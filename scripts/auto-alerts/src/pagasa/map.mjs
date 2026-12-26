const DAVAO_CITY_NAMES = new Set(["davao city", "city of davao"]);
// PSA: City of Davao 1130700000, correspondence code 112402000.
const DAVAO_CITY_GEOCODES = new Set(["112402000", "1130700000"]);

const SEVERITY_ORDER = ["Advisory", "Urgent", "Emergency"];

const normalizedText = (value) => String(value ?? "").trim().toLowerCase();

function parseTime(value, label) {
  if (value instanceof Date) {
    const date = new Date(value.getTime());
    if (Number.isNaN(date.getTime())) throw new TypeError(`Invalid ${label}`);
    return date;
  }
  if (value === null || value === undefined || String(value).trim() === "") {
    throw new TypeError(`Missing ${label}`);
  }
  const raw = String(value).trim();
  const date = new Date(raw);
  if (Number.isNaN(date.getTime())) throw new SyntaxError(`Invalid ${label}`);
  return date;
}

export function parseExpiry(value) {
  if (value instanceof Date) {
    const date = new Date(value.getTime());
    return Number.isNaN(date.getTime()) ? null : date;
  }
  if (value === null || value === undefined || String(value).trim() === "") {
    return null;
  }

  const raw = String(value).trim();
  if (!/(?:Z|[+-]\d{2}:?\d{2})$/.test(raw)) return null;
  const date = new Date(raw);
  return Number.isNaN(date.getTime()) ? null : date;
}

function normalizeAreaPart(value) {
  return String(value ?? "")
    .normalize("NFKD")
    .replace(/[^a-z0-9]+/gi, " ")
    .trim()
    .toLowerCase();
}

export function isDavaoCityInfo(info) {
  if (!info || typeof info !== "object" || Array.isArray(info)) return false;

  const areas = Array.isArray(info.areas) ? info.areas : [];
  return areas.some((area) => {
    if (!area || typeof area !== "object" || Array.isArray(area)) return false;

    const parts = String(area.desc ?? "")
      .split(/[,;|/()]+|\s+and\s+/i)
      .map(normalizeAreaPart)
      .filter(Boolean);
    if (parts.some((part) => DAVAO_CITY_NAMES.has(part))) return true;

    const geocodes = Array.isArray(area.geocodes) ? area.geocodes : [];
    return geocodes.some((geocode) => {
      if (!geocode || typeof geocode !== "object" || Array.isArray(geocode)) return false;
      const value = String(geocode.value ?? "").trim();
      return DAVAO_CITY_GEOCODES.has(value);
    });
  });
}

function stronger(left, right) {
  return SEVERITY_ORDER.indexOf(right) > SEVERITY_ORDER.indexOf(left) ? right : left;
}

function explicitHazardSeverity(info) {
  const text = [info.event, info.headline]
    .filter((value) => String(value ?? "").trim() !== "")
    .join(" ");
  if (!text) return null;

  const cyclone = /\bwind\s+signal\s*(?:no(?:\.|\s)?|number|#)?\s*([1-5])(?![0-9])/i.exec(text);
  if (cyclone) {
    const signal = Number(cyclone[1]);
    if (signal >= 4) return "Emergency";
    if (signal >= 2) return "Urgent";
    return "Advisory";
  }

  const rainfall = /\b(red|orange|yellow)\b[^.;]{0,40}\b(?:heavy\s+)?(?:rainfall|flood)\b|\b(?:heavy\s+)?(?:rainfall|flood)[^.;]{0,40}\b(red|orange|yellow)\b/i.exec(text);
  const color = rainfall?.[1] ?? rainfall?.[2];
  if (color) {
    if (color.toLowerCase() === "red") return "Emergency";
    if (color.toLowerCase() === "orange") return "Urgent";
    return "Advisory";
  }

  return null;
}

function genericSeverity(info) {
  const severity = normalizedText(info.severity);
  const responseType = normalizedText(info.responseType);
  const urgency = normalizedText(info.urgency);
  const warningPhase = responseType === "prepare" || responseType === "execute";

  if (severity === "extreme") {
    return warningPhase || urgency === "immediate" ? "Emergency" : "Urgent";
  }
  if (severity === "severe") {
    return warningPhase || urgency === "immediate" ? "Urgent" : "Advisory";
  }
  return "Advisory";
}

export function mapSeverity(info) {
  if (!info || typeof info !== "object" || Array.isArray(info)) return "Advisory";

  const generic = genericSeverity(info);
  const explicit = explicitHazardSeverity(info);
  return explicit ? stronger(generic, explicit) : generic;
}

export function mapPagasaInfo(info, { msgType = "Alert", status = "", now = new Date() } = {}) {
  const nowDate = parseTime(now, "now value");
  const lifecycle =
    normalizedText(msgType) === "cancel"
      ? "cancel"
      : normalizedText(info?.responseType) === "allclear"
        ? "allClear"
        : "active";

  const expires = parseExpiry(info?.expires);
  const expired = expires === null || expires.getTime() <= nowDate.getTime();
  const relevant = isDavaoCityInfo(info);
  const severity = lifecycle === "active" ? mapSeverity(info) : "Advisory";
  const allowedMessage = ["alert", "update"].includes(normalizedText(msgType));
  const notifyEligible =
    normalizedText(status) === "actual" &&
    allowedMessage &&
    lifecycle === "active" &&
    relevant &&
    !expired &&
    (severity === "Urgent" || severity === "Emergency");

  return {
    lifecycle,
    relevant,
    expires,
    expired,
    severity,
    notifyEligible,
  };
}
