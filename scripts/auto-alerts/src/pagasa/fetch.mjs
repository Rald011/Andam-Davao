import { parsePagasaCap, parsePagasaFeed } from "./parse.mjs";

export const PAGASA_FEED_URL = "https://publicalert.pagasa.dost.gov.ph/feeds/";
export const PAGASA_ALLOWED_HOSTS = new Set([
  "publicalert.pagasa.dost.gov.ph",
  "src.panahon.gov.ph",
]);
export const PAGASA_FETCH_TIMEOUT_MS = 15000;
export const PAGASA_CONCURRENCY = 4;
// PAGASA CAP advisories expire within 24h of issue (12h in the GFA sample), so a
// warning still valid now was sent well inside 7 days; the extra time covers missed run days.
export const PAGASA_RECENT_WINDOW_MS = 7 * 24 * 60 * 60 * 1000;

const MAX_REDIRECTS = 5;
const REDIRECT_STATUSES = new Set([301, 302, 303, 307, 308]);
const USER_AGENT = "andam-davao-alerts/0.1";

export function allowedPagasaUrl(value, base) {
  let url;
  try {
    url = base === undefined ? new URL(value) : new URL(value, base);
  } catch {
    throw new Error(`PAGASA URL is invalid: ${value}`);
  }
  if (url.protocol !== "https:") {
    throw new Error(`PAGASA URL must use HTTPS: ${url.href}`);
  }
  if (url.username || url.password) {
    throw new Error("PAGASA URL must not contain credentials");
  }
  if (url.port || !PAGASA_ALLOWED_HOSTS.has(url.hostname)) {
    throw new Error(`PAGASA URL host is not allowed: ${url.host}`);
  }
  return url;
}

export async function fetchPagasaText(
  fetchImpl,
  value,
  { timeoutMs = PAGASA_FETCH_TIMEOUT_MS } = {},
) {
  const start = allowedPagasaUrl(value);
  const controller = new AbortController();
  let timer;
  const timeout = new Promise((_, reject) => {
    timer = setTimeout(() => {
      controller.abort();
      reject(new Error(`PAGASA fetch timed out after ${timeoutMs}ms`));
    }, timeoutMs);
  });

  try {
    return await Promise.race([
      (async () => {
        let current = start;
        for (let redirects = 0; ; redirects += 1) {
          const response = await fetchImpl(current.href, {
            headers: {
              "user-agent": USER_AGENT,
              accept: "application/xml,text/xml,*/*",
            },
            redirect: "manual",
            signal: controller.signal,
          });
          if (REDIRECT_STATUSES.has(response?.status)) {
            if (redirects >= MAX_REDIRECTS) {
              throw new Error(`PAGASA fetch failed: too many redirects for ${start.href}`);
            }
            const location =
              response.headers?.get?.("location") ??
              response.headers?.location;
            if (!location) {
              throw new Error(`PAGASA redirect missing location for ${current.href}`);
            }
            current = allowedPagasaUrl(location, current);
            continue;
          }
          if (
            response?.ok === false ||
            (typeof response?.status === "number" &&
              (response.status < 200 || response.status >= 300))
          ) {
            throw new Error(
              `PAGASA fetch failed: HTTP ${response?.status ?? "unknown"} for ${current.href}`,
            );
          }
          return await response.text();
        }
      })(),
      timeout,
    ]);
  } finally {
    clearTimeout(timer);
  }
}

export function selectRecentEntries(
  entries,
  { now = new Date(), windowMs = PAGASA_RECENT_WINDOW_MS } = {},
) {
  const nowMs = now instanceof Date ? now.getTime() : new Date(now).getTime();
  if (Number.isNaN(nowMs)) throw new TypeError("Invalid now value");
  const cutoff = nowMs - windowMs;
  return (Array.isArray(entries) ? entries : []).filter((entry) => {
    const updated = Date.parse(String(entry?.updated ?? "").trim());
    return Number.isFinite(updated) && updated >= cutoff;
  });
}

async function mapWithConcurrency(items, limit, worker) {
  const results = new Array(items.length);
  let next = 0;
  const count = Math.min(Math.max(1, Math.floor(limit)), items.length);
  await Promise.all(
    Array.from({ length: count }, async () => {
      while (next < items.length) {
        const index = next;
        next += 1;
        results[index] = await worker(items[index], index);
      }
    }),
  );
  return results;
}

export async function fetchPagasaAlerts(
  fetchImpl = fetch,
  {
    now = new Date(),
    log = console.log,
    timeoutMs = PAGASA_FETCH_TIMEOUT_MS,
    concurrency = PAGASA_CONCURRENCY,
    windowMs = PAGASA_RECENT_WINDOW_MS,
    feedUrl = PAGASA_FEED_URL,
  } = {},
) {
  const feedXml = await fetchPagasaText(fetchImpl, feedUrl, { timeoutMs });
  const feed = parsePagasaFeed(feedXml);
  const recent = selectRecentEntries(feed.entries, { now, windowMs });
  const results = await mapWithConcurrency(recent, concurrency, async (entry) => {
    try {
      if (!entry.url) throw new Error("missing CAP link");
      const capXml = await fetchPagasaText(fetchImpl, entry.url, { timeoutMs });
      return { alert: parsePagasaCap(capXml) };
    } catch (error) {
      const cause = error?.cause;
      const causeDetail = cause
        ? ` (${[cause.code, cause.message].filter(Boolean).join(" ")})`
        : "";
      log(
        `pagasa: CAP failed ${entry.url || entry.id || "(no url)"}: ${error?.message ?? error}${causeDetail}`,
      );
      return { failed: true };
    }
  });
  const alerts = results.filter((result) => result.alert).map((result) => result.alert);
  const capFailed = results.filter((result) => result.failed).length;
  return {
    alerts,
    feedEntries: feed.entries.length,
    recentEntries: recent.length,
    capSkipped: capFailed,
    capFailed,
  };
}
