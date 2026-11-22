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

## Install

Copy the `.zab` to the phone and open it with Gadgetbridge's File Installer.

## Known unknowns

- Packages built by zeus carry a 48 hour expiry stamp (`expiredTime` 172800 s). It is not known whether the band
  enforces it on a sideloaded app.
- `package-band.py --no-expiry` rewrites the stamp. It has not been tested on a device.

## Pressing (1.1.0, 2026-11-22)

Every action is a key fob. The phone sends the style in the tree (`press`): `hold2` (default) = hold about
0.75 s, a full-width "Hold again to <folder> · <label>" prompt appears, hold it again within 4 s; `hold` = one hold.
A tap, a slide of more than 8 px or the timeout cancels quietly. The flow is a pure state machine in
`lib/press.js` (tested), drawn by `lib/holdui.js`. Each item is one GROUP plus one transparent touch layer
(`lib/ui.js`); `label` items are drawn dim with no touch layer. Tile labels wrap to 2 lines (ellipsis only when
that is not enough). The screen stays lit for 600 s while the app is open.
