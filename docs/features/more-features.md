# More features

Apex and Jaguar support and the features added with it. Most of it is **not yet verified on hardware**; the Apex connection,
button events and basic writes are. Settings live per watch unless noted.

## Watches

| Topic | Behaviour |
|---|---|
| Kronaby Apex (A1003, BT003) | Android 17 sends no MTU callback → 5 s soft wait; GATT timeouts are reported instead of swallowed. The `cap` map declares 24 entries but carries 25, so it is decoded leniently (trailing bytes ignored): main 0–12/0–60, right 0–100 and 1–31 (date), left 0–24 and weekdays, remote data supported. A 0–24-only face shows world time 24-hour automatically. The early `{error: 22}` battery event is buffered until the command map is known. |
| Setup mode | After pairing all hands spin until `{onboarding_done: 1}` (as in joakar/kronaby); sent once per watch on the first connection, and via Watch connection → Finish watch setup. |
| Jaguar Swiss Watch J929/A | Tested model: Jaguar Hybrid Diver Special Edition J929/A. Works: pairing from the app (createBond, retries on status 133), pushers, dials. After pairing the hands may spin until the setup mode ends; the app sends `onboarding_done` once per watch, and on the tested Jaguar the hands stopped by themselves. Use **Set the watch time now** under Watch connection if the time was not set after pairing. |
| Fast response | Pusher events can take up to ~2.5 s, because the watch asks for a 500 ms interval with slave latency 4. After each press the app asks for the high connection priority for one minute; the **Fast response** option keeps it permanently (more watch battery). |
| Connection setup | With the app open, the high connection priority is also requested for the first 20 s of a connection, so subscriptions, capabilities, clock and the first dial write do not crawl at the 500 ms interval. Reconnections in the background are left at the watch's own interval. |
| First setup | Finishes in the background when the app is left (about a minute on the Apex), then disconnects. |
| Pairing | An unpaired watch (bond state none) is paired through Android before connecting; GATT status 133 is retried up to three times. |
| Several watches | One runtime per watch slot (`KronabyApplication.runtimes`, stable slot IDs). Notifications, calls, Tasker commands and phone alerts go to every connected watch; the mirrored phone alarm rings only on the worn one (see Watch schedules); buttons, dials, profiles and titles are per watch. Any slot can be removed. |
| Find watch | Watch connection → Find watch: the watch vibrates (three long buzzes, repeated) for up to two minutes, until a pusher is pressed (that press runs no action) or it is stopped in the app. |
| Diagnostics | Connection steps, GATT status codes, the decoded `cap`, and the previous crash's stack trace are logged, plus why a connection was closed, why Android's background setup failed and why a notification from a selected app was not forwarded (the reason only, nothing about the notification). 1000 lines; a cached command map is not written out again on every connection. |

## Actions

The catalogue is a list of templates: each tap creates a fresh instance; instances live only on a pusher and get
an optional title. A saved instance without a pusher keeps its settings and is listed under **Not on a pusher** on the
Pushers page, where it can be opened, reassigned or removed. Only instances opened from the catalogue and never saved
are dropped.

