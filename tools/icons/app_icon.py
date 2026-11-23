"""The round Band-Aid app icon (band/assets/band7/icon.png): graphite tile, white band-with-rays glyph. Stdlib only."""
import math, struct, zlib

SS = 4  # supersampling per axis


def seg(x, y, a, b, r):
    """True if (x, y) is within r of the segment a-b."""
    (ax, ay), (bx, by) = a, b
    dx, dy = bx - ax, by - ay
    t = max(0.0, min(1.0, ((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy or 1)))
    return math.hypot(x - ax - t * dx, y - ay - t * dy) <= r


def app_icon(x, y):
    """Round tile, like the band's system app icons."""
    return math.hypot(x - .5, y - .5) <= .48


TILE = (0x3a, 0x3a, 0x3e)  # graphite
HALF = 1.05  # half stroke width, in the glyph's 24-unit grid
RAYS = [((9.5, 6.5), (9.5, 2.5)), ((14.5, 6.5), (14.5, 2.5)), ((9.5, 17.5), (9.5, 21.5)), ((14.5, 17.5), (14.5, 21.5)),
        ((19.5, 9.5), (21.5, 8.5)), ((19.8, 12), (22, 12)), ((19.5, 14.5), (21.5, 15.5)),
        ((4.5, 9.5), (2.5, 8.5)), ((4.2, 12), (2, 12)), ((4.5, 14.5), (2.5, 15.5))]


def round_rect_edge(u, v, cx, cy, hw, hh, r):
    """True if (u, v) lies on the outline of a rounded rectangle (stroke HALF)."""
    qx, qy = abs(u - cx) - hw + r, abs(v - cy) - hh + r
    d = math.hypot(max(qx, 0), max(qy, 0)) + min(max(qx, qy), 0) - r
    return abs(d) <= HALF


def band_glyph(x, y):
    """The band (screen plus strap ends) sending signal rays both ways. x, y in tile units 0..1."""
    u, v = (x - .2) / .6 * 24, (y - .2) / .6 * 24  # glyph fills the middle 60 % of the tile
    return round_rect_edge(u, v, 12, 12, 4.5, 5.5, 3) or any(seg(u, v, a, b, HALF) for a, b in RAYS)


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
    """96x96 round graphite tile, white glyph (the tile colour is baked in, so RGBA is built by hand)."""
    rows = []
    for py in range(96):
        row = bytearray()
        for px in range(96):
            tile = sum(app_icon((px + (i + .5) / SS) / 96, (py + (j + .5) / SS) / 96) for i in range(SS) for j in range(SS)) / (SS * SS)
            g = sum(band_glyph((px + (i + .5) / SS) / 96, (py + (j + .5) / SS) / 96) for i in range(SS) for j in range(SS)) / (SS * SS)
            row += bytes([round(c * (1 - g) + 0xff * g) for c in TILE] + [round(255 * tile)])
        rows.append(bytes(row))
    write_png(path, rows)
