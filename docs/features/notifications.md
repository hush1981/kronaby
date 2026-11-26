# Notifications

Phone notifications and incoming calls as watch vibrations; phone-side and watch-side quiet hours.

## App notifications

- Phone-wide: selected launcher apps, 1–3 pulses. Needs notification access; closed-app forwarding needs [background operation](../architecture/connection.md#background-operation).
- Forwarded: importance Default+ (option to include low). Never ongoing, group summaries, local-only, suspended apps, other profiles, own notifications.
- Follow phone DND (default on): suppress when interruption filter ≠ "all".
- Dedup: 128-key in-memory history; repeats, older updates and only-alert-once updates ignored.
- One alert per 5 s globally; extras dropped. No replay after reconnect, restart or quiet hours.
- Delivery: one `vibrator_start` pattern (150 ms pulses, 100 ms gaps). Session, access, DND and quiet hours rechecked before writing; busy states (module, calibration, schedule write) suppress. Failed write → normal disconnect, no retry.

## Incoming calls

- Off by default; requests `READ_PHONE_STATE`. Own 1–3 pulses; shares quiet hours and DND.
- On ringing: pulse every 3 s, max 30 within 90 s, each rechecking state. Stops on answer, end, lost permission, DND, quiet hours, settings change, disconnect. Duplicate broadcasts don't restart it; no catch-up after suspension.
- Doesn't silence calls; see [Quiet ringing calls](phone-controls.md#quiet-ringing-calls).

## Phone quiet hours

Start days + start/end time. A period belongs to its start day and crosses midnight if end < start. End exclusive; no days = paused; equal times rejected. Phone zone, DST-aware. Affects only forwarding and call pulses.

## Watch quiet hours

- `dnd` = `[enabled, startHour, startMinute, endHour, endMinute]`; daily, watch clock, independent of phone quiet hours.
- Shown only if `dnd` is advertised (absent on a captured Sekel map); hidden on display watches.
- Draft Off, 22:00–06:00; can't be read back. Written only on Save/resend, never on connect; stored after write and prefs commit.
- Which watch alerts it silences is unknown.

## Permissions and data

| Feature | Permission |
|---|---|
| App notifications | `BIND_NOTIFICATION_LISTENER_SERVICE` |
| Incoming calls | `READ_PHONE_STATE` |

Listener reads only package, key, post time, flags, ranking; never content or contacts. No numbers or call logs read. Keys in memory only, not logged.

## Limits

Unverified on hardware: delivery, pulse feel, listener lifecycle, SIM setups, `dnd` effect. Android may restrict listeners on low-RAM devices and work profiles.

## Code

- `core/notifications/NotificationPolicy.kt`, `core/schedules/WatchSchedules.kt` (`WatchQuietHours`).
- `android/notifications/`: `WatchNotificationListener.kt`, `NotificationRelay.kt`, `CallAlertRelay.kt`, `PhoneCallStateReceiver.kt`, `NotificationAccess.kt`, `NotificationSettingsStore.kt`, `InstalledAppRepository.kt`.
- `android/schedules/ScheduleController.kt`; `android/ui/notifications/NotificationsScreen.kt`.
- Tests: `NotificationPolicyTest`, `WatchSchedulesTest` (shared); `NotificationRelayTest`, `CallAlertRelayTest`, `ScheduleControllerTest` (Android).
