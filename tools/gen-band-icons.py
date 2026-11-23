#!/usr/bin/env python3
"""Generates the Band-Aid icon set from tools/icons/icons.json + tools/icons/svg/ (Tabler Icons, MIT).

Writes, white on transparent:
  band/assets/band7/i_<id>_<size>.png   (band app: only the sizes the band draws, see SIZES), icon.png (round app icon)
  android/app/src/main/res/drawable-nodpi/bi_<id>.png   (64 px, phone: user icons only)
and rewrites the USER_ICONS / UI_ICONS lists in band/lib/icons.js to match icons.json.
Needs cairosvg (use a temporary uv venv). Usage: python3 tools/gen-band-icons.py [--sheet out.png]
"""
import json, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, os.path.join(HERE, 'icons'))
import app_icon  # noqa: E402
import cairosvg  # noqa: E402

BAND = os.path.join(ROOT, 'band', 'assets', 'band7')
RES = os.path.join(ROOT, 'android', 'app', 'src', 'main', 'res', 'drawable-nodpi')
# Stroke width in the 24-unit grid: Tabler's 2 is too thin for a 48 px band glyph.
STROKE = {24: 2.3, 48: 2.4, 64: 2.4}
# Sizes shipped per icon id; keep in step with SPECIAL_SIZES / DEFAULT_SIZES in band/lib/icons.js.
SIZES = {'chevron': (24,), 'check': (64,), 'cross': (64,)}
DEFAULT_SIZES = (24, 48)
BADGE_STROKE = 1.9  # effective stroke of a badge (it is drawn small)
BASE = 0.8    # base glyph scale when a badge is present (top-left)
BADGE = 0.6  # badge scale, lower-right corner
BADGE_AT = 24 - 24 * BADGE - 0.4


def inner(name):
    """The drawing elements of svg/<name>.svg without the wrapper."""
    s = open(os.path.join(HERE, 'icons', 'svg', name + '.svg')).read()
    return re.search(r'<svg[^>]*>(.*)</svg>', s, re.S).group(1)


def body(src, sw):
    """SVG body for an icon: a plain glyph, or base glyph with a badge on a knocked-out circle."""
    if isinstance(src, str):
        return inner(src)
    k = BADGE_AT + 3 * BADGE - 1.8  # knockout square: lock bounds plus a margin
    return (f'<mask id="m"><rect width="24" height="24" fill="white"/><rect x="{k}" y="{k}" width="24" height="24" rx="3.5" fill="black"/></mask>'
            f'<g mask="url(#m)"><g transform="scale({BASE})" stroke-width="{sw / BASE}">{inner(src["base"])}</g></g>'
            f'<g transform="translate({BADGE_AT} {BADGE_AT}) scale({BADGE})" stroke-width="{BADGE_STROKE / BADGE}">{inner(src["badge"])}</g>')


def svg(src, size):
    sw = STROKE[size]
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" '
            f'stroke="#fff" stroke-width="{sw}" stroke-linecap="round" stroke-linejoin="round">{body(src, sw)}</svg>')


def png(src, size):
    return cairosvg.svg2png(bytestring=svg(src, size).encode(), output_width=size, output_height=size)


def js_list(ids):
    return '[' + ', '.join(f"'{i}'" for i in ids) + ']'


def update_icons_js(user, ui):
    path = os.path.join(ROOT, 'band', 'lib', 'icons.js')
    s = open(path).read()
    s = re.sub(r"(USER_ICONS = )\[[^\]]*\]", lambda m: m.group(1) + js_list(user), s)
    s = re.sub(r"(UI_ICONS = )\[[^\]]*\]", lambda m: m.group(1) + js_list(ui), s)
    open(path, 'w').write(s)


def sheet(icons, out):
    """Contact sheet: every icon at 48 px on #1F1F20 tiles, with its id."""
    from PIL import Image, ImageDraw
    import io
    cols, tile = 7, 120
    rows = (len(icons) + cols - 1) // cols
    img = Image.new('RGB', (cols * tile, rows * tile), (0x10, 0x10, 0x10))
    d = ImageDraw.Draw(img)
    for n, ic in enumerate(icons):
        x, y = (n % cols) * tile, (n // cols) * tile
        d.rounded_rectangle((x + 6, y + 6, x + tile - 6, y + tile - 6), 14, fill=(0x1F, 0x1F, 0x20))
        g = Image.open(io.BytesIO(png(ic['src'], 48))).convert('RGBA')
        img.paste(g, (x + (tile - 48) // 2, y + 18), g)
        d.text((x + 12, y + 88), ic['id'], fill=(180, 180, 180))
    img.save(out)


def main():
    icons = json.load(open(os.path.join(HERE, 'icons', 'icons.json')))['icons']
    os.makedirs(BAND, exist_ok=True)
    os.makedirs(RES, exist_ok=True)
    for f in os.listdir(BAND):  # stale icon sizes and old touch-layer PNGs go first
        if re.match(r'(i_.+_\d+|hit_\d+x\d+)\.png$', f):
            os.remove(os.path.join(BAND, f))
    for ic in icons:
        for size in SIZES.get(ic['id'], DEFAULT_SIZES):
            open(os.path.join(BAND, f"i_{ic['id']}_{size}.png"), 'wb').write(png(ic['src'], size))
        if ic.get('user'):
            open(os.path.join(RES, f"bi_{ic['id']}.png"), 'wb').write(png(ic['src'], 64))
    update_icons_js([i['id'] for i in icons if i.get('user')], [i['id'] for i in icons if not i.get('user')])
    app_icon.write_app_icon(os.path.join(BAND, 'icon.png'))
    if '--sheet' in sys.argv:
        sheet(icons, sys.argv[sys.argv.index('--sheet') + 1])


if __name__ == '__main__':
    main()
