# Architecture

ControlD Companion for TV is a **DNS-only VPN**. It changes where the TV's DNS queries go, and
nothing else. Video streams, downloads and app traffic never pass through it.

```
 ┌──────────────────────── Android TV ────────────────────────┐
 │                                                            │
 │  Any app ──DNS (UDP 53)──▶ 10.111.222.2  (virtual DNS IP)  │
 │                               │  only route into the VPN   │
 │                               ▼                            │
 │                     TUN interface (VpnService)             │
 │                               │  TunPump (Kotlin)          │
 │                               ▼                            │
 │                 ctrld on 127.0.0.1:5354 (Go, gomobile)     │
 │                               │  this app is excluded      │
 │                               │  from its own VPN          │
 └───────────────────────────────┼────────────────────────────┘
                                 ▼
                Control D over DoH3 (QUIC, UDP 443) or DoH (TCP 443)
```

## Pieces

| Package | Responsibility |
|---------|----------------|
| `vpn/DnsVpnService` | Starts ctrld, waits until it answers, then builds the VPN interface: address `x.x.x.1/24`, DNS server `x.x.x.2`, a single `/32` route to that DNS server, and this app excluded. Foreground notification with a Disconnect action. |
| `vpn/TunPump` | One reader thread polls the TUN descriptor with `poll()`, which works on Android 9 where the descriptor can't be set to blocking. UDP/53 packets for the virtual DNS IP go to a small worker pool, get forwarded to ctrld, and the answers are written back as IPv4/UDP packets. |
| `vpn/DnsForwarder` | One UDP exchange with ctrld per query, plus `awaitReady()`, which probes `controld.com` until ctrld answers. |
| `vpn/TunAddressPicker` | Picks a private /24 that doesn't clash with the TV's own networks. |
| `net/Ipv4Udp`, `net/DnsMessages` | Pure-Kotlin packet parsing and building, with RFC 1071 checksums. Unit-tested on the JVM. |
| `engine/CtrldEngine` | Wraps ctrld's gomobile API. Writes an empty `config.toml` first so ctrld takes its whole configuration from the Control D API for the Resolver ID. |
| `engine/DeviceIdentity` | Hostname and LAN IP that ctrld reports to the Control D dashboard. Tracks only non-VPN networks. |
| `vpn/VpnStatusStore` | In-process `StateFlow` the UI observes (Disconnected / Connecting / Connected / Failed), a query counter and the deactivation-PIN prompt. |
| `settings/SettingsRepository` | DataStore with the Resolver ID, client name, protocol and whether the user wants the VPN on. Kept on the device only (backups are off). |
| `vpn/AutoStart` | `AutoStartReceiver` reconnects after BOOT_COMPLETED (if "Start on boot" is on) and after MY_PACKAGE_REPLACED, but only if the VPN was on and its permission is still granted. Automatic connects keep retrying (5 s → 60 s) while the TV's network is still starting; a connect from the Configure button reports failure instead. |
| `vpn/NetworkWatcher` | Watches the app's default network (the real Wi-Fi/Ethernet, since the app is outside its own VPN). When it switches, or comes back after a drop, the service restarts ctrld with the VPN interface still up, retrying every 5 s → 60 s until Control D answers. |
| `pairing/*` | "Use your phone instead": while that screen is open, `PairingServer` serves a one-page form on the TV's LAN address and a random port. The QR code holds `http://<tv-ip>:<port>/?t=<code>`. Submitting a valid Resolver ID fills in the TV's form; the user still confirms with Configure. |
| `vpn/QueryLog` | The last 300 lookups (time, domain, type, outcome) plus lookup/blocked counters. Memory only, cleared on every connect, never written to disk. |
| `ui/AppRoot`, `ui/MainViewModel` | Shows the status screen while connected and the setup form otherwise. Handles the VPN-consent and notification prompts, and navigates to Preferences. |
| `prefs/*` | Preferences (DoH3 or DoH; switching while connected reconnects), Recent DNS activity, and the engine log viewer, which reads the tail of ctrld's own log and strips its colour codes. |

## How "Blocked" is worked out

`DnsMessages.classify` looks at each answer ctrld returns. Control D answers blocked domains with
`0.0.0.0` / `::` by default, or with REFUSED if that block mode is picked in the dashboard, so both
count as **Blocked**. NXDOMAIN is shown separately as "No such domain" because it also happens for domains
that don't exist. Custom block modes (a custom IP or a block page) show as Allowed, because they can't be
told apart from a real answer.

## Disconnecting and the deactivation PIN

Control D devices can have a deactivation PIN. Disconnect asks ctrld to stop. If a PIN is set, ctrld refuses,
the service stays up, and the UI shows the PIN dialog. The PIN goes straight to ctrld, and the app never stores it.

## Why these choices

- **Only the virtual DNS IP is routed into the VPN.** Android sends every app's DNS to the VPN's DNS
  server, so we don't need a full tunnel. That keeps throughput, latency and battery the same as without the VPN.
- **The app excludes itself.** Otherwise ctrld's own DoH/DoH3 connections would loop back into the VPN.
- **ctrld instead of a home-made DoH client.** It's Control D's own engine. It already handles DoH3,
  resolver lookup, bootstrap IPs, client reporting and failover, and it matches the official apps.
- **ctrld listens on loopback only.** See [`ctrld-mobile/patches`](../ctrld-mobile/patches).

## Setting up from a phone: what keeps it safe

- The server exists only while the pairing screen is open and stops after one valid submission, 10 minutes,
  or 10 wrong codes. It listens on the LAN address only, never on the internet.
- The 16-character code (80 random bits) is in the link and checked in constant time on every request.
- The Host header must be the TV's own `ip:port`, so a web page elsewhere can't reach the form through DNS
  rebinding.
- Requests are capped (8 KB of headers, 4 KB of body, 5 s to send), one at a time.
- The page loads nothing from anywhere (strict Content-Security-Policy, no scripts) and only ever accepts a
  Resolver ID and a client name. It never shows what's currently saved on the TV.
- It's plain HTTP on the home network. The Resolver ID isn't a password (anyone who has it can only use that
  resolver), and nothing is applied until you press Configure on the TV.

## Known limits (as of chapter 08)

- DNS over TCP isn't forwarded. Android's resolver uses UDP and retries over TCP only for truncated
  answers, which ctrld rarely produces.
- If the system "Private DNS" setting is on, Android may first try DNS-over-TLS (port 853) to the
  virtual DNS IP. That fails fast and it falls back to port 53.
- While ctrld restarts after a network change (a second or two, longer if the network is still coming up),
  DNS lookups wait or fail rather than going out unencrypted.
- Android TV's own "always-on VPN" setting isn't exposed on most TVs; "Start on boot" covers the same need.
- Phones and TVs on networks that isolate devices from each other (guest Wi-Fi, some mesh "client isolation"
  settings) can't use "Use your phone"; the address shown on the TV won't load. Type the ID on the TV instead.
