// Folder-page items (rows or tiles), built once in the page's build(): GROUP + background + icon + label
// (+ chevron on folders, red outline on risky items) + hold bar + touch layer. Nothing here runs after build.

import { COLORS, rowRect, tileRect, labelColor, bgColor, itemBoxes, outlineColor } from './layout.js'
import { iconSrc } from './icons.js'
import { fitText } from './label.js'
import { tileFits } from './ui.js'
import { createBar } from './holdbar.js'

/**
 * Draws [item] as row / tile number [i]. ctx: {mode: 'rows'|'tiles', onTouch(kind 'down'|'move'|'up', item, info)}.
 * Actions get a hold bar; actions and folders get a touch layer. Returns {label, bar, rect} (bar null when none).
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
  const color = inert ? COLORS.dim : labelColor(item)
  const label = g.createWidget(hmUI.widget.TEXT, tile
    ? { x: lb.x, y: lb.y, w: b.label.w, h: b.label.h, text: fitText(item.label, tileFits), text_size: 18, color: color,
      align_h: hmUI.align.CENTER_H, align_v: hmUI.align.CENTER_V, text_style: hmUI.text_style.WRAP }
    : { x: lb.x, y: lb.y, w: b.label.w, h: b.label.h, text: item.label, text_size: 28, color: color,
      align_h: hmUI.align.LEFT, align_v: hmUI.align.CENTER_V, text_style: hmUI.text_style.ELLIPSIS })
  if (item.risky === true && !inert) {
    g.createWidget(hmUI.widget.STROKE_RECT, { x: 0, y: 0, w: r.w, h: r.h, radius: 16, line_width: 2, color: outlineColor(bg) })
  }
  const bar = item.kind === 'action' ? createBar(g, r.w, r.h) : null
  if (!inert) touchLayer(g, r.w, r.h, (kind, info) => ctx.onTouch(kind, item, info))
  return { label: label, bar: bar, rect: r }
}

/**
 * An IMG with no picture covering [w] x [h] of [parent] (a GROUP), created last so it sits on top; reports
 * down / move / up to [on]. A src-less IMG is the touch target the Band 7 community libraries use (MMK CardEntry).
 * Fallback if a band test shows it gets no events: one shared transparent 1x1 PNG as src (IMG w/h still set the size).
 */
export function touchLayer(parent, w, h, on) {
  const hit = parent.createWidget(hmUI.widget.IMG, { x: 0, y: 0, w: w, h: h })
  hit.addEventListener(hmUI.event.CLICK_DOWN, (info) => on('down', info))
  if (hmUI.event.MOVE !== undefined) {
    try { hit.addEventListener(hmUI.event.MOVE, (info) => on('move', info)) } catch (e) { /* firmware rejects MOVE: up still checks */ }
  }
  hit.addEventListener(hmUI.event.CLICK_UP, (info) => on('up', info))
  return hit
}
