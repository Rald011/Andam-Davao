import {
  ANNOUNCEMENTS_COLLECTION,
  SELFTEST_DOC_ID,
  markPushed,
} from "./write.mjs";
import { pushPublished } from "./push.mjs";

/** Older announcements are left alone so the first run never pushes history. */
export const DASHBOARD_PUSH_WINDOW_MS = 3 * 60 * 60 * 1000;

/** publishedAt is a server Timestamp on new docs and a display string on old ones. */
function publishedAtMs(value) {
  if (value instanceof Date) return value.getTime();
  if (value && typeof value.toDate === "function") return value.toDate().getTime();
  if (typeof value === "number") return Number.isFinite(value) ? value : null;
  if (typeof value === "string") {
    const ms = Date.parse(value);
    return Number.isNaN(ms) ? null : ms;
  }
  return null;
}

export function isDashboardPushCandidate(data, now, windowMs = DASHBOARD_PUSH_WINDOW_MS) {
  if (!data || data.status !== "published") return false;
  if (String(data.owner ?? "").trim().toLowerCase() === "pagasa") return false;
  if (data.isHistory === true) return false;
  if (data.pushedAt !== undefined && data.pushedAt !== null) return false;
  const publishedMs = publishedAtMs(data.publishedAt);
  if (publishedMs === null) return false;
  return publishedMs >= now.getTime() - windowMs;
}

/**
 * Pushes announcements published from the dashboard. A failed send is logged and
 * skipped. A failed pushedAt write after retries logs the id and throws.
 */
export async function pushDashboardAnnouncements(
  db,
  {
    env = process.env,
    now = new Date(),
    messaging,
    log = console.log,
    serverTimestamp,
    sleep,
    sentIds,
  } = {},
) {
  const summary = { checked: 0, pushed: 0, failed: 0 };
  if (!String(env.AUTO_ALERTS_PUSH_TOPIC ?? "").trim()) return summary;
  if (typeof serverTimestamp !== "function") return summary;

  const collection = db.collection(ANNOUNCEMENTS_COLLECTION);
  const snapshot = await collection.where("status", "==", "published").get();
  for (const doc of snapshot.docs) {
    if (doc.id === SELFTEST_DOC_ID) continue;
    if (sentIds && sentIds.has(doc.id)) continue;
    const data = doc.data();
    if (!isDashboardPushCandidate(data, now)) continue;

    summary.checked += 1;
    const sent = await pushPublished(doc.id, data, { env, messaging, log });
    if (!sent) {
      summary.failed += 1;
      log(`dashboard-push failed: doc=${doc.id}`);
      continue;
    }
    if (sentIds) sentIds.add(doc.id);
    await markPushed(collection.doc(doc.id), doc.id, { serverTimestamp, log, sleep });
    summary.pushed += 1;
  }

  log(
    `dashboard-push: checked=${summary.checked} pushed=${summary.pushed} failed=${summary.failed}`,
  );
  return summary;
}
