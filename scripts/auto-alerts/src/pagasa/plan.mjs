import { isDavaoCityInfo, mapPagasaInfo, mapSeverity } from "./map.mjs";

const SEVERITY_ORDER = ["Advisory", "Urgent", "Emergency"];
const ALLOWED_MESSAGE_TYPES = new Set(["alert", "update", "cancel"]);

const normalizedText = (value) => String(value ?? "").trim().toLowerCase();
const isAllowedMessage = (alert) =>
  Boolean(alert) &&
  typeof alert === "object" &&
  normalizedText(alert.status) === "actual" &&
  ALLOWED_MESSAGE_TYPES.has(normalizedText(alert.msgType));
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

function buildComponents(alerts, storedEvents) {
  const ownerByMessageId = storedEventByMessageId(storedEvents);
  const byId = new Map();
  for (const alert of alerts) {
    if (alert && typeof alert === "object" && alert.identifier) {
      byId.set(alert.identifier, alert);
    }
  }

  const parent = new Map();
  for (const id of byId.keys()) parent.set(id, id);
  const find = (id) => {
    let root = id;
    while (parent.get(root) !== root) root = parent.get(root);
    let current = id;
    while (parent.get(current) !== current) {
      const next = parent.get(current);
      parent.set(current, root);
      current = next;
    }
    return root;
  };
  const union = (left, right) => {
    const leftRoot = find(left);
    const rightRoot = find(right);
    if (leftRoot !== rightRoot) parent.set(rightRoot, leftRoot);
  };

  const linkedRefs = new Map();
  for (const [id, alert] of byId) {
    for (const refId of referenceIds(alert.references)) {
      if (byId.has(refId)) {
        union(id, refId);
      } else if (linkedRefs.has(refId)) {
        union(id, linkedRefs.get(refId));
      } else {
        linkedRefs.set(refId, id);
      }
    }
  }

  const firstByStored = new Map();
  for (const id of byId.keys()) {
    const stored = ownerByMessageId.get(id);
    if (!stored) continue;
    if (firstByStored.has(stored)) union(id, firstByStored.get(stored));
    else firstByStored.set(stored, id);
  }

  const groups = new Map();
  for (const [id, alert] of byId) {
    const key = find(id);
    const group = groups.get(key) ?? [];
    group.push({ id, alert });
    groups.set(key, group);
  }

  const resolutions = new Map();
  const components = [];
  for (const group of groups.values()) {
    const memberIds = new Set(group.map(({ id }) => id));
    const missing = new Set();
    const storedHits = new Set();
    for (const { id, alert } of group) {
      const ownStored = ownerByMessageId.get(id);
      if (ownStored) storedHits.add(ownStored);
      for (const refId of referenceIds(alert.references)) {
        const storedRef = ownerByMessageId.get(refId);
        if (storedRef) storedHits.add(storedRef);
        if (!byId.has(refId) && !storedRef) missing.add(refId);
      }
    }

    const stored = storedEvents.find((event) => storedHits.has(event)) ?? null;
    const roots = group.filter(({ alert }) =>
      !referenceIds(alert.references).some((refId) => memberIds.has(refId)),
    );
    const candidates = roots.length > 0 ? roots : group;
    const rootItem = [...candidates].sort((left, right) => {
      const leftTime = parseTime(left.alert.sent)?.getTime() ?? -Infinity;
      const rightTime = parseTime(right.alert.sent)?.getTime() ?? -Infinity;
      return leftTime - rightTime || String(left.id).localeCompare(String(right.id));
    })[0];
    const rootsClean = roots.some(({ alert }) =>
      referenceIds(alert.references).every(
        (refId) => byId.has(refId) || ownerByMessageId.has(refId),
      ),
    );
    const missingIds = [...missing].sort();
    const missingReference = stored || rootsClean || missingIds.length === 0
      ? null
      : missingIds[0];
    const resolution = {
      id: stored ? String(stored.eventId) : rootItem.id,
      known: missingReference === null,
      missingReference,
      root: stored ?? rootItem.alert,
    };
    for (const { id } of group) resolutions.set(id, resolution);
    components.push({
      alerts: group.map(({ alert }) => alert),
      resolution,
    });
  }

  return { resolutions, components };
}

