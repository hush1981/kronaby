# Media control

Button modules sending media keys or volume steps on the phone. Need only the `button` command; nothing sent to the watch.

| Module | Effect |
|---|---|
| Play / pause | `KEYCODE_MEDIA_PLAY_PAUSE` |
| Play / resume | `KEYCODE_MEDIA_PLAY`; never pauses |
| Next / Previous | `KEYCODE_MEDIA_NEXT` / `KEYCODE_MEDIA_PREVIOUS` |
| Volume up / down | One `STREAM_MUSIC` step; on long press repeats every 400 ms |

## How it works

- Down/up pair via `AudioManager.dispatchMediaKeyEvent`; Android picks the active or most recent session.
- Volume hold ends on the same button's release, disable, disconnect, failure or 10 s.
- Active tally mode takes all button events.
- Failures reported; no retry or disconnect. No player info read. No permissions.

## Limits

Unverified on hardware: playback/volume effects, multiple players, screen off.

## Code

- `core/actions/MediaPlayPauseFeature.kt`, `MediaPlayFeature.kt`, `MediaNextTrackFeature.kt`, `VolumeRepeat.kt`.
- `android/modules/media/MediaModules.kt`, `AdditionalMediaModules.kt`; `android/media/AndroidMediaPlaybackControl.kt`.
- Tests: `MediaPlayPauseFeatureTest`, `MediaPlayFeatureTest`, `MediaNextTrackFeatureTest`, `VolumeRepeatTest`, `AdditionalActionsTest` (shared).
