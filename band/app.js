import { init, close } from './lib/link.js'

const data = {}

App({
  globalData: data,
  onCreate() { data.pendingBack = 0; data.backing = false; init(data) },
  onDestroy() { close() },
})
