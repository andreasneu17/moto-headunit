# Agent instructions – Moto headUnit

## Branch and scope

- Work on `moto-development` only. It is the repository's default branch and the integration target for this project.
- Do not merge, publish, or push Moto work to `main`.
- Treat `prototype/` as generated preview output. Do not edit the APK or its generated `BUILD-INFO.md` manually.
- Keep Moto-specific application code in `app/src/moto/` and Moto-specific JVM tests in `app/src/testMoto/` whenever practical. Shared Open Headunit behavior belongs in the existing shared source sets.

## Preserve the existing Android project

- This is an established Android Gradle project, not a new Compose starter app.
- Keep the existing AppCompat/Android View-based screens and navigation. Do not convert screens to Jetpack Compose merely to make a preview render.
- Do not replace the Gradle wrapper, Android Gradle Plugin, Kotlin plugin, Android SDK, NDK or CMake versions without a demonstrated compatibility need and a tested migration.
- Keep the Moto product flavor and its application ID suffix `.moto`; the intended package is `com.andrerinas.headunitrevived.moto`.
- Do not remove the `:contract` project, native CMake build or upstream connection engine to simplify an AI Studio import.
- Do not add signing keys, passwords, API keys or other secrets to the repository.

## Toolchain and verification

- JDK: 21
- Gradle wrapper: 8.14.4
- Android Gradle Plugin: 8.13.2
- Kotlin Gradle Plugin: 2.4.20
- compileSdk / targetSdk: 36
- NDK: 29.0.14206865
- CMake: 3.22.1

Build the Moto prototype from the repository root:

```bash
./gradlew :app:assembleMotoDebug
./gradlew :app:testMotoDebugUnitTest
```

The debug APK is written below `app/build/outputs/apk/moto/debug/`. The branch workflow uploads it as an Actions artifact and commits it under `prototype/` when its size is within GitHub's safe single-file limit.

Before declaring a change complete, check the relevant Moto tests and the Android flavor build. Do not claim a build or a hardware test passed unless its actual result is available. Real motorcycle head-unit, GPS, Bluetooth-intercom and audio-routing behavior still requires device testing.
