package com.ajv009.bandaid.band

import java.util.Base64

/**
 * Message bodies cross the Gadgetbridge intent API as text: the JSON string's UTF-8 bytes in standard
 * base64 with padding and no line breaks. Gadgetbridge adds and removes the transport frame itself.
 */
object PayloadCodec {
    /** [json] as canonical base64 of its UTF-8 bytes. */
    fun encode(json: String): String = Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8))

    /** The JSON text inside [payload]; throws IllegalArgumentException when it is not valid base64. */
    fun decode(payload: String): String = String(Base64.getDecoder().decode(payload), Charsets.UTF_8)
}
