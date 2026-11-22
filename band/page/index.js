// Folder page: the folder's rows or tiles, from the cached tree at once, then live state from the phone.

import { open, release, globals } from '../lib/link.js'
import { findFolder, folderSig, folderTitle } from '../lib/tree.js'
import { contentHeight, cooling, capItems, sideAction, COOLDOWN_MS, COLORS } from '../lib/layout.js'
import { blackBg, text, notice, toast, drawItem } from '../lib/ui.js'

const NOTICE_NOKEY = 'Allow Gadgetbridge in the Band-Aid phone app'

Page({
  onInit(param) {
    let p = {}
    try { p = param ? JSON.parse(param) : {} } catch (e) { p = {} }
    this.param = p
    this.folderId = p.folder || null
    this.alive = true
    this.labels = {}
  },

  build() {
    const g = globals()
    try { hmUI.setStatusBarVisible(false) } catch (e) { /* older firmware */ }
    this.handler = (ev) => this.onEvent(ev)
    this.session = open(this.handler)
    this.watchSideButton()
    g.cool = Math.max(g.cool || 0, Date.now() + COOLDOWN_MS)
    blackBg(368)
    const tree = this.session.tree
    const status = this.session.status()
    this.view = !tree ? 'empty' : status === 'nokey' ? 'notice' : status === 'none' ? 'dim' : 'live'
    if (status === 'nokey') return notice(NOTICE_NOKEY)
    if (!tree) return notice(status === 'none' ? 'Phone app not reachable' : 'Connecting...')
    const folder = findFolder(tree.root, this.folderId)
    if (!folder) return this.reload({ folder: null })
    this.sig = folderSig(folder)
    this.draw(folder, status === 'ok' || status === 'wait')
    const go = g.confirmed
    g.confirmed = null
    if (go && Date.now() - go.t < 5000) this.run(go.id, 'confirm')
  },

  draw(folder, phoneOk) {
    const kids = capItems(folder.children || [])
    text({ x: 24, y: 14, w: 146, h: 28, text: folderTitle(this.session.tree.root, this.folderId), text_size: 18, color: COLORS.grey, text_style: hmUI.text_style.ELLIPSIS })
    const mode = folder.layout === 'tiles' ? 'tiles' : 'rows'
    const ctx = {
      mode: mode, phoneOk: phoneOk,
      onTap: (it) => this.onTap(it), onHold: (it) => this.onHold(it),
    }
    kids.forEach((it, i) => { this.labels[it.id] = drawItem(it, i, ctx).label })
    hmUI.createWidget(hmUI.widget.FILL_RECT, { x: 0, y: contentHeight(mode, kids.length) - 1, w: 194, h: 1, color: 0x000000 })
  },

  onTap(item) {
    const g = globals()
    if (item.kind === 'more') return
    if (item.kind === 'folder') return this.open(item.id)
    if (cooling(Date.now(), g.cool || 0) || this.session.pending) return
    const st = this.session.status()
    if (st === 'none') return toast('Phone app not reachable')
    if (st !== 'ok') return toast('Connecting...')
    if (item.safety === 'confirm') {
      return hmApp.gotoPage({ url: 'page/confirm', param: JSON.stringify({ id: item.id, label: item.label }) })
    }
    if (item.safety === 'hold') return
    this.run(item.id, 'tap')
  },

  onHold(item) {
    if (this.session.status() === 'wait') return toast('Still connecting...')
    this.run(item.id, 'hold')
  },

  /** Side button: root from a subfolder, system default (exit) at root. The key value is logged to confirm on device. */
  watchSideButton() {
    try {
      hmApp.registerKeyEvent((key, action) => {
        console.log('side key', key, action)
        const a = hmApp.action
        const name = a && action === a.CLICK ? 'CLICK' : a && action === a.RELEASE ? 'RELEASE' : 'OTHER'
        if (sideAction(this.folderId, name) !== 'root') return false
        this.reload({ folder: null })
        return true
      })
      this.keyHooked = true
    } catch (e) { /* hook unavailable: system default applies */ }
  },

  open(id) {
    hmApp.gotoPage({ url: 'page/index', param: JSON.stringify({ folder: id }) })
  },

  /** Sends the press and marks the row busy. */
  run(id, via) {
    if (this.session.pending || this.session.status() !== 'ok') return
    if (this.session.press(id, via) === null) return
    const l = this.labels[id]
    if (l) l.setProperty(hmUI.prop.TEXT, '...')
  },

  reload(extra) {
    if (this.reloading) return
    this.reloading = true
    globals().cool = Date.now() + COOLDOWN_MS
    hmApp.reloadPage({ url: 'page/index', param: JSON.stringify(Object.assign({}, this.param, extra)) })
  },

  onEvent(ev) {
    if (!this.alive) return
    if (ev.e === 'result') {
      globals().cool = Date.now() + COOLDOWN_MS
      hmApp.gotoPage({ url: 'page/result', param: JSON.stringify(ev) })
    } else if (ev.e === 'phone') {
      const t = this.session.tree
      const view = !t ? 'empty' : ev.status === 'nokey' ? 'notice' : ev.status === 'none' ? 'dim' : 'live'
      if (view !== this.view) this.reload({})
    } else if (ev.e === 'tree') {
      const f = findFolder(this.session.tree.root, this.folderId)
      if (this.view === 'empty' || this.view === 'notice') this.reload({})
      else if (!f) this.reload({ folder: null })
      else if (folderSig(f) !== this.sig) this.reload({})
    }
  },

  onDestroy() {
    this.alive = false
    release(this.handler)
    if (this.keyHooked) { try { hmApp.unregisterKeyEvent() } catch (e) { /* ignore */ } }
  },
})
