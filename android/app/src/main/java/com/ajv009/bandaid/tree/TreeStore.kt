package com.ajv009.bandaid.tree

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/** The button tree stored in SharedPreferences as JSON; change it with [update]. */
class TreeStore(context: Context) {
    private val prefs = context.getSharedPreferences("tree", Context.MODE_PRIVATE)
    private val flow = MutableStateFlow(read())

    /** The current tree, observable. */
    val state: StateFlow<Tree> = flow

    /** The current tree right now. */
    val current: Tree get() = flow.value

    /** Applies [change] to the tree and stores the result. */
    @Synchronized
    fun update(change: (Tree) -> Tree) {
        val next = change(flow.value)
        prefs.edit().putString(KEY, TreeJson.toJson(next).toString()).apply()
        flow.value = next
    }

    private fun read(): Tree = runCatching { TreeJson.fromJson(JSONObject(prefs.getString(KEY, null)!!)) }
        .getOrElse { Tree.default() }

    private companion object { const val KEY = "tree_json" }
}
