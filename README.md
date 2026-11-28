# Kronaby Unofficial

Open-source Android app for Kronaby watches. Talks to the watch directly over Bluetooth. No account, no cloud.

Not affiliated with Kronaby.

**Download:** APK under [Releases](https://github.com/jonassjoh/kronaby/releases/latest). Allow installing from unknown sources on the phone.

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

## Supported watches

Tested on a Kronaby Sekel (A1000-1600). This fork adds the Kronaby Apex (BT003, e.g. Apex 43 mm A1003-7632, firmware 20180911.01.03), whose protocol is documented by [victorcrimea/kronaby](https://github.com/victorcrimea/kronaby). Other models using the same protocol should work, at least partly. [Hardware reports](https://github.com/jonassjoh/kronaby/issues/new/choose) welcome.

## Build

Needs JDK 21 and the Android SDK (platform 36).

```sh
cd android
./gradlew :androidApp:assembleDebug
./gradlew ktlintCheck :shared:jvmTest :androidApp:testDebugUnitTest :androidApp:lintDebug
```

Release builds are signed if `android/keystore.properties` exists (see `keystore.properties.example`).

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
