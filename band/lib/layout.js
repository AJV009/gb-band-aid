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

/** Label colour: grey with no phone, red for hold/confirm, else the item's colour or white. */
export function labelColor(item, phoneOk) {
  if (!phoneOk) return COLORS.dim
  if (item.safety === 'hold' || item.safety === 'confirm') return COLORS.red
  return parseColor(item.color, COLORS.white)
}
