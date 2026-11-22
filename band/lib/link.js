// Gadgetbridge message channel over hmBle. One Session lives in app globals and is shared by all pages.

import { PHONE_PORT, APP_ID, TYPE, encodeFrame, decodeFrame, utf8Encode, utf8Decode } from './frame.js'
import { parseIn } from './proto.js'
import { Session } from './session.js'
import { loadCache, saveCache } from './cache.js'

const fallback = {}

/** App-wide state shared by every page. */
export function globals() {
  try { return getApp()._options.globalData } catch (e) { return fallback }
}

function setTimer(fn, ms) {
  if (typeof timer !== 'undefined') return timer.createTimer(ms, 0, fn, {})
  return setTimeout(fn, ms)
}

function clearTimer(id) {
  if (!id) return
  if (typeof timer !== 'undefined') timer.stopTimer(id)
  else clearTimeout(id)
}

function sendFrame(g, type, port2, body) {
  const buf = encodeFrame(type, port2, body)
  return hmBle.send(buf, buf.byteLength)
}

function onData(g, token, data, size) {
  if (token !== g.token) return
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

/** Hooks the page's [onEvent] (see Session events) to the shared session and starts it on first use. */
export function open(onEvent) {
  const g = globals()
  g.handler = onEvent
  const first = !g.session
  if (first) {
    g.port = 0
    g.session = new Session({
      send: (text) => sendFrame(g, TYPE.MESSAGE, g.port || PHONE_PORT, utf8Encode(text)),
      emit: (ev) => { if (g.handler) g.handler(ev) },
      save: saveCache,
      setTimer: setTimer,
      clearTimer: clearTimer,
    }, loadCache())
  }
  g.token = (g.token || 0) + 1
  const token = g.token
  hmBle.createConnect((index, data, size) => onData(g, token, data, size))
  if (first) {
    sendFrame(g, TYPE.OPEN, 0, [APP_ID & 0xff])
    g.session.start()
  }
  return g.session
}

/** Sends [obj] as one JSON message. */
export function send(obj) {
  const g = globals()
  return sendFrame(g, TYPE.MESSAGE, g.port || PHONE_PORT, utf8Encode(JSON.stringify(obj)))
}

/** Closes the channel; called when the app exits. */
export function close() {
  const g = globals()
  if (!g.session) return
  try { if (g.port) sendFrame(g, TYPE.CLOSE, g.port, [APP_ID & 0xff]) } catch (e) { /* leaving anyway */ }
  try { hmBle.disConnect() } catch (e) { /* leaving anyway */ }
  g.session = null
}
