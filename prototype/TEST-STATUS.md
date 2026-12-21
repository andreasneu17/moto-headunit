# Moto prototype – test status

Last checked: 2026-12-21

## Published prototype

- Development branch: `moto-development`
- APK source commit: `5566d708a78167223920de5b202565039a65810e`
- Workflow run: [#21 – Build Moto prototype APK](https://github.com/andreasneu17/moto-headunit/actions/runs/50713329117)
- APK: [prototype/moto-headunit-prototype.apk](./moto-headunit-prototype.apk)
- Package: `com.andrerinas.headunitrevived.moto`
- Size: 52,056,424 bytes
- SHA-256: `3790e454225896a99a58a03306e7812ae8b2b508436334965c5b3628266c41d5`

## CI result

The APK assembly, package/launcher verification, signature verification and artifact upload all completed successfully.

The complete Moto unit-test task ran 7,484 tests; one test failed:

`SettingsStringLimitsTest > every help and summary key a row uses exists in every locale`

This is a locale/resource consistency failure, not an APK compilation or signing failure. The available job log identifies the failing test and source line but does not include the full list of missing locale keys. Do not mark the test suite as passing until the exact missing translations are identified and corrected.

## Next quality gate

1. Retrieve the detailed JUnit failure report (including the missing locale/key list).
2. Correct the missing resource entries in the appropriate flavour/locale resource files without exposing Moto-only strings to other distributions.
3. Run `./gradlew :app:testMotoDebugUnitTest` and require all tests to pass.
4. Rebuild and install-test the resulting APK on Android hardware; CI cannot validate GPS, Bluetooth/intercom, audio focus, gloves or sunlight readability.

The current APK remains available for early inspection, but it is a debug prototype and has not passed the complete unit-test gate.
