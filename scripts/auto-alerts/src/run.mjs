import { pathToFileURL } from "node:url";
import { parseGdacs } from "./parse.mjs";
import { isRelevant } from "./filter.mjs";
import { manilaStamp, toAnnouncement } from "./map.mjs";
import { validateAnnouncement } from "./validate.mjs";
import { connectFirestore, writeAnnouncement, SELFTEST_DOC_ID } from "./write.mjs";
import { pushDashboardAnnouncements } from "./dashboard.mjs";
import {
  effectivePagasaMode,
  readPagasaMode,
  runPagasaAlerts,
} from "./pagasa/run.mjs";

export { effectivePagasaMode, readPagasaMode };

const FEED_URL = "https://www.gdacs.org/xml/gdacs_cap.xml";
const MODES = ["off", "draft", "publish"];
const SELFTEST_EXPIRY_MS = 60 * 60 * 1000;
const MAX_RETRIES = 3;
const RETRY_BACKOFF_MS = 500;
const FETCH_TIMEOUT_MS = 15000;

const defaultSleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

function selfTestAnnouncement(now) {
  return {
    docId: SELFTEST_DOC_ID,
    title: "SYNTHETIC TEST, ignore",
    body: "Synthetic self-test from the auto-alerts job. Not a real alert.",
    severity: "Advisory",
    affectedAreas: "Philippines",
    issuingAgency: "GDACS",
    status: "draft",
    expiresAt: manilaStamp(new Date(now.getTime() + SELFTEST_EXPIRY_MS)),
    sourceUrl: "",
  };
}

export function readMode(value) {
  const mode = String(value ?? "off").trim().toLowerCase();
  if (!MODES.includes(mode)) {
    throw new Error(`AUTO_ALERTS_MODE must be off, draft or publish, got "${mode}"`);
  }
  return mode;
}

function describeCause(cause) {
  if (cause === undefined || cause === null) return "(none)";
  if (typeof cause === "string") return cause;
  if (cause instanceof Error) {
    const code = cause.code ? `${cause.code} ` : "";
    return `${code}${cause.message}`.trim();
  }
  if (typeof cause === "object") {
    try {
      return JSON.stringify(cause);
    } catch {
      return String(cause);
    }
  }
  return String(cause);
}

async function fetchAttempt(fetchImpl, timeoutMs) {
  const controller = new AbortController();
  let timer;
  const timeout = new Promise((_, reject) => {
    timer = setTimeout(() => {
      controller.abort();
      reject(new Error(`GDACS fetch timed out after ${timeoutMs}ms`));
    }, timeoutMs);
  });
  try {
    return await Promise.race([
      (async () => {
        const response = await fetchImpl(FEED_URL, {
          headers: { "user-agent": "andam-davao-alerts/0.1" },
          signal: controller.signal,
        });
        if (!response.ok) {
          throw new Error(`GDACS fetch failed: HTTP ${response.status}`);
        }
        return response.text();
      })(),
      timeout,
    ]);
  } finally {
    clearTimeout(timer);
  }
}

export async function fetchFeed(
  fetchImpl,
  {
    log = console.log,
    sleep = defaultSleep,
    timeoutMs = FETCH_TIMEOUT_MS,
    backoffMs = RETRY_BACKOFF_MS,
  } = {},
) {
  const host = new URL(FEED_URL).host;
  let lastError;
  for (let attempt = 1; attempt <= MAX_RETRIES + 1; attempt += 1) {
    try {
      return await fetchAttempt(fetchImpl, timeoutMs);
    } catch (error) {
      lastError = error;
      const retrying = attempt <= MAX_RETRIES;
      log(
        `GDACS fetch failed: host=${host} attempt=${attempt}/${MAX_RETRIES + 1} error=${error?.message ?? error} cause=${describeCause(error?.cause)}${retrying ? ", retrying" : ", giving up"}`,
      );
      if (!retrying) break;
      await sleep(backoffMs * attempt);
    }
  }
  throw new Error(
    `GDACS fetch failed after ${MAX_RETRIES + 1} attempts: ${lastError?.message ?? lastError}`,
    { cause: lastError?.cause ?? lastError },
  );
}

