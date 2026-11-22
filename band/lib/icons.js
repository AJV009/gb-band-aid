// Generic monochrome icons shipped in assets (i_<name>_<size>.png, sizes 24/48/64).

/** Icons a button can carry; the phone app (BandIcons.kt) offers exactly this list. */
export const USER_ICONS = ['lock', 'unlock', 'light', 'power', 'bell', 'home', 'play', 'star', 'bolt', 'fan', 'garage', 'snowflake', 'engine', 'door_lock', 'door_unlock', 'trunk_lock', 'trunk_open']

/** Icons the band app itself draws (folders, results, chevron). */
export const UI_ICONS = ['folder', 'check', 'cross', 'chevron']

export const ICON_NAMES = USER_ICONS.concat(UI_ICONS)

/** Asset file for icon [name] at [size], or null if the name isn't one we ship. */
export function iconSrc(name, size) {
  const n = typeof name === 'string' ? name.toLowerCase() : ''
  return ICON_NAMES.indexOf(n) >= 0 ? 'i_' + n + '_' + size + '.png' : null
}
