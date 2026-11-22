import test from 'node:test'
import assert from 'node:assert/strict'
import {
  rowRect, tileRect, contentHeight, holdFraction, holdDone, parseColor, cooling, labelColor, bgColor,
  capItems, MAX_ITEMS, fillSpec, sideAction, actionName, goneFolderPlan,
} from '../lib/layout.js'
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

test('labelColor: white with the phone, grey without (risky items keep white text)', () => {
  assert.equal(labelColor({ safety: 'hold' }, true), 0xffffff)
  assert.equal(labelColor({ safety: 'confirm' }, true), 0xffffff)
  assert.equal(labelColor({ safety: 'none' }, false), 0x6a6a6a)
  assert.equal(labelColor({ safety: 'none', color: '#00FF00' }, true), 0xffffff)
})

test('bgColor: the item colour as background, default row colour otherwise', () => {
  assert.equal(bgColor({ color: '#00FF00' }), 0x00ff00)
  assert.equal(bgColor({ color: 'nonsense' }), 0x1f1f20)
  assert.equal(bgColor({}), 0x1f1f20)
})

test('iconSrc maps known names to sized files, unknown to null', () => {
  assert.equal(iconSrc('power', 24), 'i_power_24.png')
  assert.equal(iconSrc('Lock', 48), 'i_lock_48.png')
  assert.equal(iconSrc('nonsense', 24), null)
  assert.equal(iconSrc(null, 24), null)
})


test('capItems keeps 30 and adds a +N more row', () => {
  const mk = (n) => Array.from({ length: n }, (_, i) => ({ id: 'i' + i, label: 'L' + i, kind: 'action' }))
  assert.equal(MAX_ITEMS, 30)
  assert.equal(capItems(mk(30)).length, 30)
  const c = capItems(mk(33))
  assert.equal(c.length, 31)
  assert.equal(c[30].kind, 'more')
  assert.equal(c[30].label, '+3 more - reorganise on phone')
  assert.equal(c[29].id, 'i29')
})

test('fillSpec: square-cornered sliver until wide enough for the radius', () => {
  assert.deepEqual(fillSpec(0, 186), { w: 1, radius: 0 })
  assert.deepEqual(fillSpec(100, 186), { w: 1, radius: 0 })
  assert.deepEqual(fillSpec(500, 186), { w: 93, radius: 16 })
  assert.deepEqual(fillSpec(1000, 186), { w: 186, radius: 16 })
})

test('sideAction: back `depth` pages on click/release in a folder, swallow other actions, default at root', () => {
  assert.deepEqual(sideAction(2, 'CLICK'), { act: 'back', steps: 2 })
  assert.deepEqual(sideAction(1, 'RELEASE'), { act: 'back', steps: 1 })
  assert.deepEqual(sideAction(3, 'PRESS'), { act: 'ignore' })
  assert.deepEqual(sideAction(3, 'LONG_PRESS'), { act: 'ignore' })
  assert.deepEqual(sideAction(0, 'CLICK'), { act: 'default' })
  assert.deepEqual(sideAction(0, 'PRESS'), { act: 'default' })
})


test('actionName: only a known PRESS / LONG_PRESS is held back, everything else counts as a click', () => {
  const k = { CLICK: 0, RELEASE: 1, PRESS: 2, LONG_PRESS: 3 }
  assert.equal(actionName(2, k), 'PRESS')
  assert.equal(actionName(3, k), 'PRESS')
  assert.equal(actionName(0, k), 'CLICK')
  assert.equal(actionName(1, k), 'RELEASE')
  assert.equal(actionName(99, k), 'CLICK')
  assert.equal(actionName(2, undefined), 'CLICK')
  assert.equal(actionName(undefined, {}), 'CLICK')
})

test('goneFolderPlan: unwind the real stack by going back, never reload at depth', () => {
  assert.deepEqual(goneFolderPlan(3), { act: 'back', steps: 3 })
  assert.deepEqual(goneFolderPlan(1), { act: 'back', steps: 1 })
  assert.deepEqual(goneFolderPlan(0), { act: 'reload' })
})
