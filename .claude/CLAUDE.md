# CLAUDE.md

The project's coding rules live in AGENTS.md, shared by every coding assistant and by human contributors:

@../AGENTS.md

## Quick reference

- Gradle commands run from `android/` (`cd android`).
- Checks before handing back work: `./gradlew ktlintCheck :shared:jvmTest :androidApp:testDebugUnitTest :androidApp:lintDebug`
- Format: `./gradlew ktlintFormat`, then review the blank lines yourself.
- Debug APK: `./gradlew :androidApp:assembleDebug`. On Windows, `.\build-debug.ps1 -Verify` also bumps the version. Only run it when a new APK is actually wanted, because every run reserves a version number.
- New watch-button module: follow `.agents/skills/add-watch-module/SKILL.md`.
- Feature notes live in `docs/` (index: `docs/README.md`). Update the feature's note, and `android/androidApp/src/main/res/values/information.xml` when permissions, stored data or network use change.

## Never

- Commit APKs, firmware, decompiled code or excerpts from it, or images from the official app or its servers.
- Commit credentials, `local.properties`, `keystore.properties`, keystores, real Bluetooth addresses or watch serial numbers.
- Claim a feature works on hardware from unit tests alone. Say what was verified and how.
