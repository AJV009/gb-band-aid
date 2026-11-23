import test from 'node:test'
import assert from 'node:assert/strict'
import { PressFlow, pressStyle, HOLD_MS, ARM_MS, SHOW_MS } from '../lib/press.js'

const P = { x: 50, y: 50 }
const types = (fx) => fx.map((f) => f.type)
/** Ticks every 50 ms from [from] to [to] (inclusive), collecting effects. */
const run = (f, from, to, y) => { const fx = []; for (let t = from; t <= to; t += 50) fx.push(...f.tick(t, y)); return fx }
/** hold2 flow taken to armed and lifted on 'a'; returns the arm seq. */
const armed = (f) => { f.down('a', 0, P); const fx = run(f, 50, 750); f.up(800, P); return fx[fx.length - 1].seq }

test('pressStyle: hold2 unless the tree says hold; timing constants', () => {
  assert.equal(pressStyle('hold'), 'hold')
  for (const s of ['hold2', undefined, '', 'tap', 'confirm', null]) assert.equal(pressStyle(s), 'hold2')
  assert.equal(HOLD_MS, 750)
  assert.equal(ARM_MS, 4000)
  assert.equal(SHOW_MS, 120)
})

test('idle -> hold1: start is white and the bar stays hidden before 120 ms', () => {
  const f = new PressFlow('hold2')
  assert.deepEqual(f.down('a', 0, P), [{ type: 'start', target: 'a', red: false }])
  assert.equal(f.state, 'hold1')
  assert.deepEqual(f.tick(50), [])
  assert.deepEqual(f.tick(100), [])
  assert.deepEqual(f.tick(150), [{ type: 'fill', target: 'a', frac: 150 / 750, red: false }])
})

test('hold: one full hold fires with via hold', () => {
  const f = new PressFlow('hold')
  f.down('a', 0, P)
  assert.deepEqual(f.tick(300), [{ type: 'fill', target: 'a', frac: 0.4, red: false }])
  assert.deepEqual(f.tick(750), [{ type: 'fire', target: 'a', via: 'hold' }])
  assert.equal(f.state, 'idle')
  assert.deepEqual(f.up(800, P), [])
})

test('hold2: hold1 arms, lift keeps it armed, hold2 refills red and fires with via hold2', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P)
  assert.deepEqual(f.tick(760), [{ type: 'arm', target: 'a', seq: 1 }])
  assert.equal(f.state, 'armed')
  assert.equal(f.holding(), true, 'tick keeps running until the finger lifts')
  assert.deepEqual(f.up(900, P), [])
  assert.equal(f.state, 'armed')
  assert.equal(f.holding(), false)
  assert.deepEqual(f.down('a', 2000, P), [{ type: 'start', target: 'a', red: true }])
  assert.equal(f.state, 'hold2')
  assert.deepEqual(f.tick(2100), [], 'hidden change before 120 ms in hold2 too')
  assert.deepEqual(f.tick(2375), [{ type: 'fill', target: 'a', frac: 0.5, red: true }])
  assert.deepEqual(f.tick(2750), [{ type: 'fire', target: 'a', via: 'hold2' }])
  assert.equal(f.state, 'idle')
})

test('cancel: an early UP in hold1', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P); f.tick(300)
  assert.deepEqual(f.up(400, P), [{ type: 'cancel', target: 'a' }])
  assert.equal(f.state, 'idle')
  assert.deepEqual(run(f, 450, 2000), [])
})

test('cancel: a slide of more than 8 px (small jitter does not)', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P)
  assert.deepEqual(f.move({ x: 53, y: 54 }), [])
  assert.deepEqual(f.move({ x: 50, y: 60 }), [{ type: 'cancel', target: 'a' }])
  assert.equal(f.state, 'idle')
  assert.deepEqual(f.move({ x: 0, y: 0 }), [], 'idle MOVE does nothing')
})

test('cancel: the page layer moving more than 4 px (scroll without MOVE events)', () => {
  const f = new PressFlow('hold')
  f.down('a', 0, P, -100)
  assert.deepEqual(f.tick(150, -103)[0].type, 'fill')
  assert.deepEqual(f.tick(200, -110), [{ type: 'cancel', target: 'a' }])
  assert.deepEqual(f.tick(800, -110), [])
  const g = new PressFlow('hold2')
  g.down('a', 0, P, 0)
  assert.deepEqual(g.tick(60, -30), [{ type: 'cancel', target: 'a' }], 'a scroll inside 120 ms never shows the bar')
})

