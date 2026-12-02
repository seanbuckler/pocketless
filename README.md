<p align="center">
  <img src="docs/icon.svg" width="96" alt="Pocketless icon: a pocket with a spark escaping it" />
</p>

<h1 align="center">Pocketless</h1>

<p align="center"><b>Ask Claude from your Wear OS watch. Your phone stays in your pocket.</b></p>

<p align="center">
  <a href="https://github.com/seanbuckler/pocketless/actions/workflows/ci.yml"><img src="https://github.com/seanbuckler/pocketless/actions/workflows/ci.yml/badge.svg" alt="CI" /></a>
  <a href="https://github.com/seanbuckler/pocketless/actions/workflows/codeql.yml"><img src="https://github.com/seanbuckler/pocketless/actions/workflows/codeql.yml/badge.svg" alt="CodeQL" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache--2.0-blue" alt="Apache-2.0" /></a>
</p>

> **Unofficial.** Pocketless is an independent open-source project. It is not made, endorsed, or
> supported by Anthropic. "Claude" is a trademark of Anthropic, PBC, and is used here only to
> say what this app works with.

---

Raise your wrist, press once, talk. Pocketless sends your question to Claude through your
phone and shows the answer on your watch, with a little buzz when it's ready. Ask a follow-up
the same way.

<p align="center">
  <img src="docs/screenshots/wear_1_idle.png" width="180" alt="Watch: ready to ask" />
  <img src="docs/screenshots/wear_2_thinking.png" width="180" alt="Watch: asking Claude" />
  <img src="docs/screenshots/wear_3_answered.png" width="180" alt="Watch: answer shown" />
  <img src="docs/screenshots/wear_4_error.png" width="180" alt="Watch: friendly error" />
</p>
<p align="center">
  <img src="docs/screenshots/phone_1_first_run.png" width="200" alt="Phone: add your API key" />
  <img src="docs/screenshots/phone_3_ready.png" width="200" alt="Phone: ready, test passed" />
</p>
<p align="center"><sub>Rendered by the automated screenshot tests (Robolectric + Roborazzi).</sub></p>

**Ways to launch it on the watch**

- 🟠 **Tile:** swipe to the Pocketless tile and tap **Ask**
- ⌚ **Watch-face complication:** put the "Ask" shortcut on any watch face that supports complications
- 🔘 **Hardware button:** on Galaxy watches, set Pocketless as the **Home key double-press** app
  (Settings → Buttons and gestures → Double press)
- 📱 Or just open it from the app list

Every launch goes straight into listening, so it's one press and then talk.

## How it works

```
 ┌──────────── Watch ────────────┐          ┌──────────── Phone ─────────────┐          ┌──────────────┐
 │ System speech-to-text         │  Wear OS │ Validates & rate-limits request│  HTTPS   │              │
 │ Pocketless (no internet perm) │ ───────► │ Decrypts API key (Keystore)    │ ───────► │  Claude API  │
 │ Shows answer + haptic         │ ◄─────── │ Calls Messages API             │ ◄─────── │              │
 └───────────────────────────────┘ Data Layer└────────────────────────────────┘          └──────────────┘
```

- The **watch app has no internet permission and never sees your API key.** It only talks to the
  Pocketless app on your paired phone, over Google's Wear OS Data Layer. That channel only
  connects apps with the same package name *and* signing certificate, and it's end-to-end
  encrypted when it relays through the cloud.
- The **phone app** keeps your Anthropic API key encrypted with a hardware-backed Android
  Keystore key, calls `api.anthropic.com`, and sends back a short, watch-friendly answer.

See [SECURITY.md](SECURITY.md) for the full threat model.

## Requirements

- A Wear OS 3+ watch (built and tested for Galaxy Watch Ultra / Watch 8 class devices) paired
  with an Android 10+ phone
- An **Anthropic API key** from the [Claude Console](https://console.anthropic.com/settings/keys)

> **Why not my Claude Pro/Max subscription?** Anthropic's terms only allow subscription
> logins inside Anthropic's own apps. Third-party apps like this one must use an API key, which
> is billed per use. A typical watch question with Haiku costs a fraction of a cent.

### Strongly recommended: cap your spend

In the Claude Console, create a dedicated **workspace** for Pocketless, give it a monthly spend
limit, and create the API key inside it. If the key ever leaks, the damage is capped.

## Install

Prebuilt, signed APKs are attached to each [GitHub Release](https://github.com/seanbuckler/pocketless/releases).
Install **both** APKs from the same release. They must be signed with the same key to talk to each other.

1. **Phone:** install `pocketless-phone-*.apk`, open it, paste your API key, and tap **Send test message**.
2. **Watch:** turn on developer options and ADB/wireless debugging on the watch, then run
   `adb -s <watch> install pocketless-wear-*.apk`.
3. On the watch, open Pocketless (or add the tile/complication) and ask something.

Each release includes `SHA256SUMS.txt` and a signed [build provenance attestation](https://docs.github.com/actions/security-for-github-actions/using-artifact-attestations).
To verify a download, run `gh attestation verify <apk> --repo seanbuckler/pocketless`.

## Build from source

You need JDK 17+ and the Android SDK (`ANDROID_HOME` set).

```bash
./gradlew test lint          # unit, screen (Robolectric) and end-to-end relay tests + Android lint
./gradlew test -Proborazzi.test.record=true   # also write screenshots to */screenshots/
./gradlew assembleDebug      # phone/build/outputs/apk/debug, wear/build/outputs/apk/debug
```

Debug builds of both apps are signed with your local debug key, so they can talk to each other.

### Project layout

| Module | What it is |
|---|---|
| `protocol/` | Pure-Kotlin wire format shared by both apps, with validation and size limits |
| `phone/` | Relay service, encrypted key storage, Claude API client, settings UI (Compose) |
| `wear/` | Watch UI (Compose for Wear OS), tile, complication, Data Layer client |

## Privacy

Pocketless has no servers, analytics, ads, or crash reporting. Your questions go from your watch
to your phone to Anthropic's API, and nowhere else. See [PRIVACY.md](PRIVACY.md).

## Contributing

Issues and pull requests are welcome. Start with [CONTRIBUTING.md](CONTRIBUTING.md).
Found a security problem? Please report it privately, as described in [SECURITY.md](SECURITY.md).

## License

[Apache License 2.0](LICENSE). The license does not grant rights to the "Pocketless" name or
icon (Apache-2.0 §6). Forks are welcome under their own name.
