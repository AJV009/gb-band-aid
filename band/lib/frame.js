// Frame format for Gadgetbridge's watch-app message bridge (16-byte header + body) and UTF-8 helpers.

export const APP_ID = 5271193
export const WATCH_PORT = 20
export const PHONE_PORT = 1004
export const TYPE = { OPEN: 1, CLOSE: 2, MESSAGE: 4 }

/** UTF-8 bytes of [s] as a plain array (handles surrogate pairs). */
export function utf8Encode(s) {
  const out = []
  for (let i = 0; i < s.length; i++) {
    let c = s.charCodeAt(i)
    if (c >= 0xd800 && c < 0xdc00 && i + 1 < s.length) {
      const d = s.charCodeAt(i + 1)
      if (d >= 0xdc00 && d < 0xe000) { c = 0x10000 + ((c - 0xd800) << 10) + (d - 0xdc00); i++ }
    }
    if (c < 0x80) out.push(c)
    else if (c < 0x800) out.push(0xc0 | (c >> 6), 0x80 | (c & 63))
    else if (c < 0x10000) out.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63))
    else out.push(0xf0 | (c >> 18), 0x80 | ((c >> 12) & 63), 0x80 | ((c >> 6) & 63), 0x80 | (c & 63))
  }
  return out
}

/** Text of UTF-8 [bytes], or null if malformed or holding control characters other than \n \r \t. */
export function utf8Decode(bytes) {
  let s = ''
  let i = 0
  while (i < bytes.length) {
    const b = bytes[i++]
    let c
    let extra = 0
    if (b < 0x80) c = b
    else if (b >= 0xc0 && b < 0xe0) { c = b & 31; extra = 1 }
    else if (b >= 0xe0 && b < 0xf0) { c = b & 15; extra = 2 }
    else if (b >= 0xf0 && b < 0xf8) { c = b & 7; extra = 3 }
    else return null
    if (i + extra > bytes.length) return null
    for (let k = 0; k < extra; k++) {
      const n = bytes[i++]
      if ((n & 0xc0) !== 0x80) return null
      c = (c << 6) | (n & 63)
    }
    if (c < 0x20 && c !== 10 && c !== 13 && c !== 9) return null
    s += String.fromCodePoint(c)
  }
  return s
}

/** One frame as an ArrayBuffer: header (little-endian) then [body] bytes. */
export function encodeFrame(type, port2, body) {
  const buf = new ArrayBuffer(16 + body.length)
  const v = new DataView(buf)
  v.setUint8(0, 1)
  v.setUint8(1, 1)
  v.setUint16(2, type, true)
  v.setUint16(4, WATCH_PORT, true)
  v.setUint16(6, port2, true)
  v.setUint32(8, APP_ID, true)
  v.setUint32(12, 0, true)
  new Uint8Array(buf).set(body, 16)
  return buf
}

/** {type, port2, body} from a received buffer (only the first [size] bytes), or null if too short. */
export function decodeFrame(data, size) {
  if (!data) return null
  const bytes = new Uint8Array(data)
  const n = typeof size === 'number' && size > 0 && size <= bytes.length ? size : bytes.length
  if (n < 16) return null
  const v = new DataView(data)
  return { type: v.getUint16(2, true), port2: v.getUint16(6, true), body: bytes.slice(16, n) }
}
