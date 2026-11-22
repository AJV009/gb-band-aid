// Side button: one app-wide key listener. It reads the visible page from globals, so page changes never rewire it.
// All back chains (side button or gone-folder unwind) go through the guard in backguard.js: one at a time.

import { actionName } from './layout.js'
import { sideKey, startLeave, endBack } from './backguard.js'
import { globals } from './link.js'

/** Registers the listener once (guarded by a global flag); never unregistered. g.page = {kind, depth}. */
export function hookSideButton() {
  const g = globals()
  if (g.keyHooked) return
  g.keyHooked = true
  try {
    hmApp.registerKeyEvent((key, action) => {
      // TODO remove before release: logs raw key values for the on-device session.
      console.log('side key', key, action)
      const r = sideKey(g, Date.now(), g.page, actionName(action, hmApp.action))
      if (r.steps > 0) goBackSteps(r.steps)
      return r.handled
    })
  } catch (e) { g.keyHooked = false }
}

/** Gone-folder unwind: goes back [steps] pages unless a back chain is already running. True if it started. */
export function leaveBack(steps) {
  if (!startLeave(globals(), Date.now())) return false
  goBackSteps(steps)
  return true
}

/** Goes back [steps] pages: the first now, the rest as each index page is built. Caller holds the guard. */
function goBackSteps(steps) {
  globals().pendingBack = steps - 1
  hmApp.goBack()
}

/**
 * Called when an index page is built. True if it went back again (pass-through page);
 * otherwise this page is a destination: the guard and any leftover steps are cleared.
 */
export function continueBack() {
  const g = globals()
  if (g.pendingBack > 0) {
    g.pendingBack -= 1
    hmApp.goBack()
    return true
  }
  endBack(g)
  return false
}
