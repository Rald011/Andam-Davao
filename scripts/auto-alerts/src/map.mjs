const MANILA_OFFSET_MS = 8 * 60 * 60 * 1000;
const EXPIRY_MS = 48 * 60 * 60 * 1000;

function pad(value) {
  return String(value).padStart(2, "0");
}

export function manilaStamp(date) {
  const wall = new Date(date.getTime() + MANILA_OFFSET_MS);
  const year = wall.getUTCFullYear();
  const month = pad(wall.getUTCMonth() + 1);
  const day = pad(wall.getUTCDate());
  const hour = wall.getUTCHours();
  const hour12 = hour % 12 === 0 ? 12 : hour % 12;
  return `${year}-${month}-${day} ${pad(hour12)}:${pad(wall.getUTCMinutes())} ${hour < 12 ? "AM" : "PM"}`;
}

const SEVERITY = { Orange: "Urgent", Red: "Emergency" };

export function toAnnouncement(alert, { now, mode } = {}) {
  const severity = SEVERITY[alert.alertLevel];
  if (!severity) {
    throw new Error(`Unsupported alert level: ${alert.alertLevel}`);
  }

  const start = new Date(now);
  if (Number.isNaN(start.getTime())) {
    throw new Error("Invalid now value for announcement expiry");
  }

  const description = String(alert.description || "").trim();
  const credit =
    "Source: GDACS (CC BY 4.0). Check official PAGASA, PHIVOLCS and NDRRMC channels for updates.";
  const body = [description, credit].filter(Boolean).join("\n\n");

  const countries = Array.isArray(alert.countries)
    ? alert.countries.map((country) => String(country).trim()).filter(Boolean)
    : [];
  const reportUrl = String(alert.reportUrl || "");

  return {
    title: String(alert.headline || "").trim(),
    body,
    severity,
    issuingAgency: "GDACS",
    affectedAreas: countries.length > 0 ? countries.join(", ") : "Philippines",
    expiresAt: manilaStamp(new Date(start.getTime() + EXPIRY_MS)),
    sourceUrl: reportUrl.startsWith("https://") ? reportUrl : "",
    status: mode === "publish" ? "published" : "draft",
    msgType: String(alert.msgType || "").trim(),
    docId: `gdacs-${alert.eventType}-${alert.eventId}`,
  };
}
