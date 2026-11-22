// Band <-> phone JSON messages: encode what the band sends, parse what the phone sends.

/** `hello` with the opaque tree version held in the cache (0 = none; may be negative). */
export function helloText(v) {
  return JSON.stringify({ t: 'hello', v: v || 0 })
}

/** `press` of item [id] at tree version [v]; [n] sequence, [via] hold2|hold, [k] the phone's key. */
export function pressText(id, v, n, via, k) {
  return JSON.stringify({ t: 'press', id: id, v: v, n: n, via: via, k: k })
}

/** A phone message as {t, ...} or null when it isn't one the band understands. Accepts flat and nested trees. */
export function parseIn(text) {
  let o
  try { o = JSON.parse(text) } catch (e) { return null }
  if (!o || typeof o !== 'object' || Array.isArray(o)) return null
  const k = typeof o.k === 'string' ? o.k : ''
  switch (o.t) {
    case 'ok': return { t: 'ok', k: k }
    case 'tree': {
      const src = o.tree && typeof o.tree === 'object' ? o.tree : { version: o.v, root: o.root, press: o.press }
      if (!src.root || typeof src.root !== 'object') return null
      // version is opaque (negative when the style is 'hold'): keep it exactly, never test its sign.
      const press = (src.press || o.press) === 'hold' ? 'hold' : 'hold2'
      return { t: 'tree', tree: { version: src.version | 0, root: src.root, press: press }, k: k }
    }
    case 'busy': return typeof o.n === 'number' ? { t: 'busy', n: o.n } : null
    case 'result':
      if (typeof o.n !== 'number') return null
      return { t: 'result', n: o.n, ok: o.ok === true, title: String(o.title || ''), text: String(o.text || '') }
    default: return null
  }
}
