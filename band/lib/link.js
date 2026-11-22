// Gadgetbridge message channel over hmBle. app.js onCreate calls init() once; pages only set a handler.

import { PHONE_PORT, APP_ID, TYPE, encodeFrame, decodeFrame, utf8Encode, utf8Decode } from './frame.js'
import { parseIn } from './proto.js'
import { Session } from './session.js'
import { loadCache, saveCache } from './cache.js'

let shared = null

/** App-wide state shared by every page (the object app.js passed to init). */
export function globals() {
  if (shared) return shared
  try { return getApp()._options.globalData } catch (e) { shared = {}; return shared }
}

function setTimer(fn, ms) {
  if (typeof timer === 'undefined') return setTimeout(fn, ms)
  let id = 0
  id = timer.createTimer(ms, 0, () => { timer.stopTimer(id); fn() }, {})
  return id
}

function clearTimer(id) {
  if (!id) return
  if (typeof timer !== 'undefined') timer.stopTimer(id)
  else clearTimeout(id)
}

function sendFrame(type, port2, body) {
  const buf = encodeFrame(type, port2, body)
  return hmBle.send(buf, buf.byteLength)
}

function sendOpen() { sendFrame(TYPE.OPEN, 0, [APP_ID & 0xff]) }

function onData(g, data, size) {
  const f = decodeFrame(data, size)
  if (!f) return
  if (f.type === TYPE.OPEN) {
    g.port = f.port2 || PHONE_PORT
    g.session.onOpenAck()
  } else if (f.type === TYPE.CLOSE) {
    g.port = 0
  } else if (f.type === TYPE.MESSAGE) {
    const text = utf8Decode(f.body)
    const m = text === null ? null : parseIn(text)
    if (m) g.session.receive(m)
  }
}

/** Connects once (call from App onCreate): creates the session, opens the channel, starts the hello timer. */
export function init(g) {
  shared = g
  g.port = 0
  g.session = new Session({
    send: (text) => sendFrame(TYPE.MESSAGE, g.port || PHONE_PORT, utf8Encode(text)),
    retry: () => { g.port = 0; sendOpen() },
    emit: (ev) => { if (g.handler) g.handler(ev) },
    save: saveCache,
    setTimer: setTimer,
    clearTimer: clearTimer,
  }, loadCache())
  hmBle.createConnect((index, data, size) => onData(g, data, size))
  sendOpen()
  g.session.start()
}

/** Sets the page's [onEvent] handler (see Session events) and returns the shared session. */
export function open(onEvent) {
  const g = globals()
  g.handler = onEvent
  return g.session
}

/** Drops [onEvent] if it is still the handler (a page that is going away). */
export function release(onEvent) {
  const g = globals()
  if (g.handler === onEvent) g.handler = null
}

/** Sends [obj] as one JSON message. */
export function send(obj) {
  const g = globals()
  return sendFrame(TYPE.MESSAGE, g.port || PHONE_PORT, utf8Encode(JSON.stringify(obj)))
}

/** Closes the channel; called when the app exits. */
export function close() {
  const g = globals()
  if (!g.session) return
  try { if (g.port) sendFrame(TYPE.CLOSE, g.port, [APP_ID & 0xff]) } catch (e) { /* leaving anyway */ }
  try { hmBle.disConnect() } catch (e) { /* leaving anyway */ }
  g.session = null
}
