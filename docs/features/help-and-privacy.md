# Help, privacy and licences

Offline information screens; no watch or permission needed.

## Help and setup

From main menu and Settings. Shows connection state and links to screens for connecting, faces, pushers, notification access, quiet hours, recovery, background setup, gestures and diagnostics.

## Privacy and data

Settings → Privacy and data must describe the build: private storage, backup disabled, unencrypted webhook credentials; each permission's use; network (Open-Meteo, SL, user webhooks/IFTTT); map hand-off only on tap; diagnostics in memory, shared on request; forgetting a watch ≠ clearing storage, and neither resets the watch or deletes external data. No account or analytics.

Text: `android/androidApp/src/main/res/values/information.xml`. **Update it when permissions, stored data, exports or network use change**; keep [privacy.md](../privacy.md) consistent.

## Third-party licences

- Nine notice documents cover all debug/release runtime components (75 at time of writing), OkHttp's Public Suffix List and two OFL-1.1 fonts (Hanken Grotesk, Newsreader).
- `android/androidApp/src/main/assets/notices/inventory.json`: coordinate → document, plus SHA-256 of every document and font.
- `:androidApp:verifyThirdPartyNotices` checks runtime configurations, fonts and hashes; runs in `preBuild` and `check`. Proves completeness, not legal correctness.

### Updating notices

1. From `android/`: `./gradlew :androidApp:writeThirdPartyInventory` → `android/androidApp/build/notices/runtime.tsv` (local paths; never commit).
2. Per new/changed artifact read the POM and embedded `LICENSE`/`NOTICE`/`COPYING`, including inside AARs/JARs. Keep copyright lines.
3. No embedded text → use upstream's licence; never assume.
4. Fonts: check name-table licence records; include full text. New font or licence family → add to `NoticeDocument`.
5. Update document, coordinates and hashes in `inventory.json` together.
6. Run `verifyThirdPartyNotices`, `ktlintCheck`, `lintDebug`.

## Limits

Not reviewed visually, with large text, TalkBack, or against a real watch.

## Code

- `android/ui/settings/InformationScreens.kt`, `android/androidApp/src/main/res/values/information.xml`.
- `android/androidApp/src/main/assets/notices/`, `android/androidApp/src/main/assets/licenses/`.
- `android/androidApp/build.gradle.kts`: `writeThirdPartyInventory`, `verifyThirdPartyNotices`.
