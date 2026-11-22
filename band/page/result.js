// Result page: check or cross, the phone's reply, Back; vibrates and returns by itself after 4 s.

import { globals } from '../lib/link.js'
import { iconSrc } from '../lib/icons.js'
import { COLORS } from '../lib/layout.js'
import { blackBg, text, bottomButton } from '../lib/ui.js'

const AUTO_BACK_MS = 4000

/** Short pulses only (scenes 24 / 28); long patterns such as scene 1 repeat until stopped. */
function buzz(page, ok) {
  try {
    page.vib = hmSensor.createSensor(hmSensor.id.VIBRATE)
    page.vib.stop()
    page.vib.scene = ok ? 24 : 28
    page.vib.start()
  } catch (e) { /* no vibration motor access */ }
}

Page({
  onInit(param) {
    try { this.p = JSON.parse(param) } catch (e) { this.p = { ok: false, title: 'Error', text: '' } }
  },
  build() {
    globals().page = { kind: 'result', depth: 0 }
    const p = this.p
    try { hmUI.setStatusBarVisible(false) } catch (e) { /* older firmware */ }
    blackBg(368)
    hmUI.createWidget(hmUI.widget.IMG, { x: 65, y: 72, src: iconSrc(p.ok ? 'check' : 'cross', 64) })
    const body = p.text ? p.title + '\n' + p.text : p.title
    text({ x: 4, y: 152, w: 186, h: 140, text: body, text_size: body.length > 40 ? 22 : 28, align_v: hmUI.align.TOP,
      color: p.ok ? COLORS.white : COLORS.red })
    bottomButton(306, 'Back', COLORS.blue, 0x0986d4, () => this.back())
    buzz(this, p.ok)
    this.t = timer.createTimer(AUTO_BACK_MS, 0, () => { timer.stopTimer(this.t); this.t = 0; this.back() }, {})
  },
  back() {
    if (this.done) return
    this.done = true
    hmApp.goBack()
  },
  onDestroy() {
    if (this.t) timer.stopTimer(this.t)
    try { if (this.vib) this.vib.stop() } catch (e) { /* ignore */ }
  },
})
