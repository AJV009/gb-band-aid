// Draws the press flow (lib/press.js) on the folder page: one shared timer, the hold bar (only while a hold
// runs) and the full-width "Hold again to ..." prompt with its own touch layer.

import { PressFlow, PROMPT } from './press.js'
import { promptText } from './label.js'
import { COLORS, barWidth, promptRect, promptHeight, movedTooFar } from './layout.js'
import { touchLayer } from './ui.js'

const TICK_MS = 50
const PROMPT_BG = 0x3a0f16

/** Page layer offset (scroll position), or null when the firmware doesn't report it. */
function layerY() {
  try { const y = hmApp.getLayerY(); return typeof y === 'number' ? y : null } catch (e) { return null }
}

/**
 * ctx: {style, title, atRoot, pageH, canStart() -> bool, onBlocked(), onFire(id, via), onOpen(item)}.
 * Register each drawn item with add(item, rect); feed touches through touch(kind, item, info).
 */
export class HoldUI {
  constructor(ctx) {
    this.ctx = ctx
    this.flow = new PressFlow(ctx.style)
    this.items = {}
    this.timer = 0
    this.bar = null
    this.prompt = null
    this.tap = null
    this.later = 0
  }

  add(item, rect) { this.items[item.id] = { item: item, rect: rect } }

  /** Touch on an item's layer. Folders open on a tap; actions run the press flow. */
  touch(kind, item, info) {
    if (item.kind === 'folder') return this.folderTouch(kind, item, info)
    if (kind === 'down') {
      if (!this.ctx.canStart()) { this.apply(this.flow.reset()); this.tap = info || {}; return }
      this.tap = null
      return this.apply(this.flow.down(item.id, Date.now(), info, layerY()))
    }
    if (kind === 'move') {
      if (this.tap && movedTooFar(this.tap, info)) this.tap = null
      return this.apply(this.flow.move(info))
    }
    if (this.tap && !movedTooFar(this.tap, info)) this.ctx.onBlocked()
    this.tap = null
    this.apply(this.flow.up(Date.now(), info))
  }

  folderTouch(kind, item, info) {
    if (kind === 'down') { this.apply(this.flow.reset()); this.tap = info || {}; return }
    if (kind === 'move') { if (this.tap && movedTooFar(this.tap, info)) this.tap = null; return }
    const ok = this.tap && !movedTooFar(this.tap, info)
    this.tap = null
    if (ok) this.ctx.onOpen(item)
  }

  apply(effects) {
    effects.forEach((e) => {
      const it = this.items[e.target]
      if (e.type === 'start') this.startBar(this.flow.state === 'hold2' && this.prompt ? this.prompt.rect : it && it.rect)
      else if (e.type === 'fill') this.fillBar(e.frac)
      else if (e.type === 'prompt') { this.dropBar(); if (it) this.showPrompt(it) }
      else {
        this.dropBar()
        this.dropPrompt()
        if (e.type === 'fire') this.ctx.onFire(e.target, e.via)
      }
    })
    if (this.flow.busy() && !this.timer) {
      this.timer = timer.createTimer(TICK_MS, TICK_MS, () => this.apply(this.flow.tick(Date.now(), layerY())), {})
    } else if (!this.flow.busy()) this.stopTimer()
  }

  startBar(r) {
    this.dropBar()
    if (!r) return
    const red = this.flow.state === 'hold2'
    this.bar = { r: r, color: red ? COLORS.red : COLORS.white,
      w: hmUI.createWidget(hmUI.widget.FILL_RECT, { x: r.x + 8, y: r.y + r.h - 10, w: 6, h: 5, radius: 2, color: red ? COLORS.red : COLORS.white }) }
  }

  fillBar(frac) {
    const b = this.bar
    if (!b) return
    b.w.setProperty(hmUI.prop.MORE, { x: b.r.x + 8, y: b.r.y + b.r.h - 10, w: barWidth(frac, b.r.w), h: 5, radius: 2, color: b.color })
  }

  dropBar() {
    if (this.bar) { try { hmUI.deleteWidget(this.bar.w) } catch (e) { /* already gone */ } }
    this.bar = null
  }

  showPrompt(it) {
    this.dropPrompt()
    const msg = promptText(this.ctx.title, it.item.label, this.ctx.atRoot)
    let th = NaN
    try {
      const t = hmUI.getTextLayout(msg, { text_size: 24, text_width: 174, wrapped: 1 })
      if (t && typeof t.height === 'number') th = t.height
    } catch (e) { /* promptHeight falls back to 120 */ }
    const h = promptHeight(th)
    const r = promptRect(it.rect, h, this.ctx.pageH)
    const g = hmUI.createWidget(hmUI.widget.GROUP, { x: r.x, y: r.y, w: r.w, h: r.h })
    g.createWidget(hmUI.widget.FILL_RECT, { x: 0, y: 0, w: r.w, h: r.h, radius: 16, color: PROMPT_BG })
    g.createWidget(hmUI.widget.STROKE_RECT, { x: 0, y: 0, w: r.w, h: r.h, radius: 16, line_width: 2, color: COLORS.red })
    g.createWidget(hmUI.widget.TEXT, { x: 10, y: 8, w: 174, h: r.h - 26, text: msg, text_size: 24, color: COLORS.white,
      align_h: hmUI.align.CENTER_H, align_v: hmUI.align.CENTER_V, text_style: hmUI.text_style.WRAP })
    touchLayer(g, r.w, r.h, (kind, info) => this.promptTouch(kind, info))
    this.prompt = { g: g, rect: r }
  }

  promptTouch(kind, info) {
    if (kind === 'down') this.apply(this.flow.down(PROMPT, Date.now(), info, layerY()))
    else if (kind === 'move') this.apply(this.flow.move(info))
    else this.apply(this.flow.up(Date.now(), info))
  }

  /** Hides the prompt now and deletes it a moment later (this may run inside the prompt's own touch callback). */
  dropPrompt() {
    const p = this.prompt
    this.prompt = null
    if (!p) return
    try { p.g.setProperty(hmUI.prop.VISIBLE, false) } catch (e) { /* deleted below anyway */ }
    this.flushLater()
    this.later = timer.createTimer(30, 0, () => this.flushLater(), {})
    this.laterGroup = p.g
  }

  /** Stops the delayed delete and deletes the hidden prompt now. */
  flushLater() {
    if (this.later) { timer.stopTimer(this.later); this.later = 0 }
    const g = this.laterGroup
    this.laterGroup = null
    if (g) { try { hmUI.deleteWidget(g) } catch (e) { /* already gone */ } }
  }

  stopTimer() {
    if (this.timer) { timer.stopTimer(this.timer); this.timer = 0 }
  }

  /** Page is going away. */
  destroy() {
    this.stopTimer()
    this.flow.reset()
    this.dropBar()
    this.dropPrompt()
    this.flushLater()
  }
}
