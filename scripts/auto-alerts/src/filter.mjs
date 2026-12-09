import { ALLOWED_TYPES, LEVELS, PH_BOX } from "./config.mjs";

function inside(lat, lon, box) {
  return lat >= box.minLat && lat <= box.maxLat && lon >= box.minLon && lon <= box.maxLon;
}

function overlaps(box, other) {
  return (
    box.minLat <= other.maxLat &&
    box.maxLat >= other.minLat &&
    box.minLon <= other.maxLon &&
    box.maxLon >= other.minLon
  );
}

function inPhilippines(alert) {
  const iso3 = String(alert.iso3 || "").trim().toUpperCase();
  if (iso3 === "PHL") return true;

  const countries = Array.isArray(alert.countries) ? alert.countries : [];
  if (countries.some((country) => String(country).trim().toLowerCase() === "philippines")) {
    return true;
  }

  if (Number.isFinite(alert.lat) && Number.isFinite(alert.lon) && inside(alert.lat, alert.lon, PH_BOX)) {
    return true;
  }

  return Boolean(alert.polygonBox) && overlaps(alert.polygonBox, PH_BOX);
}

export function isRelevant(alert) {
  if (!ALLOWED_TYPES.includes(alert.eventType)) {
    return { relevant: false, reason: "type not allowed" };
  }
  if (!LEVELS.includes(alert.alertLevel)) {
    return { relevant: false, reason: "level not allowed" };
  }
  if (!inPhilippines(alert)) {
    return { relevant: false, reason: "outside Philippines" };
  }
  return { relevant: true, reason: "relevant" };
}
