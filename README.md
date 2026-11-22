# GB Band-Aid

GB Band-Aid is an Android app plus a Zepp OS band app. It turns your band into a remote and a private dictation mic,
through [Gadgetbridge](https://gadgetbridge.org/).

- **Button tree.** Build folders and buttons on the phone. They show up on the band. A press calls one of your own
  servers (a trigger server, or any webhook) and the reply is shown on the wrist.
- **Private voice dictation.** Speech from the band is turned into text on the phone, with no cloud service.
  The text can be posted to your webhook ([format](docs/WEBHOOK.md)).

Tested on the Amazfit Band 7. It is the successor of
[GB Voice Bridge](https://github.com/AJV009/gb-voice-bridge).

<!-- Screenshots: to be added. -->

## What you need

- An Android phone with a Gadgetbridge build that has both of these changes:
  - the voice-service change, merged upstream (Codeberg PR #7233);
  - the watch-app messages change (Codeberg PR #7290, not merged yet as of 2026-11).
    Until it is merged you need a Gadgetbridge build that includes it.
- In Gadgetbridge, open your band's settings, then developer settings, and turn on **Allow watch app messages**.
- An Amazfit Band 7 paired with Gadgetbridge.

## Install

1. **Phone app.** Download the APK from the Releases page and install it.
2. **Band app.** Download the `.zab` from Releases and open it with Gadgetbridge's File Installer.
   If you build the band app yourself, run it through `tools/package-band.py` first. It adds the Band 7
   `deviceSource` values that zeus leaves out and that Gadgetbridge needs. See [band/README.md](band/README.md).

## Set up

1. Open GB Band-Aid and enter your band's Bluetooth address.
2. Allow Gadgetbridge to talk to the app when it asks.
3. Add a server: a base URL and a secret. For a quick test, run the example server
   (`BANDAID_SECRET=change-me python3 examples/trigger_server.py`) and use `http://<your computer's LAN address>:8080`.
4. Build your buttons. Pick an action from the server's list, or a webhook path. Put them in folders if you like.
5. Open the app on the band and press a button.

## Safety

- Every button has a safety level: a plain **press**, a **confirm** step, or a long **hold**. Mark anything that does
  real-world harm (a garage door, a lock) as confirm or hold.
- The band sends a press as an item id and a menu version. The phone checks both against its own tree. A stale menu
  is refused ("Menu changed, try again"), and so is a press that skipped the safety level the button needs.
- Presses are rate limited on the phone ("Slow down"). Resends from a Bluetooth drop reuse the same
  `Idempotency-Key`, so a server can ignore the repeat.
- Secrets are stored encrypted on the phone and are never shown in error messages.
- What another app on the phone can and cannot do: the voice service only accepts audio from apps you have allowed,
  matched by package name and signing certificate. Gadgetbridge itself is trusted to pass band messages on, so
  anything that can already control Gadgetbridge or read the app's data (root, or a malicious app with
  Gadgetbridge's permissions) can press your buttons. The protection is for ordinary apps, not for a compromised phone.
  Keep risky actions on confirm or hold, and rate limit them on your server as well.

## Build from source

- **Android app:** `cd android && ./gradlew assembleDebug` (JDK 17, Android SDK).
- **Band app:** install zeus-cli 1.10.x, then `cd band && zeus build`, then
  `python3 ../tools/package-band.py dist/<name>.zab -o band-aid.zab`. Details in [band/README.md](band/README.md).
- **Example server tests:** `cd examples && python3 -m unittest test_trigger_server`.

## Docs

- [docs/TRIGGER.md](docs/TRIGGER.md): the trigger protocol, so you can write a server for your own things.
- [docs/WEBHOOK.md](docs/WEBHOOK.md): the webhook format for dictation.
- [examples/trigger_server.py](examples/trigger_server.py): a small example server, standard library only.

## Licence

Apache 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
