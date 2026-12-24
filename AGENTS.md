# Android Repo Rules

- Native Android Kotlin / Jetpack Compose app. Never load web/React skills here.
- No `find` and no Gradle builds on Termux. CI runs the checks.

## Stack
- Kotlin, Jetpack Compose, and Firebase Authentication, Cloud Firestore, Realtime Database, and Cloud Messaging.
- Android configuration: minSdk 24, compileSdk 37, targetSdk 37.
- Java source and target compatibility: Java 11. CI uses Temurin Java 21.
- Gradle settings use the Foojay toolchain resolver plugin 1.0.0.
- Dependencies are declared through `libs.*` version-catalog aliases.

## Layout
- Gradle module: `:app`; namespace and application ID: `com.example.andamdavao`.
- Source root: `app/src/main/java/com/example/andamdavao/`.
- Screens: `ui/screens/`; shared Compose components: `ui/components/`; theme: `ui/theme/`.
- App view model: `ui/AppViewModel.kt`.
- Data code: `data/local/`, `data/model/`, and `data/repository/`.
- Navigation: `androidx.navigation.compose` is used; no separate navigation package is listed in the source tree.
- Firebase data code is in repositories under `data/repository/`; the messaging service is in `service/`, and FCM topic subscription is in `MainActivity.kt`.

## Build
- GitHub Actions builds this repository in `.github/workflows/android.yml` (`Android CI`).
- CI runs unit tests, lint, debug and release APK builds, and Firebase rules tests.

## Repository
- This repo is a fork of `daku48/Andam-Davao`.
- Commits and PRs go to `Rald011/Andam-Davao` only, never upstream.
- Never touch `app/google-services.json`, any secrets or service-account files, or any keystore files.
