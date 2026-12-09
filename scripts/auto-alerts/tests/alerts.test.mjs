import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { parseGdacs } from "../src/parse.mjs";
import { isRelevant } from "../src/filter.mjs";
import { toAnnouncement } from "../src/map.mjs";
import { synthetic } from "./synthetic.mjs";

const sample = readFileSync(
  new URL("../fixtures/gdacs-sample-2026-12-09.xml", import.meta.url),
  "utf8",
);

const FIELDS = [
  "eventType",
  "eventId",
  "version",
  "identifier",
  "msgType",
  "status",
  "alertLevel",
  "headline",
  "description",
  "countries",
  "iso3",
  "lat",
  "lon",
  "polygonBox",
  "reportUrl",
  "sentAt",
];

test("real sample parses with every field and no relevant alerts", () => {
  const alerts = parseGdacs(sample);
  assert.equal(alerts.length, 7);

  for (const alert of alerts) {
    for (const field of FIELDS) {
      assert.ok(field in alert, `missing field ${field}`);
    }
    assert.ok(Array.isArray(alert.countries));
    assert.ok(alert.countries.every((country) => country === country.trim() && country !== ""));
    assert.equal(alert.polygonBox, null);
    assert.equal(isRelevant(alert).relevant, false);
  }

  const philippines = alerts.find((alert) => alert.iso3 === "PHL");
  assert.equal(philippines.alertLevel, "Green");
  assert.deepEqual(isRelevant(philippines), { relevant: false, reason: "level not allowed" });

  const onlyOrange = alerts.filter((alert) => alert.alertLevel === "Orange");
  assert.equal(onlyOrange.length, 1);
  assert.equal(onlyOrange[0].eventType, "DR");
  assert.deepEqual(isRelevant(onlyOrange[0]), { relevant: false, reason: "type not allowed" });
});

test("real sample parses with a UTF-8 BOM", () => {
  const alerts = parseGdacs(`\uFEFF${sample}`);
  assert.equal(alerts.length, 7);
  assert.equal(alerts[0].eventType, "EQ");
});

test("junk, empty and truncated input all throw", () => {
  for (const input of ["this is not xml", "", "   ", sample.slice(0, 1000)]) {
    assert.throws(() => parseGdacs(input), /GDACS parse error/);
  }
});

test("missing rss/channel, zero items and missing identifier throw", () => {
  assert.throws(() => parseGdacs("<foo />"), /missing rss\/channel/);
  assert.throws(
    () => parseGdacs("<rss><channel><title>empty</title></channel></rss>"),
    /feed has no items/,
  );
  assert.throws(
    () =>
      parseGdacs(
        "<rss><channel><item><title>no alert</title></item></channel></rss>",
      ),
    /missing cap:identifier/,
  );
});

test("SYNTHETIC fixtures are all under 10 KB", () => {
  for (const [name, xml] of Object.entries(synthetic)) {
    assert.ok(Buffer.byteLength(xml) < 10 * 1024, `${name} is too large`);
  }
});

test("SYNTHETIC Orange Philippines earthquake is relevant", () => {
  const [alert] = parseGdacs(synthetic.orangePhilippinesEarthquake);
  assert.deepEqual(isRelevant(alert), { relevant: true, reason: "relevant" });
});

test("SYNTHETIC Red cyclone with empty country and polygon over the Philippines is relevant", () => {
  const [alert] = parseGdacs(synthetic.redPhilippinesCyclone);
  assert.deepEqual(alert.countries, []);
  assert.equal(alert.iso3, "");
  assert.ok(alert.polygonBox);
  assert.deepEqual(isRelevant(alert), { relevant: true, reason: "relevant" });
});

test("SYNTHETIC Orange flood with the Philippines in country text is relevant", () => {
  const [alert] = parseGdacs(synthetic.orangeFloodCountryTextPhilippines);
  assert.equal(alert.iso3, "MYS");
  assert.ok(alert.countries.includes("Philippines"));
  assert.deepEqual(isRelevant(alert), { relevant: true, reason: "relevant" });
});

test("SYNTHETIC Red non-Philippines earthquake is not relevant", () => {
  const [alert] = parseGdacs(synthetic.redNonPhilippinesEarthquake);
  assert.deepEqual(isRelevant(alert), { relevant: false, reason: "outside Philippines" });
});

test("SYNTHETIC Green Philippines earthquake is not relevant", () => {
  const [alert] = parseGdacs(synthetic.greenPhilippinesEarthquake);
  assert.deepEqual(isRelevant(alert), { relevant: false, reason: "level not allowed" });
});

