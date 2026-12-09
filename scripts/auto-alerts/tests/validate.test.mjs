import { test } from "node:test";
import assert from "node:assert/strict";
import { validateAnnouncement } from "../src/validate.mjs";

function valid(overrides = {}) {
  return {
    title: "Synthetic advisory",
    body: "Synthetic body for offline tests.",
    affectedAreas: "Philippines",
    issuingAgency: "GDACS",
    severity: "Urgent",
    status: "draft",
    expiresAt: "2026-12-11 08:00 AM",
    ...overrides,
  };
}

test("accepts a valid draft", () => {
  assert.doesNotThrow(() => validateAnnouncement(valid()));
});

test("accepts a valid published document", () => {
  assert.doesNotThrow(() => validateAnnouncement(valid({ status: "published" })));
});

test("accepts each allowed severity", () => {
  for (const severity of ["Advisory", "Urgent", "Emergency"]) {
    assert.doesNotThrow(() => validateAnnouncement(valid({ severity })));
  }
});

test("rejects a non-object", () => {
  for (const value of [null, undefined, "text", 42, []]) {
    assert.throws(() => validateAnnouncement(value), /announcement must be an object/);
  }
});

test("rejects every missing or blank required string", () => {
  for (const field of ["title", "body", "affectedAreas", "issuingAgency"]) {
    for (const value of ["", "   ", null, 42, undefined]) {
      assert.throws(
        () => validateAnnouncement(valid({ [field]: value })),
        new RegExp(`announcement\\.${field} must be a non-empty string`),
      );
    }
  }
});

test("rejects an unknown severity", () => {
  for (const severity of ["Info", "urgent", "", null]) {
    assert.throws(
      () => validateAnnouncement(valid({ severity })),
      /announcement\.severity must be/,
    );
  }
});

test("rejects a status other than exactly draft or published", () => {
  for (const status of ["Published", "cancelled", "archived", "", null, undefined]) {
    assert.throws(
      () => validateAnnouncement(valid({ status })),
      /announcement\.status must be exactly/,
    );
  }
});

test("accepts only the dashboard expiry format", () => {
  for (const expiresAt of ["2026-01-01 12:05 AM", "2026-12-31 11:59 PM", "2026-07-04 09:00 AM"]) {
    assert.doesNotThrow(() => validateAnnouncement(valid({ expiresAt })));
  }
});

test("rejects malformed expiry values", () => {
  const bad = [
    "2026-12-11",
    "2026-12-11T08:00",
    "2026-12-11 8:00 AM",
    "2026-12-11 08:00",
    "2026-13-11 08:00 AM",
    "2026-12-32 08:00 AM",
    "2026-12-11 00:00 AM",
    "2026-12-11 08:60 AM",
    "2026-12-11 08:00 am",
    "",
    null,
  ];
  for (const expiresAt of bad) {
    assert.throws(
      () => validateAnnouncement(valid({ expiresAt })),
      /announcement\.expiresAt must match yyyy-MM-dd hh:mm AM\/PM/,
    );
  }
});
