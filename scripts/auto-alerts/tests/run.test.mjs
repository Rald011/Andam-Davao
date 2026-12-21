import { test } from "node:test";
import assert from "node:assert/strict";
import { fetchFeed, run } from "../src/run.mjs";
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

function fetchFailed(cause) {
  const error = new TypeError("fetch failed");
  error.cause = cause;
  return error;
}

test("fetchFeed retries transient failures up to 3 times and succeeds", async () => {
  const logs = [];
  const sleeps = [];
  let calls = 0;
  const fetchImpl = async () => {
    calls += 1;
    if (calls <= 3) {
      throw fetchFailed(
        Object.assign(new Error("getaddrinfo ENOTFOUND www.gdacs.org"), {
          code: "ENOTFOUND",
        }),
      );
    }
    return { ok: true, text: async () => synthetic.greenPhilippinesEarthquake };
  };

  const xml = await fetchFeed(fetchImpl, {
    log: (line) => logs.push(line),
    sleep: async (ms) => sleeps.push(ms),
    timeoutMs: 1000,
  });

  assert.equal(calls, 4);
  assert.equal(sleeps.length, 3);
  assert.equal(xml, synthetic.greenPhilippinesEarthquake);
  assert.ok(logs.some((line) => line.includes("host=www.gdacs.org")));
  assert.ok(logs.some((line) => line.includes("ENOTFOUND")));
});

test("fetchFeed times out a hanging attempt and retries", async () => {
  const logs = [];
  let calls = 0;
  let firstSignal;
  const fetchImpl = (url, init) => {
    calls += 1;
    if (calls === 1) {
      firstSignal = init.signal;
      return new Promise(() => {});
    }
    return Promise.resolve({
      ok: true,
      text: async () => synthetic.greenPhilippinesEarthquake,
    });
  };

  const xml = await fetchFeed(fetchImpl, {
    log: (line) => logs.push(line),
    sleep: async () => {},
    timeoutMs: 10,
  });

  assert.equal(calls, 2);
  assert.equal(firstSignal.aborted, true);
  assert.equal(xml, synthetic.greenPhilippinesEarthquake);
  assert.ok(logs.some((line) => line.includes("timed out after 10ms")));
});

test("fetchFeed fails after all attempts and logs host and cause", async () => {
  const logs = [];
  const sleeps = [];
  let calls = 0;
  const fetchImpl = async () => {
    calls += 1;
    throw fetchFailed(
      Object.assign(new Error("connect ECONNREFUSED 127.0.0.1:443"), {
        code: "ECONNREFUSED",
      }),
    );
  };

  await assert.rejects(
    () =>
      fetchFeed(fetchImpl, {
        log: (line) => logs.push(line),
        sleep: async (ms) => sleeps.push(ms),
        timeoutMs: 1000,
      }),
    (error) => {
      assert.match(error.message, /GDACS fetch failed after 4 attempts/);
      assert.equal(error.cause.code, "ECONNREFUSED");
      return true;
    },
  );

  assert.equal(calls, 4);
  assert.equal(sleeps.length, 3);
  assert.equal(logs.length, 4);
  for (const line of logs) {
    assert.ok(line.includes("host=www.gdacs.org"));
    assert.ok(line.includes("ECONNREFUSED"));
  }
});

test("run connects and runs the dashboard push when GDACS is down, then rejects with the GDACS error", async () => {
  const db = fakeDb();
  let calls = 0;
  let connects = 0;
  const fetchImpl = async () => {
    calls += 1;
    throw fetchFailed(new Error("getaddrinfo EAI_AGAIN www.gdacs.org"));
  };

  await assert.rejects(
    () =>
      run({
        env: { AUTO_ALERTS_MODE: "publish" },
        fetchImpl,
        connect: () => {
          connects += 1;
          return { db, serverTimestamp: () => "server-timestamp" };
        },
        log: () => {},
        sleep: async () => {},
      }),
    /GDACS fetch failed after 4 attempts/,
  );

  assert.equal(calls, 4);
  assert.equal(connects, 1);
  assert.equal(db.docs.size, 0);
});

