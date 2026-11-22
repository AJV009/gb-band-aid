import test from 'node:test'
import assert from 'node:assert/strict'
import { PressFlow, pressStyle, HOLD_MS, ARM_MS, PROMPT } from '../lib/press.js'

const P = { x: 50, y: 50 }
const types = (fx) => fx.map((f) => f.type)

test('pressStyle: hold2 unless the tree says hold', () => {
  assert.equal(pressStyle('hold'), 'hold')
  for (const s of ['hold2', undefined, '', 'tap', 'confirm', null]) assert.equal(pressStyle(s), 'hold2')
  assert.equal(HOLD_MS, 750)
  assert.equal(ARM_MS, 4000)
})

test('hold: one full hold fires with via hold', () => {
  const f = new PressFlow('hold')
  assert.deepEqual(types(f.down('a', 0, P)), ['start'])
  assert.deepEqual(f.tick(300), [{ type: 'fill', target: 'a', frac: 0.4 }])
  assert.deepEqual(f.tick(750), [{ type: 'fire', target: 'a', via: 'hold' }])
  assert.equal(f.state, 'idle')
  assert.deepEqual(f.up(800), [])
})

test('hold2: first hold prompts, release keeps it armed, second hold fires with via hold2', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P)
  assert.deepEqual(f.tick(760), [{ type: 'prompt', target: 'a' }])
  assert.equal(f.state, 'armed')
  assert.deepEqual(f.up(900), [])
  assert.equal(f.state, 'armed')
  assert.deepEqual(types(f.down(PROMPT, 2000, P)), ['start'])
  assert.equal(f.target, 'a')
  assert.equal(f.tick(2375)[0].type, 'fill')
  assert.deepEqual(f.tick(2750), [{ type: 'fire', target: 'a', via: 'hold2' }])
  assert.equal(f.state, 'idle')
})

test('hold2: a tap on the prompt cancels quietly', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P); f.tick(750); f.up(800)
  f.down(PROMPT, 1000, P)
  assert.deepEqual(f.up(1200), [{ type: 'cancel', target: 'a' }])
  assert.equal(f.state, 'idle')
})

test('hold2: the armed prompt times out after 4 s', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P); f.tick(750); f.up(800)
  assert.deepEqual(f.tick(4700), [])
  assert.deepEqual(f.tick(4750), [{ type: 'cancel', target: 'a' }])
  assert.equal(f.state, 'idle')
})

test('a second hold started in the window may finish after it', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P); f.tick(750); f.up(800)
  f.down(PROMPT, 4500, P)
  assert.equal(f.tick(4800)[0].type, 'fill')
  assert.equal(f.tick(5250)[0].type, 'fire')
})

test('moving more than 8 px cancels in every stage; small jitter does not', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P)
  assert.deepEqual(f.move({ x: 53, y: 54 }), [])
  assert.deepEqual(f.move({ x: 50, y: 60 }), [{ type: 'cancel', target: 'a' }])
  assert.equal(f.state, 'idle')
  f.down('a', 1000, P); f.tick(1750)
  assert.deepEqual(f.move({ x: 70, y: 50 }), [{ type: 'cancel', target: 'a' }])
  f.down('a', 2000, P); f.tick(2750); f.up(2800); f.down(PROMPT, 3000, P)
  assert.deepEqual(f.move({ x: 50, y: 30 }), [{ type: 'cancel', target: 'a' }])
  assert.deepEqual(f.move({ x: 0, y: 0 }), [])
})

test('a short tap on an item is a quiet cancel, never a fire', () => {
  const f = new PressFlow('hold')
  f.down('a', 0, P)
  assert.deepEqual(f.up(200), [{ type: 'cancel', target: 'a' }])
  assert.deepEqual(f.tick(2000), [])
})

test('touching another item while armed drops the prompt and starts a new hold there', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P); f.tick(750); f.up(800)
  assert.deepEqual(f.down('b', 1000, P), [{ type: 'cancel', target: 'a' }, { type: 'start', target: 'b' }])
  assert.equal(f.target, 'b')
  assert.equal(f.state, 'hold1')
})

test('reset clears everything; ticks while idle do nothing', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P)
  assert.deepEqual(f.reset(), [{ type: 'cancel', target: 'a' }])
  assert.deepEqual(f.reset(), [])
  assert.deepEqual(f.tick(5000), [])
  assert.equal(f.busy(), false)
})

test('lifting far from the down point after the prompt appeared cancels it (MOVE may never arrive)', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P); f.tick(750)
  assert.deepEqual(f.up(900, { x: 50, y: 120 }), [{ type: 'cancel', target: 'a' }])
  f.down('a', 1000, P); f.tick(1750)
  assert.deepEqual(f.up(1800, { x: 52, y: 51 }), [])
  assert.equal(f.state, 'armed')
})

test('hold2: one continuous 10 s hold never fires; the prompt waits for the finger to lift', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P)
  const fx = []
  for (let t = 50; t <= 10000; t += 50) fx.push(...f.tick(t))
  assert.equal(fx.some((e) => e.type === 'fire'), false)
})

test('hold2: a down on the prompt before the first finger lifted is ignored', () => {
  const f = new PressFlow('hold2')
  f.down('a', 0, P); f.tick(750)
  assert.deepEqual(f.down(PROMPT, 800, P), [])
  assert.equal(f.state, 'armed')
  assert.equal(f.tick(1600).some((e) => e.type === 'fire'), false)
  f.up(1700, P)
  assert.deepEqual(types(f.down(PROMPT, 1800, P)), ['start'])
})

test('a scroll of the page layer (> 4 px) cancels a running hold even without MOVE events', () => {
  const f = new PressFlow('hold')
  f.down('a', 0, P, -100)
  assert.equal(f.tick(100, -103)[0].type, 'fill')
  assert.deepEqual(f.tick(200, -110), [{ type: 'cancel', target: 'a' }])
  assert.equal(f.tick(800, -110).length, 0)
  const g = new PressFlow('hold2')
  g.down('a', 0, P, 0)
  assert.deepEqual(g.tick(760, -30), [{ type: 'cancel', target: 'a' }])
  assert.equal(g.state, 'idle')
})

test('MOVE without numeric coordinates counts as moved once a hold runs', () => {
  const f = new PressFlow('hold')
  assert.deepEqual(f.move({}), [])
  f.down('a', 0, P)
  assert.deepEqual(f.move({}), [{ type: 'cancel', target: 'a' }])
  f.down('a', 1000, P)
  assert.deepEqual(f.move(undefined), [{ type: 'cancel', target: 'a' }])
})
