# ControlD Companion for TV

An open-source Android TV app that puts your [Control D](https://controld.com) resolver on your TV using
**DNS-over-HTTPS** or **DNS-over-HTTPS/3**, through a local VPN. That is the same approach the official
Control D Quick Setup app uses on phones, which isn't available for TVs.

> **Unofficial project.** It is not made, endorsed or supported by Control D Inc. "Control D" is their trademark.

## Why

Android TV and Google TV devices are full of ad and tracking SDKs. Control D's TV guide relies on typing
DNS IP addresses into the network settings. Many TVs ignore that setting, and it gets lost on networks that
hand out their own DNS. This app sends all of the TV's DNS through an encrypted DoH or DoH3 tunnel instead,
whatever network the TV is on.

## How it works (short version)

1. You enter your **Resolver ID** (from the Control D dashboard) and an optional device name.
2. The app starts an Android `VpnService` that carries **only DNS traffic**. Everything else bypasses it.
3. DNS queries go to an embedded copy of Control D's open-source DNS proxy,
   [`ctrld`](https://github.com/Control-D-Inc/ctrld) (MIT). It forwards them to Control D over DoH or DoH3.

How it fits together: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md). How the engine is built, pinned and verified:
[`ctrld-mobile/README.md`](ctrld-mobile/README.md).

## Requirements

- **Android TV / Google TV 9 (API 28) or newer**
- A Control D account with a device Resolver ID, or a free `x-...` resolver ID

## Building

- Android Studio **Rabbit (2026.2.3)** or newer, JDK 17+
- Open the project and run the `app` configuration on an Android TV emulator (the Android 9 / API 28 TV image is the minimum we support)

```bash
./gradlew assembleDebug
```

To see blocking in action on the emulator (it has no web browser), run the **dns-test-browser** configuration.
It's a tiny WebView browser in [`tools/dns-test-browser`](tools/dns-test-browser) that opens an ad-block test page;
afterwards ⚙ → Recent DNS activity shows the ad and tracker domains as Blocked.

## How this repo is built: chapters

The app is built in small, reviewable **chapters**. Each one is a branch (`01-setup`, `02-tv-ui`, …)
that is merged into `master` through a pull request, so the history reads like a tutorial.

| # | Chapter | Status |
|---|---------|--------|
| 01 | Project setup | ✅ |
| 02 | TV UI: theme and setup screen | ✅ |
| 03 | `ctrld` engine (gomobile build) | ✅ |
| 04 | VPN service (DNS-only tunnel) | ✅ |
| 05 | Connect flow and saved settings | ✅ |
| 06 | Preferences: protocol, activity, logs | ✅ |
| 07 | Reconnect after boot, updates and network changes | ✅ |
| 08 | Pair from your phone with a QR code | ✅ |
| 09 | CI releases and AI-agent docs | ⏳ |

## License

[MIT](LICENSE). The embedded `ctrld` library is MIT-licensed by Control D Inc.; the licences of everything
bundled with it are in [`licenses/`](licenses/). QR codes are drawn with [ZXing](https://github.com/zxing/zxing)
([Apache-2.0](licenses/zxing-Apache-2.0.txt)).
