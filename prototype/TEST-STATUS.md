Last checked: 2026-12-23

## Latest published prototype

- Canonical branch: `moto-development`
- Source commit: `ed0e89f987a260d4dcfffc239233c82bb5d993ce`
- Workflow: [#77 – Moto prototype APK](https://github.com/andreasneu17/moto-headunit/actions/runs/51323314372)
- APK: [prototype/moto-headunit-prototype.apk](./moto-headunit-prototype.apk)
- Package: `com.andrerinas.headunitrevived.moto`
- Variant: `motoDebug` (debug certificate; not a release build)
- Size: 52,056,279 bytes
- Signing certificate SHA-256: `9f01437edc53e671207fdfc8e87270e87db2ece5ebd6b75d34f178c55f88e2f1`
- APK SHA-256: `3f377888ddea5397e090f0d5c72c60b0836ea1489ae234689d555864eec38086`
- Build info: [BUILD-INFO.md](BUILD-INFO.md)

## Workflow #77 validation

Source commit: `ed0e89f987a260d4dcfffc239233c82bb5d993ce`.

- Moto debug APK assembly and all Moto unit tests passed.
- APK package, launcher and persistent debug signing certificate verification passed.
- APK artifact upload and publication to `moto-development` succeeded.
- Android API 23 and API 36 emulator startup smoke tests both passed.
- Includes the preferred-headset Bluetooth event filtering, Radio Browser click-count readiness check, and null-safe headset broadcast parsing.
- Physical-device testing remains outstanding.

## Development changes included in published build #77

The Bluetooth and radio fixes below are included in APK #77.

- `04f603c564c397efed877e9bce35322282952094`: Bluetooth ACL connect/disconnect events now clear an in-flight reconnect only when the event belongs to the selected preferred headset. Events from unrelated paired devices no longer interfere with the selected headset's connection state.
- `72b2a093e5aaaa98f28b1b2ded7988c2896c78e7`: Radio Browser click accounting now waits until the selected station's own Media3 media ID is current and READY, rather than potentially counting a stale READY state from the previous shared-session item.
- `ed0e89f987a260d4dcfffc239233c82bb5d993ce`: The headset broadcast helper safely handles a missing device intent extra.


## Development changes after published build #77

These source/documentation changes are newer than APK #77 and are not included in that binary:
- `3015dbd77e57e787cb7c58e817e5ad8905bbf558` and `506289e579d1362a3c208a90a26931ca7f3c458d`: Radio Browser station parsing now validates absolute HTTP(S) URLs with a syntactically valid host. Scheme matching is case-insensitive, while unsupported schemes, hostless URLs and malformed whitespace-containing URLs are rejected.
- `484b1b28411060d4e10a31d1ead7413d94bb9625`, `99c336293aa75cf13e45962c8d2472a3011a47b1` and `f882172cd969be4fd098be8f17209c86a770d13c`: Added regression cases for accepted HTTP(S) URL variants, malformed/unsupported values and actual station JSON parsing (including the resolved-URL preference). These tests have **not** been run yet; the change is not included in APK #77.


- `9f84d929bc67171238a1e154d0e8f669f7b37ee8` and `abf02ef92dc33872d16afe1ebc7e588e4cf232a4`: Radio Browser stream URL validation now rejects embedded user-info credentials, port zero, out-of-range ports and an explicitly empty port. This prevents malformed or credential-bearing station authorities from being handed to Media3.
- `6ede468d7fcddea4308f9d815df66c9a5026edca`: Added regression inputs for credentialed URLs and invalid/empty ports. These changes have **not** been run through unit tests or CI and are not included in APK #77.



- `0425ec9170722254c230226d7cb8436d24234b67`: Updated the Moto-only Media3 ExoPlayer, HLS and Session dependencies together from 1.11.1 to 1.11.2. The upstream 1.11.2 release fixes an offloaded-audio playback-position issue across consecutive tracks. Dependency resolution and app compilation have not been run; not included in APK #77.

- `03fa8b7c4acbb74c7aca9578651e844418329e7e`: The Moto Media3 player explicitly selects `C.WAKE_MODE_LOCAL`, so ExoPlayer manages a partial CPU wake lock while playback is ready/buffering with play requested. Media3 1.9+ already uses this as its default; this commit pins the policy visibly rather than claiming to fix a confirmed missing wake lock. It relies on the existing `WAKE_LOCK` permission and foreground `MediaSessionService`. Not built or device-verified; not included in APK #77.


- `bca007ad84e897bfa9534013c6e1614b5f9a1bb9`: Routine pushes no longer launch the full APK/unit/emulator workflow. Start `Build Moto prototype APK` manually on `moto-development` when a new installable APK or release validation is needed; manual runs still publish the canonical APK and build metadata.
- `e34166ffb2bc6d45d3bfeb4792ff8c3f84f609e6`: Music-library directory traversal now sorts each directory before applying the 2,000-track cap. Storage providers may return files in arbitrary order; repeated scans now select a stable subset instead of potentially omitting different tracks each time.
- `27a91aaac159120dca5c01f91acb9887faa85d53`: Music scan ordering now uses exact filename and document-URI tie-breakers as well as case-folded names, so providers returning names that differ only by case cannot change the capped track subset or list order.
- `a1fe0f226fbcdd1cada3f791f4a5d249ecbf1587`: The Media3 HTTP data source now explicitly sets cross-protocol redirects to `false`.
- `4464b226621f0a24ad752d613e6a63bb3b31b206`: Radio Browser API requests no longer follow HTTP redirects automatically. A redirected mirror response is treated as a failed mirror and the client falls back to another HTTPS mirror, preventing an HTTPS directory request from silently downgrading to cleartext. Media3 already uses this secure default, so this pins the intended policy in our own service configuration rather than fixing a confirmed exploitable downgrade. HTTP-only stations still require the existing explicit rider confirmation. This source change is not included in APK #77.

- `c566a727987669c9c273339bea67e2f95377567d` and `6895f889b9b7df3fc10dcb748f8f0f827b42b414`: The trip-tracking service now immediately invalidates its cached live speed when a GPS fix is rejected as stale or malformed. Previously, the last accepted speed could remain visible in the persisted snapshot until its normal 10-second expiry even after an explicitly unusable fix arrived. This source change has not been built or tested and is not included in APK #77.

- `3de028517a93c645c7413568ca1e4e024cfbcad3` and `1d8d19fc19eb94eeecf9b1e1e47666b7221115bf`: GPS fix acceptance now validates finite latitude/longitude and legal coordinate ranges before either speed or distance is updated. Previously, distance filtering rejected malformed coordinates, but the service could still publish a speed from that same malformed fix. Regression inputs were added in `4d0e13bfcf34e479c5f0b6a3092b7fe018221d7e`. Not built or tested; not included in APK #77.
- `731aeae2a20a1c2312f2356b4e8b5799f79dfee4`: The visible dashboard now passes the actual latitude and longitude into the same GPS-fix policy. This closes a missed call-site: the tracking service already supplied coordinates, but the foreground dashboard had relied on compatibility defaults and therefore had not enforced coordinate validation before rendering speed. Not built or tested; not included in APK #77.
- `75d0fc464a4afc65182bd1ae922dbfb509c26d4e` and `c7d64c8d5e1d0ce96788289e570e936f0e3bb68c`: Removed the policy's default coordinate arguments, making latitude and longitude mandatory at every call site so future callers cannot silently bypass coordinate validation. Added focused malformed-coordinate regression cases for NaN/out-of-range latitude and infinite/out-of-range longitude. Not run; not included in APK #77.

## Workflow #74 validation

Source commit: `def630c39a56e23c020474e69ee5c778f0bdee65`.

- Moto debug APK assembly and all Moto unit tests passed.
- APK package, launcher and persisted signing-certificate verification passed.
- APK artifact upload and publication to `moto-development` succeeded.
- Android API 23 and API 36 emulator startup smoke tests both passed.
- Extended emulator smoke coverage now opens the music player and Internet Radio, navigates back from each, and verifies that the Moto dashboard is again the resumed activity.
- CI and emulator tests do not replace physical-device testing.

## Workflow #73 validation

Source commit: `398bb6a49f16d7927f7a7364145af24fd1f33d17`.

- Moto debug APK assembly succeeded.
- All Moto unit tests passed.
- APK package, launcher and persisted signing-certificate verification passed.
- APK artifact upload and publication to `moto-development` succeeded.
- Android API 23 and API 36 emulator startup smoke tests both completed successfully using the same APK.
- Removed the obsolete `queuedStations` map and its write from `MotoRadioActivity.kt`; explicit station selection remains the only source for pending user-click accounting.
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

## Local music library playlist filtering

- `bf5c1b85f904e4df8e939af7cc1b92d31989f7b3`: Local audio discovery now excludes M3U/M3U8, PLS, XSPF and CUE playlist extensions before MIME fallback, and rejects common playlist MIME types. This prevents providers that label playlists as `audio/*` from presenting them as playable tracks.
- `238337db02ed199049c42c9b24d6c96bad6d89f8`: Added regression cases for playlist extensions/MIME types and ordinary audio extension/MIME fallback. Tests have not been run; these changes are not included in APK #77.


## Trip boot-marker overflow hardening (after APK #77)

- `31d9c403df334e91fb36fc8a8e8a6fc7b947a3d9`: The trip store's fallback boot-epoch comparison now uses checked subtraction. Missing/non-positive markers and arithmetic overflow are rejected instead of allowing `abs(Long.MIN_VALUE)` to remain negative and accidentally match the current boot.
- `88651cadfe7af176847df58d1483ce6a6984f457`: Added focused tests for matching epochs inside the tolerance, exact/outside tolerance boundaries, invalid markers and subtraction overflow in both directions.
- Tests have not been run and no APK has been rebuilt; this change is not included in APK #77.


## Bluetooth presence boot-marker fallback (after APK #77)

- `5da3166a0b8e5734fa937fbe606dc80807a3a0a9`: BLE presence validation now requires a matching system boot count when both counts are available; otherwise it compares the event's saved boot epoch with the current boot epoch using checked subtraction and a two-minute tolerance. Missing or overflowing fallback markers fail closed.
- `6b6ff7161dcc25d18065ddd488f6a7ea61ec7ee7` and `882e3bcb5c2b4b5639a2d4d0340ba8edbef61803`: The companion presence service now persists the boot epoch for appeared, disappeared and association-removed events.
- `86663e9a6b0b8f1d5d1951670ddec5c31e60b101`: The dashboard supplies both stored and current boot epochs when it evaluates the cached BLE state.
- `37779c1bae66b88b24b6d3fe51b5f036d092f457` and `eb387e4b7f354a82fd1d756dcaee2359d6009963`: Added tests for unavailable system boot counts, previous-boot rejection, missing markers and subtraction overflow.
- Tests have not been run and no APK has been rebuilt; these changes are not included in APK #77.


## GPS future-timestamp overflow guard (after APK #77)

- `7b3b8c37b6dbf652c6dec24a9a3b29266676404b`: GPS fix validation now uses checked subtraction when a fix timestamp is ahead of the current monotonic clock. An extreme future timestamp that would overflow signed `Long` arithmetic is rejected rather than being misclassified as a small clock skew.
- `a9ba8c82bd65b7fffae46e82c3561b5596421220`: Added a regression test using `Long.MAX_VALUE` against a minimal positive current timestamp.
- Tests have not been run and no APK has been rebuilt; this change is not included in APK #77.


## Android API 23 compatibility correction (after APK #77)

- Removed three calls to `java.lang.Math.subtractExact`, which is only available from Android API 24, while the Moto flavor supports API 23. The affected timestamp and boot-epoch inputs are validated as strictly positive before subtraction, so their signed `Long` differences cannot overflow.
- Updated regression-test names to describe the actual extreme-value/tolerance checks rather than claiming an arithmetic overflow that cannot occur for positive operands.
- Source commits: e01a86c3baf9d4da622f5863e13b5b6ab1338e46, 26543ad750ba8eea19fdb19b2c1440df07056e18, e3ac36a077f0208a0a43d213ae77b8fa25b7abec, ed074353db03cedfce732850e6cf064cdc5fd99d, 41e448a177c2c155bd67fce3a5aeda66b57d58c0, 8c009b12d04e38632bfc2b71afe6d12bdbef5546.
- Tests have not been run and no APK has been rebuilt; this correction is not included in APK #77.


## Trip timer corrupted monotonic timestamp guard (after APK #77)

- `5e3a3046a31756718b940990956675a387d3643d`: Reject negative monotonic start/current timestamps before calculating elapsed intervals. This prevents corrupted persisted `Long.MIN_VALUE` start markers from wrapping a subtraction and silently dropping elapsed time.
- `2b7ccb95e33ccdbc641c8a308cf7b7d9eb7ed61c`: Added snapshot and checkpoint regression coverage for a `Long.MIN_VALUE` start marker.
- Tests have not been run and no APK has been rebuilt; this change is not included in APK #77.


## Trip timer checkpoint recovery (after APK #77)

- `712aea5086acf9af9c9fa6d1282a3e1079ac6de8`: A running trip with a corrupted negative monotonic start timestamp is re-anchored at the current checkpoint without inventing elapsed time.
- `4910f17378be22f2ec42be6a3e4254ee09826c53`: Added regression coverage for recovery from `Long.MIN_VALUE`.
- Tests have not been run and no APK has been rebuilt; this change is not included in APK #77.


- `a58f1bb2f4c89f1b9916d64536cce5a343510c52`: If fine-location permission is revoked between the dashboard check and `ACTION_START`, the trip service now pauses the persisted timer and clears pending location/checkpoint work before stopping. Previously this branch could stop the service while leaving the stored trip marked as running, which could block foreground GPS updates on the next dashboard visit. This is a narrow service lifecycle change; no automated service-level regression test was added, no tests/build were run, and it is not included in APK #77.

- `db2a3b8a7725138d6a914d800fd68391b6a8a611`: Closed the second permission-revocation window inside `startTracking()` itself. The service rechecks permission after `ACTION_START`; if it disappears between those checks, the stored timer is now paused and pending tracking work is cleared before shutdown. This complements `a58f1bb2f4c89f1b9916d64536cce5a343510c52`. No tests/build run; neither change is included in APK #77.

- `a424d3d7a44d01b76fb2c093dc6dd049e12c1f75`: If Android rejects GPS location-listener registration with `IllegalArgumentException`, the trip service now pauses the persisted timer, clears pending checkpoints and stops instead of leaving elapsed time running without location updates. Checkpoint scheduling now additionally requires an active listener and a running trip. No tests/build run; not included in APK #77.

- `ee08f0f6092ab4c4f44e8aa83fbfd313c7a67f88`: When the dashboard resumes without GPS permission, it now pauses persisted trip time, asks the service to stop, and refreshes the UI before requesting permission. A later permission grant does not silently resume the trip. No tests/build run; not included in APK #77.

- `167dd9b409b0169e478ae135c01d194f9323db49`: GPS tracking now handles a permission/foreground-service race during `startForeground()` (including Android's foreground-start rejection) by pausing persisted trip time and cleaning up listeners/checkpoints. The location-registration `SecurityException` path uses the same cleanup, preventing a previously queued checkpoint from retrying a failed registration. No tests/build run; not included in APK #77.

- `4a1ef758cf1020c8afefb32e0650783506e92605`, `1a6a77c063baf2b14d55a0b12ef7b51ef04b9966`, `08806cec589785e768dfa9e40939db03a1ac4d99`, `5716ef6280f6ab616c28a3e6d5f9bd9882496d63`: timer checkpoints now re-anchor a corrupted future monotonic start (and retain the negative-marker recovery) without inventing elapsed time. `MotoTripStore.checkpoint` no longer exits before the recovery policy runs. Corrected an existing contradictory regression assertion that expected a negative marker to remain unchanged even though the adjacent recovery test expected it to re-anchor. Added explicit future-start coverage. Tests not run; no new APK; not included in APK #77.

- `2552ef180930fd18192b4087c3fc0adc977ffa6f`: Dashboard now persists `ACTION_PAUSE` before attempting to contact the tracking service, so a failed `startService()` cannot leave a phantom running trip. Failed `ACTION_RESTORE` starts also pause persisted time and refresh the dashboard. No tests/build run; not included in APK #77.

- `0297dad324fdb3b942e49ce19fb48a2598dd3367`: Dashboard GPS listener registration now queries provider state before registering and treats a failed provider-state query as disabled. This avoids leaving `gpsListenerRegistered=true` when a permission race makes the post-registration query fail, which could block a later retry. No tests/build run; not included in APK #77.

- `daef7afa0e00f34b45303a6b0f3c671584991f15`: Failed Companion Device presence-observer shutdown now clears the local observing marker and cached BLE state (also when the manager is unavailable). Re-enabling reconnect can therefore retry registration instead of trusting a stale local flag. No tests/build run; not included in APK #77.

- `c064be4e8135738934964a8d4c6fe1705c3e314f`: Presence-observer startup now clears stale local observation/BLE state when the companion feature or manager is unavailable; generic startup failures use the same cleanup helper. This complements the earlier stop-failure recovery. No tests/build run; not included in APK #77.

- `29c2905189be517cc4db31bfdafeea9e33fcd8cc`: Presence-observer shutdown now also clears local markers if the platform feature/API is unavailable or neither an observed nor preferred address remains. This closes the remaining early-return paths that could preserve stale observation state. No tests/build run; not included in APK #77.

- `6cbb7bea429bd7c8966dbb2f5112cb8d330281f6`: `AudioModeWatcher.Session.stop()` now retains its listener handle until `AudioManager.removeOnModeChangedListener()` succeeds and retries transient cleanup failures up to three times at one-second intervals. Previously it cleared the handle before the Binder removal call, so an exception could strand a registered listener with no retry path. No tests/build run; not included in APK #77.

- `71507d5941c72470b1f52cb2f5f87f1ea4074114`, `61bc3ca0509b7df8c3b3b1b499cb5345fd51af04` and `cb55a03600e9757f4e8e29958e67213b6d35502c`: Audio-mode watcher stop retries are now cancellable on resume, and `AapProjectionActivity` retains/reuses the same opaque watcher session across pause/resume. This prevents a queued retry from unregistering the listener after the projection screen has resumed. No tests/build run; not included in APK #77.

- `89d93be1fd5d99c2691a8978bdf148eb91734edc`, `21cbabc12a1808e9debd6cf895f15bb0a5954206` and `45721e1a1a1b08b314f306fdd4e83130d4a33809`: Audio-mode listener callback retention is now bounded. The watcher keeps a strong callback while active, refreshes it on resume, and drops it if all three listener-removal attempts fail. This avoids an Activity leak without allowing the callback to be garbage-collected during normal observation. No tests/build run; not included in APK #77.

- `0659394e0983c7bede038579fe0a6052077c6664`: `AapProjectionActivity.onResume()` now idempotently re-arms the audio-mode watcher. The listener intentionally remains active while covered so a phone call can raise the projection; if initial listener registration failed, returning to the foreground now retries it without creating a duplicate session. No tests/build run; not included in APK #77.

- `a4a24663c292eb1ca67cdaf110ccb02336f2116d`, `8a704f385198179741580f583ee536a9e7219756`, `102922952c663201b36eb53983805e0f1e367a5e`: The Moto `CompanionDeviceService` is now disabled by default and enabled only through `values-v36`, because its superclass is API 31 and its `DevicePresenceEvent` callback is API 36. This prevents Android 23–35 from instantiating the newer service component. XML/resource merge and device verification have not been run; not included in APK #77.

- `90ae95f774edf7bfb50f414fd6100781a2c712ad`, `305810d4b01fda515c71066226719bc443e5aa0a`, `1ad4d824b65786aa7e9e036d3da58daa36fbeb75`: API-36 `ObservingDevicePresenceRequest` and start/stop calls are isolated in `MotoCompanionPresenceApi36` (`@RequiresApi(36)`), removing those newer class references from `MotoHeadsetActivity`, which still runs from API 23. The activity now uses the API-26 `onDeviceFound` callback, documented as functionally equivalent to API-33 `onAssociationPending`; association success continues through the existing Activity Result callback, so the API-33 `AssociationInfo` callback is unnecessary. Not built or tested; not included in APK #77.

- `63a09095e289da6f69c77c0731e065838357c369`: Legacy `BLUETOOTH` and `BLUETOOTH_ADMIN` permissions are now capped at API 30. Android 12+ uses the separate `BLUETOOTH_CONNECT` / `BLUETOOTH_SCAN` / `BLUETOOTH_ADVERTISE` declarations and runtime permission flow. Manifest merge/lint/device checks not run; not included in APK #77.

- `49a69d3c0c921a05c44882a49928c6453d865c50`, `9bf65c855f480614635c67ddce43c2fbf6d4d1ac`, `7f4b598d0e01c493dd931a6aa74a9e2488249bcd`: Fixed Android 15+ boot auto-start compatibility in `AapService`. Its initial foreground-service mask now claims `connectedDevice` only; `mediaPlayback` is added only while Android Auto audio is actually playing and removed when playback stops. The active playback type is preserved while microphone capture is promoted/demoted. Regression tests updated for the type policy. Tests/build/emulator validation not run; not included in APK #77.

- `1d069852b17dc5d4e20d861716de7c6f30f154ba`, `174b95c0b9ba2c65fc5ed4c8fef9fa80087d7fe2`, `11412ea20c3c01e4a8327b39db0e59dd6a0e19cc`: Moto dashboard now requests Android 13+ `POST_NOTIFICATIONS` only when the rider explicitly starts a trip. Denial does not block GPS recording; the active location foreground service continues, with a dashboard status hint. The prompt is not repeated after denial; manually granting the permission later restores normal notification visibility. Not built/tested; not included in APK #77.

- `becc4c0a3af8e67995ff8b147169ce2663c0f2f0`: Added Moto timer regression coverage for future/corrupted monotonic start markers during pause and reset, plus a negative current monotonic timestamp during checkpoint. These are test-only additions; tests not run and no APK produced.

- `93676ba0e0c91e3ecfb93601fccd3edb6308be3c`: Added GPS distance-policy boundary tests at exactly 20 seconds / just beyond 20 seconds and exactly 100 m/s / just beyond 100 m/s. Test-only; not executed and not included in APK #77.

- `e2481b27864abc97e6f2eeb0814c88160ffab25c` and `c16b06b10e382d455093933e7a9bfa0beb941650`: Cached GPS speed is now scoped to the current device boot using boot count with boot-epoch fallback. A speed value persisted by the previous boot can no longer appear briefly as fresh after restart; pre-upgrade cached speed without a boot marker is conservatively hidden until a new GPS fix. Added boot-marker policy tests. Tests/build not run; not included in APK #77.

## CI-Fehleranalyse und Branch-Abgrenzung (23.12.2026)

- Der geprüfte Head von `moto-development` ist `5aaa83550933e7a35cfa67ed1729bd4a46619ed9`. Für diesen Commit wurden über die Push-Workflow-Abfrage keine Actions-Läufe gefunden. Die zuletzt dokumentierte APK bleibt daher Build #77; die neueren GPS-/Timer-Änderungen sind nicht Bestandteil dieser APK.
- Workflow [#84](https://github.com/andreasneu17/moto-headunit/actions/runs/51427174237) gehört zu einem anderen Commit (`80d3b16509b5151c83e9dc7a8677a51912d3f658`) und wird nicht als Validierung von `moto-development` gewertet.
- In dessen Job-Logs endeten 7.275 Tests mit 34 fehlgeschlagenen Testklassen. Die gemeldeten Fehler verweisen auf `MavenArtifactFetcher.java:129`; der Workflow meldet ausdrücklich, dass das APK-Artefakt trotz fehlgeschlagener Unit-Tests veröffentlicht wurde.
- Die Logs belegen einen Fehler im Maven-Artefakt-Fetcher-Pfad, aber nicht abschließend, ob ausschließlich ein externer Repository-/Netzwerkfehler oder zusätzlich ein Projektproblem vorliegt. Deshalb keine pauschale Entwarnung und keine Übernahme dieser Ergebnisse als Moto-Regression.
- Nächster Schritt: den manuellen Workflow **Build Moto prototype APK** gezielt auf `moto-development` starten, sobald GitHub Actions verfügbar ist; danach zuerst den konkreten Fehler bei `MavenArtifactFetcher.java:129` samt vollständigem Stacktrace/Fetch-URL untersuchen. Erst bei grünen Moto-Unit-Tests und APK-Prüfungen die neue APK-Metadatei aktualisieren.
- `moto-integration` bleibt AI-Studio-Synchronisationsbranch; `moto-development` bleibt Produkt-/APK-Branch; `main` bleibt unangetastet.

## Aktueller Validierungsstand nach Dokumentations-Commit (23.12.2026)

- Der geprüfte Quellstand unmittelbar vor diesem Dokumentations-Commit war `51389dc99cc857cfe24ba354b5482a6be3c27b86`; dieser Eintrag wurde anschließend mit einem separaten Doku-Commit ergänzt.
- Die Actions-Läufe für `moto-development` wurden erneut direkt über die GitHub-API geprüft. Der letzte erfolgreiche Lauf bleibt Build #77 auf Quell-Commit `ed0e89f987a260d4dcfffc239233c82bb5d993ce`: [Workflow #77](https://github.com/andreasneu17/moto-headunit/actions/runs/51323314372).
- Für den aktuellen Branch-Head ist kein Actions-Lauf vorhanden. Das ist mit der derzeitigen Workflow-Konfiguration vereinbar: `.github/workflows/build-moto-prototype.yml` startet regulär bei Pull Requests nach `moto-development` oder manuell über `workflow_dispatch`; gewöhnliche Pushes starten bewusst keinen kostenpflichtigen Build.
- Die in dieser Arbeitsumgebung verfügbaren GitHub-Aktionen können Workflows lesen und vorhandene Jobs erneut ausführen, aber keinen neuen `workflow_dispatch` auslösen. Daher wurde kein Build vorgetäuscht und kein älteres APK als aktuell ausgegeben.
- Nächster notwendiger Validierungsschritt: In GitHub unter **Actions → Build Moto prototype APK → Run workflow** den Branch `moto-development` auswählen und starten. Anschließend Build-, Unit-Test- und API-23/API-36-Emulator-Ergebnisse prüfen. Erst nach erfolgreichem Lauf darf `prototype/BUILD-INFO.md` auf den neuen Quell-Commit zeigen.
- Bis dahin bleibt APK #77 die letzte nachgewiesen installierbare Version; alle danach hinzugekommenen Änderungen sind Entwicklungsstand und noch nicht als Gesamtpaket validiert.

## Ergänzende GPS-Dashboard-Grenztests (23.12.2026)

- Commit `4e0ba8acafbe0d2f1d9410bad8a0e5f752a52eaf` ergänzt Tests für die Genauigkeitsgrenze des Live-GPS-Tachos.
- Neu abgedeckt: Genauigkeit exakt 35 m wird akzeptiert; 35,01 m wird verworfen; negative, `NaN`- und unendliche Genauigkeitswerte werden verworfen.
- Geänderte Testdatei: `app/src/testMoto/java/com/andrerinas/openheadunit/moto/dashboard/MotoDashboardSpeedPolicyTest.kt`.
- Diese Änderung ergänzt ausschließlich Unit-Tests; Produktionscode und APK bleiben unverändert.
- Ausführungsergebnis: Die Tests wurden in dieser Arbeitsumgebung nicht ausgeführt. Es wird daher kein grüner Testlauf behauptet. Der nächste Gesamt-Workflow muss diese Tests zusammen mit allen Moto-Tests ausführen.

## Bluetooth-Presence-Grenztest: Boot-Epoch-Toleranz (23.12.2026)

- Commit `d938ad0932585477817a8095d396fd2ca0440331`: [Änderung ansehen](https://github.com/andreasneu17/moto-headunit/commit/d938ad0932585477817a8095d396fd2ca0440331).
- Ergänzt wurde ein Test in `app/src/testMoto/java/com/andrerinas/openheadunit/moto/bluetooth/MotoHeadsetPresencePolicyTest.kt`.
- Abgedeckt sind beide Vorzeichen der Fallback-Boot-Epoch-Abweichung: 119.999 ms innerhalb der Toleranz werden akzeptiert; exakt 120.000 ms werden auf beiden Seiten verworfen. Damit ist die im Policy-Code bewusst strikt formulierte Grenze explizit abgesichert.
- Produktionscode, Manifest und APK wurden nicht verändert.
- Ausführung: Der Test wurde hier nicht ausgeführt. Es liegt kein neuer Unit-Test- oder APK-Build-Nachweis vor; die Änderung ist daher weiterhin unvalidierter Testcode und nicht Bestandteil der zuletzt nachgewiesenen APK #77.

## Musikplayer: Titelauswahl während MediaSession-Verbindungsaufbau (23.12.2026)

- Produktionsänderung: Commit `d721a0b4375d47cce9e19a1bff616a25d65541a5` ([Commit ansehen](https://github.com/andreasneu17/moto-headunit/commit/d721a0b4375d47cce9e19a1bff616a25d65541a5)).
- Datei: `app/src/moto/java/com/andrerinas/openheadunit/moto/media/MotoMediaPlayerActivity.kt`.
- Fehlerbild: Ein Titel-Tap vor Abschluss des asynchronen MediaController-Verbindungsaufbaus wurde verworfen. Der Controller verband sich anschließend, ohne den angeforderten Titel zu starten.
- Korrektur: Der angeforderte Track-Index wird während des Verbindungsaufbaus zwischengespeichert, beim erfolgreichen Controller-Aufbau konsumiert und vor einer Wiederherstellung der vorherigen gemeinsamen Musik-/Radio-Warteschlange abgespielt. Ungültige Indizes werden verworfen.
- Verifikation: GitHub-Commit-Diff geprüft. Kein Android-Build und keine Unit-/Instrumentierungstests ausgeführt; das Verhalten ist deshalb noch nicht zur Laufzeit bestätigt. APK-Metadaten wurden nicht verändert.
- Offen: Auf Gerät/Emulator prüfen, dass ein schneller Titel-Tap direkt nach Öffnen des Players den richtigen lokalen Titel startet und die bestehende Radio-Warteschlange ersetzt.


## Musikplayer: explizite Titelauswahl erledigt ausstehende Queue-Aktualisierung (23.12.2026)

- Produktionsänderung: Commit `5a4e549be63c1159b06ed98416305d626143e3cf` ([Commit ansehen](https://github.com/andreasneu17/moto-headunit/commit/5a4e549be63c1159b06ed98416305d626143e3cf)).
- Datei: `app/src/moto/java/com/andrerinas/openheadunit/moto/media/MotoMediaPlayerActivity.kt`.
- Fehlerbild: Wenn nach einem Ordnerwechsel bereits Titel angezeigt wurden, der MediaController aber noch verband, konnte ein währenddessen gewählter Titel zwar starten, jedoch blieb `replaceQueueOnConnect` gesetzt. Bei einer späteren Controller-Neuverbindung konnte die Queue dadurch erneut geladen und die laufende Auswahl zurückgesetzt werden.
- Korrektur: Eine gültige zwischengespeicherte Titelauswahl konsumiert jetzt sowohl `replaceQueueOnConnect` als auch `clearEmptyQueueOnConnect`, bevor der gewählte Titel gestartet wird. Die explizite Auswahl gilt damit als maßgebliche Queue-Aktion.
- Verifikation: GitHub-Dateiänderung wurde über die Contents-API geschrieben. Kein Android-Build und keine Unit-/Instrumentierungstests ausgeführt; Laufzeitverhalten nicht bestätigt. APK-Metadaten bleiben unverändert.
- Offen: Auf Gerät/Emulator den Ablauf Ordner wechseln → sofort Titel wählen → Player verlassen und erneut öffnen prüfen; die Auswahl darf nicht unerwartet auf den ersten Titel springen.


## MediaSession-Audit: Bluetooth, Bildschirm-aus und Audio-Focus (23.12.2026)

- Geprüfte Produktionsdateien:
  - `app/src/moto/java/com/andrerinas/openheadunit/moto/media/MotoMediaPlaybackService.kt`
  - `app/src/moto/AndroidManifest.xml`
  - `app/src/moto/java/com/andrerinas/openheadunit/moto/media/MotoMediaPlayerActivity.kt`
  - `app/src/moto/java/com/andrerinas/openheadunit/moto/radio/MotoRadioActivity.kt`
- Befund Bildschirm-aus/Bluetooth: Der Moto-MediaSessionService ist als `mediaPlayback`-Foreground-Service deklariert und veröffentlicht eine Media3-MediaSession. Der Service hat den Media-Button-Intent-Filter. Damit ist der vorgesehene Android-Media-Button-/AVRCP-Steuerpfad vorhanden; die UI-Aktivitäten müssen für die Steuerung nicht im Vordergrund bleiben.
- Befund Audio-Focus: ExoPlayer erhält Media-AudioAttributes mit `handleAudioFocus=true`. Die Fokusverwaltung wird somit Media3/ExoPlayer überlassen. `setHandleAudioBecomingNoisy(true)` pausiert bei einem Wechsel zu nicht mehr privater Audioausgabe (z. B. abgezogenem Kabel-Kopfhörer). Es gibt im Moto-Service keine eigene Reconnect-Automatik, die einen manuell pausierten Titel explizit wieder startet.
- Wichtige Abgrenzung: Die vorhandene `AutoResumePlaybackPolicy` im allgemeinen Android-Auto-/Reconnect-Pfad ist keine Moto-MediaSession-Wiedergabelogik und wurde nicht in den Moto-Service eingebunden. Sie wird daher nicht als Nachweis für Moto-Wiedergabeverhalten gewertet.
- Kein Produktionscode wurde in diesem Audit geändert. Keine Tests, kein Build und kein Gerätetest ausgeführt; die Aussagen beschreiben die statische Code-/Manifestprüfung, nicht bestätigtes Laufzeitverhalten.
- Noch zu prüfen auf realem Bluetooth-Headset/Intercom und Emulator: Play/Pause/Next/Previous bei ausgeschaltetem Display; Fokusverlust durch Navigation/Telefonanruf und Fokus-Rückkehr; bewusstes Pausieren vor Bluetooth-Verbindungsabbruch darf nach Rückkehr nicht selbsttätig starten; Headset-Trennung und `AUDIO_BECOMING_NOISY` müssen pausieren.
- Nächster sinnvoller Implementierungsschritt: gezielte instrumentierte Tests oder ein kleiner Media3-Player-Test-Harness für die Fokus-/Resume-Sequenzen, ohne eine zweite konkurrierende Auto-Resume-Logik neben ExoPlayer einzuführen.


## MediaSession-Prüfplan für Bluetooth/Intercom und Audio-Focus (23.12.2026)

- Neuer Prüfplan: `prototype/MEDIA-SESSION-TEST-PLAN.md`.
- Commit: `1fca36231c248933b29d226cae5e6630c3618ad6` ([Commit ansehen](https://github.com/andreasneu17/moto-headunit/commit/1fca36231c248933b29d226cae5e6630c3618ad6)).
- Enthält 12 reproduzierbare Prüffälle für AVRCP-Tasten bei ausgeschaltetem Display, Musik-/Radio-Queue-Wechsel, manuelle Pause vor Bluetooth-Abbruch, Audio-Focus/Ducking, Telefonanruf, Hintergrundbetrieb, Prozess-Neustart und Stream-Ausfall.
- Definiert Geräte-/APK-Metadaten, Ergebnisprotokoll und Freigabekriterien. Insbesondere darf eine bewusst pausierte Wiedergabe nicht automatisch erneut starten.
- Keine Produktionsdateien geändert; kein Test und kein Build ausgeführt. Die Testfälle sind ein manueller Abnahmeplan, keine bestandenen Tests.
- Weiterhin offen: reale Prüfung mit Motorrad-Headset/Intercom sowie mindestens zwei Android-API-Ständen. APK #77 bleibt letzter nachgewiesen erfolgreicher Build.


## GPS-Fahrtstrecke: Regressionstests für adaptive Bewegungsrausch-Schwelle (23.12.2026)

- Teständerung: Commit `ea79cd66f8d9c1dce8daf0b51be657ecc1316534` ([Commit ansehen](https://github.com/andreasneu17/moto-headunit/commit/ea79cd66f8d9c1dce8daf0b51be657ecc1316534)).
- Datei: `app/src/testMoto/java/com/andrerinas/openheadunit/moto/trip/MotoTripDistancePolicyTest.kt`.
- Ergänzt wurden zwei gezielte Tests zur bereits implementierten adaptiven GPS-Rauschfilterung: Bei 20 m Positionsungenauigkeit je Fix wird eine scheinbare Bewegung von etwa 3 m verworfen (die Schwelle ist auf 4 m begrenzt); eine Bewegung von etwa 4,1 m wird akzeptiert.
- Zweck: Regression gegen das Aufsummieren kleiner GPS-Positionssprünge im Stand, ohne echte Bewegung oberhalb der gefilterten Schwelle pauschal zu verwerfen.
- Produktionscode unverändert. Die Tests wurden nicht ausgeführt; kein Build und keine neue APK. APK #77 bleibt letzter nachgewiesen erfolgreicher Build.
- Nächster Schritt: Tests auf dem moto-development-Workflow ausführen und danach die Distanzaufzeichnung auf realer Fahrt gegen eine bekannte Strecke vergleichen. Der GPS-Zähler bleibt eine gefilterte Schätzung, kein geeichter Fahrzeugkilometerzähler.


## GPS-Fahrtzeit: Wiederanlauf nach Prozessende und Neustart (23.12.2026)

- Ergänzte Regressionstests: Commit `3795dc72867e7d8291db9227d415271f586968d3` ([Commit ansehen](https://github.com/andreasneu17/moto-headunit/commit/3795dc72867e7d8291db9227d415271f586968d3)).
- Datei: `app/src/testMoto/java/com/andrerinas/openheadunit/moto/trip/MotoTripTimerMathTest.kt`.
- Der Wiederanlauf-Test bildet einen gespeicherten 5-Sekunden-Checkpoint und die Fortsetzung nach Service-/Prozessneuerstellung ab. Der zweite Test stellt sicher, dass nach einem Geräte-Neustart keine Zeitdifferenz zwischen zwei unterschiedlichen `elapsedRealtime`-Epochen addiert wird.
- Statische Prüfung des vorhandenen Ablaufs: Der Service verwendet `START_STICKY`; ein Neustart ohne Intent wird als `ACTION_RESTORE` behandelt. Checkpoints erfolgen alle 5 Sekunden. Der Store erkennt einen Boot-Wechsel und setzt einen unterbrochenen Lauf auf pausiert. Das sind Codebefunde, keine Laufzeitmessung.
- Produktionscode unverändert. Tests nicht ausgeführt; kein Build und keine APK. APK #77 bleibt letzter nachgewiesen erfolgreicher Build.
- Offene Einschränkung: Der letzte nicht checkpointete Zeitanteil kann bei Prozessende bis zu etwa 5 Sekunden betragen; Distanzänderungen werden mit `SharedPreferences.apply()` asynchron geschrieben. Ein tatsächlicher Stromausfall-/Force-stop-Test auf Hardware steht aus.