test("SYNTHETIC Orange Philippines drought is not relevant", () => {
  const [alert] = parseGdacs(synthetic.orangePhilippinesDrought);
  assert.deepEqual(isRelevant(alert), { relevant: false, reason: "type not allowed" });
});

test("SYNTHETIC mapper maps severity and rejects unknown levels", () => {
  const [orange] = parseGdacs(synthetic.orangePhilippinesEarthquake);
  const [red] = parseGdacs(synthetic.redPhilippinesCyclone);
  const [green] = parseGdacs(synthetic.greenPhilippinesEarthquake);
  const now = new Date("2026-12-09T00:00:00Z");

  assert.equal(toAnnouncement(orange, { now, mode: "publish" }).severity, "Urgent");
  assert.equal(toAnnouncement(red, { now, mode: "publish" }).severity, "Emergency");
  assert.throws(() => toAnnouncement(green, { now, mode: "publish" }), /Unsupported alert level/);
});

test("SYNTHETIC mapper expires 48 hours later in Manila time", () => {
  const [alert] = parseGdacs(synthetic.orangePhilippinesEarthquake);

  assert.equal(
    toAnnouncement(alert, { now: new Date("2026-12-09T00:00:00Z"), mode: "publish" }).expiresAt,
    "2026-12-11 08:00 AM",
  );
  assert.equal(
    toAnnouncement(alert, { now: new Date("2026-12-09T04:05:00Z"), mode: "publish" }).expiresAt,
    "2026-12-11 12:05 PM",
  );
});

test("SYNTHETIC mapper keeps a stable docId and writes the expected body", () => {
  const [alert] = parseGdacs(synthetic.orangePhilippinesEarthquake);
  const now = new Date("2026-12-09T00:00:00Z");
  const first = toAnnouncement(alert, { now, mode: "publish" });
  const second = toAnnouncement({ ...alert, version: "9" }, { now, mode: "draft" });

  assert.equal(first.docId, "gdacs-EQ-9101");
  assert.equal(second.docId, first.docId);
  assert.match(first.body, /CC BY 4\.0/);
  assert.match(first.body, /PAGASA, PHIVOLCS and NDRRMC/);
  assert.equal(first.issuingAgency, "GDACS");
  assert.equal(first.title, alert.headline);
  assert.ok(!("publishedAt" in first));
});

test("SYNTHETIC mapper joins affected areas into one string with a fallback", () => {
  const [flood] = parseGdacs(synthetic.orangeFloodCountryTextPhilippines);
  const [cyclone] = parseGdacs(synthetic.redPhilippinesCyclone);
  const now = new Date("2026-12-09T00:00:00Z");

  const listed = toAnnouncement(flood, { now, mode: "publish" });
  assert.equal(listed.affectedAreas, "Malaysia, Philippines");
  assert.equal(typeof listed.affectedAreas, "string");
  assert.ok(!Array.isArray(listed.affectedAreas));

  assert.equal(toAnnouncement(cyclone, { now, mode: "publish" }).affectedAreas, "Philippines");
});

test("SYNTHETIC mapper allows only https source URLs", () => {
  const [alert] = parseGdacs(synthetic.orangePhilippinesEarthquake);
  const now = new Date("2026-12-09T00:00:00Z");

  assert.equal(toAnnouncement(alert, { now, mode: "publish" }).sourceUrl, alert.reportUrl);
  assert.equal(
    toAnnouncement({ ...alert, reportUrl: "http://example.test/x" }, { now, mode: "publish" })
      .sourceUrl,
    "",
  );
});

test("SYNTHETIC mapper sets draft unless mode is publish", () => {
  const [alert] = parseGdacs(synthetic.orangePhilippinesEarthquake);
  const now = new Date("2026-12-09T00:00:00Z");

  assert.equal(toAnnouncement(alert, { now, mode: "publish" }).status, "published");
  assert.equal(toAnnouncement(alert, { now, mode: "draft" }).status, "draft");
  assert.equal(toAnnouncement(alert, { now }).status, "draft");
});

test("SYNTHETIC mapper output contains no em dash", () => {
  const [alert] = parseGdacs(synthetic.orangePhilippinesEarthquake);
  const announcement = toAnnouncement(alert, {
    now: new Date("2026-12-09T00:00:00Z"),
    mode: "publish",
  });

  assert.ok(!JSON.stringify(announcement).includes("\u2014"));
});
