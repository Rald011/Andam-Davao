import { test } from "node:test";
import assert from "node:assert/strict";
import { main } from "../src/push-test.mjs";

function fakeMessaging(send) {
  const calls = [];
  return {
    calls,
    async send(message) {
      calls.push(structuredClone(message));
      return send();
    },
  };
}

test("push-test sends one message to the requested topic", async () => {
  const messaging = fakeMessaging(() => "projects/demo/messages/1");
  const logs = [];
  const log = (line) => logs.push(line);

  const code = await main({
    env: { PUSH_TEST_TOPIC: " public_alerts " },
    messaging,
    log,
    errorLog: log,
  });

  assert.equal(code, 0);
  assert.equal(messaging.calls.length, 1);
  assert.deepEqual(messaging.calls[0], {
    topic: "public_alerts",
    data: {
      status: "published",
      announcementId: "push-test",
      title: "Andam test",
      body: "Test notification, please ignore",
      severity: "Urgent",
    },
    android: { priority: "high" },
  });
  assert.equal(logs.length, 1);
  assert.match(logs[0], /topic=public_alerts/);
  assert.match(logs[0], /result=sent/);
});

test("push-test exits nonzero when the send fails", async () => {
  const messaging = fakeMessaging(() => {
    throw new Error("boom");
  });
  const logs = [];
  const log = (line) => logs.push(line);

  const code = await main({
    env: { PUSH_TEST_TOPIC: "public_alerts" },
    messaging,
    log,
    errorLog: log,
  });

  assert.equal(code, 1);
  assert.equal(messaging.calls.length, 1);
  assert.match(logs[0], /topic=public_alerts/);
  assert.match(logs[0], /result=error/);
  assert.match(logs[0], /boom/);
});

test("push-test exits nonzero without a topic and sends nothing", async () => {
  const messaging = fakeMessaging(() => "unused");

  const code = await main({ env: {}, messaging, log: () => {}, errorLog: () => {} });

  assert.equal(code, 1);
  assert.equal(messaging.calls.length, 0);
});
