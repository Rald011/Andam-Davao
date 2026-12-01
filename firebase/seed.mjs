// Usage (from the firebase/ folder):
//   npm install firebase-admin
//   node seed.mjs
// Needs firebase/serviceAccount.json (Firebase Console > Project settings > Service accounts > Generate new private key).
// That key is a secret: it is gitignored, never commit or share it.
import { readFileSync } from "node:fs";
import admin from "firebase-admin";

const key = JSON.parse(readFileSync(new URL("./serviceAccount.json", import.meta.url)));
const centers = JSON.parse(readFileSync(new URL("./evacuation_centers.seed.json", import.meta.url)));

admin.initializeApp({ credential: admin.credential.cert(key) });
const db = admin.firestore();

const batch = db.batch();
for (const [id, data] of Object.entries(centers)) {
  batch.set(db.collection("evacuation_centers").doc(id), data); // numbers become double/int64, as the app expects
}
await batch.commit();
console.log(`Wrote ${Object.keys(centers).length} evacuation centers.`);
process.exit(0);
