// Back-navigation guard: one back chain at a time. Pure decisions on a plain state object (the app globals).
// g.backing / g.backingAt: a chain is running; g.lastBack: when the last side-button chain started (debounce).

import { sideAction } from './layout.js'

export const BACK_DEBOUNCE_MS = 300
export const BACK_STALE_MS = 3000

/** True while a back chain runs; a chain older than BACK_STALE_MS counts as finished (destination never built). */
export function backingActive(g, now) {
  return !!g.backing && now - (g.backingAt || 0) < BACK_STALE_MS
}

function start(g, now) {
  g.backing = true
  g.backingAt = now
}

/**
 * Side-button event on [page] ({kind, depth} or null), [action] a name from actionName.
 * Returns {handled, steps}: handled=false lets the system default run; steps>0 means start going back now.
 */
export function sideKey(g, now, page, action) {
  const none = { handled: true, steps: 0 }
  if (!page || page.kind !== 'index') return { handled: false, steps: 0 }
  if (backingActive(g, now)) return none
  if (g.lastBack !== undefined && now - g.lastBack < BACK_DEBOUNCE_MS) return none
  const r = sideAction(page.depth, action)
  if (r.act === 'default') return { handled: false, steps: 0 }
  if (r.act !== 'back') return none
  start(g, now)
  g.lastBack = now
  return { handled: true, steps: r.steps }
}

/** A gone-folder unwind wants to start: true (guard now set) unless a chain is already running. */
export function startLeave(g, now) {
  if (backingActive(g, now)) return false
  start(g, now)
  return true
}

/** A non-pass-through index page finished building: the chain is over, drop any leftover steps. */
export function endBack(g) {
  g.backing = false
  g.pendingBack = 0
}
