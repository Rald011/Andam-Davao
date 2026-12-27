import { planPagasaAlerts } from "./plan.mjs";
import { isDavaoCityInfo, mapSeverity } from "./map.mjs";
import { manilaStamp } from "../map.mjs";
import { validateAnnouncement } from "../validate.mjs";
import { pushPublished } from "../push.mjs";
import { ACTIVITY_LOGS_COLLECTION, ANNOUNCEMENTS_COLLECTION } from "../write.mjs";

export const PAGASA_OWNER = "pagasa";
export const PAGASA_ADMIN_ID = "pagasa-auto-alerts";
export const PAGASA_ADMIN_NAME = "PAGASA auto-alerts";

const SEVERITY_ORDER = ["Advisory", "Urgent", "Emergency"];
const MAX_PAGASA_TITLE_LENGTH = 120;
const MAX_PAGASA_BODY_LENGTH = 2000;
const BODY_SEPARATOR = "\n\n";
const ALLOWED_MESSAGE_TYPES = new Set(["alert", "update", "cancel"]);

const normalizedText = (value) => String(value ?? "").trim().toLowerCase();
const text = (value) => String(value ?? "").trim();
const fitText = (value, max) => value.length <= max ? value : value.slice(0, max);

function buildBody(description, instruction, fallback) {
  const parts = [description, instruction].filter(Boolean);
  if (parts.length === 0) return fitText(fallback, MAX_PAGASA_BODY_LENGTH);
  const full = parts.join(BODY_SEPARATOR);
  if (full.length <= MAX_PAGASA_BODY_LENGTH) return full;
  if (instruction && instruction.length <= MAX_PAGASA_BODY_LENGTH) {
    if (!description) return instruction;
    const room = MAX_PAGASA_BODY_LENGTH - instruction.length - BODY_SEPARATOR.length;
    if (room > 0) {
      return `${description.slice(0, room).trimEnd()}${BODY_SEPARATOR}${instruction}`;
    }
    return instruction;
  }
  return fitText(full, MAX_PAGASA_BODY_LENGTH);
}

export function pagasaDocId(eventId) {
  if (eventId === null || eventId === undefined || String(eventId).trim() === "") {
    throw new Error("PAGASA eventId is required");
  }
  return `pagasa-${String(eventId).trim()}`;
}

function chooseCityInfo(alert) {
  const infos = Array.isArray(alert?.infos) ? alert.infos : [];
  const candidates = infos.filter(isDavaoCityInfo);
  if (candidates.length === 0) return null;

  return candidates.reduce((best, info) => {
    const severity = mapSeverity(info);
    const bestSeverity = mapSeverity(best);
    return SEVERITY_ORDER.indexOf(severity) > SEVERITY_ORDER.indexOf(bestSeverity) ? info : best;
  }, candidates[0]);
}

function latestSentValue(decision, alert, existing) {
  const raw = text(alert?.sent);
  if (raw) return raw;
  if (decision.sent instanceof Date && !Number.isNaN(decision.sent.getTime())) {
    return decision.sent.toISOString();
  }
  return existing?.latestSent ?? null;
}

function findAlert(alerts, decision) {
  const list = Array.isArray(alerts) ? alerts : [];
  return list.find((alert) => alert?.identifier === decision.latestMessageId) ??
    list.find((alert) => alert?.identifier === decision.eventId) ??
    list[0] ??
    null;
}

function toStoredEvent(doc) {
  const data = doc.data() ?? {};
  const eventId = text(data.eventId) ||
    (String(doc.id).startsWith("pagasa-") ? String(doc.id).slice("pagasa-".length) : String(doc.id));
  return {
    ...data,
    eventId,
    history: data.history === undefined ? Boolean(data.isHistory) : Boolean(data.history),
    docId: doc.id,
  };
}

async function loadStoredEvents(db) {
  const collection = db.collection(ANNOUNCEMENTS_COLLECTION);
  let snapshot;
  if (typeof collection.where === "function") {
    snapshot = await collection.where("owner", "==", PAGASA_OWNER).get();
  } else if (typeof collection.get === "function") {
    snapshot = await collection.get();
  } else {
    return [];
  }
  return snapshot.docs
    .filter((doc) => {
      const owner = normalizedText(doc.data()?.owner);
      return owner === PAGASA_OWNER;
    })
    .map(toStoredEvent);
}

