# AGENTS.md: working on ControlD Companion for TV with an AI coding agent

This file is for AI coding agents (Claude Code, Codex, Copilot, Cursor, Gemini, …) and for people who
use them. It says what the project is, how to build and check it, and the rules that keep it safe and
reviewable. Humans: [`CONTRIBUTING.md`](CONTRIBUTING.md) has the same rules in a shorter form.

## What this is

An Android TV app (Android 9 / API 28 and newer) that sends the TV's DNS to a Control D resolver over
DNS-over-HTTPS/3 or DNS-over-HTTPS. It is a **DNS-only VPN**: a `VpnService` whose only route is a
virtual DNS address; queries go to an embedded copy of Control D's open-source proxy
[`ctrld`](https://github.com/Control-D-Inc/ctrld), built with gomobile. Read
[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) before changing anything under `vpn/` or `engine/`.

Package `com.hatcorp.controldqs`. Kotlin + Jetpack Compose for TV (`androidx.tv.material3`).
Unofficial: not made or endorsed by Control D Inc.

## Layout

| Path | What's there |
|------|--------------|
| `app/src/main/java/com/hatcorp/controldqs/vpn/` | `DnsVpnService` (connect, teardown, retries), `TunPump` (packets ↔ ctrld), `AutoStart` (boot/update), `NetworkWatcher`, `QueryLog`, `VpnStatus` |
| `…/engine/` | `CtrldEngine` (start/stop the Go library), `DeviceIdentity`, `UpstreamProtocol` |
| `…/net/` | Pure IPv4/UDP and DNS message parsing (no Android classes) |
| `…/setup/`, `status/`, `prefs/`, `pairing/`, `about/` | Screens. `setup/ResolverInput` is pure parsing/validation |
| `…/pairing/` | "Use your phone": a tiny one-page HTTP server on the LAN plus the QR code |
| `…/ui/` | `AppRoot` (navigation), `MainViewModel`, theme, shared components |
| `app/src/test/` | JVM unit tests (JUnit 4) |
| `app/libs/ctrld.aar` | The ctrld engine, **built by** `ctrld-mobile/build-ctrld-aar.sh`, checked against `ctrld.aar.sha256` on every build |
| `ctrld-mobile/` | Pinned, reproducible build of the engine + our patch (listen on 127.0.0.1 only) |
| `tools/dns-test-browser/` | Developer-only WebView browser for checking blocking on the TV emulator |
| `docs/` | Architecture, releasing, notes on the official app |

## Build and check

JDK 17+ (CI uses 21) and the Android SDK. From the repo root:

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug   # what CI runs on every PR
./gradlew :app:assembleRelease                         # R8-shrunk build; debug-signed without release keys
```

All three must pass with **no lint warnings** before you open a PR. CI (`.github/workflows/android.yml`)
runs the same commands.

To try it, run the `app` configuration on an **Android TV** emulator (the Android 9 TV image is the
minimum). Emulators have no browser: run `dns-test-browser` and then check ⚙ → Recent DNS activity.

## Rules

### Never

- **Commit APKs, AABs, keystores, decompiled code or anything from the official Control D app.** The
  `.gitignore` blocks `*.apk`, `*.jks`, `/reference/`. Notes about the official app go in
  [`docs/OFFICIAL-APP-NOTES.md`](docs/OFFICIAL-APP-NOTES.md), in your own words, with no copied code.
- Rebuild or replace `app/libs/ctrld.aar` by hand, or edit its checksum to make a build pass. Change the
  engine only through `ctrld-mobile/build-ctrld-aar.sh` (see its README); the build is reproducible and
  CI checks it.
- Make ctrld listen on anything but `127.0.0.1`, or let the VPN route more than the virtual DNS address.
- Store or log the deactivation PIN. Log looked-up domains only in debug builds (`BuildConfig.DEBUG`);
  in release builds they exist only in the in-memory `QueryLog`, and ctrld runs at a lower log level.
- Widen the pairing server: it accepts only a Resolver ID and a client name, only with the one-time code
  and the TV's own `Host`, and never returns saved settings. See "Setting up from a phone" in
  `docs/ARCHITECTURE.md`.
- Add analytics, crash reporting, ads, or any network call other than Control D and the local pairing page.
- Add a dependency without a reason in the PR description and its licence noted in `README.md`
  (Apache-2.0 / MIT / BSD are fine; copyleft needs a discussion first).

### Always

- Keep parsing and decision logic free of Android classes so it can be unit-tested on the JVM, and add
  tests for it (see `ResolverInput`, `DnsMessages`, `AutoStart`, `NetworkChangeTracker`, `PairingHandler`).
- Put user-visible text in `res/values/strings.xml`. Write it in plain, friendly language.
- Make every screen work with a **D-pad only**: something focusable on open, visible focus, Back works.
- Keep the 10-foot layout readable at 1080p: nothing smaller than `bodySmall`, nothing off-screen.
- Explain *why* in comments when the code does something non-obvious (Android 9 quirks, ctrld behaviour).
- Bump `versionCode` and `versionName` in `app/build.gradle.kts` when a change ships to users.

## Workflow

- One topic per branch and PR. The original build was done in numbered chapters (`01-setup` …
  `09-ci-release`); new work uses short descriptive branch names (`fix-boot-retry`, `add-ipv6-dns`).
- Commit messages: a short summary line, then what changed and why.
- Describe in the PR what you tested and on what (emulator image or TV model, Android version).

## Analysing the official app with REA

The maintainers use [REA](https://www.npmjs.com/package/rea-agents) (a reverse-engineering agent
toolkit, set up with `npx rea-agents setup`, with JADX) to understand how the official Control D Quick
Setup app talks to ctrld, for interoperability only. If you do the same:

- Work on your own copy of the APK outside the repo, or under `/reference/` (git-ignored).
- Record **behaviour** (what it calls, in what order, with which options), never code, in
  `docs/OFFICIAL-APP-NOTES.md`.
- Re-implement anything useful from those notes yourself.

## Good first tasks

- Translations (`res/values-xx/strings.xml`).
- DNS over TCP forwarding for truncated answers.
- A smaller engine: try `-ldflags "-s -w"` / `-trimpath` in `ctrld-mobile/build-ctrld-aar.sh` and
  measure the APK size (the native library is ~22 MB per CPU type).
