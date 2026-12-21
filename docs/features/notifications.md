# Notifications

## App notifications

- Phone-wide: selected launcher apps, each with a number 1–12 for pulses and hour hand (one `vibrator_start` pattern holds at most 17 entries = 9 pulses; more are sent as two patterns). Closed-app forwarding needs [background operation](../architecture/connection.md#background-operation).
- App list hides apps Android blocks from notifying (Android 13+, target 33+, no `POST_NOTIFICATIONS`); selected apps stay listed.
- Needs notification access: switching on without it opens Android's access settings; the switch is on only with access, rechecked on resume.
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

Listener reads only package, key, post time, flags, ranking; never content or contacts. No call logs read; numbers only for the Decline call SMS reply (see more-features). Keys in memory only, not logged.

## Limits

Unverified on hardware: delivery, pulse feel, listener lifecycle, SIM setups, `dnd` effect. Android may restrict listeners on low-RAM devices and work profiles.

## Code

- `core/notifications/NotificationPolicy.kt`, `core/schedules/WatchSchedules.kt` (`WatchQuietHours`).
- `android/notifications/`: `WatchNotificationListener.kt`, `NotificationRelay.kt`, `CallAlertRelay.kt`, `PhoneCallStateReceiver.kt`, `NotificationAccess.kt`, `NotificationSettingsStore.kt`, `InstalledAppRepository.kt`.
- `android/schedules/ScheduleController.kt`; `android/ui/notifications/NotificationsScreen.kt`.
- Tests: `NotificationPolicyTest`, `WatchSchedulesTest`, `WatchProtocolTest` (shared); `NotificationRelayTest`, `CallAlertRelayTest`, `InstalledAppRepositoryTest`, `ScheduleControllerTest` (Android).

## App number and rules

- Every selected app has one number 1–12: the hour hand points to it and the watch pulses that many times. A newly
  added app takes the lowest free number. Numbers above 9 go out as two patterns one after the other (11 = 6 + 5).
- After the pulses the main hands show the number for *Show hands for* seconds (3–60, default 8) and then return.
  The minute hand is the app's own (0 = 12) unless a rule sets it.
- Rules per app: a name or word with a minute-hand number and a scope (name and text, name only, text only),
  read as plain text or, with *Regular expression* switched on for the rule, as a regular expression. Found
  case-insensitively anywhere in the value, first in the notification's title, conversation title and sub text
  (mail apps name the account there) — a rule equal to one of them before the others — and then in the message
  text without its title. The first rule that fits moves the minute hand. Listed and stored by minute-hand number;
  a new rule takes the lowest free one and is plain text.
- Regular expressions are searched on a thread of their own and given up on after 500 ms (`RuleGuard`), so one
  that backtracks without end cannot hold up the app. The engine cannot be stopped: that search goes on at the
  lowest priority, and the app's regular expressions are left out (its plain-text rules still count) until one of
  its rules is changed. An expression that is not valid is refused when switched on and never fits.
- Rules saved before they could be regular expressions stay plain text.
- Selected apps are listed by their number, lowest first; the order stands still while an app's block is open.
- *Hands point to the app number* (per app, on for a newly added app): switched off, the app only pulses, the
  hands stay on the time and nothing of its notifications is read for rules.
- Settings from before the app number: the pulses are the number, so the watch vibrates as often as before. An app
  with neither hands nor rules set starts with its hands switched off. A rule's own hour hand is gone.
- Titles, sub text and text are read only for apps with rules or a text filter, held in memory, never logged.