| Action | Notes |
|---|---|
| Phone Do Not Disturb | Toggles Android DND; 1 pulse = on, 2 = off. |
| Flashlight | Camera torch on/off. |
| Stopwatch / Timer | Phone-side timing (the watch's `stopwatch` command is undocumented). Result on the main hands: hour hand = minutes, minute hand = seconds. Optional live mode updates the hands every second. Timer ends with three vibrations. |
| Dice | d2–d20, result on the hands. |
| Switch dial | Cycles one dial through a list of contents per press; pulses show the position. |
| Stop alarm | Dismisses the phone's ringing alarm and ends the watch's copy of it. With notification access the alarm is found by its notification (category alarm, full-screen intent) and stopped through that notification's own Dismiss button, so the clock app that rings is asked and no app is opened; nothing ringing means nothing is done. Without notification access `AlarmClock.ACTION_DISMISS_ALARM` is sent, which Android may hand to another clock app (Fossify Clock only accepts it for a named alarm). |
| Snooze alarm | Snoozes the phone's ringing alarm through its notification's Snooze button (the first of several buttons) and mutes the watch's copy like Stop alarm. |
| Decline call | Ends the ringing call (`TelecomManager.endCall`, Android 9+, `ANSWER_PHONE_CALLS`). Optionally sends the caller a stored SMS; the number comes from the phone-state broadcast (needs `READ_CALL_LOG`), is held in memory while the phone rings and never stored or logged. A hidden number gets no reply. |
| Time in Morse code | Vibrates the phone's time as four Morse digits (24-hour), one `vibrator_start` pattern per digit; dot length 60–300 ms (default 120). A second press stops it. |
| Camera | Opens the camera app. Experimental: writes `triggers` so the side pushers act as camera shutter (1) — they then stop sending gestures. |
| Next / previous slide | Phone acts as a Bluetooth HID keyboard (Android 9+) for a laptop; sends arrow keys. |
| Emergency | SMS with a map link to the position, or a direct call (`TelecomManager.placeCall`). |
| Macro | Runs several instances in a row with a pause; macros cannot contain macros. |
| Tasker / intent | See [automation](automation.md). |
| Home Assistant | Calls a service (`domain.service`, entity, optional JSON) with the long-lived token from Settings → Home Assistant; entities can be searched. |

Also: the pusher and gesture lists of an action show what is still free (free gestures per pusher, and for each gesture "Free" or the action that has it), **Test now** per action, a grid of all gestures (the standard view of the Pushers page; the list per button is chosen under
Settings → Design), **button profiles** (saved layouts, switched by hand or automatically by weekday/time and
place, checked every 5 minutes), and a home-screen **cheat-sheet widget**.

## Watch face

- Temperature scales: minute marks, printed 0–100 (100 at minute 50), printed 0–30 (full turn).
- World time on a 24-hour subdial (`twentyFourHour`).
- Day progress, year progress and moon phase on a 0–100 scale, worked out on the phone ([watch face](watch-face.md)).
- Home Assistant sensor: a numeric state mapped from "value at 0" to "value at 100" on the printed 0–100 scale, refreshed about once a minute.
- Return-to faces in "Only after temporary displays" offer watch-owned content only; temperature and weather need
  "Managed by this app".
- Home-screen watch: main hands and clock content (time, world time, date, weekday) are worked out on the phone;
  remote data shows the hand as last written. That face is kept per watch (`dial.shown`, saved when it changes, at
  most every 10 minutes for mere value changes, and on disconnect), so every subdial has its hand as soon as the app
  opens. Step progress has no hand: only the watch counts it. A watch without a saved face shows the time only.

## Notifications

- Hand positions per app (hour and minute hand 1–12) and per person (matched against title / conversation name).
- Vibration pattern per app: presets (long, short–long, heartbeat, rising, SOS) or "on,off,on" in milliseconds.
- Text filters per app ("only if it contains", "ignore if it contains"). Titles and text are read only for apps
  with such rules, kept in memory, never logged.
- A notification that arrives while the watch is busy with another write (dial sync, a button action) waits up to
  10 s for it instead of being dropped; only the newest one waits, and one removed on the phone meanwhile is not sent.
- The Notifications page says when the watch is connected only while the app is open, with a shortcut to Android's
  background permission.
- Remind until read (off by default): a forwarded notification vibrates again every 1–30 minutes, up to 1–10 times,
  while it is still on the phone (its removal ends the reminders). A round is left out when forwarding would not
  happen at that moment. Timed in the app's process, so reminders can be late while the phone sleeps. At most
  eight notifications are followed at once.
- Several watches: notifications and calls vibrate only on the worn watch (**Only on the watch being worn**, on by
  default, shared by all watches; the same guess as for the alarm).
- A button profile can limit what reaches the watch: everything, calls only, or nothing. For a profile with a time
  or place rule this applies only while the rule holds; the buttons stay until another profile takes over.
- Stronger vibrations: 400/300 ms pulses and the official "Stronger" `vibrator_config` patterns for the watch's own
  alert slots, written only after the switch was changed.

## Watch schedules

- Quiet hours can follow the phone's Do Not Disturb (00:00–23:59 while DND is on), which also covers Android's Bedtime mode.
- The phone's next alarm can be copied into watch alarm 8 (not rewritten while the watch is ringing that copy); stopping or snoozing a watch alarm can stop or snooze the
  phone's ringing alarm (`alarm` events 4 / 3).
- The watch rings its copy on its own (Apex, firmware 20180911.01.03: `alarm` event 0, about 24 s of `alert` events
  `[0, 1, hour, minute, second]` every 2.5 s, event 2, a pause of a minute, another 24 s, event 5). Observed on that
  watch: neither `vibrator_end` nor a new alarm list ends it (the list written 4 s into the ringing changed nothing).
  When the phone's alarm is stopped or snoozed (its notification goes away, or the Stop alarm action), the alarm is
  therefore taken out of `alert_assign` (`[2, 4, 0]`), so the remaining alerts have no vibration slot, followed by
  `vibrator_end` for the buzz that is running. The slot is assigned again when the watch reports event 5, at the
  latest 150 s after the alarm's minute, and on every connection. Needs notification access when the alarm is
  stopped on the phone. **Not yet verified on hardware** that the alerts are silent without the slot.
- Several watches: the copy rings only on the worn watch (**Only on the watch being worn**, on by default, shared by
  all watches). The watches have no wear sensor; the worn one is the connected watch that moved last (a pusher press
  or a rising `steps_now` count, remembered across restarts). The others are muted as described above when the
  phone's alarm starts (its notification, or the watch's own `alarm` event 0). Without any sign of movement every
  watch rings.
