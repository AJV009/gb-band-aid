import test from 'node:test'
import assert from 'node:assert/strict'
import { APP_ID, TYPE, utf8Encode, utf8Decode, encodeFrame, decodeFrame } from '../lib/frame.js'

test('utf8 round-trips ASCII, 2/3-byte and astral characters', () => {
  for (const s of ['hello', 'Café', '日本', 'a😀b', '']) {
    assert.equal(utf8Decode(Uint8Array.from(utf8Encode(s))), s)
  }
})

test('utf8Decode rejects malformed bytes and control characters', () => {
  assert.equal(utf8Decode([0xff, 0x41]), null)
  assert.equal(utf8Decode([0xc3]), null)
  assert.equal(utf8Decode([0x01]), null)
  assert.equal(utf8Decode([0x0a, 0x41]), '\nA')
})

test('encodeFrame writes the 16-byte header little-endian then the body', () => {
  const buf = encodeFrame(TYPE.MESSAGE, 1004, [0x7b, 0x7d])
  const v = new DataView(buf)
  assert.equal(buf.byteLength, 18)
  assert.equal(v.getUint8(0), 1)
  assert.equal(v.getUint8(1), 1)
  assert.equal(v.getUint16(2, true), 4)
  assert.equal(v.getUint16(4, true), 20)
  assert.equal(v.getUint16(6, true), 1004)
  assert.equal(v.getUint32(8, true), APP_ID)
  assert.equal(v.getUint32(12, true), 0)
  assert.deepEqual([...new Uint8Array(buf, 16)], [0x7b, 0x7d])
})

test('APP_ID is the Band-Aid id', () => assert.equal(APP_ID, 5271193))

test('decodeFrame reads type, port and body, honouring size', () => {
  const buf = encodeFrame(TYPE.MESSAGE, 1004, utf8Encode('{"t":"ok"}'))
  const f = decodeFrame(buf, buf.byteLength)
  assert.equal(f.type, 4)
  assert.equal(f.port2, 1004)
  assert.equal(utf8Decode(f.body), '{"t":"ok"}')
  const cut = decodeFrame(buf, 16 + 3)
  assert.equal(cut.body.length, 3)
})

test('decodeFrame returns null for short or empty input', () => {
  assert.equal(decodeFrame(null, 0), null)
  assert.equal(decodeFrame(new ArrayBuffer(10), 10), null)
})
