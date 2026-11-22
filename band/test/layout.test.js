import test from 'node:test'
import assert from 'node:assert/strict'
import { rowRect, tileRect, contentHeight, holdFraction, holdDone, parseColor, cooling, labelColor } from '../lib/layout.js'
import { iconSrc } from '../lib/icons.js'

test('rows: 186x64 at x4, 72 pitch from y48', () => {
  assert.deepEqual(rowRect(0), { x: 4, y: 48, w: 186, h: 64 })
  assert.deepEqual(rowRect(2), { x: 4, y: 192, w: 186, h: 64 })
})

test('tiles: 2 columns, 92 squares on a 96 pitch from y48', () => {
  assert.deepEqual(tileRect(0), { x: 3, y: 48, w: 92, h: 92 })
  assert.deepEqual(tileRect(1), { x: 99, y: 48, w: 92, h: 92 })
  assert.deepEqual(tileRect(3), { x: 99, y: 144, w: 92, h: 92 })
})

test('contentHeight covers the last item plus a margin, at least a screen', () => {
  assert.equal(contentHeight('rows', 1), 368)
  assert.equal(contentHeight('rows', 8), 48 + 8 * 72 + 8)
  assert.equal(contentHeight('tiles', 8), 48 + 4 * 96 + 8)
})

test('hold: fraction grows over 1 s, done only at 1 s', () => {
  assert.equal(holdFraction(0), 0)
  assert.equal(holdFraction(500), 0.5)
  assert.equal(holdFraction(5000), 1)
  assert.equal(holdDone(999), false)
  assert.equal(holdDone(1000), true)
})

test('parseColor accepts #RRGGBB, falls back otherwise', () => {
  assert.equal(parseColor('#FE394E', 1), 0xfe394e)
  assert.equal(parseColor('fe394e', 1), 0xfe394e)
  assert.equal(parseColor('red', 7), 7)
  assert.equal(parseColor(null, 7), 7)
})

test('cooling is true until the deadline', () => {
  assert.equal(cooling(1000, 1500), true)
  assert.equal(cooling(2000, 1500), false)
})

test('labelColor: risky red, no-phone grey, else item colour or white', () => {
  assert.equal(labelColor({ safety: 'hold' }, true), 0xfe394e)
  assert.equal(labelColor({ safety: 'confirm' }, true), 0xfe394e)
  assert.equal(labelColor({ safety: 'none' }, false), 0x6a6a6a)
  assert.equal(labelColor({ safety: 'none', color: '#00FF00' }, true), 0x00ff00)
  assert.equal(labelColor({ safety: 'none' }, true), 0xffffff)
})

test('iconSrc maps known names to sized files, unknown to null', () => {
  assert.equal(iconSrc('power', 24), 'i_power_24.png')
  assert.equal(iconSrc('Lock', 48), 'i_lock_48.png')
  assert.equal(iconSrc('nonsense', 24), null)
  assert.equal(iconSrc(null, 24), null)
})
