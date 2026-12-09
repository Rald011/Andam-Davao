import { pathToFileURL } from "node:url";

/**
 * Sends one FCM test push in the same shape as push.mjs.
 * The raw service account key never leaves connectMessaging.
 */
export const TITLE = "Andam test";
export const BODY = "Test notification, please ignore";
export const SEVERITY = "Urgent";
export const STATUS = "published";
export const ANNOUNCEMENT_ID = "push-test";

export const buildMessage = (topic) => ({
  topic,
  data: {
    status: STATUS,
    announcementId: ANNOUNCEMENT_ID,
    title: TITLE,
    body: BODY,
    severity: SEVERITY,
  },
  android: { priority: "high" },
});

async function connectMessaging(env) {
  const raw = env.FIREBASE_SERVICE_ACCOUNT;
  if (typeof raw !== "string" || raw.trim() === "") {
    throw new Error("FIREBASE_SERVICE_ACCOUNT is not set");
  }

  let credentials;
  try {
    credentials = JSON.parse(raw);
  } catch {
    throw new Error("FIREBASE_SERVICE_ACCOUNT is not valid JSON");
  }

  const { initializeApp, cert } = await import("firebase-admin/app");
  const { getMessaging } = await import("firebase-admin/messaging");
  return getMessaging(initializeApp({ credential: cert(credentials) }));
}

export async function sendPushTest({ env = process.env, messaging, log = console.log } = {}) {
  const topic = String(env.PUSH_TEST_TOPIC ?? "").trim();
  if (!topic) {
    throw new Error("PUSH_TEST_TOPIC is not set");
  }

  const client = messaging ?? (await connectMessaging(env));
  const id = await client.send(buildMessage(topic));
  log(`push-test: topic=${topic} result=sent id=${id}`);
  return { topic, id };
}

export async function main({
  env = process.env,
  messaging,
  log = console.log,
  errorLog = console.error,
} = {}) {
  try {
    await sendPushTest({ env, messaging, log });
    return 0;
  } catch (error) {
    const topic = String(env.PUSH_TEST_TOPIC ?? "").trim();
    errorLog(`push-test: topic=${topic || "(none)"} result=error error=${error.message}`);
    return 1;
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  process.exitCode = await main();
}
