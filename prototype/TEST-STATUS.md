# Moto headUnit – test status

Last checked: 2026-12-21

## Latest published prototype

- Integration branch: `moto-integration`
- Source commit: `3830494901accf02554165be12adda48bff0cd14`
- Workflow run: [#45 – Moto prototype APK](https://github.com/andreasneu17/moto-headunit/actions/runs/50730960966)
- APK: [prototype/moto-headunit-prototype.apk](./moto-headunit-prototype.apk)
- Package: `com.andrerinas.headunitrevived.moto`
- Variant: `motoDebug` (debug certificate; not a release build)
- Size: 52,056,276 bytes
- Signing certificate SHA-256: `9f01437edc53e671207fdfc8e87270e87db2ece5ebd6b75d34f178c55f88e2f1`
- APK SHA-256: `ea11a41e26cea127201fd43c73488709c2ef587200c6d2ad685a808db1efad1e`
- Build info: [BUILD-INFO.md](BUILD-INFO.md)

## CI result for source commit 3830494

The Moto workflow completed successfully:

1. Android toolchain and pinned SDK/NDK/CMake setup
2. Persistent Moto prototype debug signing key restored and explicitly used by Gradle
3. Moto debug APK assembly
4. Moto unit tests
5. APK package, launcher and signing-certificate fingerprint verification
6. APK and test-report artifact upload
7. Publication of APK and build metadata to `moto-integration`

Both emulator startup smoke tests passed using the same APK:

- Android 6 / API 23: MotoDashboardActivity launched, activity remained in the activity stack and app process remained alive after startup.
- Android 16 / API 36: MotoDashboardActivity launched, activity remained in the activity stack and app process remained alive after startup.

The API 23 run exposed a legacy `LocationListener.onStatusChanged` compatibility crash before the fix. The callback was implemented and the subsequent API 23 and API 36 runs both passed.

The APK signature check matched the persisted debug keystore certificate fingerprint. This is a debug prototype signature, not a production signing identity.

## General Android variant

The separate general-variant PR validation previously passed for source commit `6653950bb42a9818cf5516c41e16841a1143d816`, including GitHub debug build, lint gate, GitHub unit tests, generated protobuf consistency, workflow security checks and legacy API compatibility checks. The temporary validation PR #1 is closed and was not merged.

## Remaining validation outside CI

Successful CI and emulator startup checks do not replace testing on a physical motorcycle display or Android head unit. The following still require device validation:

- GPS fix quality, speed stability and stale-fix handling while riding
- Bluetooth helmet/intercom presence and reconnection behavior
- Audio focus, media controls and navigation prompts
- Touch targets with gloves, vibration and sunlight readability
- Portrait/landscape layouts and thermal/performance behavior
- Long-running trip tracking, background execution and battery impact

The APK is a debug prototype, not a production or Play Store release. Do not treat emulator startup checks as proof of hardware behavior. Continue integration work on `moto-integration`; keep upstream `main` unchanged unless a deliberate upstream contribution is prepared.
