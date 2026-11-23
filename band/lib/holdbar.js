// The hold bar: one small FILL_RECT per tile, created hidden at build inside the tile's GROUP (beneath its touch layer).
// After build it only changes through setProperty (MORE / VISIBLE); nothing is created or deleted during a press.

import { COLORS, barWidth } from './layout.js'

/** Bar box inside a [w] x [h] tile at fill [frac]: 8 px in from the left, 10 px up from the bottom, 5 px tall. */
export function barBox(frac, w, h, red) {
  return { x: 8, y: h - 10, w: barWidth(frac, w), h: 5, radius: 2, color: red ? COLORS.red : COLORS.white }
}

/** Creates the hidden bar in [group] (a tile [w] x [h]); returns {fill(frac, red), hide()}. */
export function createBar(group, w, h) {
  const widget = group.createWidget(hmUI.widget.FILL_RECT, barBox(0, w, h, false))
  setVisible(widget, false)
  let shown = false
  let last = ''
  return {
    /** Draws the bar at [frac] in white (or red for the second hold) and makes it visible. */
    fill(frac, red) {
      const b = barBox(frac, w, h, red)
      const key = b.w + (red ? 'r' : 'w')
      if (key !== last) { widget.setProperty(hmUI.prop.MORE, b); last = key }
      if (!shown) { setVisible(widget, true); shown = true }
    },
    /** Hides the bar (no-op when already hidden). */
    hide() {
      if (!shown) return
      setVisible(widget, false)
      shown = false
    },
  }
}

function setVisible(widget, on) {
  try { widget.setProperty(hmUI.prop.VISIBLE, on) } catch (e) { /* cosmetic */ }
}
