package com.ajv009.bandaid.trigger

import com.ajv009.bandaid.routing.Hook
import com.ajv009.bandaid.tree.Action
import com.ajv009.bandaid.tree.Does
import com.ajv009.bandaid.tree.Safety
import com.ajv009.bandaid.tree.Tree
import com.ajv009.bandaid.webhook.Webhook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID

/**
 * Runs a button press. The press must match the tree as it stands ([version]) and the safety the
 * button needs ([via]); otherwise nothing is sent. Never throws: every failure is an [Outcome].
 */
class PressRunner(
    private val tree: () -> Tree,
    private val servers: () -> List<Hook>,
    private val http: Http = UrlHttp,
) {
    private val client = TriggerClient(http)

    /** Press [itemId] as seen at tree [version]; [seq] makes a BLE resend reuse the same Idempotency-Key ([key] overrides it). */
    suspend fun press(itemId: String, version: Int, via: Safety, seq: Int, key: String? = null): Outcome = withContext(Dispatchers.IO) {
        val current = tree()
        if (version != current.version) return@withContext Outcome.fail(Outcome.STALE)
        val node = current.find(itemId) as? Action ?: return@withContext Outcome.fail(Outcome.NOT_A_BUTTON)
        if (node.safety != via) return@withContext Outcome.fail(Outcome.STALE)
        val does = node.does
        val serverId = when (does) {
            is Does.ServerAction -> does.serverId
            is Does.Webhook -> does.serverId
        }
        val server = servers().firstOrNull { it.id == serverId } ?: return@withContext Outcome.fail(Outcome.REMOVED)
        if (does is Does.ServerAction && server.kind != Hook.Kind.TRIGGER) return@withContext Outcome.fail(Outcome.NOT_TRIGGER)
        val idem = key ?: UUID.nameUUIDFromBytes("$itemId/$version/$seq".toByteArray()).toString()
        when (does) {
            is Does.ServerAction -> client.trigger(server, does.actionId, idem)
            is Does.Webhook -> webhook(server, does, idem)
        }
    }

    /** A Test-button press from the phone: no band, so a fresh random key. */
    suspend fun test(itemId: String): Outcome {
        val t = tree()
        val safety = (t.find(itemId) as? Action)?.safety ?: Safety.NONE
        return press(itemId, t.version, safety, 0, UUID.randomUUID().toString())
    }

    private fun webhook(server: Hook, does: Does.Webhook, idem: String): Outcome {
        val url = server.url.trim().trimEnd('/') + does.path
        val body = does.body.takeIf { does.method != "GET" && it.isNotEmpty() }
        val reply = try {
            http.request(does.method, url, server.token, idem, body, TriggerClient.TIMEOUT_MS)
        } catch (e: Exception) {
            return Outcome.fromException(e)
        }
        return when (reply.code) {
            401 -> Outcome.fail(Outcome.WRONG_SECRET)
            in 200..299 -> Outcome(true, "", replyText(reply, does.replyPath) ?: "Done")
            else -> Outcome.fail(Outcome.refused(reply.code))
        }
    }

    /** The value at a simple `$.a.b` path (object keys only, no arrays or filters) as text; null when absent. */
    private fun replyText(reply: HttpReply, path: String?): String? {
        if (path.isNullOrBlank()) return Webhook.parseReply(reply.body, reply.contentType)
        return runCatching {
            var v: Any? = JSONObject(reply.body)
            for (key in path.removePrefix("$.").split('.')) v = (v as? JSONObject)?.opt(key)
            v?.takeIf { it != JSONObject.NULL }?.toString()?.take(1000)
        }.getOrNull()
    }
}
