package com.ajv009.bandaid

import com.ajv009.bandaid.band.BandAddressStore
import com.ajv009.bandaid.band.GbLink
import com.ajv009.bandaid.faces.BuiltinFaces
import com.ajv009.bandaid.faces.FaceCommand
import com.ajv009.bandaid.faces.FaceInstaller
import com.ajv009.bandaid.faces.FaceListing
import com.ajv009.bandaid.faces.GbFaces
import com.ajv009.bandaid.faces.Sent
import com.ajv009.bandaid.faces.ZeppJson
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reads a recorded Zepp Explorer answer from src/test/resources/faces. */
internal fun fixture(name: String) = File("src/test/resources/faces/$name").readText()

/** Parsing, the Gadgetbridge message mapping in both directions, built-ins and the install checks. */
class FacesTest {
    private val ON_TIME = 1039400

    @Test fun parsesDiscoverFixture() {
        val f = ZeppJson.faces(fixture("discover.json")).single()
        assertEquals(ON_TIME, f.builtinId)
        assertEquals(125378, f.appId)
        assertEquals(12330, f.releaseId)
        assertEquals("ON time", f.name)
        assertEquals("Henrique", f.publisher)
        assertEquals(254, f.deviceSource)
        assertTrue(f.iconUrl.startsWith("https://ze.mmk.pw/"))
    }

    @Test fun parsesInfoAndSearchFixtures() {
        val info = ZeppJson.face(org.json.JSONObject(fixture("info.json")))
        assertTrue(info.downloadUrl!!.startsWith("https://store-cdn.zepp.com/"))
        assertEquals(507290L, info.downloadSize)
        assertTrue(info.description.startsWith("Simple digital time"))
        val page = ZeppJson.page(fixture("search.json"))
        assertEquals(3, page.items.size)
        assertFalse("a short page is the last one", page.hasNext)
        assertEquals("Pixel", page.items[0].name)
    }

    @Test fun builtinIdsAreRecognisedAndNotDeletable() {
        for (id in 0x2CF1..0x2CF8) {
            assertTrue(BuiltinFaces.isBuiltin(id)); assertNotNull(BuiltinFaces.name(id))
            assertTrue("bundled preview for $id", com.ajv009.bandaid.ui.faces.builtinDrawable(id) != 0)
        }
        assertEquals("Graphene", BuiltinFaces.name(0x2CF8))
        assertFalse(BuiltinFaces.isBuiltin(0x2CF0)); assertFalse(BuiltinFaces.isBuiltin(0x2CF9))
        assertEquals(0, com.ajv009.bandaid.ui.faces.builtinDrawable(ON_TIME))
        val l = FaceListing.from("AA", intArrayOf(0x2CF1, ON_TIME), -1, null, null)!!
        assertEquals(listOf(false, true), l.faces.map { it.deletable })
    }

    @Test fun gbBroadcastExtrasMapToState() {
        val l = FaceListing.from("AA:BB", intArrayOf(0x2CF1, ON_TIME, 7), ON_TIME, arrayOf("", "1.0.6"), arrayOf("", "", "Named"))!!
        assertEquals("AA:BB", l.device)
        assertEquals(ON_TIME, l.currentId)
        assertEquals(listOf(false, true, false), l.faces.map { it.current })
        assertEquals(listOf("", "1.0.6", ""), l.faces.map { it.version })
        assertEquals("Named", l.faces[2].gbName)
        assertEquals(-1, FaceListing.from("x", intArrayOf(1), -1, null, null)!!.currentId)
        assertNull(FaceListing.from("x", null, -1, null, null))
        assertEquals("an id listed twice counts once", 2, FaceListing.from("x", intArrayOf(5, 6, 5), -1, null, null)!!.faces.size)
    }

    private class Mem(override var address: String? = null) : BandAddressStore

    @Test fun outboundCommandsHaveTheContractShape() {
        val sent = mutableListOf<FaceCommand>()
        val store = Mem("AA:BB")
        var allowed = setOf("nodomain.freeyourgadget.gadgetbridge")
        val gb = GbLink(store, { listOf("com.other", "nodomain.freeyourgadget.gadgetbridge") }, { it in allowed }) { }
        val faces = GbFaces(gb) { sent += it }
        assertEquals(Sent.SENT, faces.request())
        assertEquals(Sent.SENT, faces.set(0x2CF2))
        assertEquals(Sent.SENT, faces.delete(1039400))
        val pre = "nodomain.freeyourgadget.gadgetbridge.command."
        assertEquals(listOf(pre + "WATCHFACES_REQUEST", pre + "WATCHFACE_SET", pre + "WATCHFACE_DELETE"), sent.map { it.action })
        assertEquals(listOf<Int?>(null, 0x2CF2, 1039400), sent.map { it.id })
        assertTrue(sent.all { it.pkg == "nodomain.freeyourgadget.gadgetbridge" && it.device == "AA:BB" })
        sent.clear()
        allowed = emptySet(); gb.register() // lets the link notice a Gadgetbridge that is not allowed
        assertEquals(Sent.NOT_ALLOWED, faces.request())
        store.address = null
        assertEquals(Sent.NEEDS_ADDRESS, faces.request())
        assertTrue(sent.isEmpty())
        val none = GbFaces(GbLink(Mem("AA"), { emptyList() }, { true }) { }) { sent += it }
        assertEquals(Sent.NO_GADGETBRIDGE, none.request())
    }

    @Test fun installerChecksUrlAndZipMagic() {
        assertTrue(FaceInstaller.allowedUrl("https://store-cdn.zepp.com/custom_user_app/x/1.zip"))
        assertFalse(FaceInstaller.allowedUrl("http://store-cdn.zepp.com/x.zip"))
        assertFalse(FaceInstaller.allowedUrl("https://store-cdn.zepp.com.evil.example/x.zip"))
        assertTrue(FaceInstaller.looksLikeZip(byteArrayOf(0x50, 0x4B, 3, 4, 0, 0)))
        assertFalse(FaceInstaller.looksLikeZip(byteArrayOf(0x50, 0x4B, 3, 4)))
        assertFalse(FaceInstaller.looksLikeZip("<html>".toByteArray()))
    }
}
