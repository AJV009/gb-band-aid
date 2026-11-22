package com.ajv009.bandaid

import com.ajv009.bandaid.band.BandAddressStore
import com.ajv009.bandaid.band.BandMessage
import com.ajv009.bandaid.band.GbLink
import com.ajv009.bandaid.band.PayloadCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Gadgetbridge link: band address handling and which packages are targeted. */
class GbLinkTest {
    private class Mem(override var address: String? = null) : BandAddressStore
    private val sent = mutableListOf<GbLink.Transmission>()
    private val store = Mem()
    private var installed = listOf("nodomain.freeyourgadget.gadgetbridge.nightly", "com.other.app", "nodomain.freeyourgadget.gadgetbridge")
    private val link = GbLink(store, { installed }) { sent += it }

    @Test fun registerWithoutAddressSendsNothing() {
        link.register()
        assertTrue(sent.isEmpty())
        assertEquals(GbLink.Status.NEEDS_ADDRESS, link.status.value)
    }

    @Test fun registerTargetsEveryInstalledGadgetbridgeWithDevice() {
        link.setBandAddress("AA:BB")
        assertEquals(listOf("nodomain.freeyourgadget.gadgetbridge.nightly", "nodomain.freeyourgadget.gadgetbridge"), sent.map { it.pkg })
        assertTrue(sent.all { it.device == "AA:BB" && it.payload == null && it.appId == "5271193" })
        assertEquals(GbLink.Status.SENT, link.status.value)
        assertEquals(sent.map { it.pkg }, link.targets.value)
    }

    @Test fun noGadgetbridgeInstalled() {
        installed = listOf("com.other.app"); store.address = "AA:BB"
        link.register()
        assertTrue(sent.isEmpty()); assertEquals(GbLink.Status.NO_GADGETBRIDGE, link.status.value)
    }

    @Test fun addressLearnedFromIncomingDeviceOnce() {
        link.learnAddress("CC:DD")
        assertEquals("CC:DD", store.address)
        assertTrue(sent.isNotEmpty())
        link.learnAddress("EE:FF")
        assertEquals("CC:DD", store.address)
    }

    @Test fun sendCarriesStoredDevice() {
        store.address = "AA:BB"
        link.send(BandMessage.Ok("k"))
        assertEquals("AA:BB", sent.first().device)
        assertEquals("{\"t\":\"ok\",\"k\":\"k\"}", PayloadCodec.decode(sent.first().payload!!))
    }
}
