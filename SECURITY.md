# Security

## Reporting a problem

Please report security issues **privately** through GitHub: open the repository's **Security** tab and
choose **Report a vulnerability**. Don't open a public issue for them.

Say what the problem is, how to reproduce it, and what an attacker could do with it. We'll reply as soon as
we can, and credit you in the release notes if you'd like.

## What's in scope

- The VPN service and how DNS traffic is routed (anything that sends DNS outside the tunnel, or other
  traffic into it).
- The "Use your phone" pairing server on the local network.
- How settings, the Resolver ID and the deactivation PIN are handled.
- The build and release pipeline, including the ctrld engine build.

Problems in Control D's service or in upstream `ctrld` itself should go to Control D
([github.com/Control-D-Inc/ctrld](https://github.com/Control-D-Inc/ctrld)).

## Checking a download

Every release lists SHA-256 checksums in `SHA256SUMS.txt`, and each APK has a GitHub build-provenance
attestation proving it was built by this repository's release workflow:

```bash
gh attestation verify ControlD-Companion-TV-<version>-<cpu>.apk --repo devilGamer5802/ControlD-Companion-for-TV
```