function buildAnnouncement(alert, decision, existing, mode, serverTimestamp, { reopened = false } = {}) {
  const info = chooseCityInfo(alert) ??
    (Array.isArray(alert?.infos) ? alert.infos[0] : null);
  const title = fitText(text(info?.headline) || text(info?.event) ||
    text(existing?.title) || text(alert?.identifier), MAX_PAGASA_TITLE_LENGTH);
  const description = text(info?.description);
  const instruction = text(info?.instruction);
  const fallbackBody =
    [text(info?.event), text(info?.headline)].filter(Boolean).join(": ") ||
    text(existing?.body) ||
    title;
  const body = buildBody(description, instruction, fallbackBody);
  const web = text(info?.web);
  const sourceUrl = /^https?:\/\//i.test(web) ? web : (existing?.sourceUrl ?? "");
  const expiresAt = decision.expires
    ? manilaStamp(decision.expires)
    : existing?.expiresAt;
  const status = existing?.status === "published" || mode === "publish"
    ? "published"
    : "draft";

  const data = {
    title,
    body,
    severity: decision.severity,
    issuingAgency: "PAGASA",
    affectedAreas: "Davao City",
    expiresAt,
    sourceUrl,
    status,
    owner: PAGASA_OWNER,
    eventId: decision.eventId,
    latestSent: latestSentValue(decision, alert, existing),
    latestMessageId: decision.latestMessageId,
    messageIds: Array.isArray(decision.messageIds) ? [...decision.messageIds] : [],
    pushPending: false,
  };
  if (reopened) {
    data.isHistory = false;
    data.closed = false;
    data.notifiedSeverity = null;
  } else if (existing?.isHistory) {
    data.isHistory = true;
  }
  if (text(alert?.msgType)) data.msgType = text(alert.msgType);
  if (status === "published" && existing?.status !== "published") {
    if (typeof serverTimestamp !== "function") {
      throw new Error("serverTimestamp is required to publish an announcement");
    }
    data.publishedAt = serverTimestamp();
  }

  validateAnnouncement(data);
  return { data, action: status === "published"
    ? (existing?.status === "published" ? "UPDATE_ANNOUNCEMENT" : "PUBLISH_ANNOUNCEMENT")
    : (existing ? "UPDATE_ANNOUNCEMENT" : "CREATE_ANNOUNCEMENT") };
}

async function logActivity(db, action, details, options) {
  const logs = db.collection(ACTIVITY_LOGS_COLLECTION);
  if (!logs || typeof logs.add !== "function") return;
  const now = options.now;
  const timestamp = typeof now === "function"
    ? now()
    : now instanceof Date
      ? now.toISOString()
      : new Date().toISOString();
  await logs.add({
    action,
    admin: PAGASA_ADMIN_ID,
    adminName: PAGASA_ADMIN_NAME,
    collection: ANNOUNCEMENTS_COLLECTION,
    details,
    timestamp,
  });
}

