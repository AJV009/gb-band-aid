// Folder page: the folder's rows or tiles, from the cached tree at once, then live state from the phone.
// Every action is a key fob: the tree's press style (hold2 / hold) runs through lib/presser.js.
// Every widget is created in build(); afterwards the page only changes widgets through setProperty.

import { open, release, globals } from '../lib/link.js'
import { findFolder, folderSig, folderTitle } from '../lib/tree.js'
import { contentHeight, cooling, capItems, goneFolderPlan, COOLDOWN_MS, COLORS } from '../lib/layout.js'
import { hookSideButton, continueBack, leaveBack } from '../lib/side.js'
import { blackBg, text, notice } from '../lib/ui.js'
import { drawItem } from '../lib/tiles.js'
import { Presser, BUZZ_FAIL } from '../lib/presser.js'

const NOTICE_NOKEY = 'Allow Gadgetbridge in the Band-Aid phone app'
/** Small line under the title while the phone app is not reachable (labels stay white). */
const NO_PHONE = 'No phone'

Page({
  onInit(param) {
    let p = {}
    try { p = param ? JSON.parse(param) : {} } catch (e) { p = {} }
    this.param = p
    this.folderId = p.folder || null
    this.depth = this.folderId ? (p.depth || 1) : 0
    this.alive = true
    this.labels = {}
  },

  build() {
    const g = globals()
    try { hmUI.setStatusBarVisible(false) } catch (e) { /* older firmware */ }
    this.handler = (ev) => this.onEvent(ev)
    this.session = open(this.handler)
    g.page = { kind: 'index', depth: this.depth }
    hookSideButton()
    if (continueBack()) { this.passthrough = true; return }
    g.cool = Math.max(g.cool || 0, Date.now() + COOLDOWN_MS)
    blackBg(368)
    const tree = this.session.tree
    const status = this.session.status()
    this.view = !tree ? 'empty' : status === 'nokey' ? 'notice' : status === 'none' ? 'dim' : 'live'
    if (status === 'nokey') return notice(NOTICE_NOKEY)
    if (!tree) return notice(status === 'none' ? 'Phone app not reachable' : 'Connecting...')
    const folder = findFolder(tree.root, this.folderId)
    if (!folder) return this.leave()
    this.sig = folderSig(folder)
    this.draw(folder, status === 'ok' || status === 'wait')
  },

  draw(folder, phoneOk) {
    const kids = capItems(folder.children || [])
    const title = folderTitle(this.session.tree.root, this.folderId)
    const titleBox = phoneOk ? { y: 14, h: 28 } : { y: 4, h: 24 }
    text({ x: 24, y: titleBox.y, w: 146, h: titleBox.h, text: title, text_size: 18, color: COLORS.grey, text_style: hmUI.text_style.ELLIPSIS })
    if (!phoneOk) text({ x: 24, y: 28, w: 146, h: 18, text: NO_PHONE, text_size: 14, color: COLORS.red })
    const mode = folder.layout === 'tiles' ? 'tiles' : 'rows'
    const pageH = contentHeight(mode, kids.length)
    this.style = this.session.style()
    this.hold = new Presser({
      style: this.style,
      canStart: () => this.ready(),
      onFire: (id) => { if (!this.run(id)) this.hold.buzz(BUZZ_FAIL) },
      onOpen: (item) => this.open(item.id),
    })
    const ctx = { mode: mode, onTouch: (kind, item, info) => this.hold.touch(kind, item, info) }
    kids.forEach((it, i) => {
      const d = drawItem(it, i, ctx)
      this.labels[it.id] = d.label
      this.hold.add(it, d.bar)
    })
    hmUI.createWidget(hmUI.widget.FILL_RECT, { x: 0, y: pageH - 1, w: 194, h: 1, color: 0x000000 })
  },

  /** True when a press could be sent now (phone linked, nothing running, not cooling down). */
  ready() {
    return !cooling(Date.now(), globals().cool || 0) && !this.session.pending && this.session.status() === 'ok'
  },

  /** The folder is gone: unwind the real page stack to the root (reload only when already there); no-op while a back chain runs. */
  leave() {
    const plan = goneFolderPlan(this.depth)
    if (plan.act !== 'back') return this.reload({ folder: null, depth: 0 })
    if (leaveBack(plan.steps)) this.passthrough = true
  },

  open(id) {
    hmApp.gotoPage({ url: 'page/index', param: JSON.stringify({ folder: id, depth: this.depth + 1 }) })
  },

  /** Sends the press (via = the tree's style, set by the session) and marks the item busy; false when it could not be sent. */
  run(id) {
    if (!this.ready()) return false
    if (this.session.press(id) === null) return false
    const l = this.labels[id]
    if (l) l.setProperty(hmUI.prop.TEXT, '...')
    return true
  },

  reload(extra) {
    if (this.reloading) return
    this.reloading = true
    globals().cool = Date.now() + COOLDOWN_MS
    hmApp.reloadPage({ url: 'page/index', param: JSON.stringify(Object.assign({}, this.param, extra)) })
  },

  onEvent(ev) {
    if (!this.alive || this.passthrough) return
    if (ev.e === 'result') {
      globals().cool = Date.now() + COOLDOWN_MS
      if (this.hold) this.hold.destroy()
      hmApp.gotoPage({ url: 'page/result', param: JSON.stringify(ev) })
    } else if (ev.e === 'phone') {
      const t = this.session.tree
      const view = !t ? 'empty' : ev.status === 'nokey' ? 'notice' : ev.status === 'none' ? 'dim' : 'live'
      if (view !== this.view) this.reload({})
    } else if (ev.e === 'tree') {
      const f = findFolder(this.session.tree.root, this.folderId)
      if (this.view === 'empty' || this.view === 'notice') this.reload({})
      else if (!f) this.leave()
      else if (folderSig(f) !== this.sig || this.session.style() !== this.style) this.reload({})
    }
  },

  onDestroy() {
    this.alive = false
    if (this.hold) this.hold.destroy()
    release(this.handler)
  },
})