test("a dashboard announcement is pushed when GDACS is down", async () => {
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
  let calls = 0;
  let connects = 0;
  const now = new Date("2026-12-09T12:00:00Z");
  const fetchImpl = async () => {
    calls += 1;
    throw fetchFailed(new Error("getaddrinfo EAI_AGAIN www.gdacs.org"));
  };
  const connect = () => {
    connects += 1;
    return { db, serverTimestamp: () => "pushed-at" };
  };
  const messaging = {
    async send(message) {
      sent.push(structuredClone(message));
    },
  };
  const env = {
    AUTO_ALERTS_MODE: "publish",
    AUTO_ALERTS_PUSH_TOPIC: "alerts",
  };

  await assert.rejects(
    () =>
      run({
        env,
        fetchImpl,
        connect,
        messaging,
        now,
        log: (line) => logs.push(line),
        sleep: async () => {},
      }),
    (error) => {
      assert.match(error.message, /GDACS fetch failed after 4 attempts/);
      return true;
    },
  );

  assert.equal(calls, 4);
  assert.equal(connects, 1);
  assert.equal(sent.length, 1);
  assert.equal(sent[0].data.announcementId, "dash-1");
  assert.deepEqual(db.docs.get("dash-1").pushedAt, "pushed-at");
  assert.ok(
    logs.some((line) => line.includes("dashboard-push: checked=1 pushed=1 failed=0")),
  );
});

test("same run dashboard push skips an id already sent when pushedAt write failed", async () => {
  const db = fakeDb();
  const baseCollection = db.collection.bind(db);
  let stampAttempts = 0;
  db.collection = (name) => {
    const collection = baseCollection(name);
    if (name !== "announcements") return collection;
    return {
      ...collection,
      doc(id) {
        const ref = collection.doc(id);
        return {
          ...ref,
          async set(data, options) {
            if (data && Object.hasOwn(data, "pushedAt")) {
              stampAttempts += 1;
              throw new Error("stamp down");
            }
            return ref.set(data, options);
          },
        };
      },
    };
  };
  const sent = [];
  const logs = [];
  const sleeps = [];
  const now = new Date("2026-12-09T00:00:00Z");
  const fetchImpl = async () => ({
    ok: true,
    text: async () => synthetic.orangePhilippinesEarthquake,
  });
  const connect = () => ({ db, serverTimestamp: () => now });
  const messaging = {
    async send(message) {
      sent.push(structuredClone(message));
    },
  };
  const env = {
    AUTO_ALERTS_MODE: "publish",
    AUTO_ALERTS_PUSH_TOPIC: "alerts",
  };

  await assert.rejects(
    () =>
      run({
        env,
        fetchImpl,
        connect,
        messaging,
        now,
        log: (line) => logs.push(line),
        sleep: async (ms) => sleeps.push(ms),
      }),
    (error) => {
      assert.equal(error.code, "PUSHED_AT_WRITE_FAILED");
      assert.match(error.message, /gdacs-EQ-9101/);
      return true;
    },
  );

  assert.equal(sent.length, 1);
  assert.equal(sent[0].data.announcementId, "gdacs-EQ-9101");
  assert.equal(stampAttempts, 4);
  assert.equal(sleeps.length, 3);
  assert.equal(db.docs.get("gdacs-EQ-9101").pushedAt, undefined);
  assert.ok(
    logs.some(
      (line) =>
        line.includes("pushedAt write failed for gdacs-EQ-9101") &&
        line.includes("giving up"),
    ),
  );
  assert.ok(logs.includes("dashboard-push: checked=0 pushed=0 failed=0"));
});

test("a repeated run does not push the same alert twice", async () => {
  const db = fakeDb();
  const sent = [];
  const now = new Date("2026-12-09T00:00:00Z");
  const fetchImpl = async () => ({
    ok: true,
    text: async () => synthetic.orangePhilippinesEarthquake,
  });
  const connect = () => ({ db, serverTimestamp: () => now });
  const messaging = {
    async send(message) {
      sent.push(structuredClone(message));
    },
  };
  const env = {
    AUTO_ALERTS_MODE: "publish",
    AUTO_ALERTS_PUSH_TOPIC: "alerts",
  };

  const first = await run({
    env,
    fetchImpl,
    connect,
    messaging,
    now,
    log: () => {},
  });
  const second = await run({
    env,
    fetchImpl,
    connect,
    messaging,
    now,
    log: () => {},
  });

  assert.equal(first.written, 1);
  assert.equal(second.written, 0);
  assert.equal(second.skipped, 1);
  assert.equal(sent.length, 1);
  assert.equal(sent[0].data.announcementId, "gdacs-EQ-9101");
  assert.deepEqual(db.docs.get("gdacs-EQ-9101").pushedAt, now);
});
