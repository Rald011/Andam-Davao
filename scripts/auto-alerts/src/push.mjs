/**
 * Sends a data-only FCM push for a newly published announcement.
 * Never throws: a push failure must not undo the Firestore write.
 */
export async function pushPublished(
  docId,
  data,
  { env = process.env, messaging, log = console.log } = {},
) {
  const topic = String(env.AUTO_ALERTS_PUSH_TOPIC ?? "").trim();
  if (!topic) {
    log("push: skipped (no topic)");
    return false;
  }

  const message = {
    topic,
    data: {
      status: data.status,
      announcementId: docId,
      title: String(data.title ?? ""),
      body: String(data.body ?? ""),
      severity: String(data.severity ?? ""),
    },
    android: { priority: "high" },
  };

  try {
    const client = messaging ?? (await import("firebase-admin/messaging")).getMessaging();
    await client.send(message);
    log(`push: topic=${topic} doc=${docId}`);
    return true;
  } catch (error) {
    log(`push failed: topic=${topic} doc=${docId} error=${error.message}`);
    return false;
  }
}
