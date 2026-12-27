import { test } from "node:test";
import assert from "node:assert/strict";
import {
  effectivePagasaMode,
  readPagasaMode,
  run,
} from "../src/run.mjs";
import { PAGASA_FEED_URL } from "../src/pagasa/fetch.mjs";
import { synthetic } from "./synthetic.mjs";
import {
  PAGASA_CAP_URL,
  PAGASA_NOW,
  capXml,
  feedEntry,
  feedXml,
  okResponse,
  statusResponse,
} from "./pagasa-fakes.mjs";

function fakeDb() {
  const docs = new Map();
  const logs = [];
  return {
    docs,
    logs,
    collection(name) {
      if (name === "activity_logs") {
        return {
          async add(data) {
            logs.push(structuredClone(data));
            return { id: `log-${logs.length}` };
          },
        };
      }
      return {
        where(field, op, value) {
          assert.equal(op, "==");
          return {
            async get() {
              const matched = [...docs.entries()].filter(
                ([, data]) => data[field] === value,
              );
              return {
                docs: matched.map(([id, data]) => ({
                  id,
                  data: () => structuredClone(data),
                })),
              };
            },
          };
        },
        doc(id) {
          return {
            async get() {
              const data = docs.get(id);
              return { exists: data !== undefined, data: () => structuredClone(data) };
            },
            async set(data, options) {
              const previous = docs.get(id) || {};
              docs.set(
                id,
                options && options.merge
                  ? { ...previous, ...structuredClone(data) }
                  : structuredClone(data),
              );
            },
          };
        },
      };
    },
  };
}

test("PAGASA mode defaults to off and the global mode caps it", () => {
  assert.equal(readPagasaMode(undefined), "off");
  assert.equal(readPagasaMode(""), "off");
  assert.equal(readPagasaMode("unknown"), "off");
  assert.equal(readPagasaMode(" DRAFT "), "draft");
  assert.equal(readPagasaMode("publish"), "publish");

  assert.equal(effectivePagasaMode("off", "publish"), "off");
  assert.equal(effectivePagasaMode("draft", "publish"), "draft");
  assert.equal(effectivePagasaMode("publish", "draft"), "draft");
  assert.equal(effectivePagasaMode("publish", "publish"), "publish");
  assert.equal(effectivePagasaMode("publish", "unknown"), "off");
});

test("missing or unknown PAGASA mode never fetches PAGASA", async () => {
  for (const value of [undefined, "unknown"]) {
    let pagasaCalls = 0;
    const baseFetch = (url) => {
      if (url.includes("gdacs")) {
        return Promise.resolve(okResponse(synthetic.greenPhilippinesEarthquake));
      }
      pagasaCalls += 1;
      throw new Error(`unexpected PAGASA fetch: ${url}`);
    };
    const db = fakeDb();
    const env = { AUTO_ALERTS_MODE: "draft" };
    if (value !== undefined) env.AUTO_ALERTS_PAGASA_MODE = value;

    const result = await run({
      env,
      fetchImpl: baseFetch,
      connect: () => ({ db, serverTimestamp: () => "server-timestamp" }),
      now: PAGASA_NOW,
      log: () => {},
    });

    assert.equal(pagasaCalls, 0);
    assert.equal(result.pagasa.mode, "off");
    assert.equal(db.docs.size, 0);
  }
});

test("AUTO_ALERTS_MODE caps the PAGASA publish mode", async () => {
  for (const [globalMode, pagasaMode, expected] of [
    ["draft", "publish", "draft"],
    ["publish", "draft", "draft"],
    ["publish", "publish", "publish"],
  ]) {
    const fetchImpl = async (url) => {
      if (url.includes("gdacs")) return okResponse(synthetic.greenPhilippinesEarthquake);
      if (url === PAGASA_FEED_URL) return okResponse(feedXml([feedEntry()]));
      if (url === PAGASA_CAP_URL) return okResponse(capXml());
      throw new Error(`unexpected fetch: ${url}`);
    };
    const db = fakeDb();
    const sent = [];

    const result = await run({
      env: {
        AUTO_ALERTS_MODE: globalMode,
        AUTO_ALERTS_PAGASA_MODE: pagasaMode,
        AUTO_ALERTS_PUSH_TOPIC: "alerts",
      },
      fetchImpl,
      connect: () => ({ db, serverTimestamp: () => "server-timestamp" }),
      messaging: {
        async send(message) {
          sent.push(structuredClone(message));
        },
      },
      now: PAGASA_NOW,
      log: () => {},
    });

    assert.equal(result.pagasa.mode, expected);
    const stored = db.docs.get("pagasa-cap-1");
    assert.equal(stored.status, expected === "publish" ? "published" : "draft");
    assert.equal(sent.length, expected === "publish" ? 1 : 0);
  }
});

