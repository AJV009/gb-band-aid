package com.ajv009.bandaid.tree

import org.json.JSONArray
import org.json.JSONObject

/** Reads and writes the tree: the full form for phone storage (spec §7) and the stripped band form (§6). */
object TreeJson {
    /** The full tree including what each button does. Phone storage only. */
    fun toJson(tree: Tree): JSONObject = JSONObject().put("version", tree.version).put("root", node(tree.root))

    /** Parses [json]; unknown fields are ignored and items with odd content are kept (see [Tree.problems]). */
    fun fromJson(json: JSONObject): Tree = Tree(json.optInt("version", 1), (read(json.getJSONObject("root")) as Folder))

    /** The band's view: id, label, kind, layout, colour, icon, safety. No server ids, paths, bodies or URLs. */
    fun display(tree: Tree): JSONObject = JSONObject().put("version", tree.version).put("root", shown(tree.root))

    private fun shown(n: Node): JSONObject {
        val o = JSONObject().put("id", n.id).put("label", n.label)
        when (n) {
            is Folder -> o.put("kind", "folder").put("layout", n.layout.name.lowercase())
                .put("children", JSONArray(n.children.map(::shown)))
            is Action -> {
                o.put("kind", "action").put("safety", n.safety.name.lowercase())
                n.color?.let { o.put("color", it) }
                n.icon?.let { o.put("icon", it) }
            }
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
        }
        return o
    }

    private fun does(d: Does): JSONObject = when (d) {
        is Does.ServerAction -> JSONObject().put("type", "server").put("server", d.serverId)
            .put("action", d.actionId).put("risky", d.risky)
        is Does.Webhook -> JSONObject().put("type", "webhook").put("server", d.serverId).put("method", d.method)
            .put("path", d.path).put("body", d.body).also { o -> d.replyPath?.let { o.put("reply", it) } }
    }

    private fun read(o: JSONObject): Node {
        val id = o.optString("id")
        val label = o.optString("label")
        if (o.optString("kind") == "folder") {
            val kids = o.optJSONArray("children") ?: JSONArray()
            return Folder(id, label, enumOr(o.optString("layout"), Layout.ROWS),
                (0 until kids.length()).mapNotNull { kids.optJSONObject(it)?.let(::read) })
        }
        return Action(id, label, o.optString("color").ifEmpty { null }, o.optString("icon").ifEmpty { null },
            enumOr(o.optString("safety"), Safety.NONE), readDoes(o.optJSONObject("do")))
    }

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
