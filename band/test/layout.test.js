import test from 'node:test'
import assert from 'node:assert/strict'
import {
  rowRect, tileRect, contentHeight, parseColor, cooling, labelColor, bgColor,
  capItems, MAX_ITEMS, barWidth, itemBoxes, promptRect, outlineColor, promptHeight, PROMPT_HEIGHTS, hitSrc, sideAction, actionName, goneFolderPlan,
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

test('barWidth: hold bar grows across the item inside an 8 px margin, never below 6 px', () => {
  assert.equal(barWidth(0, 92), 6)
  assert.equal(barWidth(0.5, 92), 38)
  assert.equal(barWidth(1, 186), 170)
  assert.equal(barWidth(3, 186), 170)
})

test('itemBoxes: the contract numbers the phone preview mirrors', () => {
  const t = tileRect(1)
  assert.deepEqual(itemBoxes('tiles', t, 'action'), {
    icon: { x: 121, y: 52 }, label: { x: 101, y: 100, w: 88, h: 38 }, chevron: null })
  assert.deepEqual(itemBoxes('tiles', t, 'folder').chevron, { x: 163, y: 52 })
  assert.deepEqual(itemBoxes('tiles', t, 'label'), { icon: null, label: { x: 101, y: 50, w: 88, h: 88 }, chevron: null })
  const r = rowRect(0)
  assert.deepEqual(itemBoxes('rows', r, 'action'), {
    icon: { x: 16, y: 68 }, label: { x: 50, y: 52, w: 112, h: 56 }, chevron: null })
  assert.deepEqual(itemBoxes('rows', r, 'action', true).label, { x: 18, y: 52, w: 144, h: 56 })
  assert.deepEqual(itemBoxes('rows', r, 'folder').chevron, { x: 162, y: 68 })
  assert.deepEqual(itemBoxes('rows', r, 'label'), { icon: null, label: { x: 18, y: 52, w: 158, h: 56 }, chevron: null })
})

test('promptRect: full width, centred on the item, kept inside the page', () => {
  assert.deepEqual(promptRect(rowRect(2), 120, 368), { x: 0, y: 164, w: 194, h: 120 })
  assert.deepEqual(promptRect(rowRect(0), 120, 368), { x: 0, y: 20, w: 194, h: 120 })
  assert.deepEqual(promptRect({ x: 4, y: 330, w: 186, h: 64 }, 120, 400), { x: 0, y: 280, w: 194, h: 120 })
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

test('outlineColor: red outline, white on a red-ish background', () => {
  assert.equal(outlineColor(0x1f1f20), 0xfe394e)
  assert.equal(outlineColor(0x0061fe), 0xfe394e)
  assert.equal(outlineColor(0xfe394e), 0xffffff)
  assert.equal(outlineColor(0xe53935), 0xffffff)
})

test('promptHeight: text height + 40, snapped up to a shipped touch-layer size', () => {
  assert.equal(promptHeight(20), 92)
  assert.equal(promptHeight(85), 150)
  assert.equal(promptHeight(1000), 300)
  assert.equal(promptHeight(NaN), 120)
  for (const h of PROMPT_HEIGHTS) assert.ok(h >= 92 && h <= 300)
})

test('hitSrc: a transparent PNG for every touch target size', () => {
  assert.equal(hitSrc(186, 64), 'hit_186x64.png')
  assert.equal(hitSrc(92, 92), 'hit_92x92.png')
})
