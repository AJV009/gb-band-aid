"""Unit tests for band_tga (stdlib): python3 -m unittest discover -s tools -p 'test_*.py'"""
import os, sys, unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import band_tga  # noqa: E402


def zeus_tga(w, h, pixels):
    """A zeus-style type-1 TGA of BGRA [pixels] (46-byte SOMH id field, 256-entry palette, no footer)."""
    pal = sorted(set(pixels))
    head = band_tga.HEADER.pack(46, 1, 1, 0, 256, 32, 0, 0, w, h, 8, 0x20)
    idf = b'SOMH' + w.to_bytes(2, 'little') + bytes(40)
    body = b''.join(bytes(c) for c in pal + [(0, 0, 0, 0)] * (256 - len(pal)))
    return head + idf + body + bytes(pal.index(p) for p in pixels)


class RleTest(unittest.TestCase):
    def setUp(self):
        w, h = 30, 4
        px = []
        for y in range(h):
            for x in range(w):
                px.append((255, 255, 255, (x * 37 + y * 11) % 256) if 5 < x < 12 else (0, 0, 0, 0))
        self.w, self.h, self.src = w, h, zeus_tga(w, h, px)

    def test_exact_round_trip_and_format(self):
        out = band_tga.to_rle(self.src, levels=0)
        self.assertEqual(out[:3], b'\x2e\x01\x09')
        self.assertEqual(out[18:64], self.src[18:64])  # id field kept byte for byte
        self.assertEqual(int.from_bytes(out[5:7], 'little'), 256)
        self.assertTrue(out.endswith(band_tga.FOOTER))
        self.assertEqual(band_tga.decode(out), band_tga.decode(self.src))
        self.assertLess(len(out), len(self.src))

    def test_alpha_levels_bound_the_error(self):
        out = band_tga.to_rle(self.src, levels=16)
        self.assertLessEqual(band_tga.max_alpha_error(self.src, out), 8)

    def test_packets_never_cross_a_row(self):
        out = band_tga.to_rle(self.src, levels=16)
        i, px = 64 + 1024, 0
        while px < self.w * self.h:
            hd = out[i]
            n = (hd & 127) + 1
            self.assertEqual(px // self.w, (px + n - 1) // self.w)
            i += 2 if hd & 128 else 1 + n
            px += n

    def test_small_palette_and_non_zeus_input(self):
        out = band_tga.to_rle(self.src, levels=16, small_palette=True)
        self.assertLess(int.from_bytes(out[5:7], 'little'), 256)
        self.assertEqual(band_tga.decode(out)[0], (self.w, self.h))
        self.assertIsNone(band_tga.to_rle(b'\x89PNG\r\n\x1a\n' + bytes(40)))


if __name__ == '__main__':
    unittest.main()