export async function writePagasaDecision(db, decision, options = {}) {
  const {
    mode,
    alerts = [],
    now = new Date(),
    env = process.env,
    messaging,
    log = console.log,
    serverTimestamp,
    existingByEventId,
    sentIds,
  } = options;

  if (mode !== "draft" && mode !== "publish") {
    throw new Error(`Unsupported auto-alerts mode: ${mode}`);
  }
  if (!decision || typeof decision !== "object") {
    throw new Error("PAGASA decision is required");
  }
  if (decision.action === "stale" || decision.reason === "stale") {
    return { written: false, skipped: true, pushed: false, reason: "stale" };
  }

  const alert = options.alert ?? findAlert(alerts, decision);
  if (normalizedText(alert?.status) !== "actual" ||
    !ALLOWED_MESSAGE_TYPES.has(normalizedText(alert?.msgType))) {
    return { written: false, skipped: true, pushed: false, reason: "ignored message" };
  }

  const stored = Array.isArray(options.storedEvents)
    ? options.storedEvents.find((event) => String(event?.eventId) === String(decision.eventId))
    : null;
  const docId = options.docId ?? stored?.docId ??
    existingByEventId?.get(decision.eventId)?.docId ??
    pagasaDocId(decision.eventId);
  const ref = db.collection(ANNOUNCEMENTS_COLLECTION).doc(docId);

  let existing;
  if (existingByEventId?.has(decision.eventId)) {
    existing = existingByEventId.get(decision.eventId).data;
  } else if (options.existing !== undefined) {
    existing = options.existing;
  } else if (typeof ref.get === "function") {
    const snapshot = await ref.get();
    existing = snapshot && snapshot.exists ? snapshot.data() : null;
  } else {
    existing = null;
  }

  const archive = decision.action === "history" ||
    decision.history === true ||
    Boolean(existing && !decision.relevant);

  if (!existing && (archive || !decision.relevant || decision.expired)) {
    return { written: false, skipped: true, pushed: false, reason: "no document created" };
  }

  if (archive) {
    const closesEvent = decision.action === "history" ||
      decision.lifecycle === "cancel" ||
      decision.lifecycle === "allClear";
    const data = {
      owner: PAGASA_OWNER,
      eventId: decision.eventId,
      isHistory: true,
      closed: closesEvent,
      latestSent: latestSentValue(decision, alert, existing),
      latestMessageId: decision.latestMessageId,
      messageIds: Array.isArray(decision.messageIds) ? [...decision.messageIds] : [],
      pushPending: false,
    };
    if (text(alert?.msgType)) data.msgType = text(alert.msgType);
    await ref.set(data, { merge: true });
    const action = decision.action === "history" ? "CANCEL_ANNOUNCEMENT" : "UPDATE_ANNOUNCEMENT";
    const details = decision.action === "history"
      ? `Cancelled advisory: ${existing?.title || decision.eventId}`
      : `Archived advisory: ${existing?.title || decision.eventId}`;
    await logActivity(db, action, details, { ...options, now });
    return { written: true, skipped: false, pushed: false, action };
  }

  const reopened = decision.reopen === true ||
    Boolean(
      existing?.isHistory &&
      decision.action !== "history" &&
      decision.relevant === true &&
      decision.history !== true,
    );
  const built = buildAnnouncement(
    alert,
    decision,
    existing,
    mode,
    serverTimestamp,
    { reopened },
  );
  const data = built.data;
  const shouldNotify = mode === "publish" && decision.notify === true && data.isHistory !== true;
  data.pushPending = shouldNotify;
  await ref.set(data, { merge: true });

  const details = data.status === "published"
    ? `Published advisory: ${data.title}`
    : `Saved advisory draft: ${data.title}`;
  await logActivity(db, built.action, details, { ...options, now });

  if (!shouldNotify) {
    return { written: true, skipped: false, pushed: false, action: built.action };
  }

  const pushed = await pushPublished(docId, data, { env, messaging, log });
  if (!pushed) {
    log(`pagasa-push pending: doc=${docId}`);
    return { written: true, skipped: false, pushed: false, pending: true, action: built.action };
  }

  const previousSeverity = reopened ? null : existing?.notifiedSeverity;
  const notifiedSeverity = previousSeverity &&
    SEVERITY_ORDER.indexOf(previousSeverity) > SEVERITY_ORDER.indexOf(decision.severity)
    ? previousSeverity
    : decision.severity;
  await ref.set(
    { pushPending: false, notifiedSeverity },
    { merge: true },
  );
  if (sentIds) sentIds.add(docId);
  return { written: true, skipped: false, pushed: true, action: built.action };
}

export async function writePagasaAlerts(db, alerts, mode, options = {}) {
  if (mode !== "draft" && mode !== "publish") {
    throw new Error(`Unsupported auto-alerts mode: ${mode}`);
  }
  const {
    now = new Date(),
    log = console.log,
    storedEvents,
  } = options;

  const loaded = Array.isArray(storedEvents) ? [] : await loadStoredEvents(db);
  const planEvents = Array.isArray(storedEvents) ? storedEvents : loaded;
  const existingByEventId = new Map();
  for (const doc of loaded) {
    existingByEventId.set(doc.eventId, {
      docId: doc.docId,
      data: doc,
    });
  }
  const decisions = planPagasaAlerts(Array.isArray(alerts) ? alerts : [], planEvents, {
    now,
    log,
  });

  const summary = { written: 0, skipped: 0, pushed: 0, failed: 0 };
  for (const decision of decisions) {
    try {
      const result = await writePagasaDecision(db, decision, {
        ...options,
        mode,
        alerts,
        now,
        log,
        storedEvents: planEvents,
        existingByEventId,
      });
      if (result.written) summary.written += 1;
      else summary.skipped += 1;
      if (result.pushed) summary.pushed += 1;
      if (result.pending) summary.failed += 1;
    } catch (error) {
      summary.failed += 1;
      log(
        `pagasa write failed: eventId=${decision.eventId} error=${error?.message ?? error}`,
      );
    }
  }
  return summary;
}
