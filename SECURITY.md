# Security Policy

## Reporting a vulnerability

Please **do not open a public issue** for security problems. Instead, use GitHub's
[private vulnerability reporting](https://github.com/seanbuckler/pocketless/security/advisories/new)
for this repository. You'll get an acknowledgement within 7 days. Once a fix ships, you'll be
credited unless you'd rather not be.

Only the latest release is supported with security fixes.

## What Pocketless protects, and how

**The asset:** the user's Anthropic API key. Anyone holding it can spend the user's money.
Conversations are also private.

| Threat | Mitigation |
|---|---|
| Key extracted from the app download | No key ships in any APK. Each user brings their own (BYOK). We run no backend that holds keys. |
| Key read from phone storage, backups, or a device transfer | Encrypted with AES-256-GCM using a non-exportable Android Keystore key (StrongBox when available). Associated data binds the ciphertext to its purpose. Backup and device transfer are fully disabled. Removing the key also deletes the wrapping Keystore key. |
| Key exposed on the watch | The watch never receives the key. The watch app has **no INTERNET permission**, and CI fails the build if one appears. |
| Key exposed in screenshots or the app switcher | The phone settings screen sets `FLAG_SECURE`. The key field is obscured, and the saved key is shown only as its last 4 characters. |
| Key or prompts leaked through logs | No HTTP logging interceptor. Error messages never include the key or request bodies. |
| Interception in transit (phone → Anthropic) | HTTPS only (`cleartextTrafficPermitted=false`), system CAs only (user-installed CAs are not trusted), redirects disabled, host fixed to `api.anthropic.com`. |
| Interception or spoofing between watch and phone | Google Play services only delivers Data Layer messages between apps with the **same package name and signing certificate** on paired devices. Traffic routed through the cloud is end-to-end encrypted. |
| Malicious or malformed requests reaching the phone relay | Every request is treated as untrusted. Strict schema, a version check, turn order checks, a 64 KB size cap, and per-turn and total character limits are enforced before anything is sent upstream. |
| Runaway spending (bug, loop, or abuse) | Local rate limit of 12 requests per minute, a 400 output-token cap per answer, and we recommend a Console workspace **spend limit**. |
| Supply-chain attacks | All GitHub Actions are pinned to commit SHAs, Dependabot updates them, and the Gradle wrapper is checksum-validated. CodeQL (security-extended) and gitleaks run on every push. Releases carry signed build provenance and SHA-256 sums. |

### Known limitations

- **No certificate pinning.** Pinning `api.anthropic.com` would break the app whenever Anthropic
  rotates certificates. Pocketless relies on the platform trust store and blocks user-added CAs.
- **A rooted or compromised phone** can read process memory while a request is in flight. No app
  can fully defend against that.
- **Prompt content goes to Anthropic.** Anthropic's [privacy policy](https://www.anthropic.com/legal/privacy)
  and [commercial terms](https://www.anthropic.com/legal/commercial-terms) cover how API data is handled.
- **Sideloaded builds** are only as trustworthy as their source. Verify release APKs with
  `gh attestation verify` and `SHA256SUMS.txt`.

## For maintainers

- Release signing material lives only in GitHub Actions secrets in the `release` environment.
  Never commit a keystore. `.gitignore` blocks `*.jks`, `*.keystore` and `keystore.properties`.
- Consider requiring reviewers on the `release` environment and enabling branch protection on `main`.
