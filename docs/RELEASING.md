# Releasing

Releases are built and published by [`.github/workflows/release.yml`](../.github/workflows/release.yml)
when a version tag is pushed. Nothing is built or signed on anyone's laptop.

## One-time setup: the signing key

Android only installs an update if it's signed with the same key as the installed app, so **this key must
never change or be lost**. Keep an offline backup of the keystore and its passwords.

1. Create the keystore (once, on a trusted computer):

   ```bash
   keytool -genkeypair -keystore controldqs-release.jks -alias controldqs \
     -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=ControlD Companion for TV"
   ```

2. In the GitHub repository: **Settings → Environments → New environment** named `release`. Restrict it to
   tags matching `v*`, and optionally require a reviewer.
3. Add these **environment secrets** to `release`:

   | Secret | Value |
   |--------|-------|
   | `RELEASE_KEYSTORE_BASE64` | `base64 -w0 controldqs-release.jks` (macOS: `base64 -i controldqs-release.jks`) |
   | `RELEASE_KEYSTORE_PASSWORD` | the keystore password |
   | `RELEASE_KEY_ALIAS` | `controldqs` |
   | `RELEASE_KEY_PASSWORD` | the key password |

4. Delete any local copy of the keystore you don't need, and never commit it (`*.jks` is git-ignored).

## Each release

1. On a branch, bump `versionCode` (+1) and `versionName` in `app/build.gradle.kts`, and merge the PR.
2. Tag the merge commit on `master` and push the tag:

   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```

   In Android Studio: **Git → New Tag…**, then **Git → Push…** with **Push tags** ticked.
3. The workflow checks that the tag matches `versionName`, runs the tests and lint, builds the release
   APKs, refuses to continue if they're signed with the debug key, writes `SHA256SUMS.txt`, records build
   provenance, and creates the GitHub release with generated notes. Versions `0.x` are marked as
   pre-releases.

## What gets published

| File | For |
|------|-----|
| `ControlD-Companion-TV-<v>-armeabi-v7a.apk` | Most TVs and streaming sticks (many run 32-bit Android even on 64-bit chips) |
| `ControlD-Companion-TV-<v>-arm64-v8a.apk` | TVs with 64-bit Android |
| `ControlD-Companion-TV-<v>-universal.apk` | Any device; larger (~90 MB) because it holds all four |
| `ControlD-Companion-TV-<v>-x86.apk`, `-x86_64.apk` | Emulators and the rare x86 TV box |
| `SHA256SUMS.txt` | Checksums of all of the above |
