# Contributing

## Issues

Include app version, watch model and firmware (Settings → Tools → Diagnostics), phone and Android version, and what happened. Review a diagnostic export before attaching it.

"Feature X works on model Y, firmware Z" is a useful report too.

## Pull requests

- Run (from `android/`) `./gradlew ktlintCheck :shared:jvmTest :androidApp:testDebugUnitTest :androidApp:lintDebug` first.
- One change per PR. Say what you tested it on, or that it's untested on a watch.
- Coding rules are in [AGENTS.md](../AGENTS.md). New button module: [.agents/skills/add-watch-module](../.agents/skills/add-watch-module/SKILL.md).
- New dependency: add its licence notice (`verifyThirdPartyNotices` checks it).

## Don't commit

- APKs, firmware, decompiled code, or images from the official app or its servers
- Keys, credentials, personal data, real Bluetooth addresses or serial numbers

Contributions are licensed under [GPL-3.0](../LICENSE).
