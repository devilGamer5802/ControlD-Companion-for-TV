# ctrld engine

The app doesn't implement DNS-over-HTTPS itself. It embeds
[**ctrld**](https://github.com/Control-D-Inc/ctrld), Control D's open-source (MIT) DNS forwarding proxy,
compiled for Android with [gomobile](https://pkg.go.dev/golang.org/x/mobile/cmd/gomobile).
That's the same engine the official Control D apps use, so DoH, DoH3, resolver lookup and
client reporting behave exactly like upstream.

```
TV apps ──DNS──▶ VpnService (Kotlin, chapter 04) ──UDP──▶ ctrld on 127.0.0.1:5354 ──DoH/DoH3──▶ Control D
```

## What's in the repo

| File | What it is |
|------|-----------|
| `app/libs/ctrld.aar` | Prebuilt library for `armeabi-v7a`, `arm64-v8a`, `x86` and `x86_64` |
| `app/libs/ctrld.aar.sha256` | Checksum. Gradle's `verifyCtrldAar` task refuses to build if it doesn't match |
| `app/libs/ctrld.version` | ctrld release it was built from (shown in the app's About dialog) |
| `licenses/ctrld-third-party-licenses.txt` | Licences of all Go modules linked into the library (generated) |
| `ctrld-mobile/build-ctrld-aar.sh` | The build script, with every version pinned |
| `ctrld-mobile/patches/` | Small patches applied on top of the ctrld release |

The AAR is committed so the app builds in Android Studio without Go or the NDK.

## Rebuilding it

The build is **reproducible**: the same inputs produce a byte-identical AAR. The
[`ctrld AAR`](../.github/workflows/ctrld-aar.yml) GitHub Action rebuilds it and compares it with the committed copy.

Locally (Linux, macOS or WSL), with Go 1.24 and NDK `28.2.13676358` installed:

```bash
export ANDROID_HOME=~/Android/Sdk
./ctrld-mobile/build-ctrld-aar.sh
```

### Pinned versions

| | Version |
|---|---|
| ctrld | `v1.4.7` (`3ca559e5a44b`) |
| gomobile | `v0.0.0-20250808145247-395d808d53cd`: the newest that targets Go 1.23, like ctrld |
| Go | 1.24.x with `GOTOOLCHAIN=local` |
| NDK | 28.2.13676358 |
| Android API | 28 (Android 9, the app's minimum) |

Adding gomobile bumps a few `golang.org/x/*` modules in ctrld's `go.mod` by minor versions. The script
prints that diff on every build.

## Patches

- **`0001-android-listen-on-loopback.patch`**: upstream ctrld listens on `0.0.0.0:5354` on Android,
  which would let any device on your home network use the TV as a DNS proxy. Our VPN only talks to it
  over loopback, so the patch binds to `127.0.0.1` instead.

## Updating ctrld

1. Change `CTRLD_VERSION` / `CTRLD_COMMIT` in `build-ctrld-aar.sh`.
2. Run the script and check the patches still apply.
3. Commit `app/libs/ctrld.*` and `licenses/ctrld-third-party-licenses.txt` in their own PR.
