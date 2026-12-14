# Notes on the official Control D Quick Setup app

For interoperability only. These notes describe **behaviour** of Control D Quick Setup for Android
(`com.controld.setuputility`, v1.5.12), worked out by static analysis with REA + JADX in December 2026.
No code from that app is in this repository, and none may be added. See the REA section of
[`AGENTS.md`](../AGENTS.md).

## How it works

- The UI is Flutter. The VPN logic is native Kotlin: an Android `VpnService`, a controller, a network
  monitor, a boot receiver, a Quick Settings tile, and a Flutter method channel.
- The VPN is **DNS only**:
  - It creates a TUN interface on a private /24, trying 10.0.1.x, then the TEST-NET ranges, then
    192.168.50.x until one is free.
  - It sets two addresses in that range as DNS servers, adds an IPv6 ULA-style address, and excludes
    itself (and Android Auto) from the VPN.
  - It reads IP packets from the TUN, parses DNS, forwards the UDP payload to **127.0.0.1:5354**, and
    writes the answers back as packets.
- Port 5354 is served by **`ctrld_library`**, a gomobile build of Control D's open-source
  [`ctrld`](https://github.com/Control-D-Inc/ctrld) (MIT, `cmd/ctrld_library`).
  - Start options it passes: the Resolver ID (`CdUID`), the upstream protocol (`doh` or `doh3`), a home
    directory, a log path and level, and the current network's DNS servers (for bootstrap and LAN names).
  - ctrld fetches the resolver's configuration from Control D's API itself.
  - The app supplies the hostname, LAN IP and MAC address through a callback, and gets an exit callback.
- Its `ctrld_library` is newer than the public one (extra start options, name-server updates, a memory
  limit). The public `Controller.Start(...)` API is enough for this app.
- Excluded networks (by Wi-Fi name) need location permission, and its QR scanner needs a camera; neither
  makes sense on most TVs.

## What this app does differently

- Builds `ctrld` from source with a pinned, reproducible gomobile build (`ctrld-mobile/`), for arm, arm64,
  x86 and x86_64.
- Writes its own VPN service and packet handling in Kotlin.
- Patches ctrld's Android listener from `0.0.0.0:5354` to `127.0.0.1:5354`, so the TV isn't an open DNS
  proxy on the local network.
- Instead of scanning a QR code on the TV, the TV **shows** one and the phone sends the Resolver ID to it.
- Built for a remote: D-pad navigation, 10-foot layout, start on boot, automatic retries while the TV's
  network comes up.
