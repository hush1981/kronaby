# Hand calibration

Settings → Tools → Hand calibration: Start, move each hand to 12 (−10/−1/+1/+10), End. End keeps the adjustments.

## How it works

- `recalibrate` `true`/`false` enters/leaves calibration.
- Move: `recalibrate_hand` = `[face, hand, steps]`, else `recalibrate_move` = `[face * 2 + hand, steps]`. Face 0 = main, 1–2 = subdials; hand 1 = minute, 0 = hour (one-hand faces: 0). Steps are protocol units.
- After End: clock and saved-face sync (none if no saved face).
- Needs `recalibrate`, a move command, no `show_view`, and a reported layout of 1–3 faces × 1–2 hands.

## Ownership and interruptions

- Owns the connection; one pending write. Everything else waits.
- Leaving the page or 2 min idle (app policy) requests End, after any pending move.
- Disconnect, transport failure or watch switch cancels; no retries.
- **Exit watch calibration mode** sends `false` after reconnect whenever `recalibrate` exists.
- Nothing stored; offsets live on the watch.

## Limits

Never sent to a real watch: direction, step size and watch-side timeout unknown. Process death leaves the watch in calibration until the explicit exit.

## Code

- `core/calibration/HandCalibration.kt`, `core/dial/DialCapabilities.kt`.
- `android/calibration/CalibrationController.kt`, `android/ui/calibration/CalibrationScreen.kt`.
- Tests: `HandCalibrationTest` (shared); `CalibrationControllerTest` (Android).
