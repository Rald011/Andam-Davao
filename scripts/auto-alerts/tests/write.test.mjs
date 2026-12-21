import { test } from "node:test";
import assert from "node:assert/strict";
import {
  ADMIN_ID,
  ADMIN_NAME,
  SELFTEST_DOC_ID,
  planWrite,
  writeAnnouncement,
} from "../src/write.mjs";

const OPTIONS = {
  serverTimestamp: () => "server-timestamp",
  now: () => "2026-12-09T00:00:00.000Z",
};

function announcement(overrides = {}) {
  return {
    docId: "gdacs-EQ-9101",
    title: "Synthetic Orange earthquake in the Philippines",
    body: "Synthetic body for offline tests.",
    severity: "Urgent",
    issuingAgency: "GDACS",
    affectedAreas: "Philippines",
    expiresAt: "2026-12-11 08:00 AM",
    sourceUrl: "https://www.gdacs.org/report.aspx?eventtype=EQ&eventid=9101",
    status: "published",
    msgType: "Alert",
    ...overrides,
  };
}

function seedDoc(overrides = {}) {
  return {
    title: "Old title",
    body: "Old body",
    severity: "Urgent",
    issuingAgency: "GDACS",
    affectedAreas: "Philippines",
    expiresAt: "2026-12-10 08:00 AM",
    sourceUrl: "",
    status: "published",
    publishedAt: "2026-12-01T00:00:00.000Z",
    isHistory: false,
    ...overrides,
  };
}

function fakeDb(seed = {}) {
  const docs = new Map(
    Object.entries(seed).map(([id, data]) => [id, structuredClone(data)]),
  );
  const logs = [];
  const writes = [];
  return {
    docs,
    logs,
    writes,
    collection(name) {
      if (name === "announcements") {
        return {
          doc(id) {
            return {
              async get() {
                const data = docs.get(id);
                return {
                  exists: data !== undefined,
                  data: () => structuredClone(data),
                };
              },
              async set(data, options) {
                writes.push({ id, data: structuredClone(data), options });
                const previous = docs.get(id) || {};
                docs.set(id, options && options.merge
                  ? { ...previous, ...structuredClone(data) }
                  : structuredClone(data));
              },
            };
          },
        };
      }
      if (name === "activity_logs") {
        return {
          async add(data) {
            logs.push(structuredClone(data));
            return { id: `log-${logs.length}` };
          },
        };
      }
      throw new Error(`unexpected collection: ${name}`);
    },
  };
}

test("publish mode creates a published document with a server timestamp", async () => {
  const db = fakeDb();
  const doc = announcement();

  const result = await writeAnnouncement(db, doc, "publish", OPTIONS);

  assert.equal(result.written, true);
  const stored = db.docs.get(doc.docId);
  assert.equal(stored.status, "published");
  assert.equal(stored.publishedAt, "server-timestamp");
  assert.equal(stored.title, doc.title);
  assert.ok(!("isHistory" in stored));

  assert.equal(db.logs.length, 1);
  assert.deepEqual(db.logs[0], {
    action: "PUBLISH_ANNOUNCEMENT",
    admin: ADMIN_ID,
    adminName: ADMIN_NAME,
    collection: "announcements",
    details: `Published advisory: ${doc.title}`,
    timestamp: "2026-12-09T00:00:00.000Z",
  });
  assert.equal(db.logs[0].adminName, "GDACS auto-alerts");
  for (const value of Object.values(db.logs[0])) {
    assert.equal(typeof value, "string");
  }
});

test("draft mode creates a draft without publishedAt", async () => {
  const db = fakeDb();
  const doc = announcement({ status: "draft" });

  const result = await writeAnnouncement(db, doc, "draft", OPTIONS);

  assert.equal(result.written, true);
  const stored = db.docs.get(doc.docId);
  assert.equal(stored.status, "draft");
  assert.ok(!("publishedAt" in stored));
  assert.equal(db.logs[0].action, "CREATE_ANNOUNCEMENT");
  assert.equal(db.logs[0].details, `Saved advisory draft: ${doc.title}`);
});