export async function run({
  env = process.env,
  fetchImpl = fetch,
  now = new Date(),
  connect = connectFirestore,
  messaging,
  log = console.log,
  sleep,
  pagasa = {},
} = {}) {
  const mode = readMode(env.AUTO_ALERTS_MODE);
  if (mode === "off") {
    return { mode, fetched: 0, relevant: 0, written: 0, skipped: 0 };
  }
  const pagasaMode = effectivePagasaMode(mode, env.AUTO_ALERTS_PAGASA_MODE);

  let gdacsError;
  let alerts = [];
  try {
    const xml = await fetchFeed(fetchImpl, { log, sleep });
    alerts = parseGdacs(xml);
  } catch (error) {
    gdacsError = error;
  }

  const relevant = alerts.filter((alert) => isRelevant(alert).relevant);

  // Validate the whole batch before any write, so a bad document writes nothing.
  const announcements = relevant.map((alert) => toAnnouncement(alert, { now, mode }));
  for (const announcement of announcements) {
    try {
      validateAnnouncement(announcement);
    } catch (error) {
      throw new Error(`${announcement.docId}: ${error.message}`);
    }
  }

  const { db, serverTimestamp } = await connect(env);
  let written = 0;
  let skipped = 0;
  let stampFailure;
  const sentIds = new Set();
  const writeOptions = {
    serverTimestamp,
    env,
    messaging,
    log,
    sleep,
    sentIds,
  };
  for (const announcement of announcements) {
    try {
      const result = await writeAnnouncement(db, announcement, mode, writeOptions);
      if (result.written) written += 1;
      else skipped += 1;
    } catch (error) {
      if (error?.code !== "PUSHED_AT_WRITE_FAILED") throw error;
      stampFailure ??= error;
    }
  }

  if (mode === "draft" && env.AUTO_ALERTS_SELFTEST === "1") {
    const announcement = selfTestAnnouncement(now);
    try {
      validateAnnouncement(announcement);
    } catch (error) {
      throw new Error(`${announcement.docId}: ${error.message}`);
    }
    const result = await writeAnnouncement(db, announcement, mode, writeOptions);
    if (result.written) written += 1;
    else skipped += 1;
  }

  let pagasaError;
  let pagasaSummary = {
    mode: pagasaMode,
    feedEntries: 0,
    recentEntries: 0,
    fetched: 0,
    capSkipped: 0,
    capFailed: 0,
    written: 0,
    skipped: 0,
    pushed: 0,
    failed: 0,
  };
  if (pagasaMode !== "off") {
    try {
      pagasaSummary = await runPagasaAlerts(db, {
        env,
        fetchImpl,
        now,
        log,
        messaging,
        sleep,
        serverTimestamp,
        sentIds,
        ...pagasa,
        mode: pagasaMode,
      });
      if (pagasaSummary.failed > 0) {
        pagasaError = new Error(
          `PAGASA alerts failed: ${pagasaSummary.failed} item(s) failed`,
        );
        log(`pagasa failed: ${pagasaError.message}`);
      }
    } catch (error) {
      pagasaError = error;
      log(`pagasa failed: ${error.message}`);
    }
    log(
      `pagasa-summary: mode=${pagasaSummary.mode} feedEntries=${pagasaSummary.feedEntries} recentEntries=${pagasaSummary.recentEntries} parsed=${pagasaSummary.fetched} capFailed=${pagasaSummary.capFailed} written=${pagasaSummary.written} pushed=${pagasaSummary.pushed} failed=${pagasaSummary.failed}`,
    );
  }

  // Announcements published from the dashboard are pushed after the GDACS and
  // PAGASA work, even when a feed fetch has failed. Push failures are logged and
  // never fail the run. A pushedAt write failure after retries fails the job after
  // the dashboard step finishes; a GDACS or PAGASA failure fails the job after
  // the other work and dashboard step finish.
  let dashboard = { checked: 0, pushed: 0, failed: 0 };
  try {
    dashboard = await pushDashboardAnnouncements(db, {
      env,
      now,
      messaging,
      log,
      serverTimestamp,
      sleep,
      sentIds,
    });
  } catch (error) {
    log(`dashboard-push failed: ${error.message}`);
    if (error?.code === "PUSHED_AT_WRITE_FAILED") stampFailure ??= error;
  }

  if (gdacsError) throw gdacsError;
  if (pagasaError) throw pagasaError;
  if (stampFailure) throw stampFailure;
  return {
    mode,
    fetched: alerts.length,
    relevant: relevant.length,
    written,
    skipped,
    dashboard,
    pagasa: pagasaSummary,
  };
}

async function main() {
  try {
    const result = await run();
    console.log(
      `auto-alerts: mode=${result.mode} fetched=${result.fetched} relevant=${result.relevant} written=${result.written} skipped=${result.skipped}`,
    );
  } catch (error) {
    console.error(`auto-alerts failed: ${error.message}`);
    process.exitCode = 1;
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  await main();
}
