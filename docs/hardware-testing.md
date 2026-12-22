# Testing on a real watch

## Hardware so far

| Watch | Firmware | Phone | Tested |
|---|---|---|---|
| Sekel A1000-1600 | 20170502.01, 20180515.01 | Android 16 | See below |
| Apex 43 mm A1003 (BT003) | 20180911.01.03 | Android 17 | Connection, pushers, `cap` decoding, dials, flashlight, stronger vibrations (contributor) |
| Jaguar Hybrid Diver J929/A | 20201125.01.03 | Android 17 | Pairing from the app, pushers, dials, two watches at once with the Apex (contributor) |

Sekel: firmware **20170502.01** has 74 commands, **20180515.01** (via official-app update) has 83. No `device_type`/`target_id` in build info; on 20180515.01 layout comes from `cap`.

Confirmed on the Sekel:

- Bonded connect; discovery on both firmwares and after the update; cache hit (~5 s vs ~40 s); build-info decode.
- Single vibration; two-pulse feedback (with a longer pause than the current 100 ms).
- Tally hands (led to the current hour-hand scale).
- Next departure hands and face restore (found the loading-frame and screen-off timing bugs, both fixed).
- Buttons on 20180515.01: every gesture on all three buttons, except ultra long (crown only). On 20170502.01: only top/bottom presses and plain long press; crown silent (maybe official-app config).

## How to test

1. Install a debug build ([README](../README.md#build)). Stop the official Kronaby app or revoke its Nearby devices permission; it reacts to the same buttons (crown ultra long = Find Phone).
2. Note watch model, firmware (Settings → Tools → Diagnostics), phone, Android version.
3. Connect in the foreground; wait for "Connected and ready".
4. Watch connection: **Vibrate to test**, then Settings → Tools → **Button test** for each gesture/button. A dash = not observed, not unsupported.
5. Reconnect: log should report the map from cache. **Clear cached watch data** (disconnected) forces discovery.
6. Test with the app open, then screen off with background on.
7. Record expected vs observed; "GATT write completed" is not "the watch did it".

Diagnostics log: last 1000 entries, memory only; with **Keep the log for 24 hours** the last day (at most 30,000 entries) in the app's private storage, read back after a restart and removed when switched off. **Log the traffic with the watch** off leaves out TX/RX, completed writes and events. Export includes command map, sent packets, raw events, model, firmware, profile; excludes names, addresses, serials, notification content, coordinates, steps. Packets may contain alarm times: **review before attaching**.

## Reporting

[Hardware report](https://github.com/jonassjoh/kronaby/issues/new/choose) or [Contributing](../.github/CONTRIBUTING.md#issues): model, firmware, phone, Android version, results. No addresses or serials.

## Needs physical verification

| Feature | To verify |
|---|---|
| [Connection](architecture/connection.md) | Background screen-off/app closed; recovery after reboot, process death, BT toggle, range loss, Doze; retry schedule; switching watches |
| [Watch face](features/watch-face.md) | Each content type per dial; scales; DST/zone; each Watch face control mode with the official app installed; Main dial only lock leaves small dials untouched (shorter `comp_def`); Temporary dial timing |
| [Tally counter](features/tally-counter.md) | All controls; range loss; rapid input; Vibrate on input; long idle |
| [Media control](features/media-control.md) | Real players; volume repeat; screen off |
| [Phone controls](features/phone-controls.md) | Find my phone under DND; ringer toggle; call silencing across dialers |
| [Next departure](features/next-departure.md) | Screen-off duration; delay/error pulses; subdials; cancelled trips |
| [Habit tracker](features/habit-tracker.md) | Date and zone changes |
| [Location](features/location.md) | Permissions, providers, range-loss capture |
| [Webhooks](features/webhooks.md) | 150/100 ms feedback; screen-off requests; IFTTT |
| [Notifications](features/notifications.md) | Delivery, pulses; DND, quiet hours; calls; listener lifecycle; watch `dnd` |
| [Alarms](features/alarms.md) | Firing, snooze, dismiss; empty list; Get moving |
| [Activity](features/activity.md) | Counts; four-field replies; goal; 7-day import; Health Connect |
| [Hand calibration](features/hand-calibration.md) | Everything (never sent) |
| [Help and privacy](features/help-and-privacy.md) | Visual, large text, TalkBack |
