package com.ajv009.bandaid.data

import com.ajv009.bandaid.bridge.Caller
import com.ajv009.bandaid.routing.Hook
import com.ajv009.bandaid.routing.Route
import com.ajv009.bandaid.tree.Tree
import com.ajv009.bandaid.tree.TreeJson
import org.json.JSONArray
import org.json.JSONObject

/** Everything a backup file carries: settings (servers + voice), button tree, allowed callers and the log. */
data class Snapshot(val settings: SettingsState, val tree: Tree, val callers: List<Caller>, val history: List<Entry>)

/** The outcome of reading a backup file. */
sealed class ImportResult {
    /** [snapshot] is the current state with every section found in the file replaced; [replaced] names them. */
    data class Ok(val snapshot: Snapshot, val replaced: Set<String>) : ImportResult()

    /** The file can't be used; [reason] is shown to the user. */
    data class Refused(val reason: String) : ImportResult()
}

/**
 * The `bandaid-backup/1` file. Server tokens are written in plain text, so the file is a secret: the export
 * screen says so. Import replaces only the sections present in the file and keeps the rest as they are.
 */
object Backup {
    const val FORMAT = "bandaid-backup/1"
    const val NOT_A_BACKUP = "Not a Band-Aid backup"

    /** The backup text for [s]. */
    fun export(s: Snapshot): String {
        val st = s.settings
        val voice = JSONObject().put("routes", JSONArray(Route.listToJson(st.routes)))
            .put("routesEnabled", st.routesEnabled).put("defaultHookId", st.defaultHookId ?: JSONObject.NULL)
            .put("replacements", JSONArray(Replacement.listToJson(st.replacements)))
            .put("modelId", st.modelId).put("keepAudio", st.keepAudio)
            .put("webhookSendAudio", st.webhookSendAudio).put("transcribeOnPhone", st.transcribeOnPhone)
        return JSONObject().put("format", FORMAT)
            .put("servers", JSONArray(Hook.listToJson(st.hooks) { it }))
            .put("voice", voice)
            .put("callers", JSONArray(s.callers.map { JSONObject().put("pkg", it.pkg).put("label", it.label).put("cert", it.cert) }))
            .put("tree", TreeJson.toJson(s.tree))
            .put("history", JSONArray(s.history.map { it.toJson() }))
            .toString(2)
    }

    /** [export] from the separate parts. */
    fun export(settings: SettingsState, tree: Tree, history: List<Entry>, callers: List<Caller> = emptyList()): String =
        export(Snapshot(settings, tree, callers, history))

    /** Reads [text] on top of [current]; never throws. */
    fun import(text: String, current: Snapshot): ImportResult {
        val o = runCatching { JSONObject(text) }.getOrNull()
        if (o == null || o.optString("format") != FORMAT) return ImportResult.Refused(NOT_A_BACKUP)
        val replaced = linkedSetOf<String>()
        var settings = current.settings
        o.optJSONArray("servers")?.let { a ->
            settings = settings.copy(hooks = Hook.listFromJson(a.toString()) { it }); replaced += "servers"
        }
        o.optJSONObject("voice")?.let { settings = voice(it, settings); replaced += "voice" }
        val callers = o.optJSONArray("callers")?.let { replaced += "callers"; callers(it) } ?: current.callers
        val tree = o.optJSONObject("tree")?.let { replaced += "tree"; TreeJson.fromJson(it) } ?: current.tree
        val history = o.optJSONArray("history")?.let { replaced += "history"; history(it) } ?: current.history
        return ImportResult.Ok(Snapshot(settings, tree, callers, history), replaced)
    }

    private fun voice(v: JSONObject, s: SettingsState): SettingsState = s.copy(
        transcribeOnPhone = v.optBoolean("transcribeOnPhone", s.transcribeOnPhone),
        modelId = v.optString("modelId", s.modelId),
        defaultHookId = when {
            !v.has("defaultHookId") -> s.defaultHookId
            v.isNull("defaultHookId") -> null
            else -> v.optString("defaultHookId").ifBlank { null }
        },
        webhookSendAudio = v.optBoolean("webhookSendAudio", s.webhookSendAudio),
        keepAudio = v.optBoolean("keepAudio", s.keepAudio),
        replacements = v.optJSONArray("replacements")?.let { Replacement.listFromJson(it.toString()) } ?: s.replacements,
        routesEnabled = v.optBoolean("routesEnabled", s.routesEnabled),
        routes = v.optJSONArray("routes")?.let { Route.listFromJson(it.toString()) } ?: s.routes,
    )

    private fun callers(a: JSONArray): List<Caller> = (0 until a.length()).mapNotNull { i ->
        a.optJSONObject(i)?.let { o ->
            if (o.has("pkg") && o.has("cert")) Caller(o.getString("pkg"), o.optString("label", o.getString("pkg")), o.getString("cert")) else null
        }
    }

    /** Entries that can't be read are skipped, not fatal. */
    private fun history(a: JSONArray): List<Entry> = (0 until a.length()).mapNotNull { i ->
        runCatching { Entry.fromJson(a.getJSONObject(i)) }.getOrNull()
    }
}
