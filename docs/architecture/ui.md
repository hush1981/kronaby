# UI conventions

## Navigation

- Main menu: Watch face, Pushers, Notifications, Alarms, Activity, Settings, Help. Hanken Grotesk.
- No app bar, back arrow or drawer; Android Back goes up one level.
- Pages scroll as a whole, open at the top.
- Navigation never changes Bluetooth or watch state.
- Diagnostics (device list, button explorer, cache, log export) is an advanced tool under Settings.

## Editing

- Pages edit a draft. Centred floating Save shows only with unsaved changes.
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
| `CompanionList` | Rows: plain, selector (down chevron), navigation (right chevron), switch |
| `CompanionActions` | Primary buttons, floating Save |
| `CompanionSymbols` | Gesture marks, small symbols |
| `CompanionNavigationTypography` | Main-menu links |
| `NumberStepper` | Bounded numbers, optional step |
| `TimeSetting`, `WeekdaySetting` | Time and weekday pickers |
| `PageEditor` | Draft/save for companion pages |

Module pages: `ModuleTitle`, `ModuleEnabledSetting`, `ModuleModeEntry` in `android/ui/actions/`.

Check contrast, large text, touch targets, labels, narrow screens and TalkBack. No manufacturer logos, photos or screenshots; launcher icon source in `artwork/`.
