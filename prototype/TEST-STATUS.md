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

## Media queue regression fix

PR [#4](https://github.com/andreasneu17/moto-headunit/pull/4) fixed switching from an active internet-radio queue to local music: local tracks are now installed as the player's media items before preparation and playback. The fix was merged into `moto-integration`, then synchronized to `moto-development` by PR [#5](https://github.com/andreasneu17/moto-headunit/pull/5). The source commit passed Moto unit tests and API 23/API 36 startup checks in runs #61 and #63.

## Physical-device validation still required

Successful CI and emulator tests do not replace testing on a physical motorcycle display or Android head unit. The following still require device validation:

- GPS fix quality, speed stability and stale-fix handling while riding
- Bluetooth helmet/intercom presence and reconnection behavior
- Audio focus, media controls and navigation prompts on the actual helmet/intercom
- Touch targets with gloves, vibration and sunlight readability
- Portrait/landscape layouts and thermal/performance behavior
- Long-running trip tracking, background execution and battery impact

The APK is a debug prototype, not a production or Play Store release. Do not treat emulator tests as proof of hardware behavior.

---

## Media playback service fix

The emulator test exposed a real Media3 startup crash: multiple manifest receivers handled the standard `MEDIA_BUTTON` action. Android's legacy media-session bridge requires a single broadcast receiver and a single service route.

- The standard media-button action was separated from the other OEM car-key actions in the general manifest.
- The Moto manifest removes the generic static media-button filter from the car-key receiver and removes the generic AapService media-button service route.
- `MotoMediaPlaybackService` is now the Moto media-button service target.
- The car-key receiver remains dynamically registered while the app is active, preserving the existing runtime hardware-key path.
- The general Android flavors retain their original media-button behavior.

The corrected Moto manifest passed the unit-test manifest merge, and the final API 23/API 36 smoke tests verified that both player Activities open without crashing.

## Build publication and branch policy

- `moto-development` is the canonical branch for the committed prototype APK and `BUILD-INFO.md`.
- Builds on `moto-integration` still produce downloadable workflow artifacts but do not commit generated APK metadata. This prevents generated-file-only commits from making the two development branches drift.
- After run #58, `moto-integration` was aligned to the exact same head as `moto-development`.
- Both Moto branches remain ahead of upstream `main` with no upstream-only commits. Upstream `main` remains unchanged.

## General Android variant

The separate general-variant PR validation previously passed for source commit `6653950bb42a9818cf5516c41e16841a1143d816`, including GitHub debug build, lint gate, GitHub unit tests, generated protobuf consistency, workflow security checks and legacy API compatibility checks. The temporary validation PR #1 is closed and was not merged.

## Earlier integration PR #2

The integration PR [#2](https://github.com/andreasneu17/moto-headunit/pull/2) was merged into `moto-development` after all required checks passed.

- Merge commit: `080ab54fd458d77cf556dbf95f49a3b5f0182b36`
- Moto CI: [run 50748424390](https://github.com/andreasneu17/moto-headunit/actions/runs/50748424390) – build, Moto unit tests, APK identity/signature checks, and emulator startup on API 23 and API 36 all passed.
- General CI: [run 50748424347](https://github.com/andreasneu17/moto-headunit/actions/runs/50748424347) – source checks, GitHub debug build, unit tests, lint, dex API check, and startup smoke tests on API 16, 19, 21 and 23 all passed.
- The merge did not modify upstream `main`.

## Remaining validation outside CI

Successful CI and emulator tests do not replace testing on a physical motorcycle display or Android head unit. The following still require device validation:

- GPS fix quality, speed stability and stale-fix handling while riding
- Bluetooth helmet/intercom presence and reconnection behavior
- Audio focus, media controls and navigation prompts on the actual helmet/intercom
- Touch targets with gloves, vibration and sunlight readability
- Portrait/landscape layouts and thermal/performance behavior
- Long-running trip tracking, background execution and battery impact

The APK is a debug prototype, not a production or Play Store release. Do not treat emulator tests as proof of hardware behavior.

## Integration branch verification – run #59

After synchronization, `moto-integration` completed its own workflow [#59](https://github.com/andreasneu17/moto-headunit/actions/runs/50757618729) successfully:

- Moto debug APK assembled and unit tests passed.
- APK package/signature verification passed.
- Android 6 / API 23 and Android 16 / API 36 dashboard startup smoke tests passed.
- Both the music-player and internet-radio dashboard button flows passed on both APIs.
- The publication step was correctly skipped on `moto-integration`; the canonical APK remains published from `moto-development`.

## General Android CI validation after manifest changes

The temporary draft PR [#3](https://github.com/andreasneu17/moto-headunit/pull/3) triggered general Android CI [run #6](https://github.com/andreasneu17/moto-headunit/actions/runs/50758089314) against the current `moto-development` base. All jobs passed:

- Generic GitHub debug APK build
- Generic GitHub unit tests
- Connection lifecycle host harness
- Lint gate
- Workflow/security/source checks and generated protobuf consistency
- Dex/API compatibility check
- Emulator startup smoke tests on API 16, 19, 21 and 23

PR #3 was closed without merging after validation. Its branch contains only a temporary documentation marker and is not part of either Moto development branch.


## GPS distance regression coverage – PR #6

PR [#6](https://github.com/andreasneu17/moto-headunit/pull/6) was merged into `moto-development` on 2026-12-23.

- Merge commit: `2a935bcffc3249d01a695366a954716183f36c07`
- Source test commit: `19de41b0723a9402617ecaaa68c869d5085ae0a5`
- Workflow run [#64](https://github.com/andreasneu17/moto-headunit/actions/runs/51197004912) completed successfully.
- Moto unit tests passed, including regression cases for out-of-range coordinates, non-monotonic fix timestamps and short distance across the antimeridian.
- API 23 and API 36 startup smoke tests passed.
- The PR changed test code only; no production app code changed.

Because this merge contains tests only, it does not change the already published APK. The canonical APK remains the run #63 build listed above until a later production-code change is built and published. The PR validation APK is available as a run #64 Actions artifact for a limited retention period, but it is not the canonical committed APK.

The current `moto-development` head is the PR #6 merge commit above. The integration branch retains its own test commit; branch heads are therefore not identical. Upstream `main` remains untouched.
