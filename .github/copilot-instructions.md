# Copilot instructions

Follow the coding rules in [AGENTS.md](../AGENTS.md) at the repository root. Contribution and evidence rules are in [CONTRIBUTING.md](CONTRIBUTING.md).

Key points:

- Kotlin Multiplatform: protocol and feature logic in `android/shared/` without Android APIs; Android code in `android/androidApp/`.
- Discover watch command IDs at runtime; gate features on reported commands and capabilities, never on model names.
- UI text in `android/androidApp/src/main/res/values/strings.xml`, in English.
- Never log notification content, contacts, phone numbers, locations or secrets.
- Run from `android/`: `./gradlew ktlintCheck :shared:jvmTest :androidApp:testDebugUnitTest :androidApp:lintDebug` before proposing changes.
