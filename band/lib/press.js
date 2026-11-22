// Two-stage "key fob" press: a pure state machine, driven by touch events and a timer tick (no device APIs).
// hold2: hold HOLD_MS -> prompt -> a second hold of HOLD_MS (started within ARM_MS) fires.
// hold: one hold of HOLD_MS fires. A tap, a move past MOVE_LIMIT or the timeout cancels quietly.

import { movedTooFar } from './layout.js'

export const HOLD_MS = 750
export const ARM_MS = 4000
/** Target name of the prompt's touch layer. */
export const PROMPT = '_prompt'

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
  }

  /** True while a hold or prompt is running (the page keeps its timer going). */
  busy() { return this.state !== 'idle' }

  /** Finger down on [target] (an item id or PROMPT) at [now], screen point [pos]. */
  down(target, now, pos) {
    this.downAt = pos || null
    if (this.state === 'armed' && (target === PROMPT || target === this.target)) {
      this.state = 'hold2'
      this.t0 = now
      return [{ type: 'start', target: this.target }]
    }
    const out = this.reset()
    if (target === PROMPT) return out
    this.state = 'hold1'
    this.target = target
    this.t0 = now
    this.downAt = pos || null
    return out.concat([{ type: 'start', target: target }])
  }

  /** Finger moved to [pos]: a slide (scroll) cancels whatever is running. */
  move(pos) {
    if (this.state === 'idle' || !this.downAt) return []
    return movedTooFar(this.downAt, pos) ? this.reset() : []
  }

  /** Finger up at [pos]: lifting after the first hold keeps the prompt (unless it was a slide); an unfinished hold is a quiet cancel. */
  up(now, pos) {
    const slid = movedTooFar(this.downAt, pos)
    this.downAt = null
    if (this.state === 'hold1' || this.state === 'hold2' || (this.state === 'armed' && slid)) return this.reset()
    return []
  }

  /** Timer tick at [now]. */
  tick(now) {
    if (this.state === 'armed') return now - this.armedAt >= ARM_MS ? this.reset() : []
    if (this.state !== 'hold1' && this.state !== 'hold2') return []
    const el = now - this.t0
    const target = this.target
    if (el < HOLD_MS) return [{ type: 'fill', target: target, frac: Math.max(0, el / HOLD_MS) }]
    if (this.state === 'hold1' && this.style === 'hold2') {
      this.state = 'armed'
      this.armedAt = now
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
  }
}
