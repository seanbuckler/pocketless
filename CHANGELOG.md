# Changelog

All notable changes are documented here. This project follows [Semantic Versioning](https://semver.org).

## [Unreleased]

### Added
- Wear OS app: voice (or keyboard) questions, follow-ups, haptic on answer, tile and watch-face complication. Every launch goes straight into listening.
- Phone relay: bring-your-own Anthropic API key stored with Keystore-backed AES-256-GCM, model picker (Haiku/Sonnet/Opus 5.5), connection test.
- Shared, validated watch↔phone protocol with size limits and a local rate limit.
- CI (tests, lint, build, no-INTERNET check on the watch), CodeQL, gitleaks, Dependabot, and a signed-release workflow with build provenance.