- The copy of the phone's alarm (watch alarm 8) is not listed among the alarms of the Alarms page while it is mirrored: it belongs to the phone's clock app, a removed copy came back with the next change of the phone's alarm. The page names its time under the switch, saving keeps it, and seven alarms remain for the page.
- Step goal 500–30,000 in steps of 500.

## Phone alerts (shared by all watches)

- Watch left behind: alarm notification when Bluetooth reports a link loss and the watch is still away after 2 minutes (never after app-side disconnects). The phone is kept awake for those 2 minutes, so the alarm is not late when it sleeps.
- Phone out of range: the watch itself vibrates twice when it loses the phone (`alert_assign` bit `0x10`, only with `cap` field 27). It cannot tell range loss from any other end of the connection.
- The watch's own alerts get their vibration slots on every connection while this app manages alarms (or mirrors the phone's next alarm), get moving or the step goal, or the phone-out-of-range alert is on (`alert_assign`: get moving one buzz, step goal two, alarm three). Without a slot they stay silent, and nothing else sets them on a watch that never met the official app.
- Drink and move reminders (Settings → Reminders): pulses every 15–240 minutes inside a chosen part of the day, the
  first one an interval after its start. Optionally the main hands point to chosen dial numbers for as long as
  notification hands are shown (display owner `REMINDER`). Silent in the phone's Do Not Disturb; with several
  watches only the worn one is reminded. The move reminder is left out when the watch reported a rising step count
  (`steps_now`) within the last interval. Timed in the app's process: a reminder more than 5 minutes late (the phone
  slept) is left out.
- Low phone battery: three pulses at the threshold while not charging. Android's battery reports are followed only while this alert is on.
- Hourly chime: one pulse on the watch every full hour; silent in watch quiet hours and phone DND. With Android's "Alarms & reminders" consent (`SCHEDULE_EXACT_ALARM`, offered under the switch) an exact alarm wakes the phone on the hour (`ChimeAlarm`, armed again after a restart or update). Without it an in-app timer is used, which stands still while the phone sleeps; a chime more than 2 minutes late is skipped. The log says whether a chime was sent or why not.

## App

- Designs: Original (default, follows system light/dark), AMOLED black, White.
- English and German.
- Quick Settings tile "Watch notifications": forwarding on/off for every watch, with the number of connected watches.
- Settings export/import (all preferences as JSON; contains webhook URLs, MQTT logins, the automation token).
- Copy settings from another saved watch (Settings): replaces the shown watch's buttons, profiles, action settings,
  dials and schedules with the other watch's; step readings, habit history, tally count, the last shown face and the
  lost-watch place stay. Nothing is written to the watch by the copy itself. The app restarts afterwards.
- Activity: a bar chart of the last 14 days of step readings with the goal as a line, and the average of the last
  seven readings.
- Scroll position kept per page; location after connection loss also in the background ("allow all the time").
- The app list of the Notifications page is read in parallel and kept while the app is on screen, so the page opens
  at once on the next visit; unchanged apps are not read again.
