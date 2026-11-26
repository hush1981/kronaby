# Webhooks and IFTTT

Button modules sending one HTTP request each (duplicate for more). No backend.

## Webhook settings

- URL: HTTP/HTTPS; TLS always validated, no self-signed certs.
- Method: GET, POST, PUT, PATCH, DELETE, HEAD, OPTIONS, TRACE, or a previously saved custom one. No CONNECT.
- Headers: `Name: value` lines, ≤ 64, ≤ 16,384 chars. Host, Content-Length, Transfer-Encoding, Connection, Upgrade set by the client.
- Body: UTF-8, ≤ 65,536 chars; set Content-Type yourself. GET/HEAD/TRACE send none.
- Feedback: 0–5 pulses each for start, success, error.

## IFTTT

`POST https://maker.ifttt.com/trigger/{event}/json/with/key/{key}`, `Content-Type: application/json`, body optional JSON (empty → `{}`). Event and key encoded separately; host fixed. Needs a "Receive a web request with a JSON payload" applet and an IFTTT plan with Webhooks.

## How it works

- One request at a time per module; no queue, retry or replay.
- Success = 2xx. Redirects not followed (failure). Timeouts: connect 10 s, read 15 s, call 30 s.
- Cancel, disable or disconnect cancels the call and suppresses the error pulse.
- Feedback = one pattern, 150 ms on / 100 ms off (e.g. `[150, 100, 150]`); may finish after cancel (≤ 1.15 s).
- OkHttp 5.3.2, retries/redirects off; interceptor makes 408, 421, 503 final. Chosen over `HttpURLConnection` for PATCH and custom methods.
- `performNetworkRequest` defines the stages; `sendWatchFeedback` is shared with Next departure.

## Data

Internet only. Requests and IFTTT keys in private prefs (backup disabled), not separately encrypted; redacted from string representations. No HTTP logging; diagnostics show status codes only. Responses not stored.

## Limits

Tests use a local server only. Two pulses felt on the Sekel with a longer pause; current timing and full flow unverified on hardware.

## Code

- `core/actions/NetworkRequest.kt`.
- `android/modules/webhook/WebhookModule.kt`, `IftttModule.kt`, `OkHttpWebhookClient.kt`, `WebhookEditor.kt`, `WebhookFields.kt`, `WebhookSettings.kt`; `android/modules/feedback/WatchFeedback.kt`.
- Tests: `NetworkRequestTest` (shared); `WebhookClientTest`, `WebhookSettingsTest`, `ModuleCopiesTest` (Android).
