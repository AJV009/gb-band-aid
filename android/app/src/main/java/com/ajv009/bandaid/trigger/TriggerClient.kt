package com.ajv009.bandaid.trigger

import com.ajv009.bandaid.routing.Hook
import org.json.JSONObject
import java.io.IOException

/** An action a server offers, from its `/actions` list. */
data class RemoteAction(val id: String, val label: String, val risky: Boolean)

/** Speaks `bandaid-trigger/1`: list a server's actions and fire one. */
class TriggerClient(private val http: Http = UrlHttp, private val timeoutMs: Int = TIMEOUT_MS) {

    /** GET `<url>/actions`; fails when the server doesn't answer or isn't `bandaid-trigger/1`. */
    fun list(server: Hook): Result<List<RemoteAction>> = runCatching {
        val reply = http.request("GET", base(server) + "/actions", server.token, null, null, timeoutMs)
        if (reply.code == 401) throw IOException(Outcome.WRONG_SECRET)
        if (reply.code !in 200..299) throw IOException(Outcome.refused(reply.code))
        val json = JSONObject(reply.body)
        if (json.optString("protocol") != PROTOCOL) throw IOException("Not a $PROTOCOL server")
        val array = json.getJSONArray("actions")
        (0 until array.length()).map {
            val o = array.getJSONObject(it)
            RemoteAction(o.getString("id"), o.optString("label", o.getString("id")), o.optBoolean("risky"))
        }
    }

    /** POST `<url>/trigger` for [actionId]; the same [idem] key makes a resend harmless. Never throws. */
    fun trigger(server: Hook, actionId: String, idem: String): Outcome {
        val reply = try {
            http.request("POST", base(server) + "/trigger", server.token, idem,
                JSONObject().put("id", actionId).toString(), timeoutMs)
        } catch (e: IOException) {
            return Outcome.fail(Outcome.NO_ANSWER)
        }
        val json = runCatching { JSONObject(reply.body) }.getOrNull()
        val serverText = json?.optString("text")?.takeIf(String::isNotBlank)
        val title = json?.optString("title") ?: ""
        return when (reply.code) {
            401 -> Outcome.fail(Outcome.WRONG_SECRET)
            404 -> Outcome(false, title, serverText ?: Outcome.GONE)
            429 -> Outcome(false, title, serverText ?: Outcome.refused(429))
            in 200..299 -> if (json == null || !json.has("ok")) Outcome.fail(Outcome.NO_ANSWER)
            else Outcome(json.optBoolean("ok"), title, serverText ?: "")
            else -> Outcome.fail(Outcome.refused(reply.code))
        }
    }

    private fun base(server: Hook) = server.url.trim().trimEnd('/')

    companion object {
        const val PROTOCOL = "bandaid-trigger/1"
        const val TIMEOUT_MS = 12_000
    }
}
