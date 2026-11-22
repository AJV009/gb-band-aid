import { init, close } from './lib/link.js'

const data = {}

App({
  globalData: data,
  onCreate() { init(data) },
  onDestroy() { close() },
})
