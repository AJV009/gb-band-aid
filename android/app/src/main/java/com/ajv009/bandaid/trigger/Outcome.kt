package com.ajv009.bandaid.trigger

/** What a press came to: [ok], a short [title] and the [text] to show on the band and phone. */
data class Outcome(val ok: Boolean, val title: String, val text: String) {
    companion object {
        const val STALE = "Menu changed, try again"
        const val NO_ANSWER = "Server didn't answer"
        const val WRONG_SECRET = "Wrong secret"
        const val GONE = "Action gone on the server"
        const val NOT_A_BUTTON = "Not a button"

        /** Text for an HTTP status the server refused with. */
        fun refused(code: Int) = "Server refused ($code)"

        /** A failed outcome carrying just [text]. */
        fun fail(text: String) = Outcome(false, "", text)
    }
}
