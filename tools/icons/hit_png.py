"""Fully transparent PNGs used as touch layers on the band (hit_<w>x<h>.png): the firmware may not deliver
touches to an IMG without a picture. Sizes: row 186x64, tile 92x92, prompt 194 x each of PROMPT_HEIGHTS
(keep in step with band/lib/layout.js). Stdlib only."""
import os, struct, zlib

PROMPT_HEIGHTS = (92, 120, 150, 180, 220, 260, 300)
SIZES = [(186, 64), (92, 92)] + [(194, h) for h in PROMPT_HEIGHTS]


def png(w, h):
    def chunk(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
    raw = b''.join(b'\x00' + b'\x00' * (4 * w) for _ in range(h))
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


def write_hit_pngs(folder):
    for w, h in SIZES:
        open(os.path.join(folder, f'hit_{w}x{h}.png'), 'wb').write(png(w, h))


if __name__ == '__main__':
    write_hit_pngs(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'band', 'assets', 'band7'))
