import test from 'node:test'
import assert from 'node:assert/strict'
import { Session } from '../lib/session.js'

function rig(cached, now) {
  const sent = [], events = [], saved = []
  let id = 0
  const timers = new Map()
  const deps = {
    send: (t) => sent.push(JSON.parse(t)),
    emit: (e) => events.push(e),
    save: (tree, seq) => saved.push({ tree, seq }),
    setTimer: (fn, ms) => { timers.set(++id, { fn, ms }); return id },
    clearTimer: (i) => timers.delete(i),
    now: () => (now === undefined ? 0 : now),
  }
  const s = new Session(deps, cached)
  const fire = (ms) => { for (const [i, t] of [...timers]) if (t.ms === ms) { timers.delete(i); t.fn() } }
  return { s, sent, events, saved, timers, fire }
}
const TREE = { version: 3, root: { id: 'r', label: 'H', kind: 'folder', children: [] } }

test('start: hello carries cached version (0 when none) after the open ack', () => {
  const a = rig(); a.s.start(); a.s.onOpenAck()
  assert.deepEqual(a.sent, [{ t: 'hello', v: 0 }])
  const b = rig({ tree: TREE, seq: 9 }); b.s.start(); b.s.onOpenAck()
  assert.deepEqual(b.sent, [{ t: 'hello', v: 3 }])
})

test('hello timeout of 3 s moves to no-phone; a late ok recovers', () => {
  const r = rig({ tree: TREE, seq: 0 }); r.s.start()
  assert.equal(r.s.status(), 'wait')
  r.fire(3000)
  assert.equal(r.s.status(), 'none')
  assert.deepEqual(r.events.at(-1), { e: 'phone', status: 'none' })
  r.s.receive({ t: 'ok', k: 'K' })
  assert.equal(r.s.status(), 'ok')
})

test('ok clears the hello timer', () => {
  const r = rig(); r.s.start(); r.s.receive({ t: 'ok', k: 'K' })
  r.fire(3000)
  assert.equal(r.s.status(), 'ok')
})

test('ok or tree without k means nokey and presses are refused', () => {
  const r = rig({ tree: TREE, seq: 0 }); r.s.start(); r.s.receive({ t: 'ok', k: '' })
  assert.equal(r.s.status(), 'nokey')
  assert.equal(r.s.press('a', 'tap'), null)
  assert.equal(r.sent.length, 0)
})

test('tree is stored, saved and announced', () => {
  const r = rig(); r.s.start(); r.s.receive({ t: 'tree', tree: TREE, k: 'K' })
  assert.equal(r.s.tree.version, 3)
  assert.equal(r.saved.at(-1).tree, TREE)
  assert.equal(r.events.some((e) => e.e === 'tree'), true)
  assert.equal(r.s.status(), 'ok')
})

test('press echoes the key, bumps n from the cached counter and persists it', () => {
  const r = rig({ tree: TREE, seq: 41 }); r.s.start(); r.s.receive({ t: 'ok', k: 'KEY' })
  const n = r.s.press('a1', 'confirm')
  assert.equal(n, 42)
  assert.deepEqual(r.sent.at(-1), { t: 'press', id: 'a1', v: 3, n: 42, via: 'hold2', k: 'KEY' })
  assert.equal(r.saved.at(-1).seq, 42)
  assert.equal(r.s.press('a2', 'tap'), null)
  assert.equal(r.s.pending.id, 'a1')
})

test('result for the pending press is delivered and frees the slot', () => {
  const r = rig({ tree: TREE, seq: 0 }); r.s.start(); r.s.receive({ t: 'ok', k: 'K' })
  const n = r.s.press('a', 'tap')
  r.s.receive({ t: 'busy', n })
  r.s.receive({ t: 'result', n, ok: true, title: 'Done', text: 'x' })
  assert.deepEqual(r.events.at(-1), { e: 'result', ok: true, title: 'Done', text: 'x' })
  assert.equal(r.s.pending, null)
  assert.equal(r.timers.size, 0)
  assert.equal(r.s.press('a', 'tap'), n + 1)
})

test('stale result (other n) is ignored', () => {
  const r = rig({ tree: TREE, seq: 0 }); r.s.start(); r.s.receive({ t: 'ok', k: 'K' })
  r.s.press('a', 'tap')
  const before = r.events.length
  r.s.receive({ t: 'result', n: 99, ok: true, title: '', text: '' })
  assert.equal(r.events.length, before)
  assert.notEqual(r.s.pending, null)
})

