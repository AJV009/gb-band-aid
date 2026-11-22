package com.ajv009.bandaid.tree

/**
 * How a press is confirmed on the band, one setting for every button: [HOLD2] hold, then hold again at the
 * prompt; [HOLD] a single hold. [wire] is the name used in band messages and backups.
 */
enum class PressStyle(val wire: String) {
    HOLD2("hold2"), HOLD("hold");

    companion object {
        /** The style named [s], or null when [s] is missing or unknown. */
        fun of(s: String?): PressStyle? = entries.firstOrNull { it.wire == s }
    }
}
