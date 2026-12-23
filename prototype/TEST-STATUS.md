Last checked: 2026-12-23

## Latest published prototype

- Canonical publication branch: `moto-development`
- Source commit: `d2f171a9790459af20e94621b7dc8420d93f70af`
- Workflow run: [#63 – Moto prototype APK](https://github.com/andreasneu17/moto-headunit/actions/runs/51193601504)
- APK: [prototype/moto-headunit-prototype.apk](./moto-headunit-prototype.apk)
- Package: `com.andrerinas.headunitrevived.moto`
- Variant: `motoDebug` (debug certificate; not a release build)
- Size: 52,056,272 bytes
- Signing certificate SHA-256: `9f01437edc53e671207fdfc8e87270e87db2ece5ebd6b75d34f178c55f88e2f1`
- APK SHA-256: `d314611fb4d6c84b23eee295b155b5d9574f8b0ba7e2f00793181ce6665c7de3`
- Build info: [BUILD-INFO.md](BUILD-INFO.md)

## CI result for source commit d2f171a

Workflow run #63 completed successfully:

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
