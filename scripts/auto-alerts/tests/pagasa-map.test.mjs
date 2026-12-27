import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { parsePagasaCap } from "../src/pagasa/parse.mjs";
import {
  isDavaoCityInfo,
  mapPagasaInfo,
  mapSeverity,
  parseExpiry,
} from "../src/pagasa/map.mjs";

const capSample = readFileSync(
  new URL("../fixtures/pagasa-cap-gfa-sample-2026-12-07.xml", import.meta.url),
  "utf8",
);

const now = new Date("2026-12-26T00:00:00Z");
const futureManila = "2026-12-27T00:00:00+08:00";

const davaoCity = {
  desc: "Davao City",
  polygons: [],
  geocodes: [{ name: "SAME", value: "112402000" }],
};

const syntheticInfo = (overrides = {}) => ({
  event: "SYNTHETIC flood advisory",
  responseType: "Prepare",
  urgency: "Future",
  severity: "Severe",
  expires: futureManila,
  areas: [davaoCity],
  ...overrides,
});

test("the real PAGASA flood sample does not match Davao City", () => {
  const [info] = parsePagasaCap(capSample).infos;
  const mapped = mapPagasaInfo(info, { msgType: "Update", status: "Actual", now });

  assert.equal(isDavaoCityInfo(info), false);
  assert.equal(mapped.relevant, false);
  assert.equal(mapped.lifecycle, "allClear");
  assert.equal(mapped.notifyEligible, false);
});

test("SYNTHETIC area names match explicit city forms only", () => {
  const info = (desc) => ({ areas: [{ desc, polygons: [], geocodes: [] }] });

  assert.equal(isDavaoCityInfo(info("Davao City")), true);
  assert.equal(isDavaoCityInfo(info("City of Davao")), true);
  assert.equal(isDavaoCityInfo(info("Davao City (Davao del Sur)")), true);
  assert.equal(isDavaoCityInfo(info("Davao (Davao City)")), true);
  assert.equal(isDavaoCityInfo(info("Davao City, Davao del Sur")), true);
  assert.equal(isDavaoCityInfo(info("Davao City and Davao del Sur")), true);

  assert.equal(isDavaoCityInfo(info("Davao del Sur")), false);
  assert.equal(isDavaoCityInfo(info("Davao Region")), false);
  assert.equal(isDavaoCityInfo(info("Davao")), false);
  assert.equal(isDavaoCityInfo(info("Mindanao")), false);
  assert.equal(isDavaoCityInfo({ areas: [] }), false);
  assert.equal(isDavaoCityInfo(null), false);
});

test("SYNTHETIC geocodes match only the candidate city codes", () => {
  const info = (value) => ({
    areas: [{ desc: "", polygons: [], geocodes: [{ name: "PSGC", value }] }],
  });

  assert.equal(isDavaoCityInfo(info("112402000")), true);
  assert.equal(isDavaoCityInfo(info("1130700000")), true);
  assert.equal(isDavaoCityInfo(info("112400000")), false);
  assert.equal(isDavaoCityInfo(info("118200000")), false);
});

test("the parser fixture does not use a polygon or region to infer Davao City", () => {
  const [info] = parsePagasaCap(capSample).infos;

  assert.equal(info.areas.length, 4);
  assert.ok(info.areas.some((area) => area.polygons.length > 0));
  assert.equal(isDavaoCityInfo(info), false);
});

test("expiry parses only timed values and an already past expiry never notifies", () => {
  assert.equal(parseExpiry("2026-12-27T00:00:00+08:00").toISOString(), "2026-12-26T16:00:00.000Z");
  assert.equal(parseExpiry("2026-12-26T00:00:00"), null);
  assert.equal(parseExpiry("not-a-date"), null);
  assert.equal(parseExpiry(""), null);

  const valid = mapPagasaInfo(
    syntheticInfo({ expires: "2026-12-26T12:00:00+08:00" }),
    { now, status: "Actual", msgType: "Alert" },
  );
  assert.equal(valid.expired, false);
  assert.equal(valid.notifyEligible, true);

  const expired = mapPagasaInfo(
    syntheticInfo({ expires: "2026-12-26T00:00:00+08:00" }),
    { now, status: "Actual", msgType: "Alert" },
  );
  assert.equal(expired.expired, true);
  assert.equal(expired.notifyEligible, false);

  const missing = mapPagasaInfo(
    syntheticInfo({ expires: "" }),
    { now, status: "Actual", msgType: "Alert" },
  );
  assert.equal(missing.expires, null);
  assert.equal(missing.expired, true);
  assert.equal(missing.notifyEligible, false);
});

test("the mapper throws a clear error for an invalid now value", () => {
  assert.throws(
    () => mapPagasaInfo(syntheticInfo(), { now: "invalid", status: "Actual", msgType: "Alert" }),
    /Invalid now value/,
  );
});

test("SYNTHETIC warning scales override the generic CAP severity", () => {
  const info = (headline, overrides = {}) =>
    syntheticInfo({ event: "SYNTHETIC warning", headline, severity: "Minor", ...overrides });

  assert.equal(mapSeverity(info("Wind Signal No. 1")), "Advisory");
  assert.equal(mapSeverity(info("Wind Signal No. 2")), "Urgent");
  assert.equal(mapSeverity(info("Wind Signal No. 3")), "Urgent");
  assert.equal(mapSeverity(info("Wind Signal No. 4")), "Emergency");
  assert.equal(mapSeverity(info("Wind Signal No. 5")), "Emergency");

  assert.equal(mapSeverity(info("Yellow Rainfall Warning")), "Advisory");
  assert.equal(mapSeverity(info("Orange Rainfall Warning")), "Urgent");
  assert.equal(mapSeverity(info("Red Heavy Rainfall Warning")), "Emergency");
});

