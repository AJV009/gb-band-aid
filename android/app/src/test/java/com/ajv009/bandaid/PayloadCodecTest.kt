package com.ajv009.bandaid

import com.ajv009.bandaid.band.PayloadCodec
import org.junit.Assert.assertEquals
import org.junit.Test

/** The JSON text carried as base64 of its UTF-8 bytes. */
class PayloadCodecTest {
    @Test fun roundTrip() {
        val json = "{\"t\":\"hello\",\"v\":3}"
        assertEquals(json, PayloadCodec.decode(PayloadCodec.encode(json)))
    }

    @Test fun utf8Labels() {
        val json = "{\"label\":\"Garage 🚗 गेट\"}"
        assertEquals(json, PayloadCodec.decode(PayloadCodec.encode(json)))
    }

    @Test fun paddingIsCanonical() {
        assertEquals("YQ==", PayloadCodec.encode("a"))
        assertEquals("YWI=", PayloadCodec.encode("ab"))
        assertEquals("YWJj", PayloadCodec.encode("abc"))
        assertEquals("a", PayloadCodec.decode("YQ=="))
    }
}
