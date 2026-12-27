import { test } from "node:test";
import assert from "node:assert/strict";
import {
  isDashboardPushCandidate,
  pushDashboardAnnouncements,
} from "../src/dashboard.mjs";

const NOW = new Date("2026-12-09T12:00:00Z");
const ENV = { AUTO_ALERTS_PUSH_TOPIC: " alerts " };

function doc(overrides = {}) {
  return {
    title: "Flood advisory",
    body: "Avoid the riverbank.",
    severity: "Urgent",
    affectedAreas: "Davao City",
    issuingAgency: "Davao CDRRMO",
    status: "published",
    publishedAt: new Date("2026-12-09T11:00:00Z"),
    ...overrides,
  };
}

function fakeDb(seed = {}) {
  const docs = new Map(Object.entries(seed).map(([id, data]) => [id, { ...data }]));
  return {
    docs,
    collection(name) {
      assert.equal(name, "announcements");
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
                  data: () => ({ ...data }),
                })),
              };
            },
          };
        },
        doc(id) {
          return {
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

function fakeMessaging(sent = []) {
  return {
    sent,
    async send(message) {
      sent.push(structuredClone(message));
    },
  };
}

function options(overrides = {}) {
  const logs = [];
  return {
    env: ENV,
    now: NOW,
    messaging: fakeMessaging(),
    serverTimestamp: () => "pushed-at",
    log: (line) => logs.push(line),
    logs,
    ...overrides,
  };
}

test("pushes a fresh unpublished announcement and stamps pushedAt", async () => {
  const db = fakeDb({
    "dash-1": doc({ publishedAt: { toDate: () => new Date("2026-12-09T11:00:00Z") } }),
  });
  const opts = options();

  const summary = await pushDashboardAnnouncements(db, opts);

  assert.deepEqual(summary, { checked: 1, pushed: 1, failed: 0 });
  assert.equal(opts.messaging.sent.length, 1);
  assert.deepEqual(opts.messaging.sent[0], {
    topic: "alerts",
    data: {
      status: "published",
      announcementId: "dash-1",
      title: "Flood advisory",
      body: "Avoid the riverbank.",
      severity: "Urgent",
    },
    android: { priority: "high" },
  });
  assert.equal(db.docs.get("dash-1").pushedAt, "pushed-at");
  assert.ok(opts.logs.includes("dashboard-push: checked=1 pushed=1 failed=0"));
});

test("skips a document that already has pushedAt", async () => {
  const db = fakeDb({ "dash-1": doc({ pushedAt: "earlier" }) });
  const opts = options();

  const summary = await pushDashboardAnnouncements(db, opts);

  assert.deepEqual(summary, { checked: 0, pushed: 0, failed: 0 });
  assert.equal(opts.messaging.sent.length, 0);
});

test("skips a document published more than three hours ago", async () => {
  const db = fakeDb({
    "dash-1": doc({ publishedAt: { toDate: () => new Date("2026-12-09T08:59:00Z") } }),
  });
  const opts = options();

  const summary = await pushDashboardAnnouncements(db, opts);

  assert.deepEqual(summary, { checked: 0, pushed: 0, failed: 0 });
  assert.equal(opts.messaging.sent.length, 0);
});

test("skips drafts, the self-test document and history entries", async () => {
  const db = fakeDb({
    draft: doc({ status: "draft" }),
    "gdacs-TEST-selftest": doc(),
    old: doc({ isHistory: true }),
  });
  const opts = options();

  const summary = await pushDashboardAnnouncements(db, opts);

  assert.deepEqual(summary, { checked: 0, pushed: 0, failed: 0 });
  assert.equal(opts.messaging.sent.length, 0);
  assert.equal(db.docs.get("old").pushedAt, undefined);
});

test("skips PAGASA-owned documents", async () => {
  const db = fakeDb({ "pagasa-1": doc({ owner: "pagasa" }) });
  const opts = options();

  const summary = await pushDashboardAnnouncements(db, opts);

  assert.deepEqual(summary, { checked: 0, pushed: 0, failed: 0 });
  assert.equal(opts.messaging.sent.length, 0);
  assert.equal(db.docs.get("pagasa-1").pushedAt, undefined);
  assert.equal(isDashboardPushCandidate(doc({ owner: "pagasa" }), NOW), false);
});

test("a failed send leaves pushedAt unset and logs the failure", async () => {
  const db = fakeDb({ "dash-1": doc() });
  const opts = options({
    messaging: {
      async send() {
        throw new Error("messaging down");
      },
    },
  });

  const summary = await pushDashboardAnnouncements(db, opts);

  assert.deepEqual(summary, { checked: 1, pushed: 0, failed: 1 });
  assert.equal(db.docs.get("dash-1").pushedAt, undefined);
  assert.ok(opts.logs.some((line) => line.startsWith("push failed:")));
  assert.ok(opts.logs.includes("dashboard-push failed: doc=dash-1"));
  assert.ok(opts.logs.includes("dashboard-push: checked=1 pushed=0 failed=1"));
});

test("a failed pushedAt stamp retries without resending the dashboard push", async () => {
  const db = fakeDb({ "dash-1": doc() });
  const baseCollection = db.collection.bind(db);
  let stampAttempts = 0;
  db.collection = (name) => {
    const collection = baseCollection(name);
    const baseDoc = collection.doc.bind(collection);
    collection.doc = (id) => {
      const ref = baseDoc(id);
      const baseSet = ref.set.bind(ref);
      ref.set = async (data, options) => {
        if (data && Object.hasOwn(data, "pushedAt")) {
          stampAttempts += 1;
          if (stampAttempts === 1) throw new Error("stamp down");
        }
        return baseSet(data, options);
      };
      return ref;
    };
    return collection;
  };
  const sleeps = [];
  const opts = options({ sleep: async (ms) => sleeps.push(ms) });

  const summary = await pushDashboardAnnouncements(db, opts);

  assert.deepEqual(summary, { checked: 1, pushed: 1, failed: 0 });
  assert.equal(opts.messaging.sent.length, 1);
  assert.equal(stampAttempts, 2);
  assert.equal(sleeps.length, 1);
  assert.equal(db.docs.get("dash-1").pushedAt, "pushed-at");
});

test("skips the step when the push topic is unset", async () => {
  const db = fakeDb({ "dash-1": doc() });
  const opts = options({ env: {} });

  const summary = await pushDashboardAnnouncements(db, opts);

  assert.deepEqual(summary, { checked: 0, pushed: 0, failed: 0 });
  assert.equal(opts.messaging.sent.length, 0);
  assert.equal(db.docs.get("dash-1").pushedAt, undefined);
});

test("candidate check needs a published document within the window", () => {
  assert.equal(isDashboardPushCandidate(doc(), NOW), true);
  assert.equal(isDashboardPushCandidate(doc({ pushedAt: "earlier" }), NOW), false);
  assert.equal(
    isDashboardPushCandidate(doc({ publishedAt: new Date("2026-12-09T08:00:00Z") }), NOW),
    false,
  );
  assert.equal(isDashboardPushCandidate(doc({ publishedAt: undefined }), NOW), false);
});
