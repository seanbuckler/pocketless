# Contributing to Pocketless

Thanks for helping! Bug reports, ideas, docs fixes and code are all welcome.

## Ground rules

- Be kind. This project follows the [Code of Conduct](CODE_OF_CONDUCT.md).
- **Security issues go through private reporting**, not public issues. See [SECURITY.md](SECURITY.md).
- **Never commit secrets.** That includes API keys, keystores, and `local.properties`. CI runs gitleaks on every push.

## Development setup

1. Install JDK 17+ and the Android SDK, and set `ANDROID_HOME`.
2. Clone the repo and run:

   ```bash
   ./gradlew test lint assembleDebug
   ```

3. Install the debug APKs on a phone and a paired watch (or the Wear OS emulator paired with a
   phone emulator). Both must come from the same machine so they share a debug signing key.

## Pull requests

- Keep each PR focused on one change. Describe *what* changed and *why*.
- Add or update unit tests. The relay, protocol and crypto code are pure Kotlin on purpose, so they're easy to test.
- `./gradlew test lint assembleDebug` must pass. CI runs the same checks, plus CodeQL and gitleaks.
- Security-sensitive changes need extra care: anything touching key storage, the relay,
  network config, manifests or permissions. Explain the threat-model impact in the PR.
- The watch app must never gain the `INTERNET` permission or receive the API key. CI enforces this.
- By submitting a PR you agree your contribution is licensed under the [Apache License 2.0](LICENSE)
  (see section 5 of the license).

## Style

- Kotlin official code style (`kotlin.code.style=official`), four-space indents, 120-column lines.
- User-facing text should be short, friendly, and readable on a 1.4" round screen.
