// Widget helpers for the pages (hmUI), used only while a page is built. Layout numbers come from layout.js.

import { COLORS } from './layout.js'

/** Black full-screen background, so list pages never show a stale frame. */
export function blackBg(h) {
  hmUI.createWidget(hmUI.widget.FILL_RECT, { x: 0, y: 0, w: 194, h: h || 368, color: 0x000000 })
}

/** A text widget. [o] is merged over centred 28 px white wrapped defaults. */
export function text(o) {
  return hmUI.createWidget(hmUI.widget.TEXT, Object.assign({
    color: COLORS.white, text_size: 28, align_h: hmUI.align.CENTER_H, align_v: hmUI.align.CENTER_V,
    text_style: hmUI.text_style.WRAP,
  }, o))
}

/** Full-width button 186 x 60. */
export function bottomButton(y, label, color, press, onClick) {
  hmUI.createWidget(hmUI.widget.BUTTON, {
    x: 4, y: y, w: 186, h: 60, radius: 30, normal_color: color, press_color: press,
    text: label, text_size: 28, color: COLORS.white, click_func: onClick,
  })
}

/** A centred message (no phone, no key, loading). */
export function notice(msg) {
  text({ x: 8, y: 80, w: 178, h: 200, text: msg, text_size: 26 })
}

let lineH = 0

/**
 * True when [s] fits two wrapped lines of 18 px in 88 px (hmUI.getTextLayout; a character count if it is missing).
 * Build time only (label fitting): never call it from a touch or timer path.
 */
export function tileFits(s) {
  try {
    const m = (t) => hmUI.getTextLayout(t, { text_size: 18, text_width: 88, wrapped: 1 })
    if (!lineH) lineH = m('Ag').height
    const h = m(s).height
    if (typeof h === 'number' && typeof lineH === 'number' && lineH > 0) return h <= lineH * 2 + 1
  } catch (e) { /* no text layout on this firmware */ }
  return s.length <= 18
}
