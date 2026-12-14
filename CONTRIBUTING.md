# Contributing

Thanks for helping. This is a small, open-source Android TV app; contributions of any size are welcome,
from a typo fix to a translation to a new feature. Using an AI coding agent is fine, and
[`AGENTS.md`](AGENTS.md) is written for it. Please read its **Rules** section whether you use one or not.

## Getting started

1. Install Android Studio (Rabbit 2026.2.3 or newer) and create an **Android TV** emulator (Android 9 /
   API 28 is the minimum the app supports; a newer one is fine too).
2. Fork and clone the repo, open it in Android Studio, and run the `app` configuration.
3. Before you push, run what CI runs:

   ```bash
   ./gradlew assembleDebug testDebugUnitTest lintDebug
   ```

## Pull requests

- One topic per PR, on its own branch.
- Say what you changed, why, and how you tested it (emulator image or TV model and Android version).
- Add or update unit tests for logic changes. UI changes: include a screenshot from a 1080p TV emulator.
- Every screen must work with a remote's D-pad alone.
- Don't commit APKs, keystores, or anything taken from the official Control D app.

## Reporting bugs

Open an issue with your TV model, Android version, the app version (⚙ → Version), what you expected and
what happened. The engine log (⚙ → Engine log) helps a lot; remove your Resolver ID from it first if you
don't want to share it.

Security problems: please don't open a public issue. See [`SECURITY.md`](SECURITY.md).

## Licence

By contributing you agree that your contribution is licensed under the project's [MIT licence](LICENSE).
