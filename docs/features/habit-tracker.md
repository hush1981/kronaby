# Habit tracker

Button module that counts completions per day against a phone-side goal.

## How it works

- Settings per module copy: name (≤60 chars), daily goal (1–1,000, default 8). Each copy has its own triggers and history.
- Each matching button event = +1, whatever the gesture. App's "Record a completion" needs a ready watch and enabled module.
- Days follow the phone's local calendar; dates with zero completions aren't stored. Page shows up to 31 dates.
- Count may exceed goal; capped at 100,000.
- Durable commit before UI update; on failure previous counts kept. Corrupt history is ignored and restarted.
- Goal doesn't touch the watch step goal or dials.

## Data

No permissions. Per-watch private storage; not logged or uploaded.

## Limits

Unverified on hardware: watch gestures, date/zone changes, screen-off use.

## Code

- `core/actions/HabitLog.kt`, `PhoneActions.kt`.
- `android/modules/habit/HabitTrackerModule.kt`, `HabitPreferences.kt`.
- Tests: `QuietPlaceHabitTest` (shared); `HabitPreferencesTest` (Android).
