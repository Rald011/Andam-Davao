# Android Repo Rules

- Native Android Kotlin / Jetpack Compose app. Never load web/React skills here.
- Never run `find` or `./gradlew` builds unless explicitly requested.

## Stack
- Kotlin, Jetpack Compose, and Firebase Authentication, Cloud Firestore, Realtime Database, and Cloud Messaging.
- Android configuration: minSdk 24, compileSdk 37, targetSdk 37.
- Java source and target compatibility: Java 11. CI uses Temurin Java 21.
- App version: 1.4.0, versionCode 4.
- Gradle settings use the Foojay toolchain resolver plugin 1.0.0.
- Dependencies are declared through `libs.*` version-catalog aliases.

## Layout
- Gradle module: `:app`; namespace and application ID: `com.example.andamdavao`.
- Source root: `app/src/main/java/com/example/andamdavao/`.
- Screens: `ui/screens/`; shared Compose components: `ui/components/`; theme: `ui/theme/`.
- App view model: `ui/AppViewModel.kt`.
- Data code: `data/local/`, `data/model/`, and `data/repository/`.
- Navigation: `androidx.navigation.compose` is used; no separate navigation package is listed in the source tree.
- Firebase code: repositories under `data/repository/` and messaging code under `service/`.

## Build
- GitHub Actions builds this repository in `.github/workflows/android.yml` (`Android CI`).
- CI runs unit tests, lint, debug and release APK builds, and Firebase rules tests.
- Never run a local Gradle build on Termux.

## Repository
- This repo is a fork of `daku48/Andam-Davao`.
- Commits and PRs go to `Rald011/Andam-Davao` only, never upstream.
- Never touch `app/google-services.json`, any secrets or service-account files, or any keystore files.
- Never load web UI skills (`frontend-design`, `unslop`, `vercel-react-best-practices`, `web-design-guidelines`).
