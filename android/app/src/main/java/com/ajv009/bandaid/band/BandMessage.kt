package com.ajv009.bandaid.band

import com.ajv009.bandaid.tree.Safety
import com.ajv009.bandaid.tree.Tree
import com.ajv009.bandaid.tree.TreeJson
import com.ajv009.bandaid.trigger.Outcome
import org.json.JSONObject

/** One JSON message between the band and the phone: [Hello] and [Press] come in, the rest go out. */
sealed interface BandMessage {
    /** Band opened; [v] is the tree version it holds. */
    data class Hello(val v: Int) : BandMessage

    /** Band pressed item [id] shown at tree version [v]; [n] is its sequence number, [via] how it was confirmed, [k] the press key it was given. */
    data class Press(val id: String, val v: Int, val n: Int, val via: Safety, val k: String) : BandMessage

    /** The whole display tree (no URLs or secrets) and the press key [k] for this band session (empty = withheld). */
    data class TreeMsg(val tree: Tree, val k: String) : BandMessage

    /** The band's tree is current; [k] is the press key for this band session (empty = withheld). */
    data class Ok(val k: String) : BandMessage

    /** Press [n] is running. */
    data class Busy(val n: Int) : BandMessage

    /** What press [n] came to. */
    data class Result(val n: Int, val outcome: Outcome) : BandMessage

    /** True for the replies that carry the press key. */
    val carriesKey: Boolean get() = (this is Ok || this is TreeMsg)

    /** A copy of a key-bearing reply without its key (other messages unchanged). */
    fun withoutKey(): BandMessage = when (this) {
        is Ok -> Ok("")
        is TreeMsg -> TreeMsg(tree, "")
        else -> this
    }

    /** The message as JSON text; an empty key is left out. */
    fun toJson(): String = when (this) {
        is TreeMsg -> TreeJson.display(tree).let { JSONObject().put("t", "tree").put("v", it.get("version")).put("root", it.get("root")).apply { if (k.isNotEmpty()) put("k", k) } }
        is Ok -> JSONObject().put("t", "ok").apply { if (k.isNotEmpty()) put("k", k) }
        is Busy -> JSONObject().put("t", "busy").put("n", n)
        is Result -> JSONObject().put("t", "result").put("n", n).put("ok", outcome.ok)
            .put("title", outcome.title).put("text", outcome.text)
        is Hello -> JSONObject().put("t", "hello").put("v", v)
        is Press -> JSONObject().put("t", "press").put("id", id).put("v", v).put("n", n).put("via", viaName(via)).put("k", k)
    }.toString()

    companion object {
        /** An incoming message, or null when [text] isn't JSON or isn't a message the phone understands. */
        fun parse(text: String): BandMessage? = runCatching {
            val o = JSONObject(text)
            when (o.getString("t")) {
                "hello" -> Hello(o.getInt("v"))
                "press" -> Press(o.getString("id"), o.getInt("v"), o.getInt("n"), viaOf(o.optString("via")), o.optString("k"))
                else -> null
            }
        }.getOrNull()

        private fun viaOf(s: String) = when (s) {
            "confirm" -> Safety.CONFIRM
            "hold" -> Safety.HOLD
            else -> Safety.NONE
        }

        private fun viaName(s: Safety) = when (s) {
            Safety.NONE -> "tap"
            Safety.CONFIRM -> "confirm"
            Safety.HOLD -> "hold"
        }
    }
}
