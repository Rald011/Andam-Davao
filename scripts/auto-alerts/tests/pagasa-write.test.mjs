import { test } from "node:test";
import assert from "node:assert/strict";
import { PAGASA_OWNER, writePagasaAlerts } from "../src/pagasa/write.mjs";
import { validateAnnouncement } from "../src/validate.mjs";

const NOW = new Date("2026-12-26T00:00:00Z");
const FUTURE = "2026-12-27T00:00:00+08:00";

const info = ({
  area = "Davao City",
  geocode = "1130700000",
  expires = FUTURE,
  headline = "SYNTHETIC warning",
  event = "SYNTHETIC flood advisory",
  description = "Synthetic description.",
  instruction = "",
  responseType = "Prepare",
} = {}) => ({
  category: "Met",
  event,
  responseType,
  urgency: "Future",
  severity: "Severe",
  certainty: "Likely",
  expires,
  senderName: "PAGASA-DOST",
  headline,
  description,
  instruction,
  web: "https://www.pagasa.dost.gov.ph/",
  contact: "PAGASA-DOST",
  parameters: [],
  areas: area
    ? [{ desc: area, polygons: [], geocodes: [{ name: "PSGC", value: geocode }] }]
    : [],
});

const alert = (id, overrides = {}) => ({
  identifier: id,
  sender: "PAGASA-DOST",
  sent: "2026-12-26T01:00:00+08:00",
  status: "Actual",
  msgType: "Alert",
  references: "",
  ...overrides,
  infos: overrides.infos !== undefined ? overrides.infos : [info()],
});

const ref = (id) => `PAGASA-DOST,${id},2026-12-25T00:00:00+08:00`;

function seedDoc(overrides = {}) {
  return {
    title: "Old title",
    body: "Old body",
    severity: "Urgent",
    issuingAgency: "PAGASA",
    affectedAreas: "Davao City",
    expiresAt: "2026-12-27 12:00 AM",
    sourceUrl: "https://www.pagasa.dost.gov.ph/",
    status: "published",
    publishedAt: "2026-12-25T00:00:00.000Z",
    owner: PAGASA_OWNER,
    eventId: "root-1",
    latestSent: "2026-12-25T10:00:00+08:00",
    latestMessageId: "root-1",
    messageIds: ["root-1"],
    notifiedSeverity: "Urgent",
    pushPending: false,
    isHistory: false,
    ...overrides,
  };
}

