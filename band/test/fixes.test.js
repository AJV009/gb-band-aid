import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync, readdirSync, existsSync } from 'node:fs'
import { join, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'
import { movedTooFar, resultBody, blockedText } from '../lib/layout.js'
import { ICON_NAMES, USER_ICONS } from '../lib/icons.js'

const BAND = join(dirname(fileURLToPath(import.meta.url)), '..')

test('movedTooFar: more than 8 px from the down point (x + y) cancels a hold', () => {
  const down = { x: 100, y: 100 }
  assert.equal(movedTooFar(down, { x: 104, y: 104 }), false)
  assert.equal(movedTooFar(down, { x: 100, y: 109 }), true)
  assert.equal(movedTooFar(down, { x: 95, y: 96 }), true)
  assert.equal(movedTooFar(null, { x: 0, y: 0 }), false)
  assert.equal(movedTooFar(down, null), false)
})

test('resultBody: no leading blank line when the title is empty', () => {
  assert.equal(resultBody({ title: '', text: 'Opened' }), 'Opened')
  assert.equal(resultBody({ title: 'Gate', text: 'Opened' }), 'Gate\nOpened')
  assert.equal(resultBody({ title: 'Gate', text: '' }), 'Gate')
  assert.equal(resultBody({}), '')
})

test('blockedText: why a confirmed press was not sent', () => {
  assert.equal(blockedText('none', false), 'Phone app not reachable - not sent')
  assert.equal(blockedText('nokey', false), 'Phone app not ready - not sent')
  assert.equal(blockedText('wait', false), 'Still connecting - not sent')
  assert.equal(blockedText('ok', true), 'Another press is running - not sent')
})

test('every icon has 24 and 48 px PNGs; result icons also 64 px', () => {
  for (const n of ICON_NAMES) for (const s of [24, 48]) assert.ok(existsSync(join(BAND, 'assets/band7', `i_${n}_${s}.png`)), `${n} ${s}`)
  for (const n of ['check', 'cross']) assert.ok(existsSync(join(BAND, 'assets/band7', `i_${n}_64.png`)), n)
})

test('user icon set is generic: no car, includes the phone set', () => {
  assert.equal(USER_ICONS.includes('car'), false)
  assert.deepEqual([...USER_ICONS].sort(), ['bell', 'bolt', 'fan', 'garage', 'home', 'light', 'lock', 'play', 'power', 'star', 'unlock'])
})

test('no band JS file is over 300 lines', () => {
  const files = []
  const walk = (d) => readdirSync(d, { withFileTypes: true }).forEach((e) => {
    if (e.name === 'node_modules' || e.name === 'dist' || e.name === 'assets') return
    const p = join(d, e.name)
    if (e.isDirectory()) walk(p); else if (p.endsWith('.js')) files.push(p)
  })
  walk(BAND)
  assert.ok(files.length > 10)
  for (const f of files) assert.ok(readFileSync(f, 'utf8').split('\n').length <= 300, f)
})
