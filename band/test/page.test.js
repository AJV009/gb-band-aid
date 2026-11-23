// Folder page on a stubbed device: after build() nothing may be created or deleted, the bar only changes through
// setProperty, and no timer is ever stopped from inside its own callback.
import test from 'node:test'
import assert from 'node:assert/strict'

const dev = { locked: false, widgets: [], timers: new Map(), nextId: 1, inTimer: 0, selfStops: 0, vib: [], pressed: [], layerY: 0 }
let clock = 10000
const realNow = Date.now

function widget(type, opts) {
  const w = { type, opts, props: [], on: {}, kids: [] }
  w.setProperty = (k, v) => w.props.push([k, v])
  w.addEventListener = (ev, cb) => { w.on[ev] = cb }
  w.createWidget = (t, o) => { const c = create(t, o); w.kids.push(c); return c }
  return w
}
function create(type, opts) {
  if (dev.locked) throw new Error('createWidget after build: ' + type)
  const w = widget(type, opts)
  dev.widgets.push(w)
  return w
}

function install() {
  const names = ['GROUP', 'FILL_RECT', 'STROKE_RECT', 'IMG', 'TEXT', 'BUTTON']
  globalThis.hmUI = {
    widget: Object.fromEntries(names.map((n) => [n, n])),
    prop: { MORE: 'MORE', VISIBLE: 'VISIBLE', TEXT: 'TEXT' },
    event: { CLICK_DOWN: 'down', CLICK_UP: 'up', MOVE: 'move' },
    align: { CENTER_H: 1, CENTER_V: 2, LEFT: 3, TOP: 4 },
    text_style: { WRAP: 1, ELLIPSIS: 2 },
    createWidget: create,
    deleteWidget: () => { throw new Error('deleteWidget on the folder page') },
    getTextLayout: (t) => { if (dev.locked) throw new Error('text measured after build'); return { height: 20 * Math.ceil(t.length / 9) } },
    setStatusBarVisible: () => {},
    showToast: () => { throw new Error('popup (toast) on the folder page') },
  }
  globalThis.hmApp = { getLayerY: () => dev.layerY, gotoPage: () => {}, reloadPage: () => {}, goBack: () => {}, registerKeyEvent: () => {} }
  globalThis.hmSensor = { id: { VIBRATE: 1 }, createSensor: () => ({ stop() {}, start() { dev.vib.push(this.scene) } }) }
  globalThis.timer = {
    createTimer(delay, period, cb) { const id = dev.nextId++; dev.timers.set(id, { at: clock + delay, period, cb }); return id },
    stopTimer(id) { if (id === dev.inTimer) dev.selfStops++; dev.timers.delete(id) },
  }
  const tree = { version: 1, press: 'hold2', root: { id: 'r', label: 'Home', kind: 'folder', layout: 'tiles', children: [
    { id: 'a', label: 'Lock', kind: 'action', icon: 'lock' },
    { id: 'b', label: 'Open the very long garage door', kind: 'action', risky: true },
    { id: 'f', label: 'More', kind: 'folder', children: [] },
    { id: 'l', label: 'Note', kind: 'label' },
  ] } }
  const session = { tree, pending: null, status: () => 'ok', style: () => 'hold2', press: (id) => { dev.pressed.push(id); return 1 } }
  const g = { session, pendingBack: 0 }
  globalThis.getApp = () => ({ _options: { globalData: g } })
  globalThis.Page = (def) => { dev.def = def }
  Date.now = () => clock
}

/** Moves the clock in 10 ms steps, running due timers (one-shots are dropped after they run, like an expiry). */
function advance(ms) {
  const end = clock + ms
  while (clock < end) {
    clock += 10
    for (const [id, t] of [...dev.timers]) {
      if (!dev.timers.has(id) || t.at > clock) continue
      if (t.period) t.at += t.period; else dev.timers.delete(id)
      dev.inTimer = id
      try { t.cb() } finally { dev.inTimer = 0 }
    }
  }
}