function fakeDb(seed = {}) {
  const docs = new Map(
    Object.entries(seed).map(([id, data]) => [id, structuredClone(data)]),
  );
  const writes = [];
  const logs = [];
  return {
    docs,
    writes,
    logs,
    collection(name) {
      if (name === "announcements") {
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
                return {
                  exists: data !== undefined,
                  data: () => structuredClone(data),
                };
              },
              async set(data, options) {
                writes.push({ id, data: structuredClone(data), options });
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

function fakeMessaging(sent = [], onSend) {
  return {
    sent,
    async send(message) {
      if (onSend) await onSend(message);
      sent.push(structuredClone(message));
    },
  };
}

function options(overrides = {}) {
  const logs = [];
  return {
    now: NOW,
    env: { AUTO_ALERTS_PUSH_TOPIC: "alerts" },
    log: (line) => logs.push(line),
    serverTimestamp: () => "server-timestamp",
    logs,
    ...overrides,
  };
}

test("irrelevant, expired and history events never create a document", async () => {
  const db = fakeDb();
  const sent = [];
  const opts = options({ messaging: fakeMessaging(sent) });
  const alerts = [
    alert("irrelevant-1", {
      infos: [info({ area: "Davao del Sur", geocode: "112400000" })],
    }),
    alert("expired-1", {
      infos: [info({ expires: "2026-12-25T00:00:00+08:00" })],
    }),
    alert("cancel-1", {
      msgType: "Cancel",
      references: ref("root-1"),
      infos: [],
    }),
  ];

  const first = await writePagasaAlerts(db, alerts, "publish", opts);
  const second = await writePagasaAlerts(db, alerts, "draft", opts);

  assert.equal(first.written, 0);
  assert.equal(second.written, 0);
  assert.equal(db.docs.size, 0);
  assert.equal(db.writes.length, 0);
  assert.equal(db.logs.length, 0);
  assert.equal(sent.length, 0);
});

test("draft mode saves a PAGASA draft and never sends", async () => {
  const db = fakeDb();
  const sent = [];
  const opts = options({ messaging: fakeMessaging(sent) });

  const summary = await writePagasaAlerts(db, [alert("alert-1")], "draft", opts);

  assert.equal(summary.written, 1);
  assert.equal(sent.length, 0);
  const stored = db.docs.get("pagasa-alert-1");
  assert.equal(stored.owner, PAGASA_OWNER);
  assert.equal(stored.status, "draft");
  assert.equal(stored.pushPending, false);
  assert.equal(stored.notifiedSeverity, undefined);
  assert.equal(stored.latestSent, "2026-12-26T01:00:00+08:00");
  assert.equal(stored.latestMessageId, "alert-1");
  assert.deepEqual(stored.messageIds, ["alert-1"]);
  assert.equal(stored.expiresAt, "2026-12-27 12:00 AM");
  assert.ok(!("publishedAt" in stored));
});

test("publish sets pushPending before sending and clears it with notifiedSeverity on success", async () => {
  const db = fakeDb();
  const sent = [];
  let pendingAtSend;
  let severityAtSend;
  const docId = "pagasa-alert-1";
  const opts = options({
    messaging: fakeMessaging(sent, () => {
      const stored = db.docs.get(docId);
      pendingAtSend = stored.pushPending;
      severityAtSend = stored.notifiedSeverity;
    }),
  });

  const summary = await writePagasaAlerts(db, [alert("alert-1")], "publish", opts);

  assert.equal(summary.written, 1);
  assert.equal(summary.pushed, 1);
  assert.equal(pendingAtSend, true);
  assert.equal(severityAtSend, undefined);
  assert.equal(sent.length, 1);
  assert.equal(sent[0].topic, "alerts");
  assert.equal(sent[0].data.status, "published");
  assert.equal(sent[0].data.announcementId, docId);
  assert.equal(sent[0].data.severity, "Urgent");

  const stored = db.docs.get(docId);
  assert.equal(stored.owner, PAGASA_OWNER);
  assert.equal(stored.status, "published");
  assert.equal(stored.publishedAt, "server-timestamp");
  assert.equal(stored.pushPending, false);
  assert.equal(stored.notifiedSeverity, "Urgent");
  assert.equal(stored.latestSent, "2026-12-26T01:00:00+08:00");
  assert.equal(stored.latestMessageId, "alert-1");
  assert.deepEqual(stored.messageIds, ["alert-1"]);
  assert.equal(stored.issuingAgency, "PAGASA");
  assert.equal(stored.affectedAreas, "Davao City");
  assert.equal(stored.severity, "Urgent");
  assert.equal(stored.title, "SYNTHETIC warning");
});

test("a failed send keeps pushPending and the next run retries the same message", async () => {
  const db = fakeDb();
  const failedOpts = options({
    messaging: {
      async send() {
        throw new Error("messaging down");
      },
    },
  });

  const first = await writePagasaAlerts(db, [alert("alert-1")], "publish", failedOpts);

  assert.equal(first.written, 1);
  assert.equal(first.pushed, 0);
  assert.equal(first.failed, 1);
  const failed = db.docs.get("pagasa-alert-1");
  assert.equal(failed.pushPending, true);
  assert.equal(failed.notifiedSeverity, undefined);
  assert.ok(failedOpts.logs.some((line) => line.includes("push failed")));

  const sent = [];
  const second = await writePagasaAlerts(
    db,
    [alert("alert-1")],
    "publish",
    options({ messaging: fakeMessaging(sent) }),
  );

  assert.equal(second.written, 1);
  assert.equal(second.pushed, 1);
  assert.equal(sent.length, 1);
  const stored = db.docs.get("pagasa-alert-1");
  assert.equal(stored.pushPending, false);
  assert.equal(stored.notifiedSeverity, "Urgent");
});

test("an Update that no longer names Davao City archives the stored event without pushing", async () => {
  const db = fakeDb({ "pagasa-root-1": seedDoc() });
  const sent = [];
  const update = alert("update-1", {
    msgType: "Update",
    references: ref("root-1"),
    sent: "2026-12-26T02:00:00+08:00",
    infos: [info({ area: "Davao del Sur", geocode: "112400000" })],
  });

  const summary = await writePagasaAlerts(
    db,
    [update],
    "publish",
    options({ messaging: fakeMessaging(sent) }),
  );

  assert.equal(summary.written, 1);
  assert.equal(summary.pushed, 0);
  assert.equal(sent.length, 0);
  const stored = db.docs.get("pagasa-root-1");
  assert.equal(stored.isHistory, true);
  assert.equal(stored.pushPending, false);
  assert.equal(stored.title, "Old title");
  assert.equal(stored.expiresAt, "2026-12-27 12:00 AM");
  assert.equal(stored.latestMessageId, "update-1");
  assert.equal(stored.latestSent, "2026-12-26T02:00:00+08:00");
  assert.ok(stored.messageIds.includes("root-1"));
  assert.ok(stored.messageIds.includes("update-1"));
});

test("stale decisions write nothing and do not push", async () => {
  const db = fakeDb({
    "pagasa-root-1": seedDoc({ latestSent: "2026-12-26T02:00:00+08:00" }),
  });
  const sent = [];
  const stale = alert("old-1", {
    msgType: "Update",
    references: ref("root-1"),
    sent: "2026-12-25T09:00:00+08:00",
  });

  const summary = await writePagasaAlerts(
    db,
    [stale],
    "publish",
    options({ messaging: fakeMessaging(sent) }),
  );

  assert.equal(summary.written, 0);
  assert.equal(summary.skipped, 1);
  assert.equal(db.writes.length, 0);
  assert.equal(db.logs.length, 0);
  assert.equal(sent.length, 0);
  assert.equal(db.docs.get("pagasa-root-1").latestSent, "2026-12-26T02:00:00+08:00");
});

test("a missing new expiry never overwrites the stored expiry with null", async () => {
  const db = fakeDb({ "pagasa-root-1": seedDoc() });
  const update = alert("update-1", {
    msgType: "Update",
    references: ref("root-1"),
    sent: "2026-12-26T02:00:00+08:00",
    infos: [info({ expires: "" })],
  });

  await writePagasaAlerts(db, [update], "draft", options());

  const stored = db.docs.get("pagasa-root-1");
  assert.equal(stored.expiresAt, "2026-12-27 12:00 AM");
  assert.ok(db.writes.every((write) => write.data.expiresAt !== null));
});

test("a same-severity update persists state without pushing again", async () => {
  const db = fakeDb({ "pagasa-root-1": seedDoc() });
  const sent = [];
  const update = alert("update-1", {
    msgType: "Update",
    references: ref("root-1"),
    sent: "2026-12-26T02:00:00+08:00",
  });

  const summary = await writePagasaAlerts(
    db,
    [update],
    "publish",
    options({ messaging: fakeMessaging(sent) }),
  );

  assert.equal(summary.written, 1);
  assert.equal(summary.pushed, 0);
  assert.equal(sent.length, 0);
  const stored = db.docs.get("pagasa-root-1");
  assert.equal(stored.pushPending, false);
  assert.equal(stored.latestMessageId, "update-1");
  assert.equal(stored.latestSent, "2026-12-26T02:00:00+08:00");
  assert.ok(stored.messageIds.includes("update-1"));
});

test("only actual Alert, Update and Cancel messages create or update documents", async () => {
  const ignored = [
    { status: "Test" },
    { status: "Exercise" },
    { status: "Draft" },
    { msgType: "Test" },
    { msgType: "Exercise" },
    { msgType: "Draft" },
    { msgType: "Ack" },
    { msgType: "Error" },
  ];
  for (const override of ignored) {
    const db = fakeDb();
    const sent = [];
    const summary = await writePagasaAlerts(
      db,
      [alert("ignored-1", override)],
      "publish",
      options({ messaging: fakeMessaging(sent) }),
    );

    assert.equal(summary.written, 0, JSON.stringify(override));
    assert.equal(db.docs.size, 0, JSON.stringify(override));
    assert.equal(db.writes.length, 0, JSON.stringify(override));
    assert.equal(db.logs.length, 0, JSON.stringify(override));
    assert.equal(sent.length, 0, JSON.stringify(override));
  }

  for (const msgType of ["Alert", "Update", "Cancel"]) {
    const db = fakeDb(msgType === "Cancel" ? { "pagasa-root-1": seedDoc() } : {});
    const message = alert("ok-1", {
      msgType,
      references: msgType === "Cancel" ? ref("root-1") : "",
      infos: msgType === "Cancel" ? [] : [info()],
    });
    const summary = await writePagasaAlerts(
      db,
      [message],
      "publish",
      options({ messaging: fakeMessaging([]) }),
    );

    assert.equal(summary.written, 1, msgType);
  }
});

test("long PAGASA titles and bodies are truncated to fit validation", async () => {
  const db = fakeDb();
  const longTitle = "T".repeat(500);
  const longBody = "B".repeat(5000);
  const longAlert = alert("long-1", {
    infos: [info({ headline: longTitle, description: longBody, instruction: "" })],
  });

  const summary = await writePagasaAlerts(db, [longAlert], "draft", options());

  assert.equal(summary.written, 1);
  const stored = db.docs.get("pagasa-long-1");
  assert.ok(stored.title.length > 0 && stored.title.length <= 200);
  assert.ok(stored.body.length > 0 && stored.body.length <= 4000);
  assert.doesNotThrow(() => validateAnnouncement(stored));
});

test("a long description is trimmed so the instruction stays whole", async () => {
  const db = fakeDb();
  const description = "D".repeat(3000);
  const instruction = "Evacuate to higher ground immediately.";
  const longAlert = alert("long-instruction-1", {
    infos: [info({ description, instruction })],
  });

  const summary = await writePagasaAlerts(db, [longAlert], "draft", options());

  assert.equal(summary.written, 1);
  const stored = db.docs.get("pagasa-long-instruction-1");
  assert.ok(stored.body.length <= 2000);
  assert.ok(stored.body.startsWith("DDDD"));
  assert.ok(stored.body.endsWith(`\n\n${instruction}`));
  assert.ok(!stored.body.includes("D".repeat(2000)));
  assert.doesNotThrow(() => validateAnnouncement(stored));
});

test("Cancel and AllClear close events permanently even when a newer active message arrives", async () => {
  const closers = [
    alert("close-1", {
      msgType: "Cancel",
      references: ref("root-1"),
      sent: "2026-12-26T02:00:00+08:00",
      infos: [],
    }),
    alert("close-1", {
      msgType: "Update",
      references: ref("root-1"),
      sent: "2026-12-26T02:00:00+08:00",
      infos: [info({ responseType: "AllClear", severity: "Minor" })],
    }),
  ];
  for (const closer of closers) {
    const db = fakeDb({ "pagasa-root-1": seedDoc() });
    const sent = [];
    await writePagasaAlerts(
      db,
      [closer],
      "publish",
      options({ messaging: fakeMessaging(sent) }),
    );
    const closed = db.docs.get("pagasa-root-1");
    assert.equal(closed.isHistory, true);

    const active = alert("reopen-1", {
      msgType: "Update",
      references: ref("root-1"),
      sent: "2026-12-26T03:00:00+08:00",
      infos: [info()],
    });
    const summary = await writePagasaAlerts(
      db,
      [active],
      "publish",
      options({ messaging: fakeMessaging(sent) }),
    );

    assert.equal(summary.written, 0, closer.infos.length === 0 ? "Cancel" : "AllClear");
    assert.equal(sent.length, 0);
    const stored = db.docs.get("pagasa-root-1");
    assert.equal(stored.isHistory, true);
    assert.equal(stored.latestMessageId, "close-1");
  }
});

test("an event archived after dropping Davao City returns and pushes again", async () => {
  const db = fakeDb({
    "pagasa-root-1": seedDoc({ notifiedSeverity: "Emergency" }),
  });
  const sent = [];
  const opts = options();

  const drop = alert("update-1", {
    msgType: "Update",
    references: ref("root-1"),
    sent: "2026-12-26T02:00:00+08:00",
    infos: [info({ area: "Davao del Sur", geocode: "112400000" })],
  });
  const dropped = await writePagasaAlerts(
    db,
    [drop],
    "publish",
    { ...opts, messaging: fakeMessaging(sent) },
  );
  assert.equal(dropped.written, 1);
  assert.equal(sent.length, 0);
  assert.equal(db.docs.get("pagasa-root-1").isHistory, true);

  const back = alert("update-2", {
    msgType: "Update",
    references: ref("root-1"),
    sent: "2026-12-26T03:00:00+08:00",
    infos: [info()],
  });
  const returned = await writePagasaAlerts(
    db,
    [back],
    "publish",
    { ...opts, messaging: fakeMessaging(sent) },
  );

  assert.equal(returned.written, 1);
  assert.equal(returned.pushed, 1);
  assert.equal(sent.length, 1);
  const stored = db.docs.get("pagasa-root-1");
  assert.equal(stored.isHistory, false);
  assert.equal(stored.notifiedSeverity, "Urgent");
  assert.equal(stored.latestMessageId, "update-2");
});

test("a failed write is logged with its event ID and the run continues", async () => {
  const base = fakeDb();
  const db = {
    ...base,
    collection(name) {
      const collection = base.collection(name);
      if (name !== "announcements") return collection;
      return {
        ...collection,
        doc(id) {
          const ref = collection.doc(id);
          if (id !== "pagasa-fail-1") return ref;
          return {
            ...ref,
            async set() {
              throw new Error("write denied");
            },
          };
        },
      };
    },
  };
  const sent = [];
  const opts = options({ messaging: fakeMessaging(sent) });

  const summary = await writePagasaAlerts(
    db,
    [alert("fail-1"), alert("ok-1")],
    "publish",
    opts,
  );

  assert.equal(summary.failed, 1);
  assert.equal(summary.written, 1);
  assert.equal(summary.pushed, 1);
  assert.ok(opts.logs.some((line) => line.includes("fail-1")));
  assert.equal(base.docs.has("pagasa-fail-1"), false);
  assert.equal(base.docs.has("pagasa-ok-1"), true);
});
