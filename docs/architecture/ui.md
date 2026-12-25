# UI conventions

## Navigation

- Main menu: Watch face, Pushers, Notifications, Alarms, Activity, Settings, Help.
- No app bar, back arrow or drawer; Android Back goes up one level.
- Pages scroll as a whole, open at the top.
- Navigation never changes Bluetooth or watch state.
- Watch connection (Settings → Tools, and "add watch"): status, likely watches, search; other Bluetooth devices in a dialog. Diagnostics (protocol details, cache, log), Sent to the watch (history of all commands) and Button test are separate pages under Tools.

## Editing

- Pages edit a draft. Centred floating Save shows only when the draft differs from the saved value; a never-saved default is not a change. A successful save toasts "Saved".
- The save bar animates its reserved height with the slide, so content never jumps when it hides.
- Back with unsaved changes toasts once and stays; a second Back within 3 s discards and leaves.
- Validate on Save; invalid input → short toast, Save stays tappable. No permanent validation text.
- Bounded numbers: `NumberStepper`, never dropdowns. Finite choices: selectors.
- Opening a module's mode with unsaved changes → save-first toast.
- UI text only what's needed to use the feature; details go in docs.
- Strings: `android/androidApp/src/main/res/values/strings.xml`; help/privacy: `information.xml`.

## Components (`android/ui/designsystem/`)

| Component | Use |
|---|---|
| `CompanionTheme` | Colours, type (Hanken Grotesk, Newsreader), spacing |
| `CompanionPage` | Scrolling page, section labels |
| `CompanionList` | Rows: plain action (no icon), `CHEVRON_DOWN` (dialog, picker or dropdown on the same screen), `CHEVRON` (opens another screen or app), switch |
| `CompanionActions` | Primary buttons, floating Save |
| `CompanionSymbols` | Gesture marks, small symbols |
| `CompanionNavigationTypography` | Main-menu links |
| `NumberStepper` | Bounded numbers, optional step |
| `TimeSetting`, `WeekdaySetting` | Time and weekday pickers |
| `PageEditor` | Draft/save for companion pages |

Module pages: `ModuleTitle`, `ModuleEnabledSetting`, `ModuleModeEntry` in `android/ui/actions/`.

- Check contrast, large text, touch targets, labels, narrow screens and TalkBack.
- No manufacturer logos, photos or screenshots; launcher icon source in `artwork/`.
