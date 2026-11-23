// Runs the press flow (lib/press.js) on the folder page: touch routing, one repeating tick timer while a finger
// is down on a press, one ARM_MS one-shot while armed, the tiles' hold bars and a short buzz on arming.
// Nothing is created or deleted here except those two timers; a timer is never stopped from inside its own callback.
// The tick keeps running while armed with the finger still down, on purpose: it catches a scroll before the lift.
// When a press ends inside the tick (fire, scroll cancel) the tick idles as a no-op until the next touch handler,
// the ARM callback or destroy() stops it.

import { PressFlow, ARM_MS } from './press.js'
import { movedTooFar } from './layout.js'

const TICK_MS = 50
/** Vibration scenes: 24 = one short pulse, 28 = short double pulse (as on the result page). */
export const BUZZ_ARM = 24
export const BUZZ_FAIL = 28

/** Page layer offset (scroll position), or null when the firmware doesn't report it. */
function layerY() {
  try { const y = hmApp.getLayerY(); return typeof y === 'number' ? y : null } catch (e) { return null }
}

/**
 * ctx: {style, canStart() -> bool, onFire(id, via), onOpen(item)}.
 * Register each action's bar with add(item, bar); feed touches through touch(kind, item, info); destroy() on page exit.
 */
export class Presser {
  constructor(ctx) {
    this.ctx = ctx
    this.flow = new PressFlow(ctx.style)
    this.bars = {}
    this.tickId = 0
    this.armId = 0
    this.tap = null
    this.vib = null
    try { this.vib = hmSensor.createSensor(hmSensor.id.VIBRATE) } catch (e) { this.vib = null }
  }

  add(item, bar) { if (bar) this.bars[item.id] = bar }

  /** Touch on an item's layer. Folders open on a tap; actions run the press flow. */
  touch(kind, item, info) {
    if (kind === 'move' && this.flow.state === 'idle' && !this.tap) { this.stopTick(); return }
    if (item.kind === 'folder') this.folderTouch(kind, item, info)
    else if (kind === 'down') {
      this.tap = null
      if (!this.ctx.canStart()) this.apply(this.flow.reset())
      else this.apply(this.flow.down(item.id, Date.now(), info, layerY()))
    } else if (kind === 'move') this.apply(this.flow.move(info))
    else this.apply(this.flow.up(Date.now(), info))
    this.syncTimers()
  }

  /** Folder layer: a tap opens it. A move / up while a press runs (finger slid over from an action) goes to the flow. */
  folderTouch(kind, item, info) {
    if (kind === 'down') { this.apply(this.flow.reset()); this.tap = info || {}; return }
    if (this.flow.state !== 'idle') this.apply(kind === 'move' ? this.flow.move(info) : this.flow.up(Date.now(), info))
    if (kind === 'move') { if (this.tap && movedTooFar(this.tap, info)) this.tap = null; return }
    const ok = this.tap && !movedTooFar(this.tap, info)
    this.tap = null
    if (ok) this.ctx.onOpen(item)
  }

  /** Draws [effects] on the bars; fires through ctx.onFire. */
  apply(effects) {
    for (let i = 0; i < effects.length; i++) {
      const e = effects[i]
      const bar = this.bars[e.target]
      if (e.type === 'start') { if (bar) bar.hide() } // hold2 restarts hidden, then red from SHOW_MS
      else if (e.type === 'fill') { if (bar) bar.fill(e.frac, e.red) }
      else if (e.type === 'arm') { if (bar) bar.fill(1, false); this.startArm(e.seq); this.buzz(BUZZ_ARM) }
      else if (e.type === 'fire') { if (bar) bar.hide(); this.ctx.onFire(e.target, e.via) }
      else if (e.type === 'cancel') { if (bar) bar.hide() }
    }
  }

  /** Called from touch handlers (never from a timer's own callback): starts or stops the timers to match the flow. */
  syncTimers() {
    if (this.flow.state !== 'armed') this.stopArm()
    if (this.flow.holding()) { if (!this.tickId) this.tickId = timer.createTimer(TICK_MS, TICK_MS, () => this.onTick(), {}) }
    else this.stopTick()
  }

  onTick() {
    if (!this.flow.holding()) return
    this.apply(this.flow.tick(Date.now(), layerY()))
    if (this.flow.state !== 'armed') this.stopArm()
  }

  startArm(seq) {
    this.stopArm()
    let id = 0
    id = timer.createTimer(ARM_MS, 0, () => {
      if (this.armId === id) this.armId = 0 // a one-shot: let it expire, never stop it from here
      this.apply(this.flow.timeout(seq))
      if (!this.flow.holding()) this.stopTick()
    }, {})
    this.armId = id
  }

  stopArm() { if (this.armId) { timer.stopTimer(this.armId); this.armId = 0 } }

  stopTick() { if (this.tickId) { timer.stopTimer(this.tickId); this.tickId = 0 } }

  /** One vibration [scene] (short pulse); silent when the motor is not reachable. */
  buzz(scene) {
    const v = this.vib
    if (!v) return
    try { v.stop(); v.scene = scene; v.start() } catch (e) { /* no buzz, nothing else changes */ }
  }

  /** Page is going away: stop both timers and the motor. */
  destroy() {
    this.stopTick()
    this.stopArm()
    this.flow.clear()
    try { if (this.vib) this.vib.stop() } catch (e) { /* ignore */ }
  }
}
