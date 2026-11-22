package com.ajv009.bandaid.trigger

/** What a press came to: [ok], a short [title] and the [text] to show on the band and phone. */
data class Outcome(val ok: Boolean, val title: String, val text: String) {
    companion object {
        const val STALE = "Menu changed, try again"
        const val NO_ANSWER = "Server didn't answer"
        const val WRONG_SECRET = "Wrong secret"
        const val GONE = "Action gone on the server"
        const val NOT_A_BUTTON = "Not a button"
        const val INVALID = "Server address or secret is invalid"
        const val REMOVED = "Server removed"
        const val NOT_TRIGGER = "Not a trigger server"
        const val SLOW_DOWN = "Slow down"
        const val REFUSED = "Server refused"

        /** Text for an HTTP status the server refused with. */
        fun refused(code: Int) = "Server refused ($code)"

        /**
         * Names any failure by its kind only, never by the exception's message (which may carry the secret):
         * bad URL or header characters read as [INVALID], everything else as [NO_ANSWER]. Cancellation is rethrown.
         */
        fun fromException(e: Exception): Outcome {
            if (e is kotlinx.coroutines.CancellationException) throw e
            val invalid = e is IllegalArgumentException || e is ClassCastException || e is java.net.MalformedURLException
            return fail(if (invalid) INVALID else NO_ANSWER)
        }

        /** A failed outcome carrying just [text]. */
        fun fail(text: String) = Outcome(false, "", text)
    }
}
