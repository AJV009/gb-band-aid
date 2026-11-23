// Two-stage "key fob" press: a pure state machine, driven by touch events, a tick and the arm timeout (no device APIs).
// hold2: hold HOLD_MS (white bar) -> armed for ARM_MS (bar stays full) -> lift -> hold the same tile HOLD_MS again (red bar) -> fire.
// hold: one hold of HOLD_MS fires. A tap, a slide past MOVE_LIMIT, a page scroll or the timeout cancels quietly.

import { movedTooFar } from './layout.js'

export const HOLD_MS = 750
export const ARM_MS = 4000
/** The bar stays hidden for the first SHOW_MS of a hold, so a scroll that starts on a tile never shows it. */
export const SHOW_MS = 120
/** Page-layer travel (hmApp.getLayerY) that counts as a scroll while a finger is down. */
export const SCROLL_LIMIT = 4

/** The style the band must use: 'hold' only when the tree says so, else 'hold2'. */
export function pressStyle(s) { return s === 'hold' ? 'hold' : 'hold2' }

/**
 * Every method returns a list of effects for the presser to draw:
 *   {type:'start', target, red}       a hold began (start the tick; the bar stays as it is)
 *   {type:'fill', target, frac, red}  draw the bar at frac (0..1); the first one of a hold makes it visible
 *   {type:'arm', target, seq}         first hold done (hold2): bar full white, start the ARM_MS one-shot, buzz
 *   {type:'fire', target, via}        send the press, hide the bar
 *   {type:'cancel', target}           hide the bar, nothing sent
 * state: 'idle' | 'hold1' | 'armed' | 'hold2'.
 */
export class PressFlow {
  constructor(style) {
    this.style = pressStyle(style)
    this.state = 'idle'
    this.target = null
    this.t0 = 0
    this.seq = 0
    this.downAt = null
    this.layerY = null
    this.lifted = true
  }

  /** True while a finger is down on a running press (the presser keeps its tick going). */
  holding() { return this.state === 'hold1' || this.state === 'hold2' || (this.state === 'armed' && !this.lifted) }

  /**
   * Finger down on item [target] at [now], screen point [pos], page layer offset [layerY] (optional).
   * The armed tile only starts the second hold after the first finger has lifted; any other tile cancels the armed one.
   */
  down(target, now, pos, layerY) {
    if (this.state === 'armed' && target === this.target) {
      if (!this.lifted) return []
      this.state = 'hold2'
      this.t0 = now
      this.touch(pos, layerY)
      return [{ type: 'start', target: target, red: true }]
    }
    const out = this.reset()
    this.state = 'hold1'
    this.target = target
    this.t0 = now
    this.touch(pos, layerY)
    return out.concat([{ type: 'start', target: target, red: false }])
  }

  touch(pos, layerY) {
    this.downAt = pos || {}
    this.layerY = typeof layerY === 'number' ? layerY : null
    this.lifted = false
  }

  /** Finger moved to [pos]: a slide cancels whatever is running; a MOVE without coordinates counts as one. */
  move(pos) {
    if (this.state === 'idle' || !this.downAt) return []
    const bad = !pos || typeof pos.x !== 'number' || typeof pos.y !== 'number' || isNaN(pos.x) || isNaN(pos.y)
    return bad || movedTooFar(this.downAt, pos) ? this.reset() : []
  }

  /** Finger up at [pos]: lifting after the first hold keeps the tile armed (unless it was a slide); an unfinished hold cancels. */
  up(now, pos) {
    const slid = movedTooFar(this.downAt, pos)
    this.downAt = null
    this.layerY = null
    this.lifted = true
    if (this.state === 'hold1' || this.state === 'hold2' || (this.state === 'armed' && slid)) return this.reset()
    return []
  }

  /** Tick at [now]; [layerY] = current page layer offset: moved > SCROLL_LIMIT since the down = a scroll. */
  tick(now, layerY) {
    if (this.state === 'idle') return []
    if (this.layerY !== null && typeof layerY === 'number' && Math.abs(layerY - this.layerY) > SCROLL_LIMIT) return this.reset()
    if (this.state !== 'hold1' && this.state !== 'hold2') return []
    const el = now - this.t0
    const target = this.target
    const red = this.state === 'hold2'
    if (el < SHOW_MS) return []
    if (el < HOLD_MS) return [{ type: 'fill', target: target, frac: el / HOLD_MS, red: red }]
    if (this.state === 'hold1' && this.style === 'hold2') {
      this.state = 'armed'
      this.seq += 1
      return [{ type: 'arm', target: target, seq: this.seq }]
    }
    const via = this.style
    this.clear()
    return [{ type: 'fire', target: target, via: via }]
  }

  /** The ARM_MS one-shot number [seq] ran out: cancels if that arm is still waiting for the second hold. */
  timeout(seq) {
    return this.state === 'armed' && seq === this.seq ? this.reset() : []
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
