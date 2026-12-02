# AGENTS.md

Coding rules for this repository, for AI coding assistants and human contributors alike. Android is the initial delivery target; preserve the portable core for a later iOS implementation.

## Repository map

| Path | Contents |
|---|---|
| `android/shared/src/commonMain/kotlin/.../core/` | Portable core, no Android APIs: `protocol/` (MessagePack, commands, events), `connection/` (session, command discovery, metadata cache), `actions/` (feature logic and registry), `dial/`, `schedules/`, `notifications/`, `calibration/`, `compatibility/` |
| `android/shared/src/commonTest/` | JVM-run tests for the core |
| `android/androidApp/src/main/kotlin/.../android/` | `app/WatchRuntime.kt` (owns Bluetooth, session and module binding), `bluetooth/` (GATT transport, companion device, background), `modules/` (one folder per button module, `ModuleCatalogue.kt` registers them), `ui/` (Compose screens, `designsystem/` for shared components), `persistence/`, `notifications/` |
| `android/androidApp/src/main/res/values/` | All UI strings; `information.xml` holds the in-app help and privacy text |
| `android/androidApp/src/main/assets/notices/` | Third-party licence notices, checked by `verifyThirdPartyNotices` |
| `docs/` | One design note per feature (index: `docs/README.md`) |
| `.agents/skills/add-watch-module/` | Step-by-step skill for adding a button module |

## Commands

- Run Gradle from `android/`.
- All checks: `./gradlew ktlintCheck :shared:jvmTest :androidApp:testDebugUnitTest :androidApp:lintDebug`
- Format: `./gradlew ktlintFormat`
- Debug APK: `./gradlew :androidApp:assembleDebug`. On Windows, `.\build-debug.ps1 -Verify` runs the checks and bumps the version.
- Unit tests are plain JVM tests: no emulator, Robolectric or device needed. Hardware behaviour can only be verified on a real watch; say so when handing back work.

## Language and structure

- Write code, comments, documentation, logs and initial UI text in English. Keep UI strings in localization resources.
- Use Kotlin Multiplatform for shared protocol codecs, compatibility rules and feature logic, with Android delivered first and Jetpack Compose for its UI. Keep Android APIs out of shared code. Use platform-specific Bluetooth, permissions and background integration behind explicit interfaces. Future iOS UI sharing remains a separate decision. Check current official documentation and compatibility before changing pinned SDK/build versions or libraries.
- Separate BLE transport, MessagePack codecs, compatibility decisions, feature logic, persistence and UI. Test codecs and compatibility without Android or hardware.
- Deliver small feature increments; avoid abstractions for hypothetical devices.
- Evaluate existing maintained libraries before implementing standard formats or common infrastructure. Document any custom implementation's scope and reason; do not treat a prototype codec as a required protocol component.
- Keep protocol names in typed definitions and meaningful limits/defaults in named constants or policy objects. Avoid scattered string literals and unexplained values. Keep standard wire-format markers in the codec where they are defined by the format; do not turn every literal into an unrelated global constant.

## Kotlin style

- Follow the [official Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html) as the primary style guide. Kodeco's guide is a useful reference, but its tutorial-focused variations are not a second competing standard.
- Use four spaces, no tabs, descriptive names, explicit imports and a preferred line limit of 120 characters. Allow longer URLs and test data when wrapping would harm readability.
- Use a single blank line to separate logical steps within functions, such as validation, preparation, execution and result handling, and to separate distinct declarations. Keep closely related statements together; avoid both dense uninterrupted blocks and blank lines after every statement. Formatting tools do not replace this readability judgment.
- Prefer immutable values and explicit state models. Avoid `!!` in production code; handle absent values at boundaries. Use comments to explain protocol evidence and decisions rather than restating code.
- Use Android Studio's Kotlin style preset, the checked-in `.editorconfig` and the pinned ktlint formatter via `ktlintFormat`/`ktlintCheck`. Keep Compose-specific naming conventions where required by its API conventions.

See [architecture overview](docs/architecture/overview.md) for module boundaries. Android is the only initial delivery target; shared code must remain independent of Android APIs.

## Protocol and compatibility

