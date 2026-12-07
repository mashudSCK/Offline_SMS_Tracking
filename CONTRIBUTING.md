# Contributing to Offline SMS Tracking

Thank you for your interest in contributing to Offline SMS Tracking!

## Development Setup

1. Clone the repository:
   ```bash
   git clone https://github.com/mashudSCK/Offline_SMS_Tracking.git
   cd Offline_SMS_Tracking
   ```
2. Ensure **JDK 17** and **Android SDK 35** are installed.
3. Open the project in Android Studio, or build from the command line:
   ```bash
   ./gradlew :app:testDebugUnitTest :app:assembleRelease
   ```

## Guidelines

- **Offline-first & privacy-preserving**: Do **not** add `INTERNET` permission, analytics, telemetry, or third-party cloud SDKs.
- **Keep domain logic pure**: Pure Kotlin logic in `domain/` and `recovery/domain/` should remain unit-testable on the JVM without Android framework dependencies.
- **Write unit tests**: Add or update JUnit tests under `app/src/test/` for any domain or protocol changes.
- **Check before submitting**:
  - Run `./gradlew :app:testDebugUnitTest` and ensure all tests pass.
  - Run `./gradlew :app:assembleRelease` to verify the release build compiles cleanly.
  - Do not commit `local.properties`, keystores (`*.jks`, `*.keystore`), or personal phone numbers.

## Pull Request Process

1. Fork the repository and create a feature or fix branch from `main`.
2. Keep commits focused and descriptive.
3. Fill out the pull request template with what changed and how it was tested.
