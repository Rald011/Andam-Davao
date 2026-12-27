import { fetchPagasaAlerts } from "./fetch.mjs";
import { writePagasaAlerts } from "./write.mjs";

export const PAGASA_MODES = ["off", "draft", "publish"];
const MODE_ORDER = { off: 0, draft: 1, publish: 2 };

export function readPagasaMode(value) {
  const mode = String(value ?? "").trim().toLowerCase();
  return PAGASA_MODES.includes(mode) ? mode : "off";
}

export function effectivePagasaMode(globalMode, value) {
  const global = readPagasaMode(globalMode);
  const pagasa = readPagasaMode(value);
  return MODE_ORDER[pagasa] < MODE_ORDER[global] ? pagasa : global;
}

export async function runPagasaAlerts(
  db,
  {
    env = process.env,
    fetchImpl = fetch,
    now = new Date(),
    log = console.log,
    messaging,
    sleep,
    serverTimestamp,
    sentIds,
    timeoutMs,
    concurrency,
    windowMs,
    feedUrl,
    mode,
  } = {},
) {
  const pagasaMode = readPagasaMode(mode ?? env.AUTO_ALERTS_PAGASA_MODE);
  if (pagasaMode === "off") {
    return {
      mode: "off",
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
  }

  const fetched = await fetchPagasaAlerts(fetchImpl, {
    now,
    log,
    timeoutMs,
    concurrency,
    windowMs,
    feedUrl,
  });
  const summary = await writePagasaAlerts(db, fetched.alerts, pagasaMode, {
    now,
    env,
    messaging,
    log,
    sleep,
    serverTimestamp,
    sentIds,
  });
  return {
    mode: pagasaMode,
    feedEntries: fetched.feedEntries,
    recentEntries: fetched.recentEntries,
    fetched: fetched.alerts.length,
    capSkipped: fetched.capSkipped,
    capFailed: fetched.capFailed,
    written: summary.written,
    skipped: summary.skipped,
    pushed: summary.pushed,
    failed: fetched.capFailed + summary.failed,
  };
}
