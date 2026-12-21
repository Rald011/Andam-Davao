import { validateAnnouncement } from "./validate.mjs";
import { pushPublished } from "./push.mjs";

export const ANNOUNCEMENTS_COLLECTION = "announcements";
export const ACTIVITY_LOGS_COLLECTION = "activity_logs";
export const ADMIN_ID = "gdacs-auto-alerts";
export const ADMIN_NAME = "GDACS auto-alerts";
export const SELFTEST_DOC_ID = "gdacs-TEST-selftest";
export const MAX_PUSHED_AT_RETRIES = 3;
export const PUSHED_AT_RETRY_BACKOFF_MS = 100;

const defaultSleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

/**
 * Retries only the pushedAt write after a successful send. Never re-sends.
 * Logs the document id and throws when every retry fails.
 */
export async function markPushed(
  ref,
  id,
  { serverTimestamp, log = console.log, sleep = defaultSleep } = {},
) {
  let lastError;
  for (let attempt = 1; attempt <= MAX_PUSHED_AT_RETRIES + 1; attempt += 1) {
    try {
      await ref.set({ pushedAt: serverTimestamp() }, { merge: true });
      return;
    } catch (error) {
      lastError = error;
      if (attempt <= MAX_PUSHED_AT_RETRIES) {
        log(
          `pushedAt write failed: doc=${id} attempt=${attempt}/${MAX_PUSHED_AT_RETRIES + 1} error=${error?.message ?? error}, retrying`,
        );
        await sleep(PUSHED_AT_RETRY_BACKOFF_MS * attempt);
      }
    }
  }
  const message = `pushedAt write failed for ${id} after ${MAX_PUSHED_AT_RETRIES + 1} attempts: ${lastError?.message ?? lastError}`;
  log(`${message}, giving up`);
  const failure = new Error(message, { cause: lastError });
  failure.code = "PUSHED_AT_WRITE_FAILED";
  throw failure;
}

const CONTENT_FIELDS = [
  "title",
  "body",
  "severity",
  "issuingAgency",
  "affectedAreas",
  "expiresAt",
  "sourceUrl",
];

export function isCancel(announcement) {
  return String(announcement.msgType || "").trim().toLowerCase() === "cancel";
}

function content(announcement) {
  const data = {};
  for (const field of CONTENT_FIELDS) data[field] = announcement[field];
  return data;
}

function unchanged(existing, data) {
  if (!existing) return false;
  const sameContent = CONTENT_FIELDS.every(
    (field) => (existing[field] ?? "") === (data[field] ?? ""),
  );
  return (
    sameContent &&
    existing.status === data.status &&
    Boolean(existing.isHistory) === Boolean(data.isHistory)
  );
}

/** Pure write decision, so tests never need Firebase. */
export function planWrite(existing, announcement, mode, { serverTimestamp } = {}) {
  if (mode !== "draft" && mode !== "publish") {
    throw new Error(`Unsupported auto-alerts mode: ${mode}`);
  }
  validateAnnouncement(announcement);

  if (isCancel(announcement)) {
    if (!existing) {
      return {
        skipped: true,
        reason: "cancel without an existing document",
        id: announcement.docId,
      };
    }
    const data = {
      ...content(announcement),
      status: existing.status === "published" ? "published" : "draft",
      isHistory: true,
    };
    return {
      skipped: unchanged(existing, data),
      id: announcement.docId,
      data,
      action: "CANCEL_ANNOUNCEMENT",
      details: `Cancelled advisory: ${announcement.title}`,
    };
  }

  const alreadyPublished = Boolean(existing && existing.status === "published");
  const status = alreadyPublished || mode === "publish" ? "published" : "draft";
  const data = { ...content(announcement), status };

  if (status === "published" && !alreadyPublished) {
    if (typeof serverTimestamp !== "function") {
      throw new Error("serverTimestamp is required to publish an announcement");
    }
    data.publishedAt = serverTimestamp();
  }
  if (existing && existing.isHistory) data.isHistory = true;

  const action =
    status === "published"
      ? alreadyPublished
        ? "UPDATE_ANNOUNCEMENT"
        : "PUBLISH_ANNOUNCEMENT"
      : existing
        ? "UPDATE_ANNOUNCEMENT"
        : "CREATE_ANNOUNCEMENT";
  const details =
    status === "published"
      ? `Published advisory: ${announcement.title}`
      : `Saved advisory draft: ${announcement.title}`;

  return { skipped: unchanged(existing, data), id: announcement.docId, data, action, details };
}

export async function writeAnnouncement(db, announcement, mode, options = {}) {
  if (typeof announcement.docId !== "string" || announcement.docId.trim() === "") {
    throw new Error("announcement.docId is required");
  }

  const ref = db.collection(ANNOUNCEMENTS_COLLECTION).doc(announcement.docId);
  const snapshot = await ref.get();
  const existing = snapshot && snapshot.exists ? snapshot.data() : null;
  const plan = planWrite(existing, announcement, mode, options);

  if (plan.skipped) return { written: false, skipped: true, action: null };

  await ref.set(plan.data, { merge: true });
  const timestamp = options.now ? options.now() : new Date().toISOString();
  await db.collection(ACTIVITY_LOGS_COLLECTION).add({
    action: plan.action,
    admin: ADMIN_ID,
    adminName: ADMIN_NAME,
    collection: ANNOUNCEMENTS_COLLECTION,
    details: plan.details,
    timestamp,
  });

  if (
    mode === "publish" &&
    plan.action === "PUBLISH_ANNOUNCEMENT" &&
    announcement.docId !== SELFTEST_DOC_ID
  ) {
    const pushed = await pushPublished(announcement.docId, plan.data, options);
    // Stamped only on a successful send, so the dashboard step cannot push it twice.
    if (pushed) {
      if (options.sentIds) options.sentIds.add(announcement.docId);
      await markPushed(ref, announcement.docId, options);
    }
  }

  return { written: true, skipped: false, action: plan.action };
}

/** Loads the Admin SDK only at runtime; the raw key never leaves this function. */
export async function connectFirestore(env = process.env) {
  const raw = env.FIREBASE_SERVICE_ACCOUNT;
  if (typeof raw !== "string" || raw.trim() === "") {
    throw new Error("FIREBASE_SERVICE_ACCOUNT is not set");
  }

  let credentials;
  try {
    credentials = JSON.parse(raw);
  } catch {
    throw new Error("FIREBASE_SERVICE_ACCOUNT is not valid JSON");
  }
  if (
    !credentials ||
    typeof credentials !== "object" ||
    !credentials.project_id ||
    !credentials.client_email ||
    !credentials.private_key
  ) {
    throw new Error(
      "FIREBASE_SERVICE_ACCOUNT is missing project_id, client_email or private_key",
    );
  }

  const { initializeApp, cert } = await import("firebase-admin/app");
  const { getFirestore, FieldValue } = await import("firebase-admin/firestore");
  const app = initializeApp({ credential: cert(credentials) });
  return {
    db: getFirestore(app),
    serverTimestamp: () => FieldValue.serverTimestamp(),
  };
}
