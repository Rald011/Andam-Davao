> Historical notes from an earlier update. See README.md for the current app.

# Changes in this update

Added
- Optional resident email and password accounts, with admin sign-in on the same screen
- Guest-first favorites with heart toggles on center cards, the map card, and the detail screen
- Favorites screen reachable from More
- Local favorites for guests, merged into the account on sign-in
- Privacy screen, consent checkbox, password reset, and email verification
- Admin role from the admins collection, with resident fallback when the check fails
- Account deletion with password re-entry when Firebase requires a recent login
- Unit tests for email, password, and display name validation

Changed
- users/{uid} stores only displayName, createdAt, and favorites
- firestore.rules users match is limited to own documents and allowed keys

Security
- No passwords or emails are logged
- Bad credentials use one generic message
- Password minimum is 8 characters
- Sync and role-check failures do not crash the app or block residents

Not done
- Not compiled here (no Android SDK). Run a build first.
- Firestore rules cannot check every favorites element type. The client writes strings only.

# Previous update

Fixed
- WeatherRepository imported HttpUrlConnection (wrong case), so it did not compile
- Home "Latest Updates" and the Alerts tab always showed SampleData, never real data
- Map always showed SampleData and opened with a fake center selected
- Map barangay filter only listed 4 of the barangays
- Hotlines and Guides screens could not be reached from anywhere
- Alerts tab badge was hardcoded to 2
- Home search bar, bell icon and "See All" did nothing
- Google Maps never opened (resolveActivity returns null on Android 11+ without <queries>)
- Rotation reset the app to the splash screen
- Hardcoded distanceKm = 1.2 on every center

Added
- AppViewModel (shared), DataState, offline cache (SharedPreferences + JSON)
- Status banner (saved data / sample data / error) and weather card with real values only
- Nearest-first sorting and real distances when location is granted
- Status-colored map markers matching the legend
- System back button handling, rememberSaveable navigation state
- Welcome screen only on first launch, shorter splash
- 911 added to hotlines
- Unit tests (distance, filtering, weather parsing, JSON cache, time formatting)
- GitHub Actions workflow, real README

Removed
- Flood/Landslide polygons labeled "MGB". They were hand-typed rectangles, not real hazard data

Changed
- allowBackup is now false
- R8 shrinking enabled for release
- Release builds never show sample data. Debug builds do, with a banner
- pre_launch_test_plan.md statuses corrected to match reality

Not done
- Tagalog / Cebuano strings (all UI text is still hardcoded)
- Admin dashboard is still a mockup
- Not compiled here (no Android SDK in my environment). Run a build first.
