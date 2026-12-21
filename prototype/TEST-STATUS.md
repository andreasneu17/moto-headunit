# Moto prototype – test status

Last checked: 2026-12-21

## Latest published prototype

- Integration branch: `moto-integration`
- Source commit: `6653950bb42a9818cf5516c41e16841a1143d816`
- Workflow run: [#34 – Build Moto prototype APK](https://github.com/andreasneu17/moto-headunit/actions/runs/50723449700)
- APK: [prototype/moto-headunit-prototype.apk](./moto-headunit-prototype.apk)
- Package: `com.andrerinas.headunitrevived.moto`
- Variant: `motoDebug` (debug certificate; not a release build)
- Size: 52,056,203 bytes
- SHA-256: `14f0944f7c891364b01465882ef256b440abface5810bc831088cb18432f7f31`
- Build info: [BUILD-INFO.md](BUILD-INFO.md)

## CI result

The latest Moto build workflow completed successfully:

1. Android toolchain and pinned SDK/NDK/CMake setup
2. Moto debug APK assembly
3. Moto unit tests
4. APK package, launcher and debug-signature verification
5. Artifact upload
6. Publication of the APK and build metadata to `moto-integration`

The separate general-variant PR validation also completed successfully:

- GitHub debug APK build
- Lint gate (old Android APIs and format strings)
- GitHub unit tests and connection lifecycle harness
- Generated protobuf consistency and workflow security checks
- Java API compatibility check against minSdk 16
- Emulator startup smoke tests on API 16, 19, 21 and 23

No CI failures remain for source commit `6653950bb42a9818cf5516c41e16841a1143d816`.

## Remaining validation outside CI

A successful CI run does not replace testing on a physical motorcycle display or Android head unit. The following still require device validation:

- GPS fix quality, speed stability and stale-fix handling
- Bluetooth helmet/intercom presence and reconnection behavior
- Audio focus, media controls and navigation prompts
- Touch targets with gloves, vibration and sunlight readability
- Portrait/landscape layouts and thermal/performance behavior
- Long-running trip tracking, background execution and battery impact

The APK is a debug prototype, not a production or Play Store release. Do not treat emulator startup checks as proof of hardware behavior. Continue integration work on `moto-integration`; keep upstream `main` unchanged unless a deliberate upstream contribution is prepared.
