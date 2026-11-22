import test from 'node:test'
import assert from 'node:assert/strict'
import { findFolder, findItem, folderSig, folderTitle } from '../lib/tree.js'

const root = { id: 'r', label: 'Home', kind: 'folder', layout: 'rows', children: [
  { id: 'a', label: 'Lights', kind: 'action', safety: 'none' },
  { id: 'f', label: 'Garage', kind: 'folder', layout: 'tiles', children: [
    { id: 'g', label: 'Door', kind: 'action', safety: 'hold' }] }] }

test('findFolder: root by default, nested by id, null when missing or an action', () => {
  assert.equal(findFolder(root, null), root)
  assert.equal(findFolder(root, undefined), root)
  assert.equal(findFolder(root, 'f').label, 'Garage')
  assert.equal(findFolder(root, 'zz'), null)
  assert.equal(findFolder(root, 'a'), null)
})

test('findItem finds actions at any depth', () => {
  assert.equal(findItem(root, 'g').safety, 'hold')
  assert.equal(findItem(root, 'nope'), null)
})

test('folderSig changes when the folder content changes', () => {
  const s1 = folderSig(findFolder(root, 'f'))
  const copy = JSON.parse(JSON.stringify(root))
  assert.equal(folderSig(findFolder(copy, 'f')), s1)
  copy.children[1].children[0].safety = 'confirm'
  assert.notEqual(folderSig(findFolder(copy, 'f')), s1)
})

test('folderTitle falls back to the root label', () => {
  assert.equal(folderTitle(root, null), 'Home')
  assert.equal(folderTitle(root, 'f'), 'Garage')
  assert.equal(folderTitle(root, 'zz'), 'Home')
})
