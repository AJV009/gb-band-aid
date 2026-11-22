// Two-stage "key fob" press: a pure state machine, driven by touch events and a timer tick (no device APIs).
// hold2: hold HOLD_MS -> prompt -> a second hold of HOLD_MS (started within ARM_MS) fires.
// hold: one hold of HOLD_MS fires. A tap, a move past MOVE_LIMIT or the timeout cancels quietly.

import { movedTooFar } from './layout.js'

export const HOLD_MS = 750
export const ARM_MS = 4000
/** Target name of the prompt's touch layer. */
export const PROMPT = '_prompt'
/** Page-layer travel (hmApp.getLayerY) that counts as a scroll while a finger is down. */
export const SCROLL_LIMIT = 4

/** The style the band must use: 'hold' only when the tree says so, else 'hold2'. */
export function pressStyle(s) { return s === 'hold' ? 'hold' : 'hold2' }

/**
 * Every method returns a list of effects for the page to draw:
 * {type:'start', target} | {type:'fill', target, frac} | {type:'prompt', target} | {type:'fire', target, via} | {type:'cancel', target}.
 * state: 'idle' | 'hold1' (first hold) | 'armed' (prompt up) | 'hold2' (second hold).
 */
export class PressFlow {
  constructor(style) {
    this.style = pressStyle(style)
    this.state = 'idle'
    this.target = null
    this.t0 = 0
    this.armedAt = 0
    this.downAt = null
    this.layerY = null
    this.lifted = true
  }

  /** True while a hold or prompt is running (the page keeps its timer going). */
  busy() { return this.state !== 'idle' }

  /**
   * Finger down on [target] (an item id or PROMPT) at [now], screen point [pos], page layer offset [layerY]
   * (hmApp.getLayerY, optional). While armed, downs are ignored until the first finger has lifted.
   */
  down(target, now, pos, layerY) {
    if (this.state === 'armed' && !this.lifted) return []
    if (this.state === 'armed' && (target === PROMPT || target === this.target)) {
      this.state = 'hold2'
      this.t0 = now
      this.touch(pos, layerY)
      return [{ type: 'start', target: this.target }]
    }
    const out = this.reset()
    if (target === PROMPT) return out
    this.state = 'hold1'
    this.target = target
    this.t0 = now
    this.touch(pos, layerY)
    return out.concat([{ type: 'start', target: target }])
  }

  touch(pos, layerY) {
    this.downAt = pos || {}
    this.layerY = typeof layerY === 'number' ? layerY : null
    this.lifted = false
  }

  /** Finger moved to [pos]: a slide (scroll) cancels whatever is running; a MOVE without coordinates counts as one. */
  move(pos) {
    if (this.state === 'idle' || !this.downAt) return []
    const bad = !pos || typeof pos.x !== 'number' || typeof pos.y !== 'number' || isNaN(pos.x) || isNaN(pos.y)
    return bad || movedTooFar(this.downAt, pos) ? this.reset() : []
  }

  /** Finger up at [pos]: lifting after the first hold keeps the prompt (unless it was a slide); an unfinished hold is a quiet cancel. */
  up(now, pos) {
    const slid = movedTooFar(this.downAt, pos)
    this.downAt = null
    this.layerY = null
    this.lifted = true
    if (this.state === 'hold1' || this.state === 'hold2' || (this.state === 'armed' && slid)) return this.reset()
    return []
  }

  /** Timer tick at [now]; [layerY] = current page layer offset: moved > SCROLL_LIMIT since the down = a scroll. */
  tick(now, layerY) {
    if (this.layerY !== null && typeof layerY === 'number' && Math.abs(layerY - this.layerY) > SCROLL_LIMIT) return this.reset()
    if (this.state === 'armed') return now - this.armedAt >= ARM_MS ? this.reset() : []
    if (this.state !== 'hold1' && this.state !== 'hold2') return []
    const el = now - this.t0
    const target = this.target
    if (el < HOLD_MS) return [{ type: 'fill', target: target, frac: Math.max(0, el / HOLD_MS) }]
    if (this.state === 'hold1' && this.style === 'hold2') {
      this.state = 'armed'
      this.armedAt = now
      this.lifted = false
      return [{ type: 'prompt', target: target }]
    }
    const via = this.style
    this.clear()
    return [{ type: 'fire', target: target, via: via }]
  }

  /** Cancels anything running; returns the cancel effect (empty when idle). */
  reset() {
    if (this.state === 'idle') return []
    const target = this.target
    this.clear()
    return [{ type: 'cancel', target: target }]
  }

  clear() {
    this.state = 'idle'
    this.target = null
    this.downAt = null
    this.layerY = null
    this.lifted = true
  }
}
