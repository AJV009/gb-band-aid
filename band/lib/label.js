// Label text helpers (pure): fit a label into a box, build the "Hold again" prompt.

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

/** "Hold again to <label>"; inside a folder the folder title goes first ("Car · Lock") unless the label has it. */
export function promptText(title, label, atRoot) {
  const l = label || ''
  const t = title || ''
  const prefix = !atRoot && t && l.toLowerCase().indexOf(t.toLowerCase()) < 0
  return 'Hold again to ' + (prefix ? t + ' · ' + l : l)
}
