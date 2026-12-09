import { test } from "node:test";
import assert from "node:assert/strict";
import { buildDemoAnnouncement } from "../src/demo-alert.mjs";

const EXPIRES = /^\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01]) (0[1-9]|1[0-2]):[0-5]\d (AM|PM)$/;

test("buildDemoAnnouncement fills the default demo fields", () => {
  const now = new Date("2026-12-09T00:00:00Z");
  const announcement = buildDemoAnnouncement(now, {});

  assert.equal(announcement.docId, `demo-${now.getTime()}`);
  assert.equal(announcement.title, "Class Demo: Davao Flood Advisory");
  assert.equal(
    announcement.body,
    "Simulated end-to-end alert for live demonstration. Not a real emergency.",
  );
  assert.equal(announcement.severity, "Urgent");
  assert.equal(announcement.affectedAreas, "Davao City");
  assert.equal(announcement.issuingAgency, "GDACS");
  assert.equal(announcement.status, "published");
  assert.equal(announcement.expiresAt, "2026-12-09 09:00 AM");
  assert.equal(announcement.sourceUrl, "");
});

test("buildDemoAnnouncement uses the supplied inputs", () => {
  const now = new Date("2026-12-09T00:00:00Z");
  const announcement = buildDemoAnnouncement(now, {
    DEMO_SEVERITY: "Emergency",
    DEMO_TITLE: "Drill: evacuation",
    DEMO_BODY: "Practice only.",
    DEMO_AFFECTED_AREAS: "Davao del Sur",
  });

  assert.equal(announcement.severity, "Emergency");
  assert.equal(announcement.title, "Drill: evacuation");
  assert.equal(announcement.body, "Practice only.");
  assert.equal(announcement.affectedAreas, "Davao del Sur");
});

test("buildDemoAnnouncement gives each timestamp a unique docId", () => {
  const first = buildDemoAnnouncement(new Date("2026-12-09T00:00:00Z"), {});
  const second = buildDemoAnnouncement(new Date("2026-12-09T00:00:01Z"), {});

  assert.notEqual(first.docId, second.docId);
});

test("buildDemoAnnouncement writes a validator-shaped expiresAt", () => {
  const announcement = buildDemoAnnouncement(new Date("2026-12-09T15:30:00Z"), {});

  assert.match(announcement.expiresAt, EXPIRES);
});

test("buildDemoAnnouncement rejects an unknown severity", () => {
  assert.throws(
    () => buildDemoAnnouncement(new Date("2026-12-09T00:00:00Z"), { DEMO_SEVERITY: "Red" }),
    /DEMO_SEVERITY must be Advisory, Urgent or Emergency/,
  );
});