test("draft mode never downgrades an already published document", async () => {
  const doc = announcement({ body: "Fresh body", status: "draft" });
  const db = fakeDb({ [doc.docId]: seedDoc() });

  await writeAnnouncement(db, doc, "draft", OPTIONS);

  const stored = db.docs.get(doc.docId);
  assert.equal(stored.status, "published");
  assert.equal(stored.publishedAt, "2026-12-01T00:00:00.000Z");
  assert.equal(stored.body, "Fresh body");
  assert.equal(db.writes[0].data.publishedAt, undefined);
  assert.equal(db.logs[0].action, "UPDATE_ANNOUNCEMENT");
});

test("publish mode publishes an existing draft with a new timestamp", async () => {
  const doc = announcement();
  const db = fakeDb({
    [doc.docId]: seedDoc({ status: "draft", publishedAt: "old-timestamp" }),
  });

  await writeAnnouncement(db, doc, "publish", OPTIONS);

  const stored = db.docs.get(doc.docId);
  assert.equal(stored.status, "published");
  assert.equal(stored.publishedAt, "server-timestamp");
  assert.equal(db.logs[0].action, "PUBLISH_ANNOUNCEMENT");
});

test("publishing an already published document keeps its publishedAt", async () => {
  const doc = announcement({ body: "Fresh body" });
  const db = fakeDb({ [doc.docId]: seedDoc() });

  await writeAnnouncement(db, doc, "publish", OPTIONS);

  const stored = db.docs.get(doc.docId);
  assert.equal(stored.status, "published");
  assert.equal(stored.publishedAt, "2026-12-01T00:00:00.000Z");
  assert.equal(db.writes[0].data.publishedAt, undefined);
  assert.equal(db.logs[0].action, "UPDATE_ANNOUNCEMENT");
});

test("Cancel archives a published document without downgrading it", async () => {
  const doc = announcement({ msgType: "Cancel" });
  const db = fakeDb({ [doc.docId]: seedDoc({ isHistory: undefined }) });

  await writeAnnouncement(db, doc, "draft", OPTIONS);

  const stored = db.docs.get(doc.docId);
  assert.equal(stored.status, "published");
  assert.equal(stored.publishedAt, "2026-12-01T00:00:00.000Z");
  assert.equal(stored.isHistory, true);
  assert.equal(db.logs[0].action, "CANCEL_ANNOUNCEMENT");
  assert.equal(db.logs[0].details, `Cancelled advisory: ${doc.title}`);
});

test("Cancel keeps an existing draft a draft and archives it", async () => {
  const doc = announcement({ msgType: "Cancel", status: "draft" });
  const db = fakeDb({
    [doc.docId]: seedDoc({ status: "draft", publishedAt: undefined }),
  });

  await writeAnnouncement(db, doc, "draft", OPTIONS);

  const stored = db.docs.get(doc.docId);
  assert.equal(stored.status, "draft");
  assert.equal(stored.isHistory, true);
  assert.equal(stored.publishedAt, undefined);
});

test("Cancel without an existing document writes nothing", async () => {
  const db = fakeDb();
  const doc = announcement({ msgType: "Cancel" });

  const result = await writeAnnouncement(db, doc, "publish", OPTIONS);

  assert.deepEqual(result, { written: false, skipped: true, action: null });
  assert.equal(db.docs.size, 0);
  assert.equal(db.writes.length, 0);
  assert.equal(db.logs.length, 0);
});

test("Update preserves an existing archive flag", async () => {
  const doc = announcement({ msgType: "Update", body: "Fresh body" });
  const db = fakeDb({ [doc.docId]: seedDoc({ isHistory: true }) });

  await writeAnnouncement(db, doc, "draft", OPTIONS);

  assert.equal(db.docs.get(doc.docId).isHistory, true);
});

