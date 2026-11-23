// Label text helper (pure): fit a label into a box.

export const ELLIPSIS = '…'

/**
 * [text] as is when fits(text), else the longest prefix (trailing spaces dropped) + ELLIPSIS that fits.
 * fits(str) -> bool measures on the device (e.g. two wrapped lines of 18 px in 88 px).
 */
export function fitText(text, fits) {
  const s = typeof text === 'string' ? text : ''
  if (!s || fits(s)) return s
  let lo = 0
  let hi = s.length - 1
  while (lo < hi) {
    const mid = Math.ceil((lo + hi) / 2)
    if (fits(cut(s, mid))) lo = mid
    else hi = mid - 1
  }
  return cut(s, lo)
}

function cut(s, n) { return s.slice(0, n).replace(/\s+$/, '') + ELLIPSIS }
