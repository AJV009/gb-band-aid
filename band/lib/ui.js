// Widget helpers for the pages (hmUI). Layout numbers come from layout.js.

import { COLORS, rowRect, tileRect, labelColor, bgColor, itemBoxes, outlineColor, hitSrc } from './layout.js'
import { iconSrc } from './icons.js'
import { fitText } from './label.js'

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

function toast(msg) {
  try { hmUI.showToast({ text: msg }) } catch (e) { /* toast is cosmetic */ }
}
export { toast }

let lineH = 0

/** True when [s] fits two wrapped lines of 18 px in 88 px (hmUI.getTextLayout; a character count if it is missing). */
export function tileFits(s) {
  try {
    const m = (t) => hmUI.getTextLayout(t, { text_size: 18, text_width: 88, wrapped: 1 })
    if (!lineH) lineH = m('Ag').height
    const h = m(s).height
    if (typeof h === 'number' && typeof lineH === 'number' && lineH > 0) return h <= lineH * 2 + 1
  } catch (e) { /* no text layout on this firmware */ }
  return s.length <= 18
}

/**
 * Draws [item] as row / tile number [i]: one GROUP (background, icon, label, chevron, red outline when risky) and,
 * for actions and folders only, ONE transparent overlay IMG that takes all touch events.
 * ctx: {mode: 'rows'|'tiles', phoneOk, onTouch(kind 'down'|'move'|'up', item, info)}. Returns {label, rect}.
 */
export function drawItem(item, i, ctx) {
  const tile = ctx.mode === 'tiles'
  const r = tile ? tileRect(i) : rowRect(i)
  const inert = item.kind === 'label' || item.kind === 'more'
  const iconName = item.icon || (item.kind === 'folder' ? 'folder' : tile ? 'star' : '')
  const icon = inert ? null : iconSrc(iconName, tile ? 48 : 24)
  const b = itemBoxes(ctx.mode, r, item.kind, !icon)
  const g = hmUI.createWidget(hmUI.widget.GROUP, { x: r.x, y: r.y, w: r.w, h: r.h })
  const at = (p) => ({ x: p.x - r.x, y: p.y - r.y })
  const bg = bgColor(inert ? null : item)
  g.createWidget(hmUI.widget.FILL_RECT, { x: 0, y: 0, w: r.w, h: r.h, radius: 16, color: bg })
  if (icon && b.icon) g.createWidget(hmUI.widget.IMG, Object.assign(at(b.icon), { src: icon }))
  if (b.chevron) {
    const ch = iconSrc('chevron', 24)
    if (ch) g.createWidget(hmUI.widget.IMG, Object.assign(at(b.chevron), { src: ch }))
  }
  const lb = at(b.label)
  const color = inert ? COLORS.dim : labelColor(item, ctx.phoneOk)
  const label = g.createWidget(hmUI.widget.TEXT, tile
    ? { x: lb.x, y: lb.y, w: b.label.w, h: b.label.h, text: fitText(item.label, tileFits), text_size: 18, color: color,
      align_h: hmUI.align.CENTER_H, align_v: hmUI.align.CENTER_V, text_style: hmUI.text_style.WRAP }
    : { x: lb.x, y: lb.y, w: b.label.w, h: b.label.h, text: item.label, text_size: 28, color: color,
      align_h: hmUI.align.LEFT, align_v: hmUI.align.CENTER_V, text_style: hmUI.text_style.ELLIPSIS })
  if (item.risky === true && !inert) {
    g.createWidget(hmUI.widget.STROKE_RECT, { x: 0, y: 0, w: r.w, h: r.h, radius: 16, line_width: 2, color: outlineColor(bg) })
  }
  if (!inert) touchLayer(g, r.w, r.h, (kind, info) => ctx.onTouch(kind, item, info))
  return { label: label, rect: r }
}

/** A transparent IMG (hit_<w>x<h>.png) covering [w] x [h] of [parent] (a GROUP); reports down / move / up to [on]. */
export function touchLayer(parent, w, h, on) {
  const hit = parent.createWidget(hmUI.widget.IMG, { x: 0, y: 0, w: w, h: h, src: hitSrc(w, h) })
  hit.addEventListener(hmUI.event.CLICK_DOWN, (info) => on('down', info))
  if (hmUI.event.MOVE !== undefined) {
    try { hit.addEventListener(hmUI.event.MOVE, (info) => on('move', info)) } catch (e) { /* firmware rejects MOVE: up still checks */ }
  }
  hit.addEventListener(hmUI.event.CLICK_UP, (info) => on('up', info))
  return hit
}
