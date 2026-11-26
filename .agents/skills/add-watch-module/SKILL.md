---
name: add-watch-module
description: Add a new Kronaby Unofficial watch-button module with shared feature logic, Android integration, per-watch settings and focused verification. Use when adding or extending modules in this repository.
---

# Add a watch module

Read `AGENTS.md` and `docs/architecture/overview.md` first. Code, documentation and initial UI copy are English; UI text belongs in string resources. Keep Android APIs out of shared code.

## Choose the smallest concrete feature

Use `MediaPlayPauseFeature` as the example for a direct phone action, and `TallyCounterFeature` for an interactive mode with watch display/lifecycle cleanup. Do not copy tally state, hand control, recovery markers or feedback into a direct action.

Reuse `CommandWatchFeature` for discovered-command availability and exact assignment matching. Inject platform behavior through a small shared interface, as with `MediaPlaybackControl`. Keep mode state and settings in feature-specific types. If new watch packets are needed, establish and document protocol evidence before implementing them; never invent IDs or infer support from model names.

## Integration checklist

For watch displays, reuse the installed `DialController` through composition. It is the serialized owner of production main-hand writes, temporary dial frames and saved-face restoration. Use its `WatchHandDisplay` boundary for a module that only needs main-hand display and restoration. `DialWriter` owns packet encoding; `rotatingHands` supplies stepped animation frames. Do not write competing display packets directly from Android modules. Keep the module active through restoration, use `ModuleTask` for cancellable temporary modes, and use `syncModuleDisplay` when durable recovery markers are needed. Clear recovery only after the complete saved face is restored. Test suspended cleanup and foreign-owner rejection.

1. Add a stable identity to `WatchAction` in `android/shared/.../actions/ActionAssignment.kt`. Original names are persisted; do not rename them. WatchAction is a validated identity with a base and optional copy number. Accept the injected identity in module/feature constructors so copies remain independent.
2. Implement the feature under `android/shared/src/commonMain/kotlin/io/github/jonassjoh/kronaby/core/actions/`. Declare required `WatchCommand` values. Keep pure state transformations separate from platform effects.
3. Implement the Android `WatchModule` contract and add one identity-aware factory entry to `android/modules/ModuleCatalogue.kt`, the sole production list of concrete modules. Bind a fresh shared feature per session. `FeatureRegistry` receives instances and applies central Enabled filtering; feature implementations never repeat Enabled checks. Active-mode ownership includes the exit gesture. Do not replay a consumed event into another module.
4. Keep Android adapters, event handling and feature-specific lifecycle work inside the module integration. Use `ModuleEnvironment.execute` for app actions and queued effects; the host owns readiness, disconnect and central eligibility. Check busy state and feature-specific prerequisites. Catch phone platform action failures without disconnecting Bluetooth. Do not add concrete module branches or accessors to `WatchRuntime` or `FeatureRegistry`. Do not retry side effects blindly or claim that dispatch confirms an effect.
5. Reuse per-watch `ModuleEnablement`, `updateActionAssignment`, `AssignmentCodec` and `WatchActionStore.saveModuleConfiguration`. Supply a typed module-owned codec through `ModuleConfiguration`/`ModulePreferenceWriter` so assignments, Enabled and settings share one edit. Feature-specific keys and durable recovery markers belong in the module, not the common store. Use the provided module-scoped store; copies must not access original settings or share display ownership. The generic host provides Duplicate/Remove and scoped lifecycle cancellation. Preserve existing settings and other bindings. Unassigned removes one binding, not the module or its settings.
6. Reuse `ModuleDraft`, `ModuleDraftSaver`, shared assignment rows and `ModuleEnabledSetting`. Supply labels and optional module settings/mode/recovery content through `WatchModule` and its typed `ModuleEditor`. Keep saveable feature-specific drafts inside that editor. Common screens route through the installed catalogue; do not add per-module routing, state fields or Save branches to `KronabyScreen`, `AssignmentScreens`, `SettingsScreen` or `LabState`. Existing assignment rows must open the correct module.
7. Put all UI copy in `android/androidApp/src/main/res/values/strings.xml`. Reuse shared UI components, including NumberStepper for bounded numbers. Show invalid-input and assignment-conflict warnings as concise Save-time toasts; retain only necessary setup/recovery information. Avoid media/content/identifier logging.
8. Add focused tests using a fake command client/platform adapter: matching and nonmatching assignments, unknown/release events, missing commands, central disabled filtering, active-mode ownership and failure without retries. Extend persistence tests for round trips with old and new action identities. Preserve tally regression tests.
9. Update feature documentation with behavior, limits, official API/protocol sources and a physical verification checklist. Unit tests do not prove handset/watch effects.

## Verify and deliver

From `android/`, run `./gradlew.bat ktlintFormat` and review logical grouping. Run `ktlintCheck`, `:shared:jvmTest`, `:androidApp:testDebugUnitTest` and `:androidApp:lintDebug`. For a new debug APK use `./build-debug.ps1 -Verify` (optionally `-Offline`); this reserves a new version and retains a versioned APK. Never assemble a delivery APK directly. Use the existing local JDK/SDK/cache environment if configured; do not change pinned dependencies as part of a routine module addition.

Report the user-facing action, reusable code, checks and versioned APK. State physical verification limits explicitly. Keep the skill aligned with the actual implementation when module infrastructure changes.
