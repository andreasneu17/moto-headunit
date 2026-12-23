Last checked: 2026-12-23

## Latest published prototype

- Canonical branch: `moto-development`
- Source commit: `535710b80aa9ac03436afbf05f4afd0196e6dc20`
- Workflow: [#72 – Moto prototype APK](https://github.com/andreasneu17/moto-headunit/actions/runs/51264877430)
- APK: [prototype/moto-headunit-prototype.apk](./moto-headunit-prototype.apk)
- Package: `com.andrerinas.headunitrevived.moto`
- Variant: `motoDebug` (debug certificate; not a release build)
- Size: 52,056,277 bytes
- Signing certificate SHA-256: `9f01437edc53e671207fdfc8e87270e87db2ece5ebd6b75d34f178c55f88e2f1`
- APK SHA-256: `b5a1c9f018ca1d10a81913492363aacda74f78e49394f57030d166ce0ed0ec8d`
- Build info: [BUILD-INFO.md](BUILD-INFO.md)

## Workflow #72 validation

Source commit: `535710b80aa9ac03436afbf05f4afd0196e6dc20`.

- Moto debug APK assembly succeeded.
- All Moto unit tests passed.
- APK package, launcher and persisted signing-certificate verification passed.
- APK artifact upload and publication to `moto-development` succeeded.
- Android API 23 and API 36 emulator startup smoke tests both completed successfully using the same APK.
- Radio Browser click-counting fix was included: only explicit station selections count as user clicks; automatic next/previous transitions do not overwrite the pending selection.
- CI and emulator tests do not replace physical-device testing.

## GPS distance counter overflow hardening

Both current-trip and lifetime persisted distance counters now use saturating millimetre addition. Added regression tests cover ordinary increments, saturation at `Long.MAX_VALUE`, and corrupted negative persisted values. These changes are included in workflow #71 and its successful Moto unit-test run.

## Timer overflow hardening – workflow #70

Source commit: `61504b95a8ba94eb9859ba4c344a2ea677e816f2`.

- Persisted trip and lifetime elapsed-time counters use saturating addition rather than signed `Long` overflow.
- Regression tests cover snapshot and checkpoint saturation.
- Workflow [#70](https://github.com/andreasneu17/moto-headunit/actions/runs/51260982144) completed successfully, including APK assembly, Moto unit tests, package/launcher/signature verification, publication and API 23/API 36 startup smoke tests.

## GPS regression coverage

### PR #6

PR [#6](https://github.com/andreasneu17/moto-headunit/pull/6) was merged into `moto-development`.

- Merge commit: `2a935bcffc3249d01a695366a954716183f36c07`
- Workflow [#64](https://github.com/andreasneu17/moto-headunit/actions/runs/51197004912) passed.
- Tests cover out-of-range coordinates, non-monotonic fix timestamps and short distance across the antimeridian.
- API 23 and API 36 startup smoke tests passed.

### PR #7 validation

The test-only changes proposed in [PR #7](https://github.com/andreasneu17/moto-headunit/pull/7) were validated by workflow [#67](https://github.com/andreasneu17/moto-headunit/actions/runs/51258227952) on source commit `f100e41ffc3f35697a6b63c6042a6c88889fdb27`.

- Tests cover malformed longitude, NaN coordinates, NaN/infinite/negative accuracy and zero monotonic timestamp.
- APK assembly, Moto unit tests, package/launcher/signature verification and API 23/API 36 startup tests passed.
- The validated tests were applied directly to `moto-development` in commit `34b7532a52e61a1ca8253e18fb44b476f0954d4d`.
- PR #7 was closed without merging the diverged integration branch; its validated test changes are already present on `moto-development`.

## Physical-device validation still required

Successful CI and emulator tests do not prove behavior on a motorcycle display or Android head unit. Test on the actual device:

- GPS fix quality, speed stability and stale-fix handling while riding
- Bluetooth helmet/intercom presence and reconnection
- Audio focus, media controls and navigation prompts through the helmet/intercom
- Glove touch targets, vibration and sunlight readability
- Portrait/landscape layouts, thermal/performance behavior
- Long-running trip tracking, background execution and battery impact

This APK is a debug prototype, not a production or Play Store release.

## Branch policy

- `moto-development` is the canonical branch for the committed prototype APK and build metadata.
- `moto-integration` builds produce downloadable workflow artifacts but do not commit generated APK metadata.
- Upstream `main` remains untouched.
