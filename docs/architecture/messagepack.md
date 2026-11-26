# MessagePack

Standard MessagePack; Kronaby semantics live in protocol code ([protocol](../protocol.md)).

- **Encode**: pinned [`kotlinx-serialization-msgpack`](https://github.com/esensar/kotlinx-serialization-msgpack) (`com.ensarsarajcic.kotlinx:serialization-msgpack`, MIT, [notice](../features/help-and-privacy.md#third-party-licences)). Build Kotlin values (`mapOf(commandId to listOf(150))`), never headers by hand. Use lists for arrays; `ByteArray` encodes as binary.
- **Decode**: bounded decoder in `core/protocol/MessagePack.kt`: nil, bool, int, UTF-8 string, array, map. Ints normalized to `Long`.

## Why not the library for decoding

- `kotlinx-serialization-msgpack` 0.6.1 silently keeps the last duplicate map key and ignores trailing data, undetectably. Fixint and int32 keys decode to different types.
- `msgpack-java` is JVM-only.

The decoder rejects floats, bin/ext, ints beyond signed 64-bit, unsupported or duplicate keys, invalid UTF-8, trailing data, and oversize/overdeep values. Rejected events keep raw bytes in diagnostics. Don't grow it into a general codec; any replacement must keep the duplicate-key and trailing-data checks. Library behaviour pinned by `MessagePackLibraryEvaluationTest` (`android/shared/src/jvmTest`).

## int32 bootstrap page

`[0, page]` needs the page as signed int32 (`d2`); the library writes `ce`. `MessagePack.encodeInt32Pair` requests fixed width, checks the marker and swaps only that byte.

Tests: `WatchProtocolTest` (bootstrap, vibration, stop, IDs up to 65535, malformed input), `MessagePackLibraryEvaluationTest`.
