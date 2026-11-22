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

    /** Band pressed item [id] shown at tree version [v]; [n] is its sequence number, [via] how it was confirmed. */
    data class Press(val id: String, val v: Int, val n: Int, val via: Safety) : BandMessage

    /** The whole display tree (no URLs or secrets). */
    data class TreeMsg(val tree: Tree) : BandMessage

    /** The band's tree is current. */
    data object Ok : BandMessage

    /** Press [n] is running. */
    data class Busy(val n: Int) : BandMessage

    /** What press [n] came to. */
    data class Result(val n: Int, val outcome: Outcome) : BandMessage

    /** The message as JSON text. */
    fun toJson(): String = when (this) {
        is TreeMsg -> TreeJson.display(tree).let { JSONObject().put("t", "tree").put("v", it.get("version")).put("root", it.get("root")) }
        is Ok -> JSONObject().put("t", "ok")
        is Busy -> JSONObject().put("t", "busy").put("n", n)
        is Result -> JSONObject().put("t", "result").put("n", n).put("ok", outcome.ok)
            .put("title", outcome.title).put("text", outcome.text)
        is Hello -> JSONObject().put("t", "hello").put("v", v)
        is Press -> JSONObject().put("t", "press").put("id", id).put("v", v).put("n", n).put("via", viaName(via))
    }.toString()

    companion object {
        /** An incoming message, or null when [text] isn't JSON or isn't a message the phone understands. */
        fun parse(text: String): BandMessage? = runCatching {
            val o = JSONObject(text)
            when (o.getString("t")) {
                "hello" -> Hello(o.getInt("v"))
                "press" -> Press(o.getString("id"), o.getInt("v"), o.getInt("n"), viaOf(o.optString("via")))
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
