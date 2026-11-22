import { close } from './lib/link.js'

App({
  globalData: {},
  onCreate() {},
  onDestroy() { close() },
})