test("one bad PAGASA CAP file fails the run after the rest of the batch still writes", async () => {
  const badUrl = "https://src.panahon.gov.ph/cap-tool/output/gfa/bad.cap";
  const fetchImpl = async (url) => {
    if (url.includes("gdacs")) return okResponse(synthetic.greenPhilippinesEarthquake);
    if (url === PAGASA_FEED_URL) {
      return okResponse(
        feedXml([
          feedEntry({ id: "cap-1" }),
          feedEntry({
            id: "bad",
            updated: "2026-12-26T01:10:00+08:00",
            url: badUrl,
          }),
        ]),
      );
    }
    if (url === PAGASA_CAP_URL) return okResponse(capXml({ id: "cap-1" }));
    if (url === badUrl) return okResponse("<alert>broken");
    throw new Error(`unexpected fetch: ${url}`);
  };
  const db = fakeDb();
  const logs = [];

  await assert.rejects(
    () =>
      run({
        env: {
          AUTO_ALERTS_MODE: "draft",
          AUTO_ALERTS_PAGASA_MODE: "draft",
        },
        fetchImpl,
        connect: () => ({ db, serverTimestamp: () => "server-timestamp" }),
        now: PAGASA_NOW,
        log: (line) => logs.push(line),
      }),
    /PAGASA alerts failed: 1 item\(s\) failed/,
  );

  assert.equal(db.docs.has("pagasa-cap-1"), true);
  assert.ok(logs.some((line) => line.includes("bad.cap")));
  assert.ok(logs.some((line) => line.includes("pagasa failed")));
});

test("every PAGASA CAP failing with a certificate error still finishes GDACS and dashboard work", async () => {
  const urls = [1, 2].map(
    (index) => `https://src.panahon.gov.ph/cap-tool/output/gfa/cert-${index}.cap`,
  );
  const db = fakeDb();
  db.docs.set("dash-1", {
    title: "Flood advisory",
    body: "Avoid the riverbank.",
    severity: "Urgent",
    affectedAreas: "Davao City",
    issuingAgency: "Davao CDRRMO",
    status: "published",
    publishedAt: new Date("2026-12-09T11:00:00Z"),
  });
  const sent = [];
  const logs = [];
  const now = new Date("2026-12-09T12:00:00Z");
  const fetchImpl = async (url) => {
    if (url.includes("gdacs")) return okResponse(synthetic.orangePhilippinesEarthquake);
    if (url === PAGASA_FEED_URL) {
      return okResponse(
        feedXml(
          urls.map((url, index) =>
            feedEntry({
              id: `cert-${index + 1}`,
              updated: `2026-12-09T01:0${index}:00+08:00`,
              url,
            }),
          ),
        ),
      );
    }
    if (urls.includes(url)) {
      const error = new TypeError("fetch failed");
      error.cause = Object.assign(new Error("unable to verify the first certificate"), {
        code: "UNABLE_TO_VERIFY_LEAF_SIGNATURE",
      });
      throw error;
    }
    throw new Error(`unexpected fetch: ${url}`);
  };

  await assert.rejects(
    () =>
      run({
        env: {
          AUTO_ALERTS_MODE: "publish",
          AUTO_ALERTS_PAGASA_MODE: "publish",
          AUTO_ALERTS_PUSH_TOPIC: "alerts",
        },
        fetchImpl,
        connect: () => ({ db, serverTimestamp: () => "server-timestamp" }),
        messaging: {
          async send(message) {
            sent.push(structuredClone(message));
          },
        },
        now,
        log: (line) => logs.push(line),
        sleep: async () => {},
      }),
    /PAGASA alerts failed: 2 item\(s\) failed/,
  );

  assert.equal(db.docs.has("gdacs-EQ-9101"), true);
  assert.deepEqual(db.docs.get("dash-1").pushedAt, "server-timestamp");
  assert.equal(sent.length, 2);
  assert.ok(logs.some((line) => line.includes("UNABLE_TO_VERIFY_LEAF_SIGNATURE")));
  assert.ok(logs.some((line) => line.includes("pagasa failed")));
});

