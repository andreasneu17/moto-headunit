# Moto prototype – test status

Last checked: 2026-12-21

## Latest published prototype

- Development branch: `moto-development`
- Source commit: `7fcdf0fa7d09e602ad7ccb5181b25d7b015eb687`
- Workflow run: [#23 – Build Moto prototype APK](https://github.com/andreasneu17/moto-headunit/actions/runs/50715322958)
- APK: [prototype/moto-headunit-prototype.apk](./moto-headunit-prototype.apk)
- Package: `com.andrerinas.headunitrevived.moto`
- Size: 52,056,497 bytes
- SHA-256: `992d07eb8477bfd07c60ad5061f32be7564f1afeab4988a80a7b5c3f8c20046e`
- Build info: [BUILD-INFO.md](BUILD-INFO.md)

## CI result

The latest workflow completed successfully. All steps passed:

1. Android toolchain setup
2. Moto debug APK assembly
3. Moto unit tests
4. APK package, launcher and signature verification
5. Artifact upload
6. Publication of the APK into this development branch

The previous locale/resource test failure was fixed by isolating Moto-only headset-presence setting resources behind flavour-specific implementations. The latest Moto unit-test step is green; the earlier failure is historical and no longer blocks the prototype.

## Remaining validation outside CI

A successful CI run does not replace testing on a physical motorcycle display or Android head unit. The following still require device validation:

- GPS fix quality, speed stability and stale-fix handling
- Bluetooth helmet/intercom presence and reconnection behavior
- Audio focus, media controls and navigation prompts
- Touch targets with gloves, vibration and sunlight readability
- Portrait/landscape layouts and thermal/performance behavior

The APK is a debug prototype, not a production or Play Store release. Keep all work on `moto-development`; do not publish to `main` as part of prototype iteration.
