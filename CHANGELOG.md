# Changelog

All notable changes are documented here. This project follows [Semantic Versioning](https://semver.org).

## [Unreleased]

### Changed
- Watch text and buttons are inset so they stay inside the visible circle on round screens.

### Added
- Wear OS app: voice (or keyboard) questions, follow-ups, haptic on answer, tile and watch-face complication. Every launch goes straight into listening.
- Phone relay: bring-your-own Anthropic API key stored with Keystore-backed AES-256-GCM, model picker (Haiku/Sonnet/Opus 5.5), connection test.
- Shared, validated watch↔phone protocol with size limits and a local rate limit.
- Automated screen tests for every phone and watch state (Robolectric + Roborazzi screenshots), tile and complication tests, a launch-goes-straight-to-listening test, and an end-to-end relay test (watch encoding → phone relay → Claude API client → mock server).
- CI (tests, lint, build, no-INTERNET check on the watch), CodeQL, gitleaks, Dependabot, and a signed-release workflow with build provenance.
