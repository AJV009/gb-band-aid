import { init, close } from './lib/link.js'

const data = {}

App({
  globalData: data,
  onCreate() { data.pendingBack = 0; init(data) },
  onDestroy() { close() },
})
