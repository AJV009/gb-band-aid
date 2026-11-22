import test from 'node:test'
import assert from 'node:assert/strict'
import { fitText, promptText, ELLIPSIS } from '../lib/label.js'

// Fake measure: a "line" holds 9 characters, two lines fit.
const fits = (s) => Math.ceil(s.length / 9) <= 2

test('fitText: labels that fit stay whole', () => {
  assert.equal(fitText('Lock', fits), 'Lock')
  assert.equal(fitText('Garage door open', fits), 'Garage door open')
})

test('fitText: overflow keeps as much as fits and ends in an ellipsis', () => {
  const out = fitText('Climate control cooling on now', fits)
  assert.ok(out.endsWith(ELLIPSIS))
  assert.ok(fits(out))
  assert.equal(out, 'Climate control c' + ELLIPSIS)
  assert.equal(fitText('', fits), '')
})

test('fitText: trailing spaces are dropped before the ellipsis', () => {
  const f = (s) => s.length <= 7
  assert.equal(fitText('Garage door', f), 'Garage' + ELLIPSIS)
})

test('promptText: short labels carry the folder title, root items do not', () => {
  assert.equal(promptText('Car', 'Lock', false), 'Hold again to Car · Lock')
  assert.equal(promptText('Home', 'Lights on', true), 'Hold again to Lights on')
  assert.equal(promptText('', 'Lock', false), 'Hold again to Lock')
  assert.equal(promptText('Car', 'Car lock', false), 'Hold again to Car lock')
})