/** Builds a new folder page on the stub device and locks widget creation; returns {page, tile(i)}. */
async function fresh() {
  Object.assign(dev, { locked: false, widgets: [], timers: new Map(), inTimer: 0, selfStops: 0, vib: [], pressed: [], layerY: 0 })
  install()
  await import('../page/index.js')
  const page = Object.assign({}, dev.def)
  page.onInit(JSON.stringify({}))
  page.build()
  const groups = dev.widgets.filter((w) => w.type === 'GROUP')
  const tile = (i) => {
    const k = groups[i].kids
    return { hit: k[k.length - 1], bar: k.find((w) => w.type === 'FILL_RECT' && w.opts.h === 5), label: k.find((w) => w.type === 'TEXT') }
  }
  dev.locked = true
  advance(1100) // page cool-down
  return { page, tile, groups }
}

const repeating = () => [...dev.timers.values()].filter((t) => t.period).length
const shown = (bar) => { const v = bar.props.filter((p) => p[0] === 'VISIBLE'); return v.length ? v[v.length - 1][1] : true }
const lastMore = (bar) => bar.props.filter((p) => p[0] === 'MORE').pop()[1]

test('folder page: build once, then a full hold2 press, a scroll, a timeout and exit with no create/delete', async () => {
  const { page, tile, groups } = await fresh()
  assert.equal(groups.length, 4)
  const A = tile(0), B = tile(1)
  assert.equal(A.hit.type, 'IMG')
  assert.equal(A.hit.opts.src, undefined, 'touch layer is an IMG without src')
  assert.ok(A.bar && B.bar, 'actions carry a bar')
  assert.equal(tile(2).bar, undefined, 'folders do not')
  assert.equal(tile(3).hit.type, 'TEXT', 'label items get no touch layer')
  assert.equal(shown(A.bar), false, 'bars start hidden')
  assert.equal(dev.widgets.filter((w) => w.type === 'IMG' && w.opts.src && w.opts.src.startsWith('hit_')).length, 0)

  // hold1: hidden before 120 ms, white full bar on arming, one short buzz, tick stops on lift
  A.hit.on.down({ x: 40, y: 80 })
  advance(100)
  assert.equal(shown(A.bar), false)
  advance(100)
  assert.equal(shown(A.bar), true)
  assert.equal(lastMore(A.bar).color, 0xffffff)
  advance(600)
  assert.deepEqual(lastMore(A.bar), { x: 8, y: 82, w: 76, h: 5, radius: 2, color: 0xffffff })
  assert.deepEqual(dev.vib, [24])
  A.hit.on.up({ x: 40, y: 80 })
  assert.equal(repeating(), 0, 'no tick while armed and lifted')
  assert.equal(dev.timers.size, 1, 'only the ARM one-shot')
  // hold2: red refill, fires, label shows "..."
  advance(500)
  A.hit.on.down({ x: 41, y: 80 })
  advance(300)
  assert.equal(lastMore(A.bar).color, 0xfe394e)
  advance(500)
  assert.deepEqual(dev.pressed, ['a'])
  assert.equal(shown(A.bar), false)
  assert.deepEqual(A.label.props.pop(), ['TEXT', '...'])
  assert.equal(repeating(), 1, 'tick idles after the fire until the lift')
  A.hit.on.up({ x: 41, y: 80 })
  assert.equal(dev.timers.size, 0)

  // a scroll that starts on a tile: never shows the bar, the idle tick is reaped
  dev.pressed.length = 0
  B.hit.on.down({ x: 120, y: 80 })
  advance(50)
  dev.layerY = -30
  advance(100)
  assert.equal(shown(B.bar), false)
  advance(50)
  assert.equal(repeating(), 1, 'the idle tick waits for the next touch handler')
  for (let i = 0; i < 20; i++) B.hit.on.move({ x: 120, y: 80 - i * 5 })
  assert.equal(dev.timers.size, 0)
  B.hit.on.up({ x: 120, y: -15 })
  dev.layerY = 0

  // ARM timeout: armed tile goes idle after 4 s
  B.hit.on.down({ x: 120, y: 80 })
  advance(800)
  B.hit.on.up({ x: 120, y: 80 })
  advance(4100)
  assert.equal(shown(B.bar), false)
  assert.equal(dev.timers.size, 0)
  assert.deepEqual(dev.pressed, [])

  // DOWN on another tile cancels the armed one; exit stops every timer
  A.hit.on.down({ x: 40, y: 80 }); advance(800); A.hit.on.up({ x: 40, y: 80 })
  B.hit.on.down({ x: 120, y: 80 })
  assert.equal(shown(A.bar), false)
  advance(200)
  page.onDestroy()
  assert.equal(dev.timers.size, 0)
  assert.equal(dev.selfStops, 0, 'no timer stopped from inside its own callback')
  Date.now = realNow
})

