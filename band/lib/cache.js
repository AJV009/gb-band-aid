// Tree cache in the app's data folder (hmFS): tree.json = last display tree, seq.json = last press number.

import { utf8Encode, utf8Decode } from './frame.js'

let lastTree = null

function readText(name) {
  try {
    const st = hmFS.stat(name)
    const size = st && st[0] ? st[0].size : 0
    if (!size) return null
    const fd = hmFS.open(name, hmFS.O_RDONLY)
    const buf = new ArrayBuffer(size)
    hmFS.read(fd, buf, 0, size)
    hmFS.close(fd)
    return utf8Decode(new Uint8Array(buf))
  } catch (e) { return null }
}

function writeText(name, text) {
  try {
    const bytes = Uint8Array.from(utf8Encode(text))
    const fd = hmFS.open(name, hmFS.O_WRONLY | hmFS.O_CREAT | hmFS.O_TRUNC)
    hmFS.write(fd, bytes.buffer, 0, bytes.length)
    hmFS.close(fd)
  } catch (e) { /* the cache is a convenience; a failed write only costs a slower next start */ }
}

function readJson(name) {
  const t = readText(name)
  if (!t) return null
  try { return JSON.parse(t) } catch (e) { return null }
}

/** {tree, seq} from the last run; tree is null when nothing usable is stored. */
export function loadCache() {
  const tree = readJson('tree.json')
  const seq = readJson('seq.json')
  const ok = tree && tree.root && typeof tree.root === 'object'
  lastTree = ok ? tree : null
  return { tree: ok ? tree : null, seq: seq && typeof seq.n === 'number' ? seq.n : 0 }
}

/** Stores [tree] (compact JSON, only when it changed) and the press counter [seq]. */
export function saveCache(tree, seq) {
  if (tree && tree !== lastTree) { writeText('tree.json', JSON.stringify(tree)); lastTree = tree }
  writeText('seq.json', JSON.stringify({ n: seq }))
}
