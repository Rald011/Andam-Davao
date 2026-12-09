import { writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const required = [
    'FIREBASE_API_KEY',
    'FIREBASE_AUTH_DOMAIN',
    'FIREBASE_PROJECT_ID',
    'FIREBASE_STORAGE_BUCKET',
    'FIREBASE_MESSAGING_SENDER_ID',
    'FIREBASE_APP_ID'
];

const missing = required.filter((name) => !process.env[name]);

if (missing.length > 0) {
    console.error(missing.join('\n'));
    process.exit(1);
}

const firebaseConfig = {
    apiKey: process.env.FIREBASE_API_KEY,
    authDomain: process.env.FIREBASE_AUTH_DOMAIN,
    projectId: process.env.FIREBASE_PROJECT_ID,
    storageBucket: process.env.FIREBASE_STORAGE_BUCKET,
    messagingSenderId: process.env.FIREBASE_MESSAGING_SENDER_ID,
    appId: process.env.FIREBASE_APP_ID
};

const contents = `const firebaseConfig = ${JSON.stringify(firebaseConfig, null, 4)};

window.firebaseConfig = firebaseConfig;

if (typeof firebase !== 'undefined') {
    firebase.initializeApp(firebaseConfig);
    window.db = firebase.firestore();
    window.auth = firebase.auth();
}
`;

const scriptDir = dirname(fileURLToPath(import.meta.url));
const outPath = process.env.FIREBASE_CONFIG_OUT || resolve(scriptDir, 'firebase-config.js');

writeFileSync(outPath, contents);
