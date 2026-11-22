import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync, readdirSync, existsSync } from 'node:fs'
import { join, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'
import { movedTooFar, resultBody, blockedText, hitSrc, PROMPT_HEIGHTS } from '../lib/layout.js'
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

test('every icon has 24, 48 and 64 px PNGs', () => {
  for (const n of ICON_NAMES) for (const s of [24, 48, 64]) assert.ok(existsSync(join(BAND, 'assets/band7', `i_${n}_${s}.png`)), `${n} ${s}`)
})

test('user icon set: old ids stay, new vehicle ids present, no bare car', () => {
  assert.equal(USER_ICONS.includes('car'), false)
  for (const n of ['bell', 'bolt', 'fan', 'garage', 'home', 'light', 'lock', 'play', 'power', 'star', 'unlock', 'snowflake', 'engine', 'door_lock', 'door_unlock', 'trunk_lock', 'trunk_open']) assert.ok(USER_ICONS.includes(n), n)
})

test('transparent touch-layer PNGs exist for rows, tiles and every prompt height', () => {
  const sizes = [[186, 64], [92, 92]].concat(PROMPT_HEIGHTS.map((h) => [194, h]))
  for (const [w, h] of sizes) assert.ok(existsSync(join(BAND, 'assets/band7', hitSrc(w, h))), `${w}x${h}`)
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
