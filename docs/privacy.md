# Privacy policy

_Last updated: 2026-11-28_

Kronaby Unofficial ("the app") is an independent, open-source companion app for Kronaby hybrid watches. It has no user accounts, no analytics, no advertising and no server of its own. The developer does not receive any data from the app.

## Data stored on your phone

The app stores the following in its private storage on your phone. It is excluded from Android cloud backups and from phone-to-phone transfers.

- Saved watches: names, Bluetooth addresses and reported model, firmware and capabilities
- Your settings: button assignments, watch-face choices, alarms, quiet hours and selected notification apps
- Activity: step counts read from the watch, habit and tally counts
- Location, only if you use these features: places saved with *Remember this place*, and the phone's location recorded when the watch connection is lost unexpectedly (*Lost watch location*)
- Webhook, IFTTT and MQTT settings you enter, including URLs, headers, keys, broker addresses, usernames and passwords. These are stored in plain app storage, not encrypted separately.

## Permissions

All permissions except Bluetooth are optional and requested only when you turn on a feature that needs them.

| Permission | Used for |
|---|---|
| Bluetooth (nearby devices) | Finding and connecting to your watch |
| Location | Scanning for watches on Android 11 and older; *Remember this place* and *Lost watch location* |
| Notification access | Vibrating the watch for notifications from apps you choose; quieting a ringing call. Notification content is not stored or sent anywhere. |
| Phone state | Detecting incoming calls for call alerts. Contacts are not read. |
| Calendar | Only for the dial content Next calendar event: the start time of the next event is read. Titles, places and guests are not read; nothing is stored or sent. |
| Ending calls, call log | Only for the Decline call action. The call log permission is what lets Android report the number of the ringing call; it is used for the optional SMS reply, held in memory while the phone rings and never stored. The call log itself is not read. |
| Do Not Disturb access, audio settings | Find phone, mute/unmute phone |
| Health Connect (write steps) | Exporting step counts to Health Connect when you ask for it |
| Companion device, background, start at boot, wake lock | Keeping the watch connected in the background, if you enable it |
| Alarms & reminders (exact alarms) | Waking the phone on the full hour for the hourly chime, if you allow it |
| Internet | The network features listed below |

## When data leaves your phone

Only when you use these features:

- **Weather, UV and sunrise/sunset:** your city search and the selected city's coordinates are sent to [Open-Meteo](https://open-meteo.com/en/terms).
- **Next departure:** stop searches and journey queries are sent to SL (Storstockholms Lokaltrafik).
- **Webhooks and IFTTT:** the requests you configure, including any credentials, are sent to the addresses you choose. Plain HTTP addresses are sent unencrypted.
- **MQTT:** the messages you configure, including the username and password, are sent to the broker you enter. Without TLS they are sent unencrypted.
- **Opening a saved place** passes its coordinates to the map app you choose.
- **Health Connect:** step counts you export are written to Health Connect on your phone and governed by its settings.
- **Diagnostics:** nothing is sent automatically. If you save or share a diagnostic export, you choose the recipient.

These services receive normal connection information such as your IP address and handle it under their own privacy policies.

## Deleting data

Turn off individual features in the app, or revoke permissions in Android settings. To delete all app data, use Android *Settings → Apps → Kronaby Unofficial → Storage → Clear storage*, or uninstall the app. This does not change settings already written to the watch.

## Children

The app is not directed at children.

## Changes and contact

Changes to this policy are published in this file in the project repository, with the update date above. Questions: open an issue at <https://github.com/jonassjoh/kronaby/issues>.