test('no timer is created after a fire or a scroll cancel; the next touch stops the idle tick; destroy stops all', async () => {
  const { page, tile } = await fresh()
  const A = tile(0)
  A.hit.on.down({ x: 40, y: 80 }); advance(800); A.hit.on.up({ x: 40, y: 80 })
  A.hit.on.down({ x: 40, y: 80 })
  const before = dev.nextId
  advance(800)
  assert.deepEqual(dev.pressed, ['a'])
  assert.equal(dev.nextId, before, 'fire creates no timer')
  advance(500)
  assert.equal(repeating(), 1)
  A.hit.on.up({ x: 40, y: 80 })
  assert.equal(dev.timers.size, 0)
  A.hit.on.down({ x: 40, y: 80 }, 0)
  advance(60)
  dev.layerY = -20
  const mark = dev.nextId
  advance(100)
  assert.equal(dev.nextId, mark, 'scroll cancel creates no timer')
  assert.equal(repeating(), 1)
  A.hit.on.down({ x: 40, y: 80 })
  assert.equal(repeating(), 1, 'a new DOWN reuses the idle tick')
  page.onDestroy()
  assert.equal(dev.timers.size, 0)
  assert.equal(dev.selfStops, 0)
})

test('a slide from an action onto a folder tile cancels the hold; an UP on the folder counts as the lift', async () => {
  const { tile } = await fresh()
  const A = tile(0), F = tile(2)
  A.hit.on.down({ x: 40, y: 80 }); advance(300)
  assert.equal(shown(A.bar), true)
  F.hit.on.move({ x: 40, y: 140 })
  assert.equal(shown(A.bar), false)
  F.hit.on.up({ x: 40, y: 140 })
  assert.equal(dev.timers.size, 0)
  advance(1000)
  assert.deepEqual(dev.pressed, [])
  A.hit.on.down({ x: 40, y: 80 }); advance(800)
  F.hit.on.up({ x: 42, y: 81 })
  assert.equal(dev.timers.size, 1, 'lifted: only the ARM one-shot remains')
  A.hit.on.down({ x: 40, y: 80 }); advance(800)
  assert.deepEqual(dev.pressed, ['a'])
})

test('hold2 starts hidden: the full white armed bar is hidden on DOWN, then refills red from 120 ms', async () => {
  const { tile } = await fresh()
  const A = tile(0)
  A.hit.on.down({ x: 40, y: 80 }); advance(800); A.hit.on.up({ x: 40, y: 80 })
  assert.equal(shown(A.bar), true)
  assert.equal(lastMore(A.bar).color, 0xffffff)
  A.hit.on.down({ x: 40, y: 80 })
  assert.equal(shown(A.bar), false)
  advance(100)
  assert.equal(shown(A.bar), false)
  advance(50)
  assert.equal(shown(A.bar), true)
  assert.equal(lastMore(A.bar).color, 0xfe394e)
  Date.now = realNow
})