test("an unchanged document is skipped without a write or log", async () => {
  const doc = announcement({ status: "draft" });
  const db = fakeDb({
    [doc.docId]: {
      ...announcement({ status: "published" }),
      publishedAt: "2026-12-01T00:00:00.000Z",
      isHistory: false,
    },
  });

  const result = await writeAnnouncement(db, doc, "draft", OPTIONS);

  assert.deepEqual(result, { written: false, skipped: true, action: null });
  assert.equal(db.writes.length, 0);
  assert.equal(db.logs.length, 0);
});

test("validation failure writes nothing", async () => {
  const db = fakeDb();
  const doc = announcement({ title: "   " });

  await assert.rejects(
    () => writeAnnouncement(db, doc, "publish", OPTIONS),
    /announcement\.title must be a non-empty string/,
  );
  assert.equal(db.docs.size, 0);
  assert.equal(db.writes.length, 0);
  assert.equal(db.logs.length, 0);
});

test("publishing without a server timestamp function is refused", () => {
  assert.throws(
    () => planWrite(null, announcement(), "publish"),
    /serverTimestamp is required/,
  );
});

test("an unsupported mode is refused", () => {
  assert.throws(
    () => planWrite(null, announcement(), "live", OPTIONS),
    /Unsupported auto-alerts mode/,
  );
});

test("write output contains no em dash", () => {
  const plan = planWrite(null, announcement(), "publish", OPTIONS);
  assert.ok(!JSON.stringify(plan).includes("\u2014"));
});

const PUSH_ENV = { AUTO_ALERTS_PUSH_TOPIC: "alerts" };

function fakeMessaging(sent = []) {
  return {
    sent,
    async send(message) {
      sent.push(structuredClone(message));
    },
  };
}

test("a new publish sends one data-only high priority push", async () => {
  const db = fakeDb();
  const sent = [];
  const doc = announcement();

  await writeAnnouncement(db, doc, "publish", {
    ...OPTIONS,
    env: PUSH_ENV,
    messaging: fakeMessaging(sent),
    log: () => {},
  });

  assert.equal(sent.length, 1);
  assert.deepEqual(sent[0], {
    topic: "alerts",
    data: {
      status: "published",
      announcementId: doc.docId,
      title: doc.title,
      body: doc.body,
      severity: doc.severity,
    },
    android: { priority: "high" },
  });
});

test("a new publish stamps pushedAt after the push", async () => {
  const db = fakeDb();
  const doc = announcement();

  await writeAnnouncement(db, doc, "publish", {
    ...OPTIONS,
    env: PUSH_ENV,
    messaging: fakeMessaging(),
    log: () => {},
  });

  assert.equal(db.docs.get(doc.docId).pushedAt, "server-timestamp");
});

test("a draft does not push", async () => {
  const db = fakeDb();
  const sent = [];
  const doc = announcement({ status: "draft" });

  await writeAnnouncement(db, doc, "draft", {
    ...OPTIONS,
    env: PUSH_ENV,
    messaging: fakeMessaging(sent),
    log: () => {},
  });

  assert.equal(sent.length, 0);
});

test("an already published document does not push", async () => {
  const db = fakeDb();
  const sent = [];
  const doc = announcement({ body: "Fresh body" });
  db.docs.set(doc.docId, seedDoc());

  await writeAnnouncement(db, doc, "publish", {
    ...OPTIONS,
    env: PUSH_ENV,
    messaging: fakeMessaging(sent),
    log: () => {},
  });

  assert.equal(sent.length, 0);
});

test("an unset topic skips the push and logs it", async () => {
  const db = fakeDb();
  const sent = [];
  const lines = [];

  await writeAnnouncement(db, announcement(), "publish", {
    ...OPTIONS,
    env: {},
    messaging: fakeMessaging(sent),
    log: (line) => lines.push(line),
  });

  assert.equal(sent.length, 0);
  assert.deepEqual(lines, ["push: skipped (no topic)"]);
});

test("the self-test document does not push", async () => {
  const db = fakeDb();
  const sent = [];
  const doc = announcement({ docId: SELFTEST_DOC_ID });

  await writeAnnouncement(db, doc, "publish", {
    ...OPTIONS,
    env: PUSH_ENV,
    messaging: fakeMessaging(sent),
    log: () => {},
  });

  assert.equal(sent.length, 0);
});

