# GB Band-Aid

**Your Amazfit Band 7 as a remote, a private dictation mic and a watch-face manager, with no Zepp app.**
GB Band-Aid is an Android app plus a Zepp OS band app that work through [Gadgetbridge](https://gadgetbridge.org/).

[Download the latest release](https://github.com/AJV009/gb-band-aid/releases/latest) ·
[What you need](#what-you-need) · [Install](#install) · [Set up](#set-up) · [Safety](#safety)

## Features

### Buttons on your wrist

Build folders and buttons on the phone; they show up on the band as big tiles. Hold a tile and the phone calls one of
your own servers (a [trigger server](docs/TRIGGER.md) or any webhook). The reply is shown on the wrist.

<table><tr>
<td width="50%"><img src="docs/screenshots/buttons.png" alt="A folder of buttons on the phone"></td>
<td width="50%"><img src="docs/screenshots/band-preview.png" alt="The same folder as the band shows it">
<br><sub>The phone shows exactly what the band will show. Taps never press: a press is a hold (or two holds).</sub></td>
</tr></table>

### Private voice dictation

Press the band's assistant button and speak. The speech is turned into text **on the phone**, with offline
Whisper or Parakeet models; no cloud service. The text goes back to the band and, if you like, to your webhook
([format](docs/WEBHOOK.md)).

Music or podcasts on the phone **pause while you speak** and resume the moment you stop.

<p align="center"><img src="docs/screenshots/voice.png" width="320" alt="Speech models and the pause switch"></p>

### Watch faces

See every face on your band with a preview. Tap one to switch to it, long-press to delete it. **Browse faces**
finds free Band 7 faces from the community catalogue [Zepp Explorer](https://ze.mmk.pw/), with search, sorting
and categories, and installs them.

<table><tr>
<td width="33%"><img src="docs/screenshots/faces.png" alt="Faces on the band"></td>
<td width="33%"><img src="docs/screenshots/browse.png" alt="Searching the catalogue"></td>
<td width="33%"><img src="docs/screenshots/face-detail.png" alt="A face's details with Install"></td>
</tr></table>

Tested on the Amazfit Band 7 (firmware 1.11.0.1). GB Band-Aid replaces
[GB Voice Bridge](https://github.com/AJV009/gb-voice-bridge).

## What you need

- An **Amazfit Band 7** paired with Gadgetbridge.
- A **Gadgetbridge build with these changes** (the release includes one, see [Install](#install)):

  | Change | Needed for | Status |
  |---|---|---|
  | Voice service (Codeberg PR #7233) | Dictation | Merged upstream |
  | Watch-app messages (PR #7290) | Everything except dictation | Not merged yet |
  | Watch face commands (PR #7486, stacked on #7290) | The Faces tab. Without it the tab says "Gadgetbridge didn't answer" | Not merged yet |
  | Band 7 face names (PR #7423), app-list fix (PR #7425) | Nicer names; Gadgetbridge's own App Manager | Optional |

- In Gadgetbridge, in your band's settings, then Developer settings: turn on **Allow watch app messages**.
  To delete faces, also turn on Gadgetbridge's experimental **App management** setting.

## Install

0. **Gadgetbridge.** Until the changes above are merged upstream, each release also carries a ready-built
   Gadgetbridge (`gadgetbridge-band-aid-*.apk`, named "GB WatchMsg" on the phone). It is upstream Gadgetbridge plus
   #7290, #7486, #7423 (Band 7 face names) and #7425, built from the
   source tag [`band-aid-gb-v0.4.0`](https://codeberg.org/ajv009/Gadgetbridge/src/tag/band-aid-gb-v0.4.0)
   (on the `band-aid-gb` branch; AGPL-3.0, like Gadgetbridge). It has its own package name, so it installs next to an official Gadgetbridge, but the band can
   only be paired with one of them: unpair it in the other one first. It is signed with a test key, not the
   Gadgetbridge team's, so it can't update an official install and the official one can't update it.
   This is a community build; please report problems with it here, not to the Gadgetbridge project.
1. **Phone app.** Download the APK from the Releases page and install it.
2. **Band app.** Download the `.zab` from Releases and open it with Gadgetbridge's File Installer.
   If you build the band app yourself, run it through `tools/package-band.py` first. It adds the Band 7
   `deviceSource` values that zeus leaves out and that Gadgetbridge needs. See [band/README.md](band/README.md).
   zeus stamps a 48-hour expiry into the package; on the Band 7 (firmware 1.11.0.1) it is not enforced, the app
   kept working for over a week.

## Set up

1. **Setup tab, Band link.** Type your band's Bluetooth address in "Band address" and tap Save. Copy it from
   Gadgetbridge (your band's card).
2. **Allow Gadgetbridge.** When the Log tab (or Setup tab, Allowed apps) shows "wants to send voice" or Band link
   says "Allow Gadgetbridge", tap **Allow**. Allow only the Gadgetbridge you installed.
3. **Setup tab, Servers, Add a server.** Pick the type **Trigger server**, then fill in Name, URL and
   "Secret (bearer token)". For a quick test, run the example server
   (`BANDAID_SECRET=change-me python3 examples/trigger_server.py`) and use `http://<your computer's LAN address>:8080`.
4. **Buttons tab.** Add a Folder or a Button. Pick an action from the server's list, or a webhook path. Put them in
   folders if you like. The same tab sets how buttons are pressed (see Safety).
5. Open the app on the band and press a button.

### Voice (dictation)

1. **In Gadgetbridge:** open your watch's settings, then Developer settings, then **Voice Assistant**, and fill in
   the two values shown in GB Band-Aid under **Setup tab, Voice assistant link** ("Voice service package" and
   "Voice service class"; each has a copy button).
2. **Voice tab, Speech page:** under "Speech engine" keep "On this phone", then tap the download icon next to one
   speech model (a model must be downloaded before dictation works).
3. **Allow Gadgetbridge** as a caller (step 2 above), if you have not yet.
4. Optional: on the Voice tab's **Webhook** page, set where the text is posted ([format](docs/WEBHOOK.md)).

## Safety

- Buttons are pressed on the band with a hold. One global setting, in the Buttons tab ("How to press a button on the
  band"), chooses **Hold once** (one hold presses) or **Hold twice** (hold, then hold again when asked; the default).
  Taps never press. A press made with a different style than the one set is refused.
- The band sends a press as an item id and a menu version. The phone checks both against its own tree. A stale menu
  is refused ("Menu changed, try again").
- Presses are rate limited on the phone ("Slow down"). A resend after a Bluetooth drop is answered by the phone from
  its own cache, so the button doesn't run twice. Every press that does run reaches your server with a new
  `Idempotency-Key`.
- Secrets are stored encrypted on the phone and are never shown in error messages.
- The voice service only accepts audio from apps you have allowed, matched by package name and signing certificate.
- Put real checks for risky actions (a garage door, a lock) on your server too; see below.

<details>
<summary><b>What "Allow watch app messages" opens up</b> (read this before you put anything risky on a button)</summary>


- With **Allow watch app messages** on, any app installed on the phone can register itself in Gadgetbridge as the
  band app's companion and then receive what the band sends, and send messages to the band.
- The phone app gives the band a press key and only answers presses that carry it. A new key is made every time the
  band says hello (each time the band app opens). Rotating the key does not stop an app that stays registered as
  the Gadgetbridge companion: it sees the new key in the band's next press. Such an app can send presses, including
  holds, for as long as it listens. Key rotation only limits a key that leaked once. A forged hello may cost the
  real band one "Menu changed, try again".
- The hold steps happen on the band. An app that talks to Gadgetbridge directly can skip them.
  They protect against stray touches, not against a hostile app.
- So keep real checks for risky actions on your server: rate limits, time windows, a second factor, whatever fits.
  Root, or an app with Gadgetbridge's own permissions, can press any button.
- If you do not trust the apps on your phone, turn off "Allow watch app messages".

</details>

## Third-party services

The Faces tab's Browse page reads the public catalogue of [Zepp Explorer](https://ze.mmk.pw/), a community mirror of
the Zepp store, and downloads free faces from Zepp's CDN. Paid faces are not shown. Speech models are downloaded from
[Hugging Face](https://huggingface.co/csukuangfj) (the `csukuangfj` sherpa-onnx model repos) only when you tap
download in the Voice tab. Nothing else in the app talks to an online service unless you configure your own servers.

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
