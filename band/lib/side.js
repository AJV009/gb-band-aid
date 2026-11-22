// Side button: one app-wide key listener. It reads the visible page from globals, so page changes never rewire it.

import { sideAction, actionName } from './layout.js'
import { globals } from './link.js'

/** Registers the listener once (guarded by a global flag); never unregistered. g.page = {kind, depth}. */
export function hookSideButton() {
  const g = globals()
  if (g.keyHooked) return
  g.keyHooked = true
  try {
    hmApp.registerKeyEvent((key, action) => {
      console.log('side key', key, action)
      const page = g.page
      if (!page || page.kind !== 'index') return false
      const r = sideAction(page.depth, actionName(action, hmApp.action))
      if (r.act === 'default') return false
      if (r.act === 'back') goBackSteps(r.steps)
      return true
    })
  } catch (e) { g.keyHooked = false }
}

/** Goes back [steps] pages: the first now, the rest as each index page is built. */
export function goBackSteps(steps) {
  globals().pendingBack = steps - 1
  hmApp.goBack()
}

/** Called when an index page is built: continues a multi-page side-button back. True if it went back again. */
export function continueBack() {
  const g = globals()
  if (!g.pendingBack || g.pendingBack <= 0) { g.pendingBack = 0; return false }
  g.pendingBack -= 1
  hmApp.goBack()
  return true
}
