import test from 'node:test'
import assert from 'node:assert/strict'
import { helloText, pressText, parseIn } from '../lib/proto.js'

test('helloText and pressText are compact JSON', () => {
  assert.equal(helloText(0), '{"t":"hello","v":0}')
  assert.deepEqual(JSON.parse(pressText('a1', 3, 7, 'hold', 'KEY')),
    { t: 'press', id: 'a1', v: 3, n: 7, via: 'hold', k: 'KEY' })
})

test('parseIn: ok with and without k', () => {
  assert.deepEqual(parseIn('{"t":"ok","k":"abc"}'), { t: 'ok', k: 'abc' })
  assert.deepEqual(parseIn('{"t":"ok"}'), { t: 'ok', k: '' })
})

test('parseIn: flat tree as the phone sends it', () => {
  const m = parseIn('{"t":"tree","v":4,"root":{"id":"r","label":"Home","kind":"folder","layout":"rows","children":[]},"k":"K"}')
  assert.equal(m.t, 'tree')
  assert.equal(m.k, 'K')
  assert.equal(m.tree.version, 4)
  assert.equal(m.tree.root.id, 'r')
})

test('parseIn: nested tree form and missing k', () => {
  const m = parseIn('{"t":"tree","tree":{"version":2,"root":{"id":"r","label":"H","kind":"folder","children":[]}}}')
  assert.equal(m.tree.version, 2)
  assert.equal(m.k, '')
})

test('parseIn: busy and result', () => {
  assert.deepEqual(parseIn('{"t":"busy","n":5}'), { t: 'busy', n: 5 })
  assert.deepEqual(parseIn('{"t":"result","n":5,"ok":false,"title":"T","text":"x"}'),
    { t: 'result', n: 5, ok: false, title: 'T', text: 'x' })
})

test('parseIn: junk gives null', () => {
  for (const s of ['', 'nope', '{}', '{"t":"zzz"}', '{"t":"tree","v":1}', '{"t":"busy"}', '[1]'])
    assert.equal(parseIn(s), null, s)
})
