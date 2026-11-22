// Link state machine: hello handshake, press key, sequence numbers, timeouts. No device APIs, so testable.

import { helloText, pressText } from './proto.js'
import { pressStyle } from './press.js'

export const HELLO_TIMEOUT_MS = 3000
export const PRESS_TIMEOUT_MS = 15000
export const RETRY_MS = 10000

/**
 * deps: send(text), retry() (optional), emit(event), save(tree, seq), setTimer(fn, ms) -> id, clearTimer(id),
 * now() (optional, ms; default Date.now).
 * cached: {tree, seq} from the last run. Events: {e:'phone', status}, {e:'tree'}, {e:'busy', n}, {e:'result', ok, title, text}.
 * status(): 'wait' (hello sent) | 'none' (no answer) | 'nokey' (phone gave no press key) | 'ok'.
 * seq starts at the larger of the cached counter and the wall clock in seconds, so a reinstalled app (empty
 * cache) never reuses a number the phone has already seen.
 */
export class Session {
  constructor(deps, cached) {
    this.d = deps
    this.tree = cached && cached.tree ? cached.tree : null
    const now = deps.now ? deps.now() : Date.now()
    this.seq = Math.max(cached && cached.seq ? cached.seq : 0, Math.floor(now / 1000))
    this.key = ''
    this.state = 'wait'
    this.pending = null
    this.helloTimer = 0
    this.retryTimer = 0
  }

  /** Starts the hello timeout; call when the channel open is sent. */
  start() {
    this.state = 'wait'
    this.d.clearTimer(this.helloTimer)
    this.helloTimer = this.d.setTimer(() => {
      this.helloTimer = 0
      if (this.state === 'wait') { this.setState('none'); this.armRetry() }
    }, HELLO_TIMEOUT_MS)
  }

  /** While no phone answers (or it gave no key), ask again every RETRY_MS (deps.retry re-sends the channel open). */
  armRetry() {
    this.d.clearTimer(this.retryTimer)
    this.retryTimer = this.d.setTimer(() => {
      this.retryTimer = 0
      if (this.state !== 'none' && this.state !== 'nokey') return
      if (this.d.retry) this.d.retry()
      this.armRetry()
    }, RETRY_MS)
  }

  /** The phone acknowledged the open: say hello with the cached tree version. */
  onOpenAck() {
    this.d.send(helloText(this.tree ? this.tree.version : 0))
  }

  /** Press style of the tree held ('hold2' | 'hold'); a press must send it as via. */
  style() { return pressStyle(this.tree && this.tree.press) }

  /** 'wait' | 'none' | 'nokey' | 'ok'. */
  status() { return this.state }

  setState(s) {
    if (s === this.state) return
    this.state = s
    this.d.emit({ e: 'phone', status: s })
  }

  /** A parsed phone message (see proto.parseIn). */
  receive(m) {
    if (m.t === 'ok' || m.t === 'tree') this.onSync(m)
    else if (m.t === 'busy') this.onBusy(m)
    else if (m.t === 'result') this.onResult(m)
  }

  onSync(m) {
    this.d.clearTimer(this.helloTimer)
    this.helloTimer = 0
    this.d.clearTimer(this.retryTimer)
    this.retryTimer = 0
    this.key = m.k || ''
    if (m.t === 'tree') {
      this.tree = m.tree
      this.d.save(this.tree, this.seq)
    }
    this.setState(this.key ? 'ok' : 'nokey')
    if (!this.key) this.armRetry()
    if (m.t === 'tree') this.d.emit({ e: 'tree' })
  }

  onBusy(m) {
    if (!this.pending || this.pending.n !== m.n) return
    this.armPress(m.n)
    this.d.emit({ e: 'busy', n: m.n })
  }

  onResult(m) {
    if (!this.pending || this.pending.n !== m.n) return
    this.d.clearTimer(this.pending.timer)
    this.pending = null
    this.d.emit({ e: 'result', ok: m.ok, title: m.title, text: m.text })
  }

  armPress(n) {
    this.d.clearTimer(this.pending.timer)
    this.pending.timer = this.d.setTimer(() => {
      this.pending = null
      this.d.emit({ e: 'result', ok: false, title: 'No reply', text: 'The phone did not answer.' })
    }, PRESS_TIMEOUT_MS)
  }

  /** Sends a press of [id]; via is always style() (the tree's style), never the caller's. Returns n, or null. */
  press(id) {
    const via = this.style()
    if (this.state !== 'ok' || !this.key || !this.tree || this.pending) return null
    this.seq += 1
    this.pending = { n: this.seq, id: id, timer: 0 }
    this.d.save(this.tree, this.seq)
    this.d.send(pressText(id, this.tree.version, this.seq, via, this.key))
    this.armPress(this.seq)
    return this.seq
  }
}
