# Watch face

Per-dial content, saved per watch and reapplied on reconnect. Temporary dial shows other content briefly, then restores the saved face.

## Setup

- Nothing is written until a face is saved for that watch; connecting only reads capabilities.
- **Control time and dials** (default on; turning it on again shows the official-app warning). Off: no clock, mode, remote-data or zone writes; Temporary dial and Next departure unavailable; tally still returns to time. One global switch because `comp_def` always carries every dial's mode and modes can't be read back.

## Content

| Content | Dials | Shown as |
|---|---|---|
| Time | Any | Phone zone (default) or chosen IANA zone |
| World time | Any | Zone per dial; with home time set, shows home zone while away. Native dials share one offset; several independent zones use remote hands |
| Date | Main, 0–31 subdial | Mode 0; main dial day 15 → minute 15 |
| Day of week | Weekday subdial | Mode 28 |
| Step progress | Main, 0–100 subdial | Mode 4, vs. watch step goal ([Activity](activity.md)) |
| Temperature | Remote | Air/apparent, °C/°F; 6°/unit or printed 0–100 at 3°/unit; negatives anticlockwise |
| Chance of rain | Remote | Max hourly probability (incl. snow), next hour or rest of day; 2%/minute mark |
| Sunrise/sunset | Remote | City-local time of next event |
| UV index | Main; 0–12/24/60/31 subdial | Current hour (default) or today's max |
| Phone battery | Main, 0–100 subdial | 0% → 0°, 100% → 300° |

- Watch-owned modes run from the watch clock and work disconnected. Date/weekday follow the base clock.
- Remote content needs `remote_data` and `cap` field 4; refreshed every 30 s. Missing, invalid or > 1 h old → normal time, never zero.
- UV: hourly = Open-Meteo mean over the preceding hour, shifted to interval start; daily = `uv_index_max` (includes a passed peak). Angle truncated: /12 on 0–12 (cap 11), /24 on 0–24 (cap 23), /30 on 0–31 (cap 29); 0–60 treated as 0–12. Caps prevent wrap-around. Older capability layout: subdials use 0–12.
- Battery: current battery broadcast read once per sync, only if needed. Invalid → unknown. No permission.

## Temporary dial

Button module: dial, content, duration (1–300 s, default 10). Needs a saved face. Countdown starts after the write; repeat presses don't extend. Owns the display. Timeout, disable, cancel and disconnect restore; after process death, restored on next connection.

## How it works

- `comp_def` modes: time 5, world 1, date 0, steps 4, weekday 28, remote 3 (main) / 10 (subdial 1) / 36 (subdial 2). Unchanged native modes not rewritten.
- `remote_data`: angle pairs up to the last visible remote dial, preserving slot 4 (crown double-press complication).
- `datetime`: local time, plus UTC offset if `cap` field 37. `timezone`: native world-time offset.
- Clock sync on save, connect, Android time/zone change, hourly. 30 s loop refreshes remote data and catches DST; DST changes while disconnected apply on reconnect.
- Only legacy `complications` command → clock sync only. Unknown layouts → no dial writes.
- `DialController`: zones, forecasts, serialized writes, per-watch reconciliation. `DialWriter`: encoding. Each content is a `DialFeature`.

## Weather data

- [Open-Meteo](https://open-meteo.com/en/docs) forecast and [geocoding](https://open-meteo.com/en/docs/geocoding-api); credits Open-Meteo (CC BY 4.0) and GeoNames. Public endpoint is non-commercial.
- Sends search text and city coordinates; phone location never used. City saved; forecasts in memory, reused 1 h, failures retried ≥ 5 min apart. Not logged; failures never disconnect Bluetooth.

## Limits

Remote hands and return to time seen on the Sekel (via tally, Next departure). Content types, subdial scales, world/home time and DST unchecked; see [hardware testing](../hardware-testing.md).

## Code

- `core/dial/`: `DialConfiguration.kt`, `DialCapabilities.kt`, `DialWriter.kt`, `DateDialSupport.kt`, `DayOfWeekDialSupport.kt`, `StepsDialSupport.kt`, `PercentageDialSupport.kt`, `UvDialScale.kt`, `WeatherSnapshot.kt`.
- `core/actions/TemporaryDialFeature.kt`, `TemporaryDialDisplay.kt`.
- `android/dial/`: `DialController.kt`, `DialClock.kt`, `DialPreferences.kt`, `DialPresentation.kt`, `OpenMeteoWeather.kt`, `PhoneBatterySource.kt`.
- `android/modules/dial/TemporaryDialModule.kt`, `android/ui/dial/WatchFaceEditor.kt`, `DialSettingsEditor.kt`.
- Tests: `DialFeatureTest`, `DialSessionTest`, `DialWriterTest`, `DateDialTest`, `DayOfWeekDialTest`, `StepsDialTest`, `UvDialTest`, `PhoneBatteryDialTest`, `TemporaryDialFeatureTest` (shared); `DialClockTest`, `DialPreferencesTest`, `TemporaryDisplayPowerTest` (Android).
