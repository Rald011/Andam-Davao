import { test } from "node:test";
import assert from "node:assert/strict";
import { planPagasaAlerts, resolvePagasaEventId } from "../src/pagasa/plan.mjs";

const now = "2026-12-26T00:00:00Z";
const futureManila = "2026-12-27T00:00:00+08:00";

const info = ({
  area = "Davao City",
  severity = "Severe",
  responseType = "Prepare",
  headline = "SYNTHETIC warning",
  event = "SYNTHETIC flood advisory",
  expires = futureManila,
  geocode = "1130700000",
} = {}) => ({
  category: "Met",
  event,
  responseType,
  urgency: "Future",
  severity,
  certainty: "Likely",
  expires,
  senderName: "PAGASA-DOST",
  headline,
  description: "",
  instruction: "",
  web: "",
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

test("the stable root survives newest-first input and repeated runs", () => {
  const root = alert("root", {
    sent: "2026-12-25T10:00:00+08:00",
    infos: [info()],
  });
  const update = alert("update", {
    sent: "2026-12-25T12:00:00+08:00",
    references: ref("root"),
    msgType: "Update",
    infos: [info()],
  });

  for (const input of [[update, root], [root, update]]) {
    const [decision] = planPagasaAlerts(input, [], { now });

    assert.equal(decision.eventId, "root");
    assert.equal(decision.latestMessageId, "update");
    assert.equal(decision.lifecycle, "active");
  }
});

test("the stored event ID beats a current message ID", () => {
  const current = alert("current-update", {
    sent: "2026-12-26T02:00:00+08:00",
    msgType: "Update",
    references: ref("old-message"),
    infos: [info({ severity: "Moderate", responseType: "Monitor" })],
  });

  const [decision] = planPagasaAlerts([current], [
    {
      eventId: "stored-root",
      messageIds: ["old-message", "current-update"],
      notifiedSeverity: "Advisory",
      history: false,
      latestSent: "2026-12-26T01:00:00+08:00",
      pushPending: false,
    },
  ], { now });

  assert.equal(decision.eventId, "stored-root");
  assert.equal(decision.action, "active");
});

test("an unknown reference is logged and treated as a new event", () => {
  const logs = [];
  const current = alert("current-update", {
    references: ref("missed-root"),
    infos: [info()],
  });

  const [decision] = planPagasaAlerts([current], [], {
    now,
    log: (line) => logs.push(line),
  });

  assert.equal(decision.eventId, "current-update");
  assert.equal(decision.missingReference, "missed-root");
  assert.match(logs.join("\n"), /missed-root/);
  assert.equal(decision.notify, true);
});

test("a new relevant urgent or emergency alert notifies once", () => {
  const [decision] = planPagasaAlerts([alert("alert-1")], [], { now });

  assert.equal(decision.action, "active");
  assert.equal(decision.notify, true);
  assert.equal(decision.reason, "firstUrgentOrEmergency");
});

test("a repeat run does not re-notify the same sent alert", () => {
  const message = alert("alert-1", {
    sent: "2026-12-25T10:00:00+08:00",
    infos: [info()],
  });
  const stored = [{
    eventId: "alert-1",
    messageIds: ["alert-1"],
    notifiedSeverity: "Urgent",
    history: false,
    latestSent: "2026-12-25T10:00:00+08:00",
    pushPending: false,
  }];

  const [decision] = planPagasaAlerts([message], stored, { now });

  assert.equal(decision.action, "stale");
  assert.equal(decision.notify, false);
  assert.equal(decision.stale, true);
});

test("a failed send stays retryable through stored pushPending", () => {
  const message = alert("alert-1", {
    sent: "2026-12-25T10:00:00+08:00",
    infos: [info()],
  });
  const [decision] = planPagasaAlerts([message], [
    {
      eventId: "alert-1",
      messageIds: ["alert-1"],
      notifiedSeverity: "Urgent",
      history: false,
      latestSent: "2026-12-25T10:00:00+08:00",
      pushPending: true,
    },
  ], { now });

  assert.equal(decision.notify, true);
  assert.equal(decision.reason, "pendingRetry");
});

test("a rise to Emergency notifies again, but same Urgent or Emergency does not", () => {
  const emergency = alert("update-1", {
    msgType: "Update",
    references: ref("root-1"),
    sent: "2026-12-26T02:00:00+08:00",
    infos: [info({ headline: "Wind Signal No. 4", severity: "Moderate" })],
  });

  for (const previous of [
    { notifiedSeverity: "Advisory", pushPending: false },
    { notifiedSeverity: "Urgent", pushPending: false },
  ]) {
    const stored = [{
      eventId: "root-1",
      messageIds: ["root-1", "update-1"],
      notifiedSeverity: previous.notifiedSeverity,
      history: false,
      latestSent: "2026-12-26T01:00:00+08:00",
      pushPending: previous.pushPending,
    }];

    const [decision] = planPagasaAlerts([emergency], stored, { now });

    assert.equal(decision.notify, true, `${previous.notifiedSeverity} should notify on rise`);
    assert.equal(decision.reason, "riseToEmergency");
  }

  for (const same of [
    { severity: "Urgent", severityInfo: "Severe", responseType: "Prepare" },
    { severity: "Emergency", severityInfo: "Severe", responseType: "Prepare", headline: "Wind Signal No. 4" },
  ]) {
    const message = alert(`same-${same.severity}`, {
      msgType: "Update",
      references: ref("root-1"),
      sent: "2026-12-26T02:00:00+08:00",
      infos: [info({
        headline: same.headline ?? "SYNTHETIC warning",
        severity: same.severityInfo,
        responseType: same.responseType,
      })],
    });
    const stored = [{
      eventId: "root-1",
      messageIds: ["root-1", message.identifier],
      notifiedSeverity: same.severity,
      history: false,
      latestSent: "2026-12-26T01:00:00+08:00",
      pushPending: false,
    }];

    const [decision] = planPagasaAlerts([message], stored, { now });

    assert.equal(decision.notify, false, same.severity);
  }
});

test("an Update becomes Urgent on its own and notifies if first time", () => {
  const message = alert("update-1", {
    msgType: "Update",
    references: ref("root-1"),
    sent: "2026-12-26T02:00:00+08:00",
    infos: [info()],
  });

  const [decision] = planPagasaAlerts([message], [
    {
      eventId: "root-1",
      messageIds: ["root-1", "update-1"],
      notifiedSeverity: "Advisory",
      history: false,
      latestSent: "2026-12-26T01:00:00+08:00",
      pushPending: false,
    },
  ], { now });

  assert.equal(decision.notify, true);
  assert.equal(decision.reason, "firstUrgentOrEmergency");
});

test("Updates receive the same notification semantics as Alerts", () => {
  for (const msgType of ["Alert", "Update"]) {
    const stored = msgType === "Update"
      ? [{
          eventId: "root-1",
          messageIds: ["root-1", "message-1"],
          notifiedSeverity: "Advisory",
          history: false,
          latestSent: "2026-12-26T01:00:00+08:00",
          pushPending: false,
        }]
      : [];

    const message = alert("message-1", {
      msgType,
      references: msgType === "Update" ? ref("root-1") : "",
      sent: "2026-12-26T02:00:00+08:00",
    });

    const [decision] = planPagasaAlerts([message], stored, { now });

    assert.equal(decision.notify, true, msgType);
  }
});

test("Cancel and AllClear never notify and move the event to history", () => {
  for (const message of [
    alert("cancel-1", {
      msgType: "Cancel",
      references: ref("root-1"),
      sent: "2026-12-26T02:00:00+08:00",
      infos: [],
    }),
    alert("all-clear-1", {
      msgType: "Update",
      references: ref("root-1"),
      sent: "2026-12-26T02:00:00+08:00",
      infos: [info({ responseType: "AllClear", severity: "Minor" })],
    }),
  ]) {
    const [decision] = planPagasaAlerts([message], [
      {
        eventId: "root-1",
        messageIds: ["root-1", message.identifier],
        notifiedSeverity: "Urgent",
        history: false,
        latestSent: "2026-12-26T01:00:00+08:00",
        pushPending: false,
      },
    ], { now });

    assert.equal(decision.action, "history");
    assert.equal(decision.history, true);
    assert.equal(decision.notify, false);
    assert.equal(decision.severity, "Advisory");
  }
});

test("a stale message cannot overwrite an existing event or reopen cancellation", () => {
  const staleCancel = alert("old-alert", {
    sent: "2026-12-25T10:00:00+08:00",
    references: ref("root-1"),
    infos: [info()],
  });

  const [decision] = planPagasaAlerts([staleCancel], [
    {
      eventId: "root-1",
      messageIds: ["root-1", "cancel-1"],
      notifiedSeverity: "Urgent",
      history: true,
      latestSent: "2026-12-26T01:00:00+08:00",
      pushPending: false,
    },
  ], { now });

  assert.equal(decision.action, "stale");
  assert.equal(decision.stale, true);
  assert.equal(decision.notify, false);
  assert.equal(decision.history, true);
});

test("expires, missing status and non-Alert or Update messages never notify", () => {
  const expired = alert("expired-1", {
    infos: [info({ expires: "2026-12-25T00:00:00+08:00" })],
  });
  const testStatus = alert("status-1", { status: "Exercise" });
  const ack = alert("ack-1", { msgType: "Ack" });
  const error = alert("error-1", { msgType: "Error" });

  const expiredDecision = planPagasaAlerts([expired], [], { now })[0];
  assert.equal(expiredDecision.notify, false);
  assert.equal(expiredDecision.expired, true);

  for (const message of [testStatus, ack, error]) {
    const decisions = planPagasaAlerts([message], [], { now });
    assert.equal(decisions.length, 0, `${message.status}/${message.msgType}`);
  }
});

test("a newer Test message referencing a real warning is ignored before grouping", () => {
  const warning = alert("real-1", {
    sent: "2026-12-26T01:00:00+08:00",
  });
  const testMessage = alert("test-1", {
    status: "Test",
    msgType: "Update",
    sent: "2026-12-26T02:00:00+08:00",
    references: ref("real-1"),
  });

  for (const input of [[testMessage, warning], [warning, testMessage]]) {
    const decisions = planPagasaAlerts(input, [], { now });

    assert.equal(decisions.length, 1);
    assert.equal(decisions[0].eventId, "real-1");
    assert.equal(decisions[0].latestMessageId, "real-1");
    assert.equal(decisions[0].notify, true);
  }
});

test("a missing ancestor still keeps referenced messages in one event", () => {
  const b = alert("B", {
    sent: "2026-12-25T10:00:00+08:00",
    references: ref("A"),
    infos: [info()],
  });
  const c = alert("C", {
    sent: "2026-12-25T11:00:00+08:00",
    references: ref("B"),
    msgType: "Cancel",
    infos: [],
  });

  for (const input of [[b, c], [c, b]]) {
    const decisions = planPagasaAlerts(input, [], { now });

    assert.equal(decisions.length, 1);
    const [decision] = decisions;
    assert.equal(decision.eventId, "B");
    assert.equal(decision.action, "history");
    assert.equal(decision.notify, false);
  }
});

test("all references are checked when resolving an event", () => {
  const root = alert("root-1", {
    sent: "2026-12-25T10:00:00+08:00",
    infos: [info()],
  });
  const update = alert("update-1", {
    msgType: "Update",
    references: `${ref("missing-root")} ${ref("root-1")}`,
    sent: "2026-12-25T12:00:00+08:00",
    infos: [info()],
  });

  const decisions = planPagasaAlerts([update, root], [], { now });

  assert.equal(decisions.length, 1);
  assert.equal(decisions[0].eventId, "root-1");
  assert.equal(decisions[0].latestMessageId, "update-1");
});

test("a message older than latestSent is stale even when a push is pending", () => {
  const older = alert("alert-1", {
    sent: "2026-12-25T09:00:00+08:00",
    infos: [info()],
  });
  const [decision] = planPagasaAlerts([older], [{
    eventId: "alert-1",
    messageIds: ["alert-1"],
    notifiedSeverity: "Urgent",
    history: false,
    latestSent: "2026-12-25T10:00:00+08:00",
    pushPending: true,
  }], { now });

  assert.equal(decision.action, "stale");
  assert.equal(decision.stale, true);
  assert.equal(decision.notify, false);
  assert.equal(decision.reason, "stale");
});

test("an older history message is stale and never retries a pending push", () => {
  const cancel = alert("cancel-1", {
    msgType: "Cancel",
    references: ref("root-1"),
    sent: "2026-12-25T09:00:00+08:00",
    infos: [],
  });
  const [decision] = planPagasaAlerts([cancel], [{
    eventId: "root-1",
    messageIds: ["root-1", "cancel-1"],
    notifiedSeverity: "Urgent",
    history: false,
    latestSent: "2026-12-25T10:00:00+08:00",
    pushPending: true,
  }], { now });

  assert.equal(decision.action, "stale");
  assert.equal(decision.history, true);
  assert.equal(decision.notify, false);
  assert.equal(decision.reason, "stale");
});

test("a same-latest history message never retries a pending push", () => {
  const cancel = alert("cancel-1", {
    msgType: "Cancel",
    references: ref("root-1"),
    sent: "2026-12-25T10:00:00+08:00",
    infos: [],
  });
  const [decision] = planPagasaAlerts([cancel], [{
    eventId: "root-1",
    messageIds: ["root-1", "cancel-1"],
    notifiedSeverity: "Urgent",
    history: false,
    latestSent: "2026-12-25T10:00:00+08:00",
    pushPending: true,
  }], { now });

  assert.equal(decision.action, "history");
  assert.equal(decision.notify, false);
  assert.equal(decision.reason, "history");
});

test("pushPending retries only the same latest message", () => {
  const newer = alert("update-2", {
    msgType: "Update",
    references: ref("root-1"),
    sent: "2026-12-26T02:00:00+08:00",
    infos: [info()],
  });
  const [decision] = planPagasaAlerts([newer], [{
    eventId: "root-1",
    messageIds: ["root-1", "update-1"],
    notifiedSeverity: "Emergency",
    history: false,
    latestSent: "2026-12-26T01:00:00+08:00",
    pushPending: true,
  }], { now });

  assert.equal(decision.notify, false);
  assert.equal(decision.reason, "unchanged");
});

test("notifiedSeverity keeps the highest notified level and only a rise pushes", () => {
  const storedFor = (notifiedSeverity, latestSent) => [{
    eventId: "root-1",
    messageIds: ["root-1", "next"],
    notifiedSeverity,
    history: false,
    latestSent,
    pushPending: false,
  }];
  const first = alert("root-1", {
    sent: "2026-12-26T01:00:00+08:00",
    infos: [info()],
  });
  const [firstDecision] = planPagasaAlerts([first], [], { now });
  assert.equal(firstDecision.notify, true);
  assert.equal(firstDecision.reason, "firstUrgentOrEmergency");

  const advisory = alert("next", {
    msgType: "Update",
    references: ref("root-1"),
    sent: "2026-12-26T02:00:00+08:00",
    infos: [info({ severity: "Moderate", responseType: "Monitor" })],
  });
  const [advisoryDecision] = planPagasaAlerts(
    [advisory],
    storedFor("Urgent", "2026-12-26T01:00:00+08:00"),
    { now },
  );
  assert.equal(advisoryDecision.notify, false);

  const urgent = alert("next", {
    msgType: "Update",
    references: ref("root-1"),
    sent: "2026-12-26T02:00:00+08:00",
    infos: [info()],
  });
  const [urgentDecision] = planPagasaAlerts(
    [urgent],
    storedFor("Urgent", "2026-12-26T01:00:00+08:00"),
    { now },
  );
  assert.equal(urgentDecision.notify, false);

  const emergency = alert("next", {
    msgType: "Update",
    references: ref("root-1"),
    sent: "2026-12-26T02:00:00+08:00",
    infos: [info({ headline: "Wind Signal No. 4", severity: "Moderate" })],
  });
  const [emergencyDecision] = planPagasaAlerts(
    [emergency],
    storedFor("Urgent", "2026-12-26T01:00:00+08:00"),
    { now },
  );
  assert.equal(emergencyDecision.notify, true);
  assert.equal(emergencyDecision.reason, "riseToEmergency");

  const laterEmergency = alert("next", {
    msgType: "Update",
    references: ref("root-1"),
    sent: "2026-12-26T03:00:00+08:00",
    infos: [info({ headline: "Wind Signal No. 4", severity: "Moderate" })],
  });
  const [laterDecision] = planPagasaAlerts(
    [laterEmergency],
    storedFor("Emergency", "2026-12-26T02:00:00+08:00"),
    { now },
  );
  assert.equal(laterDecision.notify, false);
});

test("each decision returns all stored, batch and referenced message IDs", () => {
  const stored = [{
    eventId: "root-1",
    messageIds: ["stored-old", "root-1"],
    notifiedSeverity: "Advisory",
    history: false,
    latestSent: "2026-12-25T10:00:00+08:00",
    pushPending: false,
  }];
  const b = alert("B", {
    msgType: "Update",
    references: `${ref("A")} ${ref("root-1")}`,
    sent: "2026-12-25T12:00:00+08:00",
  });
  const c = alert("C", {
    msgType: "Update",
    references: ref("B"),
    sent: "2026-12-25T13:00:00+08:00",
  });

  const [decision] = planPagasaAlerts([c, b], stored, { now });

  assert.equal(decision.eventId, "root-1");
  assert.deepEqual(
    [...decision.messageIds].sort(),
    ["A", "B", "C", "root-1", "stored-old"],
  );
  assert.equal(decision.messageIds.length, 5);
});

test("an identifier is not treated as its own cycle through its characters", () => {
  const root = alert("a", {
    sent: "2026-12-25T10:00:00+08:00",
    infos: [info()],
  });
  const update = alert("alpha", {
    msgType: "Update",
    references: ref("a"),
    sent: "2026-12-25T12:00:00+08:00",
    infos: [info()],
  });

  const decisions = planPagasaAlerts([update, root], [], { now });

  assert.equal(decisions.length, 1);
  assert.equal(decisions[0].eventId, "a");
  assert.equal(decisions[0].latestMessageId, "alpha");
});
