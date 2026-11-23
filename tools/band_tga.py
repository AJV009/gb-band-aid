"""Re-encodes zeus's band images as the firmware's own image format. Stdlib only.

zeus writes every band PNG as an uncompressed colour-mapped TGA (type 1): 46-byte id field ("SOMH" + stride + zeros),
a 256 x 32-bit BGRA palette, one index byte per pixel, origin top-left (descriptor 0x20), no footer.
The firmware's own JS assets (fw 1.11.0.1, 3428 of 3429 checked) use the same header but are type 9 (RLE colour-mapped),
with RLE packets that never cross a row, a 256-entry palette (zmake pads to 256 too) and the 26-byte TGA 2.0 footer.
to_rle() writes exactly that, after optionally snapping alpha to [levels] steps (white glyphs: invisible at 24-64 px).
"""
import struct

FOOTER = b'\x00' * 8 + b'TRUEVISION-XFILE.\x00'
HEADER = struct.Struct('<BBBHHBHHHHBB')


def parse(b):
    """(header fields, id field, palette [BGRA tuples], pixel colours) of a zeus type-1 TGA, or None if not one."""
    if len(b) < 18 or b[0] != 46 or b[1] != 1 or b[2] != 1:
        return None
    idl, _, _, first, n, bits, _, _, w, h, depth, desc = HEADER.unpack(b[:18])
    if first != 0 or bits != 32 or depth != 8 or desc != 0x20 or b[18:22] != b'SOMH':
        return None
    p0 = 18 + idl
    pal = [tuple(b[p0 + 4 * i:p0 + 4 * i + 4]) for i in range(n)]
    px = b[p0 + 4 * n:p0 + 4 * n + w * h]
    if len(px) != w * h:
        return None
    return (w, h), b[18:p0], pal, [pal[i] for i in px]


def snap(c, levels):
    """BGRA colour with alpha snapped to [levels] even steps (0 = unchanged); fully transparent = (0, 0, 0, 0)."""
    a = c[3]
    if levels:
        step = 255 / (levels - 1)
        a = int(round(round(a / step) * step))
    return (0, 0, 0, 0) if a == 0 else (c[0], c[1], c[2], a)


def rle_row(idx):
    """TGA RLE packets for one row of palette indices: runs of 2+ as run packets, the rest as raw packets."""
    out, raw, i, n = bytearray(), [], 0, len(idx)

    def flush():
        while raw:
            chunk = raw[:128]
            del raw[:128]
            out.append(len(chunk) - 1)
            out.extend(chunk)
    while i < n:
        j = i
        while j + 1 < n and idx[j + 1] == idx[i] and j - i < 127:
            j += 1
        if j > i:
            flush()
            out.extend((0x80 | (j - i), idx[i]))
        else:
            raw.append(idx[i])
        i = j + 1
    flush()
    return out


def to_rle(b, levels=16, small_palette=False):
    """Type-9 copy of zeus TGA bytes [b] (None if [b] is not one). Keeps the id field byte for byte.
    small_palette writes only the colours used (UNVERIFIED: firmware and zmake always write 256 entries)."""
    t = parse(b)
    if not t:
        return None
    (w, h), idf, _, colours = t
    colours = [snap(c, levels) for c in colours]
    pal, index = [], {}
    for c in colours:
        if c not in index:
            index[c] = len(pal)
            pal.append(c)
    if len(pal) > 256:
        return None
    n = len(pal) if small_palette else 256
    pal += [(0, 0, 0, 0)] * (n - len(pal))
    out = bytearray(HEADER.pack(len(idf), 1, 9, 0, n, 32, 0, 0, w, h, 8, 0x20))
    out += idf
    for c in pal:
        out.extend(c)
    idx = [index[c] for c in colours]
    for y in range(h):
        out += rle_row(idx[y * w:(y + 1) * w])
    return bytes(out + FOOTER)


def decode(b):
    """((w, h), [BGRA per pixel]) of a type-1 or type-9 colour-mapped TGA; used to self-check to_rle()."""
    idl, _, kind, _, n, _, _, _, w, h, _, _ = HEADER.unpack(b[:18])
    p0 = 18 + idl
    pal = [tuple(b[p0 + 4 * i:p0 + 4 * i + 4]) for i in range(n)]
    i, px = p0 + 4 * n, []
    if kind == 1:
        return (w, h), [pal[k] for k in b[i:i + w * h]]
    while len(px) < w * h:
        hd = b[i]
        cnt = (hd & 127) + 1
        if hd & 128:
            px += [pal[b[i + 1]]] * cnt
            i += 2
        else:
            px += [pal[k] for k in b[i + 1:i + 1 + cnt]]
            i += 1 + cnt
    return (w, h), px


def max_alpha_error(zeus, ours):
    """Largest alpha difference between two decoded images, or None when sizes / visible colours differ."""
    (s1, a), (s2, b) = decode(zeus), decode(ours)
    if s1 != s2:
        return None
    err = 0
    for p, q in zip(a, b):
        if p[3] and q[3] and p[:3] != q[:3]:
            return None
        err = max(err, abs(p[3] - q[3]))
    return err