test('cancel: UP or a slide in hold2 cancels everything', () => {
  const f = new PressFlow('hold2')
  armed(f)
  f.down('a', 1000, P); f.tick(1300)
  assert.deepEqual(f.up(1400, P), [{ type: 'cancel', target: 'a' }])
  assert.equal(f.state, 'idle')
  const g = new PressFlow('hold2')
  armed(g)
  g.down('a', 1000, P)
  assert.deepEqual(g.move({ x: 50, y: 30 }), [{ type: 'cancel', target: 'a' }])
  assert.equal(g.state, 'idle')
})

test('cancel: DOWN on another tile cancels the armed one and starts hold1 there', () => {
  const f = new PressFlow('hold2')
  armed(f)
  assert.deepEqual(f.down('b', 1000, P), [{ type: 'cancel', target: 'a' }, { type: 'start', target: 'b', red: false }])
  assert.equal(f.target, 'b')
  assert.equal(f.state, 'hold1')
})

test('cancel: the ARM timeout (only for the arm it belongs to)', () => {
  const f = new PressFlow('hold2')
  const seq = armed(f)
  assert.deepEqual(f.timeout(seq - 1), [])
  assert.equal(f.state, 'armed')
  assert.deepEqual(f.timeout(seq), [{ type: 'cancel', target: 'a' }])
  assert.equal(f.state, 'idle')
  assert.deepEqual(f.timeout(seq), [])
})

test('an old arm timeout never cancels a later arm', () => {
  const f = new PressFlow('hold2')
  const s1 = armed(f)
  f.down('b', 1000, P); run(f, 1050, 1750); f.up(1800, P)
  assert.equal(f.state, 'armed')
  assert.deepEqual(f.timeout(s1), [])
  assert.equal(f.state, 'armed')
})

test('a second hold started in the window may finish after it', () => {
  const f = new PressFlow('hold2')
  const seq = armed(f)
  f.down('a', 3900, P)
  assert.deepEqual(f.timeout(seq), [], 'the timeout is late: hold2 already runs')
  assert.equal(f.tick(4200)[0].type, 'fill')
  assert.equal(f.tick(3900 + 750)[0].type, 'fire')
})

test('no fire without a lift between the two holds: one continuous 10 s hold never fires', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P)
  const fx = run(f, 50, 10000)
  assert.equal(fx.some((e) => e.type === 'fire'), false)
  assert.deepEqual(types(fx), ['fill', 'fill', 'fill', 'fill', 'fill', 'fill', 'fill', 'fill', 'fill', 'fill', 'fill', 'fill', 'arm'])
})

test('no fire without a lift: a DOWN on the armed tile before the first finger lifted is ignored', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P); run(f, 50, 750)
  assert.deepEqual(f.down('a', 800, P), [])
  assert.equal(f.state, 'armed')
  assert.equal(run(f, 850, 1700).some((e) => e.type === 'fire'), false)
  f.up(1700, P)
  assert.deepEqual(types(f.down('a', 1800, P)), ['start'])
})

test('lifting far from the down point after arming cancels (MOVE may never arrive); a still lift keeps it armed', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P); run(f, 50, 750)
  assert.deepEqual(f.up(900, { x: 50, y: 120 }), [{ type: 'cancel', target: 'a' }])
  f.down('a', 1000, P); run(f, 1050, 1750)
  assert.deepEqual(f.up(1800, { x: 52, y: 51 }), [])
  assert.equal(f.state, 'armed')
})

test('a scroll while the finger still rests after arming cancels', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P, 0); run(f, 50, 750, 0)
  assert.equal(f.state, 'armed')
  assert.deepEqual(f.tick(800, -20), [{ type: 'cancel', target: 'a' }])
})

test('MOVE without numeric coordinates counts as moved once a hold runs', () => {
  const f = new PressFlow('hold')
  assert.deepEqual(f.move({}), [])
  f.down('a', 0, P)
  assert.deepEqual(f.move({}), [{ type: 'cancel', target: 'a' }])
  f.down('a', 1000, P)
  assert.deepEqual(f.move(undefined), [{ type: 'cancel', target: 'a' }])
})

test('reset clears everything; ticks while idle do nothing', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P)
  assert.deepEqual(f.reset(), [{ type: 'cancel', target: 'a' }])
  assert.deepEqual(f.reset(), [])
  assert.deepEqual(f.tick(5000), [])
  assert.equal(f.holding(), false)
})