test("a pushedAt write retries without resending the push", async () => {
  const db = fakeDb();
  const baseCollection = db.collection.bind(db);
  let stampAttempts = 0;
  db.collection = (name) => {
    const collection = baseCollection(name);
    if (name !== "announcements") return collection;
    const baseDoc = collection.doc.bind(collection);
    collection.doc = (id) => {
      const ref = baseDoc(id);
      const baseSet = ref.set.bind(ref);
      ref.set = async (data, options) => {
        if (data && Object.hasOwn(data, "pushedAt")) {
          stampAttempts += 1;
          if (stampAttempts <= 2) throw new Error("stamp unavailable");
        }
        return baseSet(data, options);
      };
      return ref;
    };
    return collection;
  };
  const sent = [];
  const sleeps = [];
  const lines = [];
  const doc = announcement();

  const result = await writeAnnouncement(db, doc, "publish", {
    ...OPTIONS,
    env: PUSH_ENV,
    messaging: fakeMessaging(sent),
    log: (line) => lines.push(line),
    sleep: async (ms) => sleeps.push(ms),
  });

  assert.equal(result.written, true);
  assert.equal(sent.length, 1);
  assert.equal(stampAttempts, 3);
  assert.equal(sleeps.length, 2);
  assert.equal(db.docs.get(doc.docId).pushedAt, "server-timestamp");
  assert.ok(lines.some((line) => line.includes("pushedAt write failed: doc=gdacs-EQ-9101")));
});

test("all pushedAt retries failing logs the id, fails, and never resends", async () => {
  const db = fakeDb();
  const baseCollection = db.collection.bind(db);
  let stampAttempts = 0;
  db.collection = (name) => {
    const collection = baseCollection(name);
    if (name !== "announcements") return collection;
    const baseDoc = collection.doc.bind(collection);
    collection.doc = (id) => {
      const ref = baseDoc(id);
      const baseSet = ref.set.bind(ref);
      ref.set = async (data, options) => {
        if (data && Object.hasOwn(data, "pushedAt")) {
          stampAttempts += 1;
          throw new Error("stamp unavailable");
        }
        return baseSet(data, options);
      };
      return ref;
    };
    return collection;
  };
  const sent = [];
  const sleeps = [];
  const lines = [];
  const doc = announcement();

  await assert.rejects(
    () =>
      writeAnnouncement(db, doc, "publish", {
        ...OPTIONS,
        env: PUSH_ENV,
        messaging: fakeMessaging(sent),
        log: (line) => lines.push(line),
        sleep: async (ms) => sleeps.push(ms),
      }),
    (error) => {
      assert.equal(error.code, "PUSHED_AT_WRITE_FAILED");
      assert.match(error.message, /gdacs-EQ-9101/);
      return true;
    },
  );

  assert.equal(sent.length, 1);
  assert.equal(stampAttempts, 4);
  assert.equal(sleeps.length, 3);
  assert.equal(db.docs.get(doc.docId).pushedAt, undefined);
  assert.ok(
    lines.some(
      (line) =>
        line.includes("pushedAt write failed for gdacs-EQ-9101") &&
        line.includes("giving up"),
    ),
  );
});

test("a thrown send error is logged and does not undo the write", async () => {
  const db = fakeDb();
  const lines = [];
  const doc = announcement();
  const messaging = {
    async send() {
      throw new Error("messaging unavailable");
    },
  };

  const result = await writeAnnouncement(db, doc, "publish", {
    ...OPTIONS,
    env: PUSH_ENV,
    messaging,
    log: (line) => lines.push(line),
  });

  assert.equal(result.written, true);
  assert.equal(db.docs.get(doc.docId).status, "published");
  assert.equal(db.docs.get(doc.docId).pushedAt, undefined);
  assert.equal(db.logs.length, 1);
  assert.equal(lines.length, 1);
  assert.match(lines[0], /push failed: topic=alerts doc=gdacs-EQ-9101/);
});
