# Notifications

Phone notifications and incoming calls as watch vibrations; phone-side and watch-side quiet hours.

## App notifications

- Phone-wide: selected launcher apps, 1–9 pulses (one `vibrator_start` pattern holds at most 17 entries). Closed-app forwarding needs [background operation](../architecture/connection.md#background-operation).
- App list hides apps Android blocks from notifying (Android 13+, target 33+, no `POST_NOTIFICATIONS`); selected apps stay listed.
- Needs notification access. Turning the switch on without it opens Android's access settings; the switch is on only with access, rechecked on resume.
- Forwarded: importance Default+ (option to include low). Never ongoing, group summaries, local-only, suspended apps, other profiles, own notifications.
- Follow phone DND (default on): suppress when interruption filter ≠ "all".
- Dedup: 128-key in-memory history; repeats, older updates and only-alert-once updates ignored.
- One alert per 5 s globally; extras dropped. No replay after reconnect, restart or quiet hours.
- Delivery: one `vibrator_start` pattern (150 ms pulses, 100 ms gaps). Session, access, DND and quiet hours rechecked before writing; busy states (module, calibration, schedule write) suppress. Failed write → normal disconnect, no retry.

## Incoming calls

- Off by default; requests `READ_PHONE_STATE`. Own 1–9 pulses (at most 2.15 s, within the 3 s repeat); shares quiet hours and DND.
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
- Tests: `NotificationPolicyTest`, `WatchSchedulesTest`, `WatchProtocolTest` (shared); `NotificationRelayTest`, `CallAlertRelayTest`, `InstalledAppRepositoryTest`, `ScheduleControllerTest` (Android).

## Hand positions per app and per person (fork)

Per selected app: hour and minute hand numbers 1–12 (0 = off). After the pulses the main hands point there for
*Show hands for* seconds (3–60, default 8), then the saved face returns. Per-person rules: a name is matched against
the notification title and conversation title (exact first, then "contains"); a match overrides the app's hands.
Titles are read only for apps that have person rules, held in memory, never logged. Unverified on hardware.
