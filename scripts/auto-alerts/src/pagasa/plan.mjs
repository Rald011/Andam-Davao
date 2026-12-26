import { isDavaoCityInfo, mapPagasaInfo, mapSeverity } from "./map.mjs";

const SEVERITY_ORDER = ["Advisory", "Urgent", "Emergency"];

const normalizedText = (value) => String(value ?? "").trim().toLowerCase();
const referenceIds = (references) => {
  if (typeof references !== "string" || references.trim() === "") return [];
  return references
    .trim()
    .split(/\s+/)
    .map((part) => {
      const id = part.split(",")[1];
      return typeof id === "string" ? id.trim() : "";
    })
    .filter(Boolean);
};

const parseTime = (value) => {
  if (value instanceof Date) {
    const time = value.getTime();
    return Number.isNaN(time) ? null : new Date(time);
  }
  if (value === null || value === undefined || String(value).trim() === "") return null;
  const time = new Date(String(value).trim());
  return Number.isNaN(time.getTime()) ? null : time;
};

const storedEventByMessageId = (storedEvents) => {
  const owner = new Map();
  for (const event of storedEvents) {
    if (!event || typeof event !== "object" || !event.eventId) continue;
    for (const messageId of Array.isArray(event.messageIds) ? event.messageIds : []) {
      if (messageId && !owner.has(messageId)) owner.set(messageId, event);
    }
  }
  return owner;
};

export function resolvePagasaEventId(alert, alerts = [], storedEvents = []) {
  if (!alert || typeof alert !== "object" || !alert.identifier) {
    return { id: "", known: false, missingReference: null, root: null };
  }

  const ownerByMessageId = storedEventByMessageId(storedEvents);
  const ownStored = ownerByMessageId.get(alert.identifier);
  if (ownStored) {
    return { id: String(ownStored.eventId), known: true, missingReference: null, root: ownStored };
  }

  const byId = new Map();
  for (const candidate of alerts) {
    if (candidate && typeof candidate === "object" && candidate.identifier) {
      byId.set(candidate.identifier, candidate);
    }
  }

  const visited = new Set(alert.identifier);
  let root = alert;
  for (let depth = 0; depth < 20; depth += 1) {
    const references = referenceIds(root.references);
    if (references.length === 0) {
      return { id: root.identifier, known: true, missingReference: null, root };
    }

    const parentId = references[0];
    const storedOwner = ownerByMessageId.get(parentId);
    if (storedOwner) {
      return {
        id: String(storedOwner.eventId),
        known: true,
        missingReference: null,
        root: storedOwner,
      };
    }

    if (visited.has(parentId)) {
      return { id: root.identifier, known: true, missingReference: null, root };
    }
    visited.add(parentId);

    const parent = byId.get(parentId);
    if (!parent) {
      return {
        id: alert.identifier,
        known: false,
        missingReference: parentId,
        root: alert,
      };
    }
    root = parent;
  }

  return { id: alert.identifier, known: false, missingReference: null, root: alert };
}

function chooseCityInfo(alert) {
  const infos = Array.isArray(alert.infos) ? alert.infos : [];
  const candidates = infos.filter(isDavaoCityInfo);
  if (candidates.length === 0) return null;

  return candidates.reduce((best, info) => {
    const severity = mapSeverity(info);
    const bestSeverity = mapSeverity(best);
    return SEVERITY_ORDER.indexOf(severity) > SEVERITY_ORDER.indexOf(bestSeverity) ? info : best;
  }, candidates[0]);
}

