# Kronaby Unofficial

Open-source Android app for Kronaby watches. Talks to the watch directly over Bluetooth. No account, no cloud.

Not affiliated with Kronaby.

**Download:** APK under [Releases](https://github.com/hush1981/kronaby/releases/latest) of this fork (upstream: [jonassjoh/kronaby](https://github.com/jonassjoh/kronaby/releases/latest)). Allow installing from unknown sources on the phone.

## Notes

This has mainly been coded with AI.

Most things are not tested. I've mainly tested features I use myself.

## Features

- Assign actions to the pushers and crown: media, find phone, mute, webhooks/IFTTT, MQTT, tally counter, habit tracker, next SL departure, save location
- Watch face: world time, weather, UV, sunrise/sunset, phone battery, steps, date
- App notifications and call alerts, quiet hours
- Alarms, step goal, Health Connect export, hand calibration
- Optional background connection

What's available depends on what your watch reports.

### More

- **Kronaby Apex** and **Jaguar Swiss Watch J929/A** support: connection on Android 17 (MTU and timeout fixes), dial layout, battery level, pairing of unpaired watches, ending the setup mode (spinning hands) after pairing
- **Fast response** option: keeps the fast Bluetooth interval so pushers react sooner (costs watch battery)
- **Several watches at once** (e.g. Apex and Jaguar), each with its own buttons, dials and profiles
- **Actions:** phone Do Not Disturb, flashlight, stopwatch and timer (optionally live on the hands), dice, switch dial (cycle contents), stop alarm, camera, presentation remote (next/previous slide), emergency SMS or call, macros, Tasker / intent
- **Action catalogue as templates**, titles per action, test button, gesture grid, pusher profiles per pusher, watch profiles switched by time and place, home-screen cheat-sheet widget
- **Watch face:** temperature on 0–30 and 0–100 scales, 24-hour world time, one block per dial
- **Notifications:** hand positions per app and per person, text filters, stronger vibrations
- **Watch:** follow phone Do Not Disturb, copy the phone's next alarm, stopping the watch alarm stops the phone alarm, step goal from 500
- **Phone alerts:** watch left behind, low phone battery, hourly chime on the watch
- **Home Assistant** directly: service calls from a button and a sensor on a dial
- **Automation** from Tasker & co. (vibrate, hands, quiet hours, alarms) with a token
- **Designs:** Original (follows system light/dark), AMOLED black, White; English, German and Swedish
- Custom vibration patterns per app, Quick Settings tile
- **Sent to the watch:** every hand position, vibration and other command of the last 7 days, drawn, with what caused it
- Settings export/import, crash capture in the diagnostics log

Details: [docs/features/more-features.md](docs/features/more-features.md).

## Supported watches

- Kronaby Sekel (A1000-1600)
- Kronaby Apex (A1003)
- Jaguar Swiss Watch J929/A

Firmware and phones tested: [docs/hardware-testing.md](docs/hardware-testing.md).

Other models using the same protocol should work, at least partly. [Hardware reports](https://github.com/jonassjoh/kronaby/issues/new/choose) welcome.

Hybrid watches from these brands work at least partially, or may work:

- Festina Connected
- Lotus Connected
- Jaguar Connected

## Build

Needs JDK 21 and the Android SDK (platform 36).

```sh
cd android
./gradlew :androidApp:assembleDebug
./gradlew ktlintCheck :shared:jvmTest :androidApp:testDebugUnitTest :androidApp:lintDebug
```

Release builds are signed if `android/keystore.properties` exists (see `keystore.properties.example`).

In this fork, every push to `main` builds and tests the signed APK on a self-hosted runner and publishes a GitHub release when `versionName` is new (`.github/workflows/fork-release.yml`).

## Layout

```
android/      Gradle project
  androidApp/ Android app: UI, Bluetooth, modules
  shared/     Protocol and feature logic, no Android APIs
docs/         Architecture, protocol, features
```

## Thanks

Earlier protocol work: [joakar/kronaby](https://github.com/joakar/kronaby), [victorcrimea/kronaby](https://github.com/victorcrimea/kronaby).

## Licence

[GPL-3.0](LICENSE)
