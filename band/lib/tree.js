// Lookups in the display tree the phone sends (folders hold `children`; actions, folders and `label` items).

/** The folder with [id] (root when id is empty), or null. */
export function findFolder(root, id) {
  if (!id) return root
  if (root.id === id) return root.kind === 'folder' ? root : null
  const kids = root.children || []
  for (let i = 0; i < kids.length; i++) {
    if (kids[i].kind !== 'folder') continue
    const f = findFolder(kids[i], id)
    if (f) return f
  }
  return null
}

/** The action with [id] anywhere in the tree, or null. */
export function findItem(node, id) {
  if (node.kind !== 'folder') return node.id === id ? node : null
  const kids = node.children || []
  for (let i = 0; i < kids.length; i++) {
    const f = findItem(kids[i], id)
    if (f) return f
  }
  return null
}

/** A string that changes whenever what the folder shows changes. */
export function folderSig(folder) {
  return JSON.stringify(folder)
}

/** Title for folder [id]; the root's label when it is missing. */
export function folderTitle(root, id) {
  const f = findFolder(root, id)
  return (f || root).label || ''
}
