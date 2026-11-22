// Generic monochrome icons shipped in assets (i_<name>_<size>.png, sizes 24/48/64).

export const ICON_NAMES = ['power', 'lock', 'unlock', 'light', 'fan', 'garage', 'star', 'folder', 'check', 'cross', 'chevron']

/** Asset file for icon [name] at [size], or null if the name isn't one we ship. */
export function iconSrc(name, size) {
  const n = typeof name === 'string' ? name.toLowerCase() : ''
  return ICON_NAMES.indexOf(n) >= 0 ? 'i_' + n + '_' + size + '.png' : null
}
