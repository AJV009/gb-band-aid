"""The round Band-Aid app icon (band/assets/band7/icon.png): blue tile, white tap glyph. Stdlib only."""
import math, struct, zlib

SS = 4  # supersampling per axis


def seg(x, y, a, b, r):
    """True if (x, y) is within r of the segment a-b."""
    (ax, ay), (bx, by) = a, b
    dx, dy = bx - ax, by - ay
    t = max(0.0, min(1.0, ((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy or 1)))
    return math.hypot(x - ax - t * dx, y - ay - t * dy) <= r


def poly(x, y, pts):
    inside = False
    for i in range(len(pts)):
        (x1, y1), (x2, y2) = pts[i], pts[(i + 1) % len(pts)]
        if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1:
            inside = not inside
    return inside


def app_icon(x, y):
    """Round tile, like the band's system app icons."""
    return math.hypot(x - .5, y - .5) <= .48


def tap_glyph(x, y):
    """Pointer arrow with three click rays: 'press a button'."""
    x, y = x + .06, y + .04
    return poly(x, y, [(.4, .3), (.4, .86), (.52, .74), (.61, .93), (.7, .89), (.61, .7), (.78, .7)]) \
        or seg(x, y, (.4, .06), (.4, .17), .045) or seg(x, y, (.12, .3), (.23, .3), .045) \
        or seg(x, y, (.17, .1), (.25, .18), .045)


def write_png(path, rows):
    size = len(rows)
    raw = b''.join(b'\x00' + r for r in rows)
    def chunk(t, d):
        c = struct.pack('>I', len(d)) + t + d
        return c + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
    png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', size, size, 8, 6, 0, 0, 0)) \
        + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b'')
    open(path, 'wb').write(png)


def write_app_icon(path):
    """96x96 round blue tile, white tap glyph (blue is baked in, so RGBA is built by hand)."""
    rows = []
    for py in range(96):
        row = bytearray()
        for px in range(96):
            tile = sum(app_icon((px + (i + .5) / SS) / 96, (py + (j + .5) / SS) / 96) for i in range(SS) for j in range(SS)) / (SS * SS)
            g = sum(tap_glyph(.5 + ((px + (i + .5) / SS) / 96 - .5) * 1.6, .5 + ((py + (j + .5) / SS) / 96 - .5) * 1.6) for i in range(SS) for j in range(SS)) / (SS * SS)
            r = round(0xff * g); gg = round((0x61 * (1 - g)) + 0xff * g); b = round(0xfe * (1 - g) + 0xff * g)
            row += bytes((r, gg, b, round(255 * tile)))
        rows.append(bytes(row))
    write_png(path, rows)