function newestByEvent(alerts, storedEvents) {
  const groups = new Map();
  for (const alert of alerts) {
    if (!alert || typeof alert !== "object" || !alert.identifier) continue;
    const resolution = resolvePagasaEventId(alert, alerts, storedEvents);
    const group = groups.get(resolution.id || alert.identifier) ?? [];
    group.push({ alert, resolution });
    groups.set(resolution.id || alert.identifier, group);
  }

  return [...groups.entries()].map(([eventId, items]) => {
    const latest = items.sort((left, right) => {
      const leftTime = parseTime(left.alert.sent)?.getTime() ?? -Infinity;
      const rightTime = parseTime(right.alert.sent)?.getTime() ?? -Infinity;
      return leftTime - rightTime;
    }).at(-1);
    return { eventId, resolution: latest.resolution, alert: latest.alert };
  });
}

export function planPagasaAlerts(
  alerts,
  storedEvents = [],
  { now = new Date(), log = () => {} } = {},
) {
  const ownerByMessageId = storedEventByMessageId(storedEvents);
  const ownersByEventId = new Map();
  for (const event of storedEvents) {
    if (event && typeof event === "object" && event.eventId) {
      ownersByEventId.set(event.eventId, event);
    }
  }

  const decisions = [];
  for (const { eventId, alert, resolution } of newestByEvent(alerts, storedEvents)) {
    if (resolution.missingReference) {
      log(`pagasa: missing reference ${resolution.missingReference} in ${alert.identifier}`);
    }

    const stored = ownersByEventId.get(eventId) ?? ownerByMessageId.get(alert.identifier);
    const currentOwner = stored ?? resolution.root;
    const infos = Array.isArray(alert.infos) ? alert.infos : [];
    const msgType = alert.msgType;
    const status = alert.status;
    const lifecycle = normalizedText(msgType) === "cancel"
      ? "cancel"
      : infos.some((info) => normalizedText(info?.responseType) === "allclear")
        ? "allClear"
        : "active";
    const history = lifecycle !== "active";
    const cityInfo = history ? null : chooseCityInfo(alert);
    const maintenanceInfo = cityInfo ?? infos[0] ?? null;
    const mapped = mapPagasaInfo(maintenanceInfo, { status, msgType, now });
    const sent = parseTime(alert.sent);
    const storedLatest = parseTime(stored?.latestSent);
    const stale = Boolean(storedLatest) && (!sent || sent.getTime() <= storedLatest.getTime());
    const relevant = history ? Boolean(stored) : mapped.relevant;
    const storedSeverity = stored?.severity;

    let notify = false;
    let reason = "notRelevant";

    if (stale && !stored?.pushPending) {
      reason = "stale";
    } else if (history) {
      reason = "history";
    } else if (stored?.pushPending) {
      notify = Boolean(mapped.notifyEligible);
      reason = notify ? "pendingRetry" : "notEligible";
    } else if (!mapped.notifyEligible) {
      reason = mapped.relevant ? "notEligible" : "notRelevant";
    } else if (!stored) {
      notify = true;
      reason = "firstUrgentOrEmergency";
    } else {
      const currentSeverity = SEVERITY_ORDER.indexOf(mapped.severity);
      const previousSeverity = SEVERITY_ORDER.indexOf(storedSeverity ?? "Advisory");
      if (currentSeverity >= 1 && previousSeverity < currentSeverity) {
        notify = true;
        reason = mapped.severity === "Emergency" ? "riseToEmergency" : "firstUrgentOrEmergency";
      } else {
        reason = storedSeverity ? "unchanged" : "firstUrgentOrEmergency";
      }
    }

    const action = stale && !stored?.pushPending
      ? "stale"
      : history
        ? "history"
        : "active";

    decisions.push({
      eventId,
      latestMessageId: alert.identifier,
      action,
      lifecycle,
      relevant,
      severity: history ? "Advisory" : mapped.severity,
      expires: cityInfo ? mapped.expires : null,
      expired: history ? true : mapped.expired,
      history: history || (stale ? Boolean(stored?.history) : false),
      notify,
      reason,
      sent,
      stale,
      missingReference: resolution.missingReference,
      resolution,
      resolutionRoot: currentOwner,
    });
  }

  return decisions;
}
