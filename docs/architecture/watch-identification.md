# Watch identification and compatibility

## Sequence

1. Read `2a24` (model) and `2a26` (firmware) if present.
2. Discover command map or load from cache.
3. If both `status_buildinfo` and `map_buildinfo` exist, read each with `[id, []]`, status first. Reply must be `{id: {number: …}}`.
4. Resolve `device_type` and `target_id` (firmware variant) by name via `map_buildinfo`, values from `status_buildinfo`. Non-negative ints or decimal strings.
5. If `cap` exists, read it ([fields](../protocol.md#field-maps)), every connection, cache or not.

Build info can contain serials: decoded in memory only; diagnostics log sizes, field names and numbers, values only for `device_type`/`target_id`.

## Decisions

| Observation | Result |
|---|---|
| `cap` reports dials | Layout and scales from `cap` |
| `cap` malformed | No dial features; diagnostics still work |
| No `cap`, `device_type` 1 | Main dial + one subdial (0–100) |
| No `cap`, `device_type` 2 | Main dial only |
| No `cap`, `device_type` 3 (Apex) | Main dial, subdial 1 = right 0–100, subdial 2 = left weekdays ([victorcrimea](https://github.com/victorcrimea/kronaby), Apex 43 mm fw 20180911.01.03) |
| No `cap`, other/missing type | Unknown; no dial writes |
| Build-info command(s) missing | No identity; reads skipped |
| Fields missing | Partial identity |
| Malformed/contradictory build info | Unknown, invalid; still `READY` |
| GATT failure/disconnect/cancel | Connection closes, no retry |
| `show_view` present | Display watch; dials, alarms, activity, calibration, quiet hours hidden |

- Model/firmware comparisons only via a known mapping table (legacy types above); model string is display-only.
- "Available" = commands exist, not verified.
- Identity cleared on disconnect.

## Metadata cache

Full discovery ~40 s (~20 s/page) + ~3 s per build-info read.

- Key: device key + freshly read model and firmware. Missing/unusable/overlong strings disable caching.
- Cached: command map, build-info field map, valid complete or partial identification. Never failures.
- Not cached: capabilities, status, configuration.
- Changed model, firmware or schema → rediscovery. Same-version firmware swaps aren't detected: Clear cached watch data (disconnected).
- Bad entries fall back to discovery.
- Android: one Properties file per device in `filesDir/watch-metadata`, filename = SHA-256 of device key, atomic temp-file replace, size-limited. No address, name, raw build info or serials. Clearing doesn't touch the watch or bond.

## Code and tests

- `core/connection/`: `WatchSession.kt`, `WatchMetadataCache.kt`, `CommandDiagnostics.kt`.
- `core/compatibility/WatchCompatibility.kt`, `core/dial/DialCapabilities.kt`, `android/persistence/FileWatchMetadataCache.kt`.
- Tests: `WatchCompatibilityTest`, `WatchMetadataCacheTest`, `CommandDiagnosticsTest`, `FileWatchMetadataCacheTest`.