test("the generic severity table uses response evidence, not severity alone", () => {
  assert.equal(
    mapSeverity(syntheticInfo({ severity: "Extreme", responseType: "Prepare" })),
    "Emergency",
  );
  assert.equal(
    mapSeverity(syntheticInfo({ severity: "Extreme", responseType: "Monitor", urgency: "Immediate" })),
    "Emergency",
  );
  assert.equal(
    mapSeverity(syntheticInfo({ severity: "Extreme", responseType: "Monitor", urgency: "Future" })),
    "Urgent",
  );
  assert.equal(
    mapSeverity(syntheticInfo({ severity: "Severe", responseType: "Prepare" })),
    "Urgent",
  );
  assert.equal(
    mapSeverity(syntheticInfo({ severity: "Severe", responseType: "Monitor" })),
    "Advisory",
  );
  assert.equal(
    mapSeverity(syntheticInfo({ severity: "Moderate", responseType: "Prepare", urgency: "Immediate" })),
    "Advisory",
  );
  assert.equal(
    mapSeverity(syntheticInfo({ severity: "unknown", responseType: "Prepare" })),
    "Advisory",
  );
});

test("Updates receive the same severity as Alerts", () => {
  const info = syntheticInfo({ severity: "Severe", responseType: "Prepare" });

  const alert = mapPagasaInfo(info, { msgType: "Alert", status: "Actual", now });
  const update = mapPagasaInfo(info, { msgType: "Update", status: "Actual", now });

  assert.equal(alert.severity, "Urgent");
  assert.equal(update.severity, alert.severity);
  assert.equal(update.notifyEligible, true);
});

test("Status and message type are required for notification", () => {
  const notificationCases = [
    { status: "Actual", msgType: "Alert", expected: true },
    { status: "ACTUAL", msgType: "update", expected: true },
    { status: "Test", msgType: "Alert", expected: false },
    { status: "Exercise", msgType: "Alert", expected: false },
    { status: "Draft", msgType: "Alert", expected: false },
    { status: "", msgType: "Alert", expected: false },
    { status: "Actual", msgType: "Ack", expected: false },
    { status: "Actual", msgType: "Error", expected: false },
  ];

  for (const { status, msgType, expected } of notificationCases) {
    const mapped = mapPagasaInfo(syntheticInfo(), { status, msgType, now });
    assert.equal(mapped.notifyEligible, expected, `${status || "<missing>"} / ${msgType}`);
  }
});

test("narrative description text cannot create a warning-scale severity", () => {
  const info = syntheticInfo({
    event: "SYNTHETIC advisory",
    headline: "SYNTHETIC advisory",
    description: "Wind Signal No. 5",
    severity: "Moderate",
    responseType: "Monitor",
  });

  assert.equal(mapSeverity(info), "Advisory");
});

test("relevant urgent and emergency alerts are eligible for notification", () => {
  const urgent = mapPagasaInfo(syntheticInfo(), { now, status: "Actual", msgType: "Alert" });
  const emergency = mapPagasaInfo(
    syntheticInfo({ headline: "Wind Signal No. 4", severity: "Moderate" }),
    { now, status: "Actual", msgType: "Alert" },
  );

  assert.equal(urgent.lifecycle, "active");
  assert.equal(urgent.severity, "Urgent");
  assert.equal(urgent.relevant, true);
  assert.equal(urgent.notifyEligible, true);

  assert.equal(emergency.severity, "Emergency");
  assert.equal(emergency.notifyEligible, true);
});

test("Expired, AllClear and Cancel notifications never notify", () => {
  const allClear = mapPagasaInfo(
    syntheticInfo({
      responseType: "AllClear",
      event: "SYNTHETIC General Flood Advisory (Final)",
      headline: "Wind Signal No. 4",
    }),
    { now, status: "Actual", msgType: "Update" },
  );
  assert.equal(allClear.lifecycle, "allClear");
  assert.equal(allClear.severity, "Advisory");
  assert.equal(allClear.notifyEligible, false);

  const cancel = mapPagasaInfo(
    syntheticInfo({ responseType: "Prepare" }),
    { now, status: "Actual", msgType: "Cancel" },
  );
  assert.equal(cancel.lifecycle, "cancel");
  assert.equal(cancel.severity, "Advisory");
  assert.equal(cancel.notifyEligible, false);

  const expired = mapPagasaInfo(
    syntheticInfo({ expires: "2026-12-26T00:00:00+08:00" }),
    { now, status: "Actual", msgType: "Alert" },
  );
  assert.equal(expired.expired, true);
  assert.equal(expired.notifyEligible, false);
});

test("a Cancel without an info block does not crash the mapper", () => {
  assert.doesNotThrow(() => mapPagasaInfo(null, { msgType: "Cancel", status: "Actual", now }));

  const mapped = mapPagasaInfo(null, { msgType: "Cancel", status: "Actual", now });
  assert.equal(mapped.lifecycle, "cancel");
  assert.equal(mapped.relevant, false);
  assert.equal(mapped.expires, null);
  assert.equal(mapped.expired, true);
  assert.equal(mapped.severity, "Advisory");
  assert.equal(mapped.notifyEligible, false);
});
