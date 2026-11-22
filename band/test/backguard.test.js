import test from 'node:test'
import assert from 'node:assert/strict'
import { sideKey, startLeave, endBack, backingActive, BACK_DEBOUNCE_MS, BACK_STALE_MS } from '../lib/backguard.js'

const folder = (depth) => ({ kind: 'index', depth: depth })

test('first click in a folder starts a back chain of `depth` steps', () => {
  const g = {}
  assert.deepEqual(sideKey(g, 1000, folder(2), 'CLICK'), { handled: true, steps: 2 })
  assert.equal(backingActive(g, 1000), true)
})

test('double event from one press: the second is swallowed, no second back', () => {
  const g = {}
  assert.deepEqual(sideKey(g, 1000, folder(2), 'CLICK'), { handled: true, steps: 2 })
  assert.deepEqual(sideKey(g, 1040, folder(2), 'RELEASE'), { handled: true, steps: 0 })
  assert.deepEqual(sideKey(g, 1080, folder(1), 'CLICK'), { handled: true, steps: 0 })
})

test('trailing event after the destination built is debounced, not a root exit', () => {
  const g = {}
  sideKey(g, 1000, folder(1), 'CLICK')
  endBack(g)
  assert.equal(backingActive(g, 1100), false)
  assert.deepEqual(sideKey(g, 1100, folder(0), 'RELEASE'), { handled: true, steps: 0 })
  assert.deepEqual(sideKey(g, 1000 + BACK_DEBOUNCE_MS + 1, folder(0), 'CLICK'), { handled: false, steps: 0 })
})

test('gone-folder unwind then a side press: the press is swallowed', () => {
  const g = {}
  assert.equal(startLeave(g, 1000), true)
  assert.deepEqual(sideKey(g, 1500, folder(3), 'CLICK'), { handled: true, steps: 0 })
})

test('side press then a gone-folder unwind: leave does nothing', () => {
  const g = {}
  sideKey(g, 1000, folder(2), 'CLICK')
  assert.equal(startLeave(g, 1100), false)
})

test('guard cleared after the destination builds: new presses and unwinds work again', () => {
  const g = { pendingBack: 2 }
  sideKey(g, 1000, folder(2), 'CLICK')
  endBack(g)
  assert.equal(g.pendingBack, 0)
  assert.equal(backingActive(g, 1001), false)
  assert.deepEqual(sideKey(g, 2000, folder(1), 'CLICK'), { handled: true, steps: 1 })
  endBack(g)
  assert.equal(startLeave(g, 3000), true)
})

test('stale guard (destination never built) recovers after BACK_STALE_MS', () => {
  const g = {}
  sideKey(g, 1000, folder(2), 'CLICK')
  assert.equal(backingActive(g, 1000 + BACK_STALE_MS - 1), true)
  assert.equal(backingActive(g, 1000 + BACK_STALE_MS + 1), false)
  assert.deepEqual(sideKey(g, 1000 + BACK_STALE_MS + 1, folder(2), 'CLICK'), { handled: true, steps: 2 })
})

test('non-folder pages and root keep the system default; press/long-press in a folder are swallowed', () => {
  const g = {}
  assert.deepEqual(sideKey(g, 1000, { kind: 'result', depth: 0 }, 'CLICK'), { handled: false, steps: 0 })
  assert.deepEqual(sideKey(g, 1000, null, 'CLICK'), { handled: false, steps: 0 })
  assert.deepEqual(sideKey(g, 1000, folder(0), 'CLICK'), { handled: false, steps: 0 })
  assert.deepEqual(sideKey(g, 1000, folder(2), 'PRESS'), { handled: true, steps: 0 })
  assert.equal(backingActive(g, 1000), false)
})
