# Andam Davao

Andam Davao is a Kotlin and Jetpack Compose Android app for Davao City emergencies: evacuation map and centers, public alerts, hotlines, preparedness guides, weather, earthquakes, and notifications.

This is a fork of [daku48/Andam-Davao](https://github.com/daku48/Andam-Davao).

Download the latest signed APK from [Releases](https://github.com/Rald011/Andam-Davao/releases/latest).

## My contribution

This is a group project, and the original repository is daku48/Andam-Davao. My pull requests merged there include:

- Announcement publishing and alert fixes ([#14](https://github.com/daku48/Andam-Davao/pull/14))
- GDACS auto-alerts with Firebase Cloud Messaging push ([#15](https://github.com/daku48/Andam-Davao/pull/15))
- A manual demo-alert workflow and a PAGASA default in the dashboard form ([#16](https://github.com/daku48/Andam-Davao/pull/16))

Later work on this fork includes dark mode, a redesigned Home screen, updated hotlines, password and email verification settings, and a mobile-friendly admin dashboard.

## Features

- Required sign-in with email and password or Google. Account creation, password reset, sign out, and account deletion are supported. Google-only accounts can set a password, and password accounts can verify their email.
- Evacuation centers and public announcements are read live from Cloud Firestore.
- Favorites are synced to the signed-in user's Firestore profile.
- My Emergency Contacts stores each user's contacts in Firebase Realtime Database with add, edit, delete, and dial actions.
- Public alerts are delivered through Firebase Cloud Messaging with per-category notification settings.
- MainActivity logs its lifecycle callbacks under the `AndamLifecycle` log tag.
- A theme setting switches between light, dark and system.
- Davao City current weather and a 7-day forecast come from Open-Meteo, not an official PAGASA bulletin.
- Emergency hotlines open the dialer, including CDRRMO operations mobile numbers.

## Admin dashboard and auto-alerts

`admin-dashboard/` is a web dashboard for publishing announcements and managing evacuation centers, with a mobile layout. `scripts/auto-alerts/` is a Node.js job run by GitHub Actions that reads GDACS and PAGASA alerts and pushes announcements. `AUTO_ALERTS_MODE` sets the job mode to `off`, `draft`, or `publish`; `AUTO_ALERTS_PAGASA_MODE` sets the PAGASA mode and is capped by `AUTO_ALERTS_MODE`. The workflow sets `NODE_EXTRA_CA_CERTS` to the bundled GlobalSign GCC R46 OV TLS CA 2025 intermediate at `scripts/auto-alerts/certs/gsgccr46ovtlsca2025.pem` so PAGASA CAP fetches validate. Scheduled runs can be delayed or skipped.

## Firebase setup

The project compiles without `google-services.json`, but Firebase features need it. Put the file at `app/google-services.json`; it is gitignored and must not be committed. Never commit service account keys.

1. Enable Email/Password and Google in Firebase Authentication.
2. Keep evacuation centers and announcements in Cloud Firestore. User profiles are stored at `users/{uid}`.
3. Create a Realtime Database and deploy `database.rules.json`. Contacts are stored at `users/{uid}/contacts/{contactId}`.
4. For Google sign-in, register the app's SHA-1 and SHA-256 certificate fingerprints in the Firebase project. The shared debug key is `app/debug.keystore` with alias `androiddebugkey` and password `android`, so CI-built debug APKs use the same certificate. Inspect it with:

   ```sh
   keytool -list -v -keystore app/debug.keystore -alias androiddebugkey -storepass android
   ```

The web client ID is read from the generated `default_web_client_id` string resource. Without `google-services.json`, the app still builds and reports that Google sign-in is not set up.

### Announcement documents

Each document in the `announcements` collection must have these non-empty string fields:

- `title`
- `body`
- `affectedAreas`
- `issuingAgency`
- `status`: exactly `published`. Drafts and any other value are hidden from the app.

`expiresAt` must use the `yyyy-MM-dd hh:mm a` format in Manila time, for example `2026-12-31 11:59 PM`. A blank `expiresAt` means the alert never expires. Documents missing a required field are dropped from the feed.

The feed is ordered newest first by `publishedAt`, so documents without that field do not appear in the ordered query. Documents published by the admin dashboard store it as a Firestore Timestamp; older string values are still read and shown as written.

## Build and test

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

CI runs the same commands and does not require `google-services.json`.

## Data stored

The Firestore `users/{uid}` document stores only `displayName`, `createdAt`, and `favorites`. Favorites are evacuation center IDs. Realtime Database contacts store `name`, `phone`, `relationship`, `notes`, `createdAt`, and `updatedAt`, and the rules allow only their owner to read or write them. Email is stored by Firebase Authentication for sign-in. The app does not store the user's home address or device location.

To delete an account, open More, tap Delete account, and confirm. The app asks for the password again when Firebase requires a recent login.

## Push notifications

Send public alerts as data-only Firebase Cloud Messaging messages. Each message must include these data fields:

- `status`: `published`. Any other value is ignored.
- `category`: `emergency`, `weather`, or `evacuation`. Selects the matching alert toggle and notification channel.
- `severity`: `Urgent`, `Emergency`, or another value. Urgent and Emergency use the loud channel.
- `announcementId`: the Firestore document ID of the published announcement. Tapping the notification opens its detail screen.

Do not add a `notification` payload. Android displays those automatically while the app is in the background, which skips the status check and the per-category settings.

## Known limitations

- A real GDACS Orange or Red alert for the Philippines has not been tested end to end.

## Contact

andamdavao@gmail.com
