#!/usr/bin/env python3
"""Generates the Band-Aid band icons (white glyphs on transparent, PNG, stdlib only).

Writes i_<name>_<24|48|64>.png and the 96x96 icon.png into band/assets/band7/.
Usage: python3 tools/gen-band-icons.py [outdir]
"""
import math, os, struct, sys, zlib

SS = 4  # supersampling per axis


def seg(x, y, a, b, r):
    """True if (x, y) is within r of the segment a-b."""
    (ax, ay), (bx, by) = a, b
    dx, dy = bx - ax, by - ay
    t = max(0.0, min(1.0, ((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy or 1)))
    return math.hypot(x - ax - t * dx, y - ay - t * dy) <= r


def ring(x, y, c, r, w, a0=0.0, a1=360.0):
    """Arc of a ring (angles in degrees, 0 = up, clockwise)."""
    d = math.hypot(x - c[0], y - c[1])
    if abs(d - r) > w / 2:
        return False
    ang = math.degrees(math.atan2(x - c[0], -(y - c[1]))) % 360
    return a0 <= ang <= a1


def rrect(x, y, x0, y0, x1, y1, r):
    cx, cy = min(max(x, x0 + r), x1 - r), min(max(y, y0 + r), y1 - r)
    return x0 <= x <= x1 and y0 <= y <= y1 and math.hypot(x - cx, y - cy) <= r


def poly(x, y, pts):
    inside = False
    for i in range(len(pts)):
        (x1, y1), (x2, y2) = pts[i], pts[(i + 1) % len(pts)]
        if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1:
            inside = not inside
    return inside


def star_pts():
    out = []
    for i in range(10):
        r = 0.42 if i % 2 == 0 else 0.18
        a = math.radians(i * 36)
        out.append((0.5 + r * math.sin(a), 0.52 - r * math.cos(a)))
    return out


GLYPHS = {
    'power': lambda x, y: ring(x, y, (.5, .54), .3, .1, 40, 320) or seg(x, y, (.5, .12), (.5, .5), .05),
    'lock': lambda x, y: rrect(x, y, .2, .45, .8, .88, .08) or ring(x, y, (.5, .45), .2, .1, 270, 360) or ring(x, y, (.5, .45), .2, .1, 0, 90) or seg(x, y, (.3, .3), (.3, .45), .05) or seg(x, y, (.7, .3), (.7, .45), .05),
    'unlock': lambda x, y: rrect(x, y, .2, .45, .8, .88, .08) or ring(x, y, (.5, .45), .2, .1, 0, 90) or seg(x, y, (.7, .3), (.7, .45), .05) or seg(x, y, (.3, .3), (.3, .2), .05),
    'light': lambda x, y: math.hypot(x - .5, y - .4) <= .26 or rrect(x, y, .38, .66, .62, .74, .03) or rrect(x, y, .4, .78, .6, .86, .03),
    'fan': lambda x, y: math.hypot(x - .5, y - .5) <= .07 or any(
        math.hypot((x - .5) * math.cos(a) + (y - .5) * math.sin(a) - .2, -(x - .5) * math.sin(a) + (y - .5) * math.cos(a)) <= .17 and
        math.hypot((x - .5) * math.cos(a) + (y - .5) * math.sin(a), -(x - .5) * math.sin(a) + (y - .5) * math.cos(a)) > .06
        for a in (math.radians(v) for v in (0, 120, 240))),
    'garage': lambda x, y: poly(x, y, [(.5, .12), (.92, .42), (.82, .42), (.5, .2), (.18, .42), (.08, .42)]) or seg(x, y, (.2, .42), (.2, .88), .05) or seg(x, y, (.8, .42), (.8, .88), .05) or seg(x, y, (.2, .88), (.8, .88), .05) or seg(x, y, (.28, .6), (.72, .6), .04) or seg(x, y, (.28, .74), (.72, .74), .04),
    'star': lambda x, y: poly(x, y, star_pts()),
    'bell': lambda x, y: poly(x, y, [(.5, .14), (.68, .22), (.74, .4), (.76, .62), (.86, .74), (.14, .74), (.24, .62), (.26, .4), (.32, .22)]) or math.hypot(x - .5, y - .82) <= .08,
    'home': lambda x, y: poly(x, y, [(.5, .12), (.9, .48), (.78, .48), (.78, .88), (.58, .88), (.58, .66), (.42, .66), (.42, .88), (.22, .88), (.22, .48), (.1, .48)]),
    'play': lambda x, y: poly(x, y, [(.28, .16), (.84, .5), (.28, .84)]),
    'bolt': lambda x, y: poly(x, y, [(.58, .08), (.22, .56), (.48, .56), (.4, .92), (.78, .42), (.52, .42)]),
    'folder': lambda x, y: rrect(x, y, .1, .28, .9, .8, .06) or rrect(x, y, .1, .18, .42, .4, .05),
    'check': lambda x, y: seg(x, y, (.2, .55), (.42, .75), .07) or seg(x, y, (.42, .75), (.82, .27), .07),
    'cross': lambda x, y: seg(x, y, (.22, .22), (.78, .78), .07) or seg(x, y, (.78, .22), (.22, .78), .07),
    'chevron': lambda x, y: seg(x, y, (.35, .2), (.65, .5), .07) or seg(x, y, (.65, .5), (.35, .8), .07),
}


def render(fn, size):
    """RGBA rows: white with antialiased alpha."""
    rows = []
    for py in range(size):
        row = bytearray()
        for px in range(size):
            hit = sum(fn((px + (i + .5) / SS) / size, (py + (j + .5) / SS) / size) for i in range(SS) for j in range(SS))
            row += bytes((255, 255, 255, round(255 * hit / (SS * SS))))
        rows.append(bytes(row))
    return rows


def write_png(path, rows):
    size = len(rows)
    raw = b''.join(b'\x00' + r for r in rows)
    def chunk(t, d):
        c = struct.pack('>I', len(d)) + t + d
        return c + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
    png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', size, size, 8, 6, 0, 0, 0)) \
        + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b'')
    open(path, 'wb').write(png)


def app_icon(x, y):
    """Blue rounded square with a white 'tap' dot ring."""
    return rrect(x, y, .04, .04, .96, .96, .22)


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), '..', 'band', 'assets', 'band7')
    os.makedirs(out, exist_ok=True)
    for name, fn in GLYPHS.items():
        for size in (24, 48, 64):
            write_png(os.path.join(out, f'i_{name}_{size}.png'), render(fn, size))
    # App icon: blue tile, white power glyph (blue is baked in, so rebuild RGBA by hand).
    rows = []
    for py in range(96):
        row = bytearray()
        for px in range(96):
            tile = sum(app_icon((px + (i + .5) / SS) / 96, (py + (j + .5) / SS) / 96) for i in range(SS) for j in range(SS)) / (SS * SS)
            g = sum(GLYPHS['power'](.5 + ((px + (i + .5) / SS) / 96 - .5) * 1.6, .5 + ((py + (j + .5) / SS) / 96 - .5) * 1.6) for i in range(SS) for j in range(SS)) / (SS * SS)
            r = round(0xff * g); gg = round((0x61 * (1 - g)) + 0xff * g); b = round(0xfe * (1 - g) + 0xff * g)
            row += bytes((r, gg, b, round(255 * tile)))
        rows.append(bytes(row))
    write_png(os.path.join(out, 'icon.png'), rows)


if __name__ == '__main__':
    main()
