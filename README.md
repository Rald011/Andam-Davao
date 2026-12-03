# Andam Davao

Emergency information for Davao City: evacuation map, centers, alerts, hotlines, guides, weather, and notifications.

## Guests

Every emergency feature works without an account. Sign-in is optional. Guests keep favorites on the device with SharedPreferences.

## Optional accounts

Residents can create an email and password account to sync favorites across devices. Sign in from the More tab. Passwords must be at least 8 characters.

Admin sign-in uses the same screen. After sign-in the app checks the admins collection. An admin document with active set to true gives the admin role. Everyone else is a resident. A failed admin check does not block sign-in.

## Data stored

The users/{uid} document stores only displayName, createdAt, and favorites. Favorites are evacuation center IDs. Email is stored by Firebase Authentication for sign-in. The app does not store phone number, address, or location.

To delete an account, open More, tap Delete account, and confirm. The app asks for the password again when Firebase requires a recent login.

## Push notifications

Send public alerts as data-only Firebase Cloud Messaging messages. Each message must include these data fields:

- `status`: `published`. Any other value is ignored.
- `category`: `emergency`, `weather`, or `evacuation`. Selects the matching alert toggle and notification channel.
- `severity`: `Urgent`, `Emergency`, or another value. Urgent and Emergency use the loud channel.

Do not add a `notification` payload. Android displays those automatically while the app is in the background, which skips the status check and the per-category settings.
