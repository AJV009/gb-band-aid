// Geometry, colours and timing for the folder page (screen 194 x 368). Pure, so it is unit-tested.

export const COLORS = {
  row: 0x1f1f20, press: 0x333333, red: 0xfe394e, blue: 0x0061fe, grey: 0x959595, dim: 0x6a6a6a, white: 0xffffff,
}
export const HOLD_MS = 1000
export const COOLDOWN_MS = 1000
export const TOP = 48

/** Row [i]: 186 x 64 at x 4, 8 px gap. */
export function rowRect(i) { return { x: 4, y: TOP + i * 72, w: 186, h: 64 } }

/** Tile [i]: two columns of 92 px squares on a 96 px pitch. */
export function tileRect(i) { return { x: 3 + 96 * (i % 2), y: TOP + 96 * Math.floor(i / 2), w: 92, h: 92 } }

/** Page height for [count] items in 'rows' or 'tiles' layout (never less than the screen). */
export function contentHeight(layout, count) {
  const h = layout === 'tiles' ? TOP + Math.ceil(count / 2) * 96 + 8 : TOP + count * 72 + 8
  return Math.max(368, h)
}

/** Share of the hold done after [elapsed] ms (0..1). */
export function holdFraction(elapsed) { return Math.max(0, Math.min(1, elapsed / HOLD_MS)) }

/** True once the hold has lasted the full time. */
export function holdDone(elapsed) { return elapsed >= HOLD_MS }

/** True while [now] is before [until] (taps ignored after any state change). */
export function cooling(now, until) { return now < until }

/** '#RRGGBB' (or 'RRGGBB') to a number, else [fallback]. */
export function parseColor(s, fallback) {
  const m = typeof s === 'string' ? /^#?([0-9a-fA-F]{6})$/.exec(s) : null
  return m ? parseInt(m[1], 16) : fallback
}

/** Label colour: white, grey with no phone. Risky items are marked by their red outline, not the text. */
export function labelColor(item, phoneOk) {
  return phoneOk ? COLORS.white : COLORS.dim
}

/** Row / tile background: the item's colour, else the default row colour. */
export function bgColor(item) {
  return parseColor(item && item.color, COLORS.row)
}

/** Touch travel (|dx| + |dy|) beyond which a touch is a scroll, not a tap or hold. */
export const MOVE_LIMIT = 8

/** True when [info] lies more than MOVE_LIMIT px from the touch-down point [down]. */
export function movedTooFar(down, info) {
  if (!down || !info) return false
  return Math.abs(info.x - down.x) + Math.abs(info.y - down.y) > MOVE_LIMIT
}

/** Result text: title and text on their own lines, skipping empty parts. */
export function resultBody(p) {
  return [p.title, p.text].filter((s) => typeof s === 'string' && s !== '').join('\n')
}

/** Toast for a confirmed press that could not be sent ([busy] = another press is running). */
export function blockedText(status, busy) {
  if (busy) return 'Another press is running - not sent'
  if (status === 'none') return 'Phone app not reachable - not sent'
  if (status === 'wait') return 'Still connecting - not sent'
  return 'Phone app not ready - not sent'
}

/** Most items drawn per folder (widget-memory limit on the band); the phone preview should mirror it. */
export const MAX_ITEMS = 30

/** [kids] capped at MAX_ITEMS plus a trailing non-interactive "+N more" row when cut. */
export function capItems(kids) {
  if (kids.length <= MAX_ITEMS) return kids
  const n = kids.length - MAX_ITEMS
  return kids.slice(0, MAX_ITEMS).concat([{ id: '_more', kind: 'more', label: '+' + n + ' more - reorganise on phone' }])
}

/** Hold-fill width and corner radius after [elapsed] ms on a [rowW] wide item; square until 2 x 16 px wide. */
export function fillSpec(elapsed, rowW) {
  const w = Math.max(1, Math.round(rowW * holdFraction(elapsed)))
  return w >= 32 ? { w: w, radius: 16 } : { w: 1, radius: 0 }
}

/** Side button: {act:'back', steps} on click/release inside a folder at [depth], 'ignore' for its other actions, 'default' (exit) at root. */
export function sideAction(depth, action) {
  if (!depth) return { act: 'default' }
  return action === 'CLICK' || action === 'RELEASE' ? { act: 'back', steps: depth } : { act: 'ignore' }
}

/** 'PRESS' for a known press / long-press constant, 'RELEASE', else 'CLICK' (also when the constants are missing). */
export function actionName(action, k) {
  if (k && action !== undefined) {
    if ((k.PRESS !== undefined && action === k.PRESS) || (k.LONG_PRESS !== undefined && action === k.LONG_PRESS)) return 'PRESS'
    if (k.RELEASE !== undefined && action === k.RELEASE) return 'RELEASE'
  }
  return 'CLICK'
}

/** What to do when the folder on screen no longer exists at stack [depth]: go back through the real stack. */
export function goneFolderPlan(depth) {
  return depth > 0 ? { act: 'back', steps: depth } : { act: 'reload' }
}
