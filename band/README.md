# Band app

The Zepp OS app that runs on the Amazfit Band 7. App id `5271193`, API level 1.0.

## Build

Needs Node and zeus-cli 1.10.x.

```
cd band
npm test            # unit tests
zeus build          # makes a .zab in dist/
python3 ../tools/package-band.py dist/<name>.zab -o band-aid.zab
```

zeus writes no Band 7 `deviceSource` into the package, and Gadgetbridge matches the band by it.
`tools/package-band.py` adds the Band 7 sources (254, 253, 252). Always run it before installing.
It also re-encodes the images in the package as the firmware's own RLE palette TGA (`tools/band_tga.py`, alpha in 16
steps), 113 KB -> 69 KB on the band. `--no-rle` keeps zeus's images for an A/B test (RLE in a sideloaded app is not yet
confirmed on the band; the firmware's own apps use it). Tests: `python3 -m unittest discover -s tools -p 'test_*.py'`.

## Install

Copy the `.zab` to the phone and open it with Gadgetbridge's File Installer.

## Known unknowns

- Packages built by zeus carry a 48 hour expiry stamp (`expiredTime` 172800 s). It is not known whether the band
  enforces it on a sideloaded app.
- `package-band.py --no-expiry` rewrites the stamp. It has not been tested on a device.

## Pressing (1.2.0, 2026-11-23)

Every action is a key fob. The phone sends the style in the tree (`press`): `hold2` (default) = hold about
0.75 s (a small white bar slides along the bottom of the tile, hidden for the first 120 ms), the tile stays armed
for 4 s with the bar full and one short buzz; lift, then hold the same tile again (the bar refills red) to send.
`hold` = one hold. A tap, a slide of more than 8 px, a scroll, a lift during the second hold, a touch on another
tile or the 4 s timeout cancels quietly. There are no prompts or popups. Folders open on a tap.

The flow is a pure state machine in `lib/press.js` (tested), run by `lib/presser.js` (one 50 ms tick while a finger
is down, one 4 s one-shot while armed). Each item is one GROUP built by `lib/tiles.js`: background, icon, label,
a hidden hold bar (`lib/holdbar.js`, actions only) and a src-less IMG on top as the touch layer. Every widget is
created in `build()`; afterwards the page only uses `setProperty` (`test/page.test.js` checks this on a stub device).
No phone: labels stay white and a small "No phone" line sits under the title. The screen stays lit for 600 s.
Assets are only the icon sizes the band draws (48 tiles, 24 rows and chevron, 64 check / cross) plus the app icon.