test("PAGASA failure fails the run after GDACS writes and the dashboard push finish", async () => {
  const db = fakeDb();
  db.docs.set("dash-1", {
    title: "Flood advisory",
    body: "Avoid the riverbank.",
    severity: "Urgent",
    affectedAreas: "Davao City",
    issuingAgency: "Davao CDRRMO",
    status: "published",
    publishedAt: new Date("2026-12-09T11:00:00Z"),
  });
  const sent = [];
  const logs = [];
  const now = new Date("2026-12-09T12:00:00Z");
  const fetchImpl = async (url) => {
    if (url.includes("gdacs")) return okResponse(synthetic.orangePhilippinesEarthquake);
    if (url === PAGASA_FEED_URL) return statusResponse(503);
    throw new Error(`unexpected fetch: ${url}`);
  };

  await assert.rejects(
    () =>
      run({
        env: {
          AUTO_ALERTS_MODE: "publish",
          AUTO_ALERTS_PAGASA_MODE: "publish",
          AUTO_ALERTS_PUSH_TOPIC: "alerts",
        },
        fetchImpl,
        connect: () => ({ db, serverTimestamp: () => "server-timestamp" }),
        messaging: {
          async send(message) {
            sent.push(structuredClone(message));
          },
        },
        now,
        log: (line) => logs.push(line),
        sleep: async () => {},
      }),
    /PAGASA fetch failed: HTTP 503/,
  );

  assert.equal(db.docs.has("gdacs-EQ-9101"), true);
  assert.deepEqual(db.docs.get("dash-1").pushedAt, "server-timestamp");
  assert.equal(sent.length, 2);
  assert.ok(logs.some((line) => line.includes("pagasa failed")));
});

test("PAGASA summary line logs counts on successful and partial-failure runs", async () => {
  const successLogs = [];
  const successFetch = async (url) => {
    if (url.includes("gdacs")) return okResponse(synthetic.greenPhilippinesEarthquake);
    if (url === PAGASA_FEED_URL) return okResponse(feedXml([feedEntry()]));
    if (url === PAGASA_CAP_URL) return okResponse(capXml());
    throw new Error(`unexpected fetch: ${url}`);
  };
  const successDb = fakeDb();
  const sent = [];
  await run({
    env: {
      AUTO_ALERTS_MODE: "publish",
      AUTO_ALERTS_PAGASA_MODE: "publish",
      AUTO_ALERTS_PUSH_TOPIC: "alerts",
    },
    fetchImpl: successFetch,
    connect: () => ({ db: successDb, serverTimestamp: () => "server-timestamp" }),
    messaging: {
      async send(message) {
        sent.push(structuredClone(message));
      },
    },
    now: PAGASA_NOW,
    log: (line) => successLogs.push(line),
  });

  assert.ok(
    successLogs.includes(
      "pagasa-summary: mode=publish feedEntries=1 recentEntries=1 parsed=1 capFailed=0 written=1 pushed=1 failed=0",
    ),
  );

  const badUrl = "https://src.panahon.gov.ph/cap-tool/output/gfa/bad.cap";
  const failureLogs = [];
  const failureFetch = async (url) => {
    if (url.includes("gdacs")) return okResponse(synthetic.greenPhilippinesEarthquake);
    if (url === PAGASA_FEED_URL) {
      return okResponse(
        feedXml([
          feedEntry({ id: "cap-1" }),
          feedEntry({
            id: "bad",
            updated: "2026-12-26T01:10:00+08:00",
            url: badUrl,
          }),
        ]),
      );
    }
    if (url === PAGASA_CAP_URL) return okResponse(capXml({ id: "cap-1" }));
    if (url === badUrl) return okResponse("<alert>broken");
    throw new Error(`unexpected fetch: ${url}`);
  };
  const failureDb = fakeDb();

  await assert.rejects(
    () =>
      run({
        env: {
          AUTO_ALERTS_MODE: "draft",
          AUTO_ALERTS_PAGASA_MODE: "draft",
        },
        fetchImpl: failureFetch,
        connect: () => ({
          db: failureDb,
          serverTimestamp: () => "server-timestamp",
        }),
        now: PAGASA_NOW,
        log: (line) => failureLogs.push(line),
      }),
    /PAGASA alerts failed: 1 item\(s\) failed/,
  );

  assert.ok(
    failureLogs.includes(
      "pagasa-summary: mode=draft feedEntries=2 recentEntries=2 parsed=1 capFailed=1 written=1 pushed=0 failed=1",
    ),
  );
});
