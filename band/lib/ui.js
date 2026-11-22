// Widget helpers for the pages (hmUI). Layout numbers come from layout.js.

import { COLORS, rowRect, tileRect, fillSpec, holdDone, labelColor, bgColor, movedTooFar } from './layout.js'
import { iconSrc } from './icons.js'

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

/**
 * Draws [item] (folder or action) as a row or tile number [i].
 * ctx: {mode: 'rows'|'tiles', phoneOk, onTap(item), onHold(item)}. Every widget of the item takes the touch events. Returns {label} for busy marking.
 */
const FILL_COLOR = 0x5a1a22

export function drawItem(item, i, ctx) {
  const tile = ctx.mode === 'tiles'
  const r = tile ? tileRect(i) : rowRect(i)
  const risky = item.safety === 'hold' || item.safety === 'confirm'
  const bg = hmUI.createWidget(hmUI.widget.FILL_RECT, { x: r.x, y: r.y, w: r.w, h: r.h, radius: 16, color: bgColor(item) })
  const hit = [bg]
  const more = item.kind === 'more'
  const fill = item.safety === 'hold'
    ? hmUI.createWidget(hmUI.widget.FILL_RECT, { x: r.x, y: r.y, w: 1, h: r.h, radius: 0, color: FILL_COLOR })
    : null
  if (fill) hit.push(fill)
  if (risky) {
    hit.push(hmUI.createWidget(hmUI.widget.STROKE_RECT, { x: r.x, y: r.y, w: r.w, h: r.h, radius: 16, line_width: 2, color: COLORS.red }))
  }
  const icon = more ? null : iconSrc(item.icon || (item.kind === 'folder' ? 'folder' : tile ? 'star' : ''), tile ? 48 : 24)
  const color = more ? COLORS.dim : labelColor(item, ctx.phoneOk)
  let label
  if (tile) {
    if (icon) hit.push(hmUI.createWidget(hmUI.widget.IMG, { x: r.x + 22, y: r.y + 6, src: icon }))
    label = text({ x: r.x + 2, y: r.y + 56, w: r.w - 4, h: 34, text: item.label, text_size: 18, color: color, text_style: hmUI.text_style.ELLIPSIS })
  } else {
    if (icon) hit.push(hmUI.createWidget(hmUI.widget.IMG, { x: r.x + 12, y: r.y + 20, src: icon }))
    label = text({ x: r.x + (icon ? 46 : 14), y: r.y + 4, w: r.w - (icon ? 46 : 14) - 28, h: 56, text: item.label,
      color: color, align_h: hmUI.align.LEFT, text_style: hmUI.text_style.ELLIPSIS })
  }
  if (item.kind === 'folder') {
    const ch = iconSrc('chevron', 24)
    if (ch) hit.push(hmUI.createWidget(hmUI.widget.IMG, { x: r.x + r.w - 28, y: r.y + (tile ? 4 : 20), src: ch }))
  }
  hit.push(label)
  if (!more) attach(hit, item, r, fill, ctx)
  return { label: label }
}

function attach(targets, item, r, fill, ctx) {
  let down = null
  let tick = 0
  const paint = (el) => {
    const f = fillSpec(el, r.w)
    fill.setProperty(hmUI.prop.MORE, { x: r.x, y: r.y, w: f.w, h: r.h, radius: f.radius, color: FILL_COLOR })
  }
  const stop = () => { if (tick) { timer.stopTimer(tick); tick = 0 } if (fill) paint(0) }
  const start = () => {
    if (tick) return
    const t0 = Date.now()
    tick = timer.createTimer(0, 100, () => {
      const el = Date.now() - t0
      if (holdDone(el)) { stop(); down = null; ctx.onHold(item) }
      else paint(el)
    }, {})
  }
  targets.forEach((w) => {
    w.addEventListener(hmUI.event.CLICK_DOWN, (info) => { down = info; if (fill && ctx.phoneOk) start() })
    // A slide (list scroll) cancels the hold as soon as it travels past MOVE_LIMIT from the down point.
    if (hmUI.event.MOVE !== undefined) {
      try {
        w.addEventListener(hmUI.event.MOVE, (info) => { if (movedTooFar(down, info)) { stop(); down = null } })
      } catch (e) { /* firmware rejects MOVE on this widget: keep CLICK_DOWN/UP only */ }
    }
    w.addEventListener(hmUI.event.CLICK_UP, (info) => {
      const moved = movedTooFar(down, info)
      stop()
      if (!down || moved) { down = null; return }
      down = null
      if (item.safety === 'hold' && item.kind !== 'folder') { if (!ctx.phoneOk) ctx.onTap(item) }
      else ctx.onTap(item)
    })
  })
}
