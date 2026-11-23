// Generic monochrome icons shipped in assets (i_<name>_<size>.png): only the sizes the band draws.

/** Icons a button can carry; the phone app (BandIcons.kt) offers exactly this list. */
export const USER_ICONS = ['lock', 'unlock', 'light', 'power', 'bell', 'home', 'play', 'star', 'bolt', 'fan', 'garage', 'snowflake', 'engine', 'door_lock', 'door_unlock', 'trunk_lock', 'trunk_open']

/** Icons the band app itself draws (folders, results, chevron). */
export const UI_ICONS = ['folder', 'check', 'cross', 'chevron']

export const ICON_NAMES = USER_ICONS.concat(UI_ICONS)

/** Sizes shipped per icon: 48 on tiles, 24 in rows; the chevron only in 24, check / cross only in 64 (result page).
 * tools/gen-band-icons.py writes exactly these (keep the two in step). */
export const SPECIAL_SIZES = { chevron: [24], check: [64], cross: [64] }
export const DEFAULT_SIZES = [24, 48]

/** Sizes shipped for icon [name] (lower case). */
export function iconSizes(name) { return SPECIAL_SIZES[name] || DEFAULT_SIZES }

/** Asset file for icon [name] at [size], or null if that name / size isn't one we ship. */
export function iconSrc(name, size) {
  const n = typeof name === 'string' ? name.toLowerCase() : ''
  return ICON_NAMES.indexOf(n) >= 0 && iconSizes(n).indexOf(size) >= 0 ? 'i_' + n + '_' + size + '.png' : null
}
