import { init, close } from './lib/link.js'

const data = {}

/** Keeps the screen lit while the app is open (seconds), released on exit. */
const BRIGHT_S = 600

App({
  globalData: data,
  onCreate() {
    data.pendingBack = 0; data.backing = false
    try { hmSetting.setBrightScreen(BRIGHT_S) } catch (e) { /* not on this firmware */ }
    init(data)
  },
  onDestroy() {
    try { hmSetting.setBrightScreenCancel() } catch (e) { /* not on this firmware */ }
    close()
  },
})
