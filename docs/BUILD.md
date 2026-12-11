# Build, test, and release

Everything here runs from the repository root.

## Prerequisites

| Tool | Version |
| --- | --- |
| JDK | 17 (Temurin is what CI uses) |
| Android SDK | platform 34, build-tools 34.0.0, platform-tools |
| Gradle | none to install; the checked-in wrapper fetches 8.7 |

Point Gradle at the SDK with `ANDROID_HOME` or `local.properties`
(`sdk.dir=/path/to/android-sdk`). `local.properties` is ignored by git.

## Commands

```bash
./gradlew :app:testDebugUnitTest    # 17 JVM tests, no model or device needed
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease      # unsigned-key release build, includes lintVital
./gradlew :app:lintDebug            # full lint, slower than the vital subset
```

The combined command CI runs:

```bash
./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug
```

Verified on Debian 13 with Temurin 17.0.21 and SDK 34: unit tests, debug and
release builds all pass. The debug APK is about 27 MB, the release APK about
24 MB.

## Continuous integration

`.github/workflows/android.yml` runs on every push and pull request: wrapper
validation, JDK 17, Android SDK 34, then the combined test-and-assemble command.

Dependency resolution prefers Google's Maven Central mirror
(`maven-central.storage-download.googleapis.com`) because Maven Central
rate-limits shared runner IPs with HTTP 429; `mavenCentral()` remains as a
fallback and `org.gradle.internal.repository.max.retries` is raised in
`gradle.properties`.

If a run fails during configuration with `429 Too Many Requests`, it is
infrastructure, not code. Re-run it before changing anything. Runs triggered by
an account without repository write access sit at `action_required` until a
maintainer approves them.

## Releases

`.github/workflows/release.yml` fires on any `v*` tag, or manually from the
Actions tab with a tag name. It runs the unit tests, builds `assembleRelease`,
names the APK `confusion-engine-<versionName>-arm64.apk`, uploads it as a
workflow artifact, and publishes or updates a **pre-release**.

```bash
# 1. Bump the version in app/build.gradle.kts
#    versionCode must increase; versionName appears in the APK file name.
# 2. Commit, then tag the commit that should ship.
git tag -a v0.1.0-test.2 -m "Confusion Engine 0.1.0-test.2"
git push origin v0.1.0-test.2
```

Android refuses to install an update whose `versionCode` is not higher than the
installed one, so always bump it.

### Signing

Release builds use the Android debug key unless repository secrets exist. A
debug-signed APK installs fine, but a build signed with a different key cannot
update it; uninstall first.

For a stable key, create a keystore once and keep it safe — losing it means you
can never update an existing install:

```bash
keytool -genkeypair -v -keystore release.jks -alias confusion \
  -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 release.jks
```

Add these repository secrets: `SIGNING_KEYSTORE_BASE64`,
`SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`.

This repository already has all four configured, so tagged builds are signed
with a stable key. Check a downloaded APK with:

```bash
apksigner verify --print-certs app-release.apk   # SHA-256 must stay constant
```

The certificate is `CN=Confusion Engine, O=ones-is-lord, C=US`, SHA-256
`32:CC:9E:AB:1A:8C:AE:23:2B:0F:44:44:B2:C3:F6:72:73:D6:7C:DC:1B:FB:9A:34:38:D1:2D:BB:F0:AE:BA:0A`.
Rotating the key means every installed copy must be uninstalled first, so keep
the keystore and its password backed up outside the repository.

## Project conventions

- Kotlin + Compose only; no WebView, no NDK build.
- The application id is `dev.confusionengine.app`. Changing it makes the app a
  separate install with no upgrade path, so treat it as fixed.
- Engine code implements the `DiffusionEngine` interface, so a new backend does
  not touch the UI.
- Keep unit tests runnable without a device or model weights.
- Never commit weights, keystores, API keys, or generated images.

## Before you hand off

1. `./gradlew :app:testDebugUnitTest :app:assembleDebug`
2. For UI or storage changes, walk
   [`DEVICE_SMOKE_TEST.md`](DEVICE_SMOKE_TEST.md) on real hardware.
3. Update `TODO.md` and any doc the change invalidates.