export function resolvePagasaEventId(alert, alerts = [], storedEvents = []) {
  if (!alert || typeof alert !== "object" || !alert.identifier) {
    return { id: "", known: false, missingReference: null, root: null };
  }

  const list = Array.isArray(alerts) ? [alert, ...alerts] : [alert];
  const { resolutions } = buildComponents(list, storedEvents);
  return resolutions.get(alert.identifier) ?? {
    id: alert.identifier,
    known: false,
    missingReference: null,
    root: alert,
  };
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
  const { components } = buildComponents(alerts, storedEvents);
  const groups = new Map();
  for (const component of components) {
    const eventId = component.resolution.id;
    const existing = groups.get(eventId);
    if (existing) {
      existing.alerts.push(...component.alerts);
      if (!existing.resolution.missingReference && component.resolution.missingReference) {
        existing.resolution = component.resolution;
      }
    } else {
      groups.set(eventId, {
        eventId,
        resolution: component.resolution,
        alerts: [...component.alerts],
      });
    }
  }

  return [...groups.values()].map(({ eventId, resolution, alerts: eventAlerts }) => {
    const latest = [...eventAlerts].sort((left, right) => {
      const leftTime = parseTime(left.sent)?.getTime() ?? -Infinity;
      const rightTime = parseTime(right.sent)?.getTime() ?? -Infinity;
      return leftTime - rightTime || String(left.identifier).localeCompare(String(right.identifier));
    }).at(-1);
    return { eventId, resolution, alert: latest, alerts: eventAlerts };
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

  const allowedAlerts = (Array.isArray(alerts) ? alerts : []).filter(isAllowedMessage);
  const decisions = [];
  for (const { eventId, alert, resolution, alerts: eventAlerts } of newestByEvent(allowedAlerts, storedEvents)) {
    if (resolution.missingReference) {
      log(`pagasa: missing reference ${resolution.missingReference} in ${alert.identifier}`);
    }

    const stored = ownersByEventId.get(eventId) ?? ownerByMessageId.get(alert.identifier);
    const currentOwner = stored ?? resolution.root;
    const storedMessageIds = Array.isArray(stored?.messageIds)
      ? stored.messageIds.filter(Boolean)
      : [];
    const batchMessageIds = [...new Set(
      eventAlerts.map((item) => item.identifier).filter(Boolean),
    )].sort();
    const referencedMessageIds = [...new Set(
      eventAlerts.flatMap((item) => referenceIds(item.references)),
    )].sort();
    const messageIds = [...new Set([
      ...storedMessageIds,
      ...batchMessageIds,
      ...referencedMessageIds,
    ])];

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
    const olderThanLatest = Boolean(storedLatest) && (!sent || sent.getTime() < storedLatest.getTime());
    const sameLatest = Boolean(storedLatest) &&
      Boolean(sent) &&
      sent.getTime() === storedLatest.getTime() &&
      (!stored?.latestMessageId || stored.latestMessageId === alert.identifier);
    const stale = Boolean(storedLatest) && (!sent || sent.getTime() <= storedLatest.getTime());
    const relevant = history ? Boolean(stored) : mapped.relevant;
    const storedLifecycle = normalizedText(stored?.lifecycle);
    const storedClosed = stored?.closed === true ||
      normalizedText(stored?.msgType) === "cancel" ||
      storedLifecycle === "cancel" ||
      storedLifecycle === "allclear";
    const closed = storedClosed && !history;
    const storedHistory = Boolean(stored?.history ?? stored?.isHistory);
    const reopen = storedHistory && !storedClosed && !history && !stale && mapped.relevant;
    const notifiedSeverity = reopen ? null : stored?.notifiedSeverity;

    let notify = false;
    let reason = "notRelevant";
    let action = "active";

    if (olderThanLatest) {
      action = "stale";
      reason = "stale";
    } else if (closed) {
      action = "stale";
      reason = "closed";
    } else if (history) {
      action = "history";
      reason = "history";
    } else if (stored?.pushPending && sameLatest) {
      notify = Boolean(mapped.notifyEligible);
      reason = notify ? "pendingRetry" : "notEligible";
    } else if (stale) {
      action = "stale";
      reason = "stale";
    } else if (!mapped.notifyEligible) {
      reason = mapped.relevant ? "notEligible" : "notRelevant";
    } else if (!stored || reopen) {
      notify = true;
      reason = "firstUrgentOrEmergency";
    } else {
      const currentSeverity = SEVERITY_ORDER.indexOf(mapped.severity);
      const previousSeverity = SEVERITY_ORDER.indexOf(notifiedSeverity ?? "Advisory");
      if (currentSeverity >= 1 && previousSeverity < currentSeverity) {
        notify = true;
        reason = mapped.severity === "Emergency" ? "riseToEmergency" : "firstUrgentOrEmergency";
      } else {
        reason = notifiedSeverity ? "unchanged" : "firstUrgentOrEmergency";
      }
    }

    decisions.push({
      eventId,
      latestMessageId: alert.identifier,
      messageIds,
      action,
      lifecycle,
      relevant,
      severity: history || closed ? "Advisory" : mapped.severity,
      expires: history || closed ? null : cityInfo ? mapped.expires : null,
      expired: history || closed ? true : mapped.expired,
      history: history || closed || (stale ? storedHistory : false),
      notify,
      reason,
      sent,
      stale,
      reopen,
      missingReference: resolution.missingReference,
      resolution,
      resolutionRoot: currentOwner,
    });
  }

  return decisions;
}
