# MQTT

Button module publishing one MQTT message per gesture (duplicate for more). Connect, publish, disconnect; no persistent connection, no subscribe. No backend.

## Settings

- Host and port (1–65535; 1883 by default, 8883 when TLS is switched on). Port is a text field validated on Save.
- TLS: system trust store, host name checked like HTTPS. No self-signed certificates, no client certificates.
- Username and password: optional; a password needs a username (MQTT 3.1.1).
- Client ID: random `kronaby-` plus 12 hex digits, kept once saved. Empty asks the broker to assign one.
- Topic: required, no `+` or `#`, ≤ 65,535 bytes UTF-8. Payload: UTF-8 text, may be empty, ≤ 65,536 chars.
- QoS 0 or 1, Retain.
- Feedback: 0–5 pulses each for start, success, error (shared with webhooks).

## Home Assistant

Mosquitto broker add-on, port 1883 (or 8883 with TLS set up), a Home Assistant user as username/password. Example topic `kronaby/top/press`, payload `pressed`, QoS 1. Automation trigger: MQTT, topic `kronaby/top/press`, payload `pressed`.

## How it works

- MQTT 3.1.1: CONNECT (clean session, keep-alive 60 s), wait for CONNACK, PUBLISH, wait for PUBACK at QoS 1, DISCONNECT.
- Success = CONNACK accepted and PUBLISH written (QoS 0) or PUBACK received (QoS 1). QoS 0 cannot confirm delivery.
- Errors: connection failed, TLS failed, timeout, broker refused (bad username or password, not authorised, client ID rejected, unavailable), unexpected reply.
- Timeouts: connect 10 s, each read 10 s, whole publish 20 s (host lookup is bounded by the system resolver).
- One message at a time per module; no queue, retry or replay. Cancel, disable or disconnect closes the socket and suppresses the error pulse.

## Why no library

Evaluated: HiveMQ MQTT Client (maintained, but pulls in Netty and RxJava), Eclipse Paho Java (no meaningful maintenance in years). Publishing one message needs five packet types, so the codec is hand-written: `core/mqtt/MqttPackets.kt`, pure Kotlin, tested byte for byte. Revisit if subscribe, persistent sessions or MQTT 5 are needed.

## Data

Internet only. Settings, including the password, in private prefs (backup disabled), not separately encrypted; redacted from string representations. The diagnostic log gets the outcome text only, never host, topic, payload or credentials. Plain port 1883 sends the password and message unencrypted.

## Limits

Tests use a local fake broker only. Not verified against a real broker or on a watch.

## Code

- `core/mqtt/MqttPackets.kt`; `core/actions/NetworkRequest.kt` (`MqttFeature`, `performWithFeedback`).
- `android/modules/mqtt/MqttModule.kt`, `MqttEditor.kt`, `MqttSettings.kt`, `SocketMqttClient.kt`.
- Tests: `MqttPacketsTest`, `NetworkRequestTest` (shared); `MqttClientTest`, `MqttSettingsTest` (Android).
