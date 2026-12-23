Last checked: 2026-12-23

## Latest published prototype

- Canonical publication branch: `moto-development`
- Source commit: `61504b95a8ba94eb9859ba4c344a2ea677e816f2`
- Workflow run: [#70 – Moto prototype APK](https://github.com/andreasneu17/moto-headunit/actions/runs/51260982144)
- APK: [prototype/moto-headunit-prototype.apk](./moto-headunit-prototype.apk)
- Package: `com.andrerinas.headunitrevived.moto`
- Variant: `motoDebug` (debug certificate; not a release build)
- Size: 52,056,280 bytes
- Signing certificate SHA-256: `9f01437edc53e671207fdfc8e87270e87db2ece5ebd6b75d34f178c55f88e2f1`
- APK SHA-256: `d1ef38253a4ceb3f3a8af7cccfa45e2e9aa09acb10456b83fdefe1aaa0eadd66`
- Build info: [BUILD-INFO.md](BUILD-INFO.md)

## CI result for source commit d2f171a

Workflow run #70 completed successfully:

1. Android toolchain and pinned SDK/NDK/CMake setup
2. Persistent Moto prototype debug signing key restored
3. Moto debug APK assembly
4. Moto unit tests
5. APK package, launcher and signing-certificate fingerprint verification
6. APK and test-report artifact upload
7. Publication of APK and build metadata to the canonical `moto-development` branch

Both emulator startup tests passed with the same APK:

- Android 6 / API 23: dashboard launched successfully.
- Android 16 / API 36: dashboard launched successfully.

The run also uploaded diagnostics for both emulator versions. These checks do not replace physical-device testing.

## GPS distance regression coverage – PR #6

PR [#6](https://github.com/andreasneu17/moto-headunit/pull/6) was merged into `moto-development` on 2026-12-23.

- Merge commit: `2a935bcffc3249d01a695366a954716183f36c07`
- Source test commit: `19de41b0723a9402617ecaaa68c869d5085ae0a5`
- Workflow run [#64](https://github.com/andreasneu17/moto-headunit/actions/runs/51197004912) completed successfully.
- Moto unit tests passed, including regression cases for out-of-range coordinates, non-monotonic fix timestamps and short distance across the antimeridian.
- API 23 and API 36 startup smoke tests passed.
- The PR changed test code only; no production app code changed.

## GPS malformed-fix regression coverage – PR #7 validation

The test-only changes proposed in [PR #7](https://github.com/andreasneu17/moto-headunit/pull/7) were validated by workflow [#67](https://github.com/andreasneu17/moto-headunit/actions/runs/51258227952) on source commit `f100e41ffc3f35697a6b63c6042a6c88889fdb27`.

- Moto debug APK assembly succeeded.
- All Moto unit tests passed, including malformed longitude, NaN coordinate, NaN/infinite/negative accuracy and zero monotonic timestamp cases.
- APK package, launcher and signature verification passed.
- Android 6 / API 23 and Android 16 / API 36 startup smoke tests passed.
- Installable debug APK artifact: [moto-headunit-prototype-f100e41ffc3f35697a6b63c6042a6c88889fdb27](https://github.com/andreasneu17/moto-headunit/actions/runs/51258227952).
- The artifact is retained until 2027-01-22. It is an Actions artifact from `moto-integration`, not the canonical committed APK.
- The validated test cases were then applied directly to `moto-development` in commit `34b7532a52e61a1ca8253e18fb44b476f0954d4d` (test-only).
- Since no production app code changed, the canonical APK remains the run #63 build listed above. A new APK publication will occur with the next qualifying `moto-development` build.
- PR #7 remains open but its branch is not mergeable because `moto-integration` and `moto-development` diverged. Do not merge the whole integration branch just to transfer these test changes.

## Physical-device validation still required

Successful CI and emulator tests do not replace testing on a physical motorcycle display or Android head unit. The following still require device validation:

- GPS fix quality, speed stability and stale-fix handling while riding
- Bluetooth helmet/intercom presence and reconnection behavior
- Audio focus, media controls and navigation prompts on the actual helmet/intercom
- Touch targets with gloves, vibration and sunlight readability
- Portrait/landscape layouts and thermal/performance behavior
- Long-running trip tracking, background execution and battery impact

The APK is a debug prototype, not a production or Play Store release. Do not treat emulator tests as proof of hardware behavior.

## Build publication and branch policy

- `moto-development` is the canonical branch for the committed prototype APK and `BUILD-INFO.md`.
- Builds on `moto-integration` still produce downloadable workflow artifacts but do not commit generated APK metadata. This prevents generated-file-only commits from making the two development branches drift.
- Upstream `main` remains untouched.


## Timer overflow hardening – workflow #70

Source commit: `61504b95a8ba94eb9859ba4c344a2ea677e816f2`.

- Persisted trip and lifetime elapsed-time counters now use saturating addition rather than allowing signed `Long` overflow to wrap.
- Added regression tests for snapshot and checkpoint saturation.
- Workflow [#70](https://github.com/andreasneu17/moto-headunit/actions/runs/51260982144) completed successfully: APK assembly, Moto unit tests, package/launcher/signature verification, APK publication, and API 23/API 36 startup smoke tests all passed.
- The canonical APK and build metadata were published to this branch by the workflow.

## GPS distance counter overflow hardening

The current change adds saturating millimetre arithmetic for both the current-trip and lifetime distance counters, including tests for ordinary addition, overflow saturation and corrupted negative values. Validation is pending the next CI run.
