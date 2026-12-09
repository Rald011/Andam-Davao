const SEVERITIES = new Set(["Advisory", "Urgent", "Emergency"]);
const REQUIRED_STRINGS = ["title", "body", "affectedAreas", "issuingAgency"];
const EXPIRES = /^\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01]) (0[1-9]|1[0-2]):[0-5]\d (AM|PM)$/;

function requireNonEmpty(doc, field) {
  const value = doc[field];
  if (typeof value !== "string" || value.trim() === "") {
    throw new Error(`announcement.${field} must be a non-empty string`);
  }
}

/** Admin SDK writes bypass Firestore rules, so this is the only guard. */
export function validateAnnouncement(doc) {
  if (!doc || typeof doc !== "object" || Array.isArray(doc)) {
    throw new Error("announcement must be an object");
  }
  for (const field of REQUIRED_STRINGS) requireNonEmpty(doc, field);
  if (!SEVERITIES.has(doc.severity)) {
    throw new Error('announcement.severity must be "Advisory", "Urgent" or "Emergency"');
  }
  if (doc.status !== "draft" && doc.status !== "published") {
    throw new Error('announcement.status must be exactly "draft" or "published"');
  }
  if (typeof doc.expiresAt !== "string" || !EXPIRES.test(doc.expiresAt)) {
    throw new Error("announcement.expiresAt must match yyyy-MM-dd hh:mm AM/PM");
  }
  return doc;
}
