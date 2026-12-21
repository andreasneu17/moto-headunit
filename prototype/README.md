# Moto headUnit – prototype build

This directory contains the latest installable Moto debug prototype produced from the `moto-integration` branch.

After a successful **Build Moto prototype APK** workflow run:

- `moto-headunit-prototype.apk` is committed here when it is below the safe GitHub single-file size threshold.
- `BUILD-INFO.md` records the exact source commit, workflow run, package ID, file size and SHA-256.
- The complete APK is also uploaded as a GitHub Actions artifact for 30 days.

The file is debug-signed and intended for preview/testing only. It is not a production or Play Store release.

Install with:

```bash
adb install -r prototype/moto-headunit-prototype.apk
```

For Google AI Studio import and Gradle compatibility notes, see [docs/MOTO_AI_STUDIO.md](../docs/MOTO_AI_STUDIO.md).
