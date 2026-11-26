# Roadmap

Not built yet, unordered. Rule for all: gate on discovered commands and capabilities; never overwrite watch settings from an empty local copy.

- Camera remote via the stock camera app. `triggers` sets both side buttons at once (`[top, bottom]`; 0 events, 1 camera, 2 HID media) and can't be read back, so it needs button-mode ownership, restore of the other button, Android HID pairing validation and hardware testing. No blind `triggers` write, key injection or accessibility hacks.
- Advanced command console in Diagnostics: named command + structured MessagePack payload (raw hex labelled), preview before explicit send, no auto-replay, flag destructive commands, redact secrets in history.
- Home Assistant and Tasker integrations on top of [webhooks](features/webhooks.md).
- Notification filters by contact and message text.
- VoIP call alerts; simultaneous and multi-SIM call handling.
- Editable `alert_assign`, after an import/ownership policy exists.
- Read alarms from the watch; one-off alarms.
- Custom Get moving intervals once other `stillness` values are understood.
- Hourly steps, charts, longer history; export previous days to Health Connect.
- More subdial modes.
- Dial config for watches with only the combined `complications` command, without losing crown settings.
- Calibration for legacy layouts without hand counts; handle the watch's calibration timeout.
- Optional foreground-service mode for phones where companion background is unreliable.
- Background location capture for lost-watch location (separate permission).
- Live switching between saved watches; several watches at once.
- Follow a watch whose Bluetooth address changes.
- Explicit unpair/reset flow.
- Next departure for other regions (most need API keys or billing).
- iOS app on the shared core.

Out of scope: firmware updates (use the official app), accounts/cloud/backend, Walk Me Home and Distress.