- Discover command IDs dynamically. Keep capability field numbers distinct from command IDs.
- Gate features on discovered commands and capabilities, not hard-coded model or firmware comparisons. Model-specific rules are allowed only when backed by a mapping table from the official app; record its source. Keep the evidence scope and physical verification status separate from feature availability.
- Validate payload shapes, ranges and response types. Preserve unknown fields/events for diagnostics without treating them automatically as supported features or fatal errors.
- Select legacy behavior through explicit discovery/profile rules. Do not infer identity from a display name or temporary default profile.
- Centralize support decisions with a reason and evidence scope. Distinguish unsupported, unknown, expected and physically verified behavior.
- Distinguish attempted writes, completed GATT writes, decoded responses and observed physical effects.

## Connection and state

- Use one owner of the GATT connection and a serialized operation queue. Define cancellation, timeouts and retries per operation.
- Separate GATT connection from protocol readiness. Cancel pending jobs on disconnect and prevent competing reconnect attempts.
- Do not blindly retry writes with side effects. Reconcile durable configuration separately from transient notifications/calls.
- Persist identity and configuration, not assumed connection state. An empty local database must not silently clear watch settings.
- Keep intentional disconnect stopped until a defined user or recovery action restarts it.

## UI components and validation

- Reuse existing UI components. Use the shared NumberStepper for bounded numeric inputs; do not use dropdowns for entering numbers. Use selectors for finite choices such as HTTP methods.
- Validate user input when Save is pressed and show a concise toast for invalid data. Keep Save actionable so the user can discover the error. Avoid permanent validation paragraphs and redundant lifecycle or implementation explanations. Retain only information needed to configure or use the feature.

## Writing

Keep all texts concise: UI strings, docs, code comments, commit messages and PR descriptions.

- UI: a description is optional. Write one only if the user needs it to decide or to avoid a surprise. Don't state what the title already implies. Avoid timings, intervals, protocol and how it works. Good: "Uses more watch battery.", "Overwrites watch alarm 8."
- Docs: facts, limits and evidence in short bullets. No introductions, summaries or selling.
- Comments: explain why, not what the code does.
- Commits and PRs: what changed and what was verified, in a few lines.
- If something needs a lot of explaining, simplify the feature or ask instead of adding text.

## User control and diagnostics

- Normal connection must not factory-reset, unbond, recalibrate or overwrite alarms. Use explicit user actions for configuration changes.
- Every implemented module exposes the shared per-watch Enabled setting. The central registry/dispatcher filters disabled modules before delegation; individual modules must not duplicate Enabled checks. Disabling preserves configuration and safely exits an active mode through host-owned lifecycle cleanup. Unassigned removes a pusher binding without deleting its module or settings.
- Temporary watch-face features must expose a saved display duration per watch/module copy, using the shared duration range and NumberStepper. Start the countdown after the result is displayed. Interactive tally mode is explicitly exempt and exits manually (user decision, 2026-11-11).
- Request permissions when needed; explain unavailable behavior and recovery actions.
- Exclude notification bodies, contacts, phone numbers, location and secrets from logs by default. Support redaction of device identifiers in exports.
- Keep credentials out of source control/logs. Let users review webhook destinations and exported diagnostics.

## Evidence and verification

- Implement from documented findings. Record evidence in the docs as observed protocol behavior, captures, firmware version and hardware results, with the evidence level of each finding.
- Never commit APKs, firmware, reverse-engineered vendor code, or excerpts or identifiers taken from such code.
- Add meaningful packet/compatibility tests for new formats and variants. Include malformed responses, command-map termination, unknown events and reconnection races where relevant.
- Use focused hardware checks for physical effects and background operation. Record model/type, firmware, handset/OS, expected result and observed result.
- Run checks appropriate to the change. Unit tests and static analysis do not establish physical verification.

## Delivery

- Use `build-debug.ps1` for each new debug APK. It increments the minor version and versionCode before building and keeps a versioned APK in `build/outputs/`. Use `-Verify` for delivery checks. Compilation/style-only checks do not reserve a new app version.

- Keep increments reviewable and runnable; document requirements and limitations.
- Exclude APKs, firmware, reverse-engineered vendor code, personal captures, identifiers and credentials from releases and site bundles.
- Broaden feature/platform support only with recorded compatibility rules and evidence.

