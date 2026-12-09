import { test } from "node:test";
import assert from "node:assert/strict";
import { run } from "../src/run.mjs";
import { synthetic } from "./synthetic.mjs";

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

test("SYNTHETIC self-test runs only in draft mode", async () => {
  const db = fakeDb();
  const now = new Date("2026-12-09T00:00:00Z");
  const fetchImpl = async () => ({
    ok: true,
    text: async () => synthetic.greenPhilippinesEarthquake,
  });
  let connects = 0;
  const connect = () => {
    connects += 1;
    return { db, serverTimestamp: () => "server-timestamp" };
  };

  const publish = await run({
    env: { AUTO_ALERTS_MODE: "publish", AUTO_ALERTS_SELFTEST: "1" },
    fetchImpl,
    connect,
    now,
  });
  assert.equal(publish.written, 0);
  assert.equal(db.docs.size, 0);
  assert.equal(db.logs.length, 0);

  const off = await run({
    env: { AUTO_ALERTS_MODE: "off", AUTO_ALERTS_SELFTEST: "1" },
    fetchImpl,
    connect,
    now,
  });
  assert.deepEqual(off, { mode: "off", fetched: 0, relevant: 0, written: 0, skipped: 0 });
  assert.equal(connects, 1);
  assert.equal(db.docs.size, 0);

  const draft = await run({
    env: { AUTO_ALERTS_MODE: "draft", AUTO_ALERTS_SELFTEST: "1" },
    fetchImpl,
    connect,
    now,
  });
  assert.equal(draft.written, 1);
  const doc = db.docs.get("gdacs-TEST-selftest");
  assert.equal(doc.title, "SYNTHETIC TEST, ignore");
  assert.equal(doc.body, "Synthetic self-test from the auto-alerts job. Not a real alert.");
  assert.equal(doc.severity, "Advisory");
  assert.equal(doc.affectedAreas, "Philippines");
  assert.equal(doc.issuingAgency, "GDACS");
  assert.equal(doc.status, "draft");
  assert.equal(doc.expiresAt, "2026-12-09 09:00 AM");
  assert.equal(db.logs.length, 1);
  assert.equal(db.logs[0].action, "CREATE_ANNOUNCEMENT");
});
