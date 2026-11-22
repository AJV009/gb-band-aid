package com.ajv009.bandaid.tree

import com.ajv009.bandaid.routing.Hook
import java.security.SecureRandom

/**
 * The whole button tree. Immutable: every edit returns a new tree with [version] + 1, which is how the band
 * and the phone notice a stale menu.
 */
data class Tree(val version: Int, val root: Folder) {
    /** The item with [id], or null. */
    fun find(id: String): Node? = findIn(root, id)

    /** The folder directly holding [id], or null (for the root and unknown ids). */
    fun parentOf(id: String): Folder? = allFolders(root).firstOrNull { f -> f.children.any { it.id == id } }

    /**
     * The version the band sees under [style]: [version] for the default hold-twice style, its negative for
     * hold-once. Changing the style therefore changes what a band holds, so it refreshes at its next hello.
     */
    fun wireVersion(style: PressStyle): Int = if (style == PressStyle.HOLD) -version else version

    /** Appends [node] to folder [parentId]; unchanged tree when the folder is missing or the id already exists. */
    fun add(parentId: String, node: Node): Tree {
        if (find(parentId) !is Folder || find(node.id) != null) return this
        return edit(parentId) { it.copy(children = it.children + node) }
    }

    /** Replaces the item with the same id as [node]; a folder keeps its current children when [node] is a folder. */
    fun update(node: Node): Tree {
        val old = find(node.id) ?: return this
        val next = if (node is Folder && old is Folder) node.copy(children = old.children) else node
        if (node.id == root.id) return (next as? Folder)?.let { Tree(version + 1, it) } ?: this
        val parent = parentOf(node.id) ?: return this
        return edit(parent.id) { f -> f.copy(children = f.children.map { if (it.id == node.id) next else it }) }
    }

    /** Removes the item and everything under it; the root can't be removed. */
    fun remove(id: String): Tree {
        val parent = parentOf(id) ?: return this
        return edit(parent.id) { f -> f.copy(children = f.children.filter { it.id != id }) }
    }

    /** Moves [id] into folder [newParentId] at [index]; refused (same tree) into itself or its own descendants. */
    fun move(id: String, newParentId: String, index: Int): Tree {
        val node = find(id) ?: return this
        val target = find(newParentId) as? Folder ?: return this
        if (id == root.id || (node is Folder && findIn(node, newParentId) != null)) return this
        val removed = remove(id)
        val dest = removed.find(target.id) as? Folder ?: return this
        val at = index.coerceIn(0, dest.children.size)
        // remove() bumped the version once already; edit() below bumps again, so set it back to +1 total
        return Tree(version + 1, removed.edit(dest.id) {
            it.copy(children = it.children.take(at) + node + it.children.drop(at))
        }.root)
    }

    /**
     * Items that can't work right now, id to reason: "server missing" (the saved server was deleted) or
     * "action gone" (the server's action list no longer has it). [known] maps serverId to the action ids the
     * server offers; an empty or absent set means unknown, so nothing is flagged.
     */
    fun problems(servers: List<Hook>, known: Map<String, Set<String>> = emptyMap()): Map<String, String> {
        val ids = servers.map { it.id }.toSet()
        val out = LinkedHashMap<String, String>()
        walk(root) { n ->
            val does = (n as? Action)?.does
            when {
                does is Does.ServerAction && does.serverId !in ids -> out[n.id] = "server missing"
                does is Does.Webhook && does.serverId !in ids -> out[n.id] = "server missing"
                does is Does.ServerAction -> {
                    val set = known[does.serverId]
                    if (!set.isNullOrEmpty() && does.actionId !in set) out[n.id] = "action gone"
                }
            }
        }
        return out
    }

    /** Applies [change] to folder [id] and bumps the version once. */
    private fun edit(id: String, change: (Folder) -> Folder): Tree = Tree(version + 1, rebuild(root, id, change))

    private fun rebuild(f: Folder, id: String, change: (Folder) -> Folder): Folder {
        val kids = f.children.map { if (it is Folder) rebuild(it, id, change) else it }
        val withKids = f.copy(children = kids)
        return if (f.id == id) change(withKids) else withKids
    }

    private fun walk(n: Node, visit: (Node) -> Unit) {
        visit(n)
        if (n is Folder) n.children.forEach { walk(it, visit) }
    }

    private fun findIn(n: Node, id: String): Node? {
        if (n.id == id) return n
        return (n as? Folder)?.children?.firstNotNullOfOrNull { findIn(it, id) }
    }

    private fun allFolders(f: Folder): List<Folder> = listOf(f) + f.children.filterIsInstance<Folder>().flatMap(::allFolders)

    companion object {
        private val rnd = SecureRandom()
        private const val ALPHABET = "0123456789abcdefghijklmnopqrstuvwxyz"

        /** The tree before anything is stored: an empty root menu. */
        fun default() = Tree(1, Folder("root", "Band-Aid", Layout.ROWS, emptyList()))

        /** A fresh item id: "n_" plus 8 random base36 characters. */
        fun newId(): String {
            return "n_" + (1..8).map { ALPHABET[rnd.nextInt(36)] }.joinToString("")
        }
    }
}
