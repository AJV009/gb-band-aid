// Confirm page for items marked "confirm": label + "?", red Confirm, Cancel.

import { globals } from '../lib/link.js'
import { COLORS } from '../lib/layout.js'
import { blackBg, text, bottomButton } from '../lib/ui.js'

Page({
  onInit(param) {
    try { this.p = JSON.parse(param) } catch (e) { this.p = { id: '', label: '' } }
  },
  build() {
    globals().page = { kind: 'confirm', depth: 0 }
    try { hmUI.setStatusBarVisible(false) } catch (e) { /* older firmware */ }
    blackBg(368)
    text({ x: 8, y: 60, w: 178, h: 150, text: this.p.label + '?', text_size: 32 })
    bottomButton(232, 'Confirm', COLORS.red, 0xc42742, () => {
      globals().confirmed = { id: this.p.id, t: Date.now() }
      hmApp.goBack()
    })
    bottomButton(306, 'Cancel', 0x262626, COLORS.press, () => hmApp.goBack())
  },
})