test('press timeout of 15 s yields a No reply result', () => {
  const r = rig({ tree: TREE, seq: 0 }); r.s.start(); r.s.receive({ t: 'ok', k: 'K' })
  r.s.press('a', 'tap'); r.fire(15000)
  assert.equal(r.events.at(-1).e, 'result')
  assert.equal(r.events.at(-1).ok, false)
  assert.equal(r.events.at(-1).title, 'No reply')
  assert.equal(r.s.pending, null)
})

test('busy restarts the 15 s timer', () => {
  const r = rig({ tree: TREE, seq: 0 }); r.s.start(); r.s.receive({ t: 'ok', k: 'K' })
  const n = r.s.press('a', 'tap')
  const ids = [...r.timers.keys()]
  r.s.receive({ t: 'busy', n })
  assert.equal(r.timers.size, 1)
  assert.notDeepEqual([...r.timers.keys()], ids)
})

test('stale-menu result followed by a fresh tree redraws', () => {
  const r = rig({ tree: TREE, seq: 0 }); r.s.start(); r.s.receive({ t: 'ok', k: 'K' })
  const n = r.s.press('a', 'tap')
  r.s.receive({ t: 'result', n, ok: false, title: 'Menu changed', text: 'Try again' })
  r.s.receive({ t: 'tree', tree: { version: 4, root: TREE.root }, k: 'K2' })
  assert.equal(r.s.tree.version, 4)
  assert.equal(r.events.at(-1).e, 'tree')
  r.s.press('a', 'tap')
  assert.equal(r.sent.at(-1).k, 'K2')
  assert.equal(r.sent.at(-1).v, 4)
})

test('no-phone state retries the open every 10 s until connected', () => {
  const r = rig(); let retries = 0
  r.s.d.retry = () => { retries++ }
  r.s.start(); r.fire(3000)
  assert.equal(r.s.status(), 'none')
  r.fire(10000); assert.equal(retries, 1)
  r.fire(10000); assert.equal(retries, 2)
  r.s.receive({ t: 'ok', k: 'K' })
  r.fire(10000); assert.equal(retries, 2)
})

test('seq starts at the wall clock in seconds when that is ahead of the cache (fresh install)', () => {
  const a = rig({ tree: TREE, seq: 41 }, 1_700_000_000_000); a.s.start(); a.s.receive({ t: 'ok', k: 'K' })
  assert.equal(a.s.press('a', 'tap'), 1_700_000_001)
  const b = rig({ tree: TREE, seq: 1_800_000_000 }, 1_700_000_000_000); b.s.start(); b.s.receive({ t: 'ok', k: 'K' })
  assert.equal(b.s.press('a', 'tap'), 1_800_000_001)
})

test('nokey state also retries every 10 s, so allowing Gadgetbridge takes effect without reopening', () => {
  const r = rig({ tree: TREE, seq: 0 }); let retries = 0
  r.s.d.retry = () => { retries++ }
  r.s.start(); r.s.receive({ t: 'ok', k: '' })
  assert.equal(r.s.status(), 'nokey')
  r.fire(10000); assert.equal(retries, 1)
  r.fire(10000); assert.equal(retries, 2)
  r.s.receive({ t: 'ok', k: 'K' })
  assert.equal(r.s.status(), 'ok')
  r.fire(10000); assert.equal(retries, 2)
})

test('press style follows the tree; negative v is echoed as is in hello and press', () => {
  const tree = { version: -5, press: 'hold', root: TREE.root }
  const r = rig({ tree, seq: 1 }); r.s.start(); r.s.onOpenAck()
  assert.deepEqual(r.sent.at(-1), { t: 'hello', v: -5 })
  assert.equal(r.s.style(), 'hold')
  r.s.receive({ t: 'ok', k: 'K' })
  r.s.press('a', r.s.style())
  assert.equal(r.sent.at(-1).v, -5)
  assert.equal(r.sent.at(-1).via, 'hold')
  r.s.receive({ t: 'tree', tree: { version: 6, root: TREE.root }, k: 'K' })
  assert.equal(r.s.style(), 'hold2')
  assert.equal(rig().s.style(), 'hold2')
})

test('press sends the tree style as via, whatever the caller passes', () => {
  const r = rig({ tree: { version: 2, press: 'hold2', root: TREE.root }, seq: 1 })
  r.s.start(); r.s.receive({ t: 'ok', k: 'K' })
  r.s.press('a', 'tap')
  assert.equal(r.sent.at(-1).via, 'hold2')
})
