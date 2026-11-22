package com.ajv009.bandaid.tree

import org.json.JSONArray
import org.json.JSONObject

/** Reads and writes the tree: the full form for phone storage (spec §7) and the stripped band form (§6). */
object TreeJson {
    /** The full tree including what each button does. Phone storage only. */
    fun toJson(tree: Tree): JSONObject = JSONObject().put("version", tree.version).put("root", node(tree.root))

    /**
     * Parses [json]; unknown fields are ignored and items with odd content are kept (see [Tree.problems]).
     * A missing or non-folder root becomes a default root holding whatever could be read. Never throws on shape.
     * Ids must be unique (presses and edits find items by id): a later duplicate gets a fresh id.
     */
    fun fromJson(json: JSONObject): Tree {
        val seen = hashSetOf<String>()
        val node = json.optJSONObject("root")?.let { read(it, seen) }
        val root = when (node) {
            is Folder -> node
            null -> Tree.default().root
            else -> Tree.default().root.copy(children = listOf(node))
        }
        return Tree(json.optInt("version", 1).coerceAtLeast(1), root) // wire version is +/-version: never 0 or negative
    }

    /**
     * The band's view: id, label, kind, layout, colour, icon, and `risky` (only when true). Labels carry just
     * id, label and kind. No server ids, paths, bodies or URLs.
     */
    fun display(tree: Tree): JSONObject = JSONObject().put("version", tree.version).put("root", shown(tree.root))

    private fun shown(n: Node): JSONObject {
        val o = JSONObject().put("id", n.id).put("label", n.label)
        when (n) {
            is Folder -> o.put("kind", "folder").put("layout", n.layout.name.lowercase())
                .put("children", JSONArray(n.children.map(::shown)))
            is Action -> {
                o.put("kind", "action")
                n.color?.let { o.put("color", it) }
                n.icon?.let { o.put("icon", it) }
                if ((n.does as? Does.ServerAction)?.risky == true) o.put("risky", true)
            }
            is Label -> o.put("kind", "label")
        }
        return o
    }

    private fun node(n: Node): JSONObject {
        val o = JSONObject().put("id", n.id).put("label", n.label)
        when (n) {
            is Folder -> o.put("kind", "folder").put("layout", n.layout.name.lowercase())
                .put("children", JSONArray(n.children.map(::node)))
            is Action -> {
                o.put("kind", "action").put("safety", n.safety.name.lowercase())
                n.color?.let { o.put("color", it) }
                n.icon?.let { o.put("icon", it) }
                o.put("do", does(n.does))
            }
            is Label -> o.put("kind", "label")
        }
        return o
    }

    private fun does(d: Does): JSONObject = when (d) {
        is Does.ServerAction -> JSONObject().put("type", "server").put("server", d.serverId)
            .put("action", d.actionId).put("risky", d.risky)
        is Does.Webhook -> JSONObject().put("type", "webhook").put("server", d.serverId).put("method", d.method)
            .put("path", d.path).put("body", d.body).also { o -> d.replyPath?.let { o.put("reply", it) } }
    }

    private fun read(o: JSONObject, seen: MutableSet<String>): Node {
        val id = o.optString("id").takeIf { it.isNotEmpty() && it !in seen } ?: Tree.newId()
        seen += id
        val label = o.optString("label")
        if (o.optString("kind") == "folder") {
            val kids = o.optJSONArray("children") ?: JSONArray()
            return Folder(id, label, enumOr(o.optString("layout"), Layout.ROWS),
                (0 until kids.length()).map { i -> kids.optJSONObject(i)?.let { read(it, seen) } ?: unreadable() })
        }
        if (o.optString("kind") == "label") return Label(id, label)
        return Action(id, label, text(o, "color"), text(o, "icon"),
            enumOr(o.optString("safety"), Safety.NONE), readDoes(o.optJSONObject("do")))
    }

    /** Stand-in for a child that isn't an object: kept in the tree and flagged by [Tree.problems]. */
    private fun unreadable() = Action(Tree.newId(), "Unreadable item", does = Does.ServerAction("", ""))

    private fun text(o: JSONObject, key: String): String? =
        if (o.isNull(key)) null else o.optString(key).ifEmpty { null }

    private fun readDoes(d: JSONObject?): Does {
        d ?: return Does.ServerAction("", "")
        return if (d.optString("type") == "webhook") {
            Does.Webhook(d.optString("server"), d.optString("method", "POST"), d.optString("path"),
                d.optString("body"), d.optString("reply").ifEmpty { null })
        } else Does.ServerAction(d.optString("server"), d.optString("action"), d.optBoolean("risky", false))
    }

    private inline fun <reified E : Enum<E>> enumOr(s: String, default: E): E =
        enumValues<E>().firstOrNull { it.name.equals(s, ignoreCase = true) } ?: default
}
