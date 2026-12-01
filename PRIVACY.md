# Privacy Policy

_Last updated: December 1, 2026_

Pocketless is an open-source app made by an individual developer. It has **no servers**, and it
collects **no analytics, telemetry, crash reports, advertising identifiers, or account data**.

## What happens to your data

| Data | Where it goes | Stored? |
|---|---|---|
| Your spoken question | Transcribed by your watch's built-in speech recognition service (for example Google or Samsung), under that provider's policy. Pocketless receives only the resulting text. | No |
| Question text and conversation | Watch → your paired phone (Wear OS Data Layer) → Anthropic's API (`api.anthropic.com`) | Kept in memory only for the current conversation, and cleared when you start over or close the app |
| Claude's answer | Anthropic → your phone → your watch | Memory only |
| Your Anthropic API key | Stored on your phone, encrypted with a hardware-backed key. Sent only to Anthropic in the request header. | Yes, on your phone only, until you remove it |
| Model choice | Your phone | Yes |

Pocketless does not send your data anywhere else. App data is excluded from Android cloud
backup and device-to-device transfer.

## Third parties

When you ask a question, the text is processed by **Anthropic, PBC** under your own API account.
Their handling is described in Anthropic's [Privacy Policy](https://www.anthropic.com/legal/privacy)
and [Commercial Terms](https://www.anthropic.com/legal/commercial-terms).

## Deleting your data

On the phone, tap **Remove key**, or uninstall the apps. Nothing is kept anywhere else.

## Contact

Open an issue at https://github.com/seanbuckler/pocketless/issues. For anything sensitive, use
[private reporting](https://github.com/seanbuckler/pocketless/security/advisories/new).
