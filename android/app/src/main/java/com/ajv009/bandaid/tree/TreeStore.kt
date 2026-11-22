package com.ajv009.bandaid.tree

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/** The button tree stored in SharedPreferences as JSON; change it with [update]. */
class TreeStore(context: Context) {
    private val prefs = context.getSharedPreferences("tree", Context.MODE_PRIVATE)
    /** Stored text that couldn't be parsed; saved aside before the first write so it is never lost. */
    private var unreadable: String? = null
    private val flow = MutableStateFlow(read())

    /** The current tree, observable. */
    val state: StateFlow<Tree> = flow

    /** The current tree right now. */
    val current: Tree get() = flow.value

    /** Applies [change] to the tree and stores the result. */
    @Synchronized
    fun update(change: (Tree) -> Tree) {
        val next = change(flow.value)
        unreadable?.let { prefs.edit().putString(KEPT, it).apply(); unreadable = null }
        prefs.edit().putString(KEY, TreeJson.toJson(next).toString()).apply()
        flow.value = next
    }

    private fun read(): Tree {
        val raw = prefs.getString(KEY, null) ?: return Tree.default()
        return runCatching { TreeJson.fromJson(JSONObject(raw)) }.getOrElse {
            unreadable = raw
            Tree.default()
        }
    }

    private companion object { const val KEY = "tree_json"
        const val KEPT = "tree_unreadable"
    }
}
