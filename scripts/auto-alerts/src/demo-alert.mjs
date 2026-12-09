import { pathToFileURL } from "node:url";
import { manilaStamp } from "./map.mjs";
import { validateAnnouncement } from "./validate.mjs";
import { connectFirestore, writeAnnouncement } from "./write.mjs";

const SEVERITIES = ["Advisory", "Urgent", "Emergency"];
const DEMO_EXPIRY_MS = 60 * 60 * 1000;

export function buildDemoAnnouncement(now = new Date(), env = process.env) {
  const severity = String(env.DEMO_SEVERITY ?? "").trim() || "Urgent";
  if (!SEVERITIES.includes(severity)) {
    throw new Error(
      `DEMO_SEVERITY must be Advisory, Urgent or Emergency, got "${severity}"`,
    );
  }

  return validateAnnouncement({
    // Timestamped so repeated demos never reuse a published document.
    docId: `demo-${now.getTime()}`,
    title: String(env.DEMO_TITLE ?? "").trim() || "Class Demo: Davao Flood Advisory",
    body:
      String(env.DEMO_BODY ?? "").trim() ||
      "Simulated end-to-end alert for live demonstration. Not a real emergency.",
    severity,
    affectedAreas: String(env.DEMO_AFFECTED_AREAS ?? "").trim() || "Davao City",
    issuingAgency: "GDACS",
    status: "published",
    expiresAt: manilaStamp(new Date(now.getTime() + DEMO_EXPIRY_MS)),
    sourceUrl: "",
  });
}

export async function runDemoAlert({
  env = process.env,
  now = new Date(),
  connect = connectFirestore,
  messaging,
  log = console.log,
} = {}) {
  const announcement = buildDemoAnnouncement(now, env);
  const { db, serverTimestamp } = await connect(env);
  const result = await writeAnnouncement(db, announcement, "publish", {
    serverTimestamp,
    env,
    messaging,
    log,
    now: () => now.toISOString(),
  });
  log(
    `demo-alert: docId=${announcement.docId} severity=${announcement.severity} written=${result.written}`,
  );
  return result;
}

export async function main({
  env = process.env,
  now = new Date(),
  connect = connectFirestore,
  messaging,
  log = console.log,
  errorLog = console.error,
} = {}) {
  try {
    await runDemoAlert({ env, now, connect, messaging, log });
    return 0;
  } catch (error) {
    errorLog(`demo-alert failed: ${error.message}`);
    return 1;
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  process.exitCode = await main();
}
