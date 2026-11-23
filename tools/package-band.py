#!/usr/bin/env python3
"""Repackages a zeus-built .zab so Gadgetbridge accepts it for the Amazfit Band 7.

zeus 1.10.2 writes only one platform entry per zpk in manifest.json (no `name`, no `deviceSource`).
Gadgetbridge matches the band by deviceSource, so this adds the Band 7 sources 254 / 253 / 252
(band7 / band7-w / band7-c) to every zpk platform.

--no-expiry (UNVERIFIED): zeus stamps `packageInfo.expiredTime` = 172800 s (48 h) into the app.json
inside each zpk (device.zip and app-side.zip). The option rewrites it to 0 (or removes it with
`--no-expiry=remove`), repacks the zpk and fixes its name and md5 in the manifest. Whether the band
honours the stamp, and whether it then accepts 0 / a missing value, has not been tested on a device.

Images (default ON, --no-rle to skip): every zeus image in device.zip's assets/ (uncompressed palette TGA, type 1)
is re-encoded as the firmware's own RLE palette TGA (type 9, see tools/band_tga.py), alpha snapped to --alpha-levels
(16; 0 = exact). Each file is decoded again and checked before it is used. RLE TGA in a sideloaded app is UNVERIFIED
on the band until installed; the firmware's own apps and watchfaces use it.

Usage: package-band.py in.zab [-o out.zab] [--no-expiry[=zero|remove]] [--no-rle] [--alpha-levels N] [--small-palette]
"""
import argparse, hashlib, io, json, os, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import band_tga  # noqa: E402

BAND7_SOURCES = (254, 253, 252)


def add_sources(manifest):
    """Replaces each zpk's platforms by one entry per Band 7 deviceSource (base entry's fields kept)."""
    for zpk in manifest['zpks']:
        base = dict(zpk['platforms'][0])
        base.pop('deviceSource', None)
        zpk['platforms'] = [dict(base, name='band7', deviceSource=s) for s in BAND7_SOURCES]


def recode_image(name, body, img, stats):
    """RLE copy of image [body] when img = {levels, small} and it is a zeus TGA; logs (name, before, after, alpha error)."""
    new = band_tga.to_rle(body, img['levels'], img['small'])
    if new is None:
        print(f'warning: {name} kept as zeus wrote it (not a TGA, or > 256 colours)', file=sys.stderr)
        return body
    err = band_tga.max_alpha_error(body, new)
    limit = 0 if not img['levels'] else (255 // (img['levels'] - 1)) // 2 + 1
    if err is None or err > limit:
        raise SystemExit(f'{name}: RLE self-check failed (alpha error {err})')
    stats.append((name, len(body), len(new), err))
    return new


def rewrite_zip(data, mode, img=None, stats=None):
    """Copy of the zip in [data]: packageInfo.expiredTime zeroed/removed in app.json when [mode], assets/ images
    re-encoded when [img]; reports the old expiredTime."""
    out, old = io.BytesIO(), None
    with zipfile.ZipFile(io.BytesIO(data)) as src, zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as dst:
        for item in src.infolist():
            body = src.read(item.filename)
            if img and item.filename.startswith('assets/') and item.filename.endswith('.png'):
                body = recode_image(item.filename, body, img, stats)
            if mode and item.filename == 'app.json':
                doc = json.loads(body)
                info = doc.get('packageInfo', {})
                old = info.get('expiredTime')
                if mode == 'remove':
                    info.pop('expiredTime', None)
                elif 'expiredTime' in info:
                    info['expiredTime'] = 0
                body = json.dumps(doc, separators=(',', ':')).encode()
            dst.writestr(item, body)
    return out.getvalue(), old


def rewrite_zpk(zpk_bytes, mode, img, stats):
    """The zpk with expiry stripped inside both nested zips and device.zip's images re-encoded; old expiredTime values."""
    out, olds = io.BytesIO(), []
    with zipfile.ZipFile(io.BytesIO(zpk_bytes)) as src, zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as dst:
        for item in src.infolist():
            body = src.read(item.filename)
            if item.filename.endswith('.zip'):
                body, old = rewrite_zip(body, mode, img if item.filename == 'device.zip' else None, stats)
                if mode:
                    olds.append(old)
            dst.writestr(item, body)
    return out.getvalue(), olds


def package(src_path, dst_path, expiry_mode=None, img=None, stats=None):
    """Writes the repackaged zab; returns (old manifest, new manifest, old expiredTime values).
    img = {levels, small} re-encodes the band images (per-file sizes appended to [stats])."""
    with zipfile.ZipFile(src_path) as src:
        entries = {i.filename: src.read(i.filename) for i in src.infolist()}
        order = [i.filename for i in src.infolist()]
    old_manifest = json.loads(entries['manifest.json'])
    manifest = json.loads(entries['manifest.json'])
    add_sources(manifest)
    olds = []
    if expiry_mode or img:
        for zpk in manifest['zpks']:
            data, o = rewrite_zpk(entries.pop(zpk['name']), expiry_mode, img, stats if stats is not None else [])
            olds += o
            md5 = hashlib.md5(data).hexdigest()
            zpk['md5'], zpk['name'] = md5, md5 + '.zpk'
            entries[zpk['name']] = data
            order = [zpk['name'] if n not in entries else n for n in order]
        order = [n for n in order if n in entries]
        order += [n for n in entries if n not in order]
    entries['manifest.json'] = json.dumps(manifest, separators=(',', ':')).encode()
    with zipfile.ZipFile(dst_path, 'w', zipfile.ZIP_STORED) as dst:
        for name in order:
            dst.writestr(name, entries[name])
    return old_manifest, manifest, olds


def main():
    ap = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    ap.add_argument('zab')
    ap.add_argument('-o', '--output')
    ap.add_argument('--no-expiry', nargs='?', const='zero', choices=['zero', 'remove'], dest='expiry',
                    help='unverified: neutralise the 48 h expiredTime stamp (zero or remove)')
    ap.add_argument('--no-rle', action='store_true', help='keep zeus\'s uncompressed images (for an A/B band test)')
    ap.add_argument('--alpha-levels', type=int, default=16, help='alpha steps for the images (0 = exact; default 16)')
    ap.add_argument('--small-palette', action='store_true',
                    help='UNVERIFIED: write only the palette entries used (firmware and zmake always write 256)')
    a = ap.parse_args()
    if a.alpha_levels == 1 or a.alpha_levels < 0 or a.alpha_levels > 256:
        ap.error('--alpha-levels must be 0 or 2..256')
    out = a.output or os.path.splitext(a.zab)[0] + '-gb.zab'
    img = None if a.no_rle else {'levels': a.alpha_levels, 'small': a.small_palette}
    stats = []
    old, new, olds = package(a.zab, out, a.expiry, img, stats)
    print('wrote', out)
    if stats:
        b, n = sum(s[1] for s in stats), sum(s[2] for s in stats)
        print(f'images: {len(stats)} re-encoded as RLE TGA, {b} -> {n} bytes, max alpha error {max(s[3] for s in stats)}')
    print('platforms:', [p.get('deviceSource') for z in new['zpks'] for p in z['platforms']])
    if a.expiry:
        print('expiredTime was', olds, '->', a.expiry, '(UNVERIFIED on a device)')


if __name__ == '__main__':
    sys.exit(main())
