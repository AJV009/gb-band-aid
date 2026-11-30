package com.ajv009.bandaid.data

import com.ajv009.bandaid.bridge.Caller
import com.ajv009.bandaid.routing.Hook
import com.ajv009.bandaid.routing.Route
import com.ajv009.bandaid.tree.Folder
import com.ajv009.bandaid.tree.Label
import com.ajv009.bandaid.tree.PressStyle
import com.ajv009.bandaid.tree.Tree
import com.ajv009.bandaid.tree.TreeJson
import org.json.JSONArray
import org.json.JSONObject

/** Everything a backup file carries: settings (servers + voice), button tree, allowed callers and the log. */
data class Snapshot(val settings: SettingsState, val tree: Tree, val callers: List<Caller>, val history: List<Entry>)

/** The outcome of reading a backup file. */
sealed class ImportResult {
    /** [snapshot] is the current state with every section found in the file replaced; [replaced] names them. */
    data class Ok(val snapshot: Snapshot, val replaced: Set<String>, val skipped: Int = 0) : ImportResult()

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
            .put("pauseAudioWhileSpeaking", st.pauseAudioWhileSpeaking)
        return JSONObject().put("format", FORMAT)
            .put("servers", JSONArray(Hook.listToJson(st.hooks) { it }))
            .put("voice", voice)
            .put("pressStyle", st.pressStyle.wire)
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
        val skipped = intArrayOf(0)
        var settings = current.settings
        o.optJSONArray("servers")?.let { a ->
            settings = settings.copy(hooks = each(a, skipped) { Hook.listFromJson(it) { t -> t } }); replaced += "servers"
        }
        if (o.has("pressStyle")) settings = settings.copy(pressStyle = PressStyle.of(o.optString("pressStyle")) ?: PressStyle.HOLD2)
        o.optJSONObject("voice")?.let { settings = voice(it, settings, skipped); replaced += "voice" }
        val callers = o.optJSONArray("callers")?.let { replaced += "callers"; callers(it, skipped) } ?: current.callers
        val tree = o.optJSONObject("tree")?.let { replaced += "tree"; TreeJson.fromJson(it) } ?: current.tree
        val history = o.optJSONArray("history")?.let { replaced += "history"; history(it, skipped) } ?: current.history
        return ImportResult.Ok(Snapshot(settings, tree, callers, history), replaced, skipped[0])
    }

    /** What the confirm dialog lists: one line per replaced section with counts and names, so nothing is a surprise. */
    fun summary(ok: ImportResult.Ok): List<String> {
        val s = ok.snapshot
        fun names(list: List<String>) = if (list.isEmpty()) "" else
            " (" + list.take(3).joinToString(", ") + (if (list.size > 3) ", …" else "") + ")"
        val lines = ok.replaced.mapNotNull { section ->
            when (section) {
                "servers" -> "Servers: ${s.settings.hooks.size}${names(s.settings.hooks.map { it.label })}"
                "callers" -> "Allowed apps: ${s.callers.size}${names(s.callers.map { it.pkg })}"
                "tree" -> "Buttons: ${countActions(s.tree.root)}"
                "history" -> "History: ${s.history.size}"
                "voice" -> "Voice settings"
                else -> null
            }
        }
        return if (ok.skipped > 0) lines + "Unreadable entries skipped: ${ok.skipped}" else lines
    }

    private fun countActions(f: Folder): Int = f.children.sumOf { if (it is Folder) countActions(it) else if (it is Label) 0 else 1 }

    /** Parses [a] element by element with [parse] (a one-item JSON array in, a list out); bad elements are counted and skipped. */
    private fun <T> each(a: JSONArray, skipped: IntArray, parse: (String) -> List<T>): List<T> = (0 until a.length()).mapNotNull { i ->
        val item = a.opt(i) as? JSONObject
        val one = item?.let { runCatching { parse(JSONArray().put(it).toString()).firstOrNull() }.getOrNull() }
        if (one == null) skipped[0]++
        one
    }

    private fun voice(v: JSONObject, s: SettingsState, skipped: IntArray): SettingsState = s.copy(
        transcribeOnPhone = v.optBoolean("transcribeOnPhone", s.transcribeOnPhone),
        modelId = v.optString("modelId", s.modelId),
        defaultHookId = when {
            !v.has("defaultHookId") -> s.defaultHookId
            v.isNull("defaultHookId") -> null
            else -> v.optString("defaultHookId").ifBlank { null }
        },
        webhookSendAudio = v.optBoolean("webhookSendAudio", s.webhookSendAudio),
        keepAudio = v.optBoolean("keepAudio", s.keepAudio),
        pauseAudioWhileSpeaking = v.optBoolean("pauseAudioWhileSpeaking", true), // older backups: the default
        replacements = v.optJSONArray("replacements")?.let { a -> each(a, skipped) { Replacement.listFromJson(it) } } ?: s.replacements,
        routesEnabled = v.optBoolean("routesEnabled", s.routesEnabled),
        routes = v.optJSONArray("routes")?.let { a -> each(a, skipped) { Route.listFromJson(it) } } ?: s.routes,
    )

    private fun callers(a: JSONArray, skipped: IntArray): List<Caller> = (0 until a.length()).mapNotNull { i ->
        val o = a.optJSONObject(i)
        val c = if (o != null && o.has("pkg") && o.has("cert")) Caller(o.getString("pkg"), o.optString("label", o.getString("pkg")), o.getString("cert")) else null
        if (c == null) skipped[0]++
        c
    }

    /** Entries that can't be read are skipped, not fatal. */
    private fun history(a: JSONArray, skipped: IntArray): List<Entry> = (0 until a.length()).mapNotNull { i ->
        runCatching { Entry.fromJson(a.getJSONObject(i)) }.getOrNull().also { if (it == null) skipped[0]++ }
    }
}
