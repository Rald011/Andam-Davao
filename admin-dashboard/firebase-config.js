const firebaseConfig = {
    apiKey: "YOUR_FIREBASE_WEB_API_KEY",
    authDomain: "andam-davao.firebaseapp.com",
    projectId: "andam-davao",
    storageBucket: "andam-davao.appspot.com",
    messagingSenderId: "YOUR_SENDER_ID",
    appId: "YOUR_APP_ID"
};

// Exposed so app.js can warn when these placeholder values are still in place.
window.firebaseConfig = firebaseConfig;

if (typeof firebase !== 'undefined') {
    firebase.initializeApp(firebaseConfig);
    window.db = firebase.firestore();
    window.auth = firebase.auth();
}
