# Trigger protocol (`bandaid-trigger/1`)

A trigger server offers a list of actions. GB Band-Aid shows them as buttons and fires one when you press it on the band.
In the app this is the "Server action" kind: add a server by base URL and secret, then pick from its list.
A working example is in [`examples/trigger_server.py`](../examples/trigger_server.py).

All requests carry `Authorization: Bearer <secret>`. `<base>` is the URL you typed in the app, without a trailing slash.

## List the actions

`GET <base>/actions`

```json
{
  "protocol": "bandaid-trigger/1",
  "name": "Example server",
  "actions": [
    { "id": "ping", "label": "Ping", "risky": false },
    { "id": "garage", "label": "Garage door", "risky": true, "icon": "garage", "group": "Home" }
  ]
}
```
- `protocol` must be exactly `bandaid-trigger/1`. The app refuses anything else ("Not a bandaid-trigger/1 server").
- `id` is stable. Buttons point at it, so never reuse an id for something else.
- `label` is the text on the button. `risky` marks actions that can do real-world harm. In the app it only adds a warning and a confirm step before the phone's Test button runs the action; on the band every press is a hold, set once for all buttons. `icon` and `group` are optional.
  Icons the band can draw: power, lock, unlock, light, fan, garage, star, bell, home, play, bolt.
- 401 means a wrong secret. Any other non-2xx status shows as "Server refused (code)".

## Fire an action

`POST <base>/trigger`

Headers: `Content-Type: application/json`, `Authorization: Bearer <secret>`, `Idempotency-Key: <key>`.

```json
{ "id": "ping" }
```

Reply:

```json
{ "ok": true, "title": "Ping", "text": "Pong" }
```
- `ok` is required. A 2xx reply without `ok` shows as "Server didn't answer".
- `text` is shown on the band and the phone. `title` is optional.
- Answer within about 12 seconds, counted from the start of the connection. The app gives up after that. Slow work can carry on in the background and
  report its result some other way (a notification, for example).

### Idempotency

The band may resend a press (for example after a Bluetooth drop). The phone answers a resend from its own cache,
so the server sees the press once. Each press that runs carries a new random `Idempotency-Key`; a server may use it
to drop exact repeats of one request (a proxy retry, for example).

### Errors

| Status | Meaning | What the app shows |
|---|---|---|
| 401 | Wrong secret | "Wrong secret" |
| 404 | Unknown action | the reply's `text`, or "Action gone on the server" |
| 429 | Too soon | the reply's `text`, or "Server refused (429)" |
| other non-2xx | Refused | "Server refused (code)" |

For 404 and 429 you can send the same JSON as above with `ok: false` and your own `text`.
A refusal with `ok: false` in a 2xx reply shows your `text`, or "Server refused".

## Security notes

- Use a long random secret. Put the server behind HTTPS if it is not on your own network.
- Rate-limit risky actions on the server too. The example refuses the same action twice within 2 seconds.
- Never put the secret in an action's `text`. The app also never shows raw error messages, since they could contain it.
