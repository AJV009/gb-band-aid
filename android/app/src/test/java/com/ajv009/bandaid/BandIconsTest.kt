package com.ajv009.bandaid

import com.ajv009.bandaid.ui.buttons.BandIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** icons.json, the band app and the phone offer exactly the same icons, in the same order, with every picture present. */
class BandIconsTest {
    private val root = File("../..")
    private val band = File(root, "band")

    /** Icon ids from icons.json (one icon per line), the user ones or the band-UI ones. */
    private fun jsonIcons(user: Boolean): List<String> =
        File(root, "tools/icons/icons.json").readLines().filter { it.contains("{\"id\": ") }
            .filter { it.contains("\"user\": true") == user }
            .map { Regex("\"id\": \"([a-z_]+)\"").find(it)!!.groupValues[1] }

    private fun bandList(name: String): List<String> {
        val src = File(band, "lib/icons.js").readText()
        val list = Regex("$name\\s*=\\s*\\[([^\\]]*)]").find(src)?.groupValues?.get(1) ?: error("$name not found")
        return Regex("'([a-z_]+)'").findAll(list).map { it.groupValues[1] }.toList()
    }

    @Test fun jsonBandAndPhoneShareOneIconList() {
        assertTrue(jsonIcons(true).size >= 17)
        assertEquals(jsonIcons(true), bandList("USER_ICONS"))
        assertEquals(jsonIcons(true), BandIcons.ids)
        assertEquals(jsonIcons(false), bandList("UI_ICONS"))
    }

    @Test fun everyIconHasAllBandPictures() {
        for (id in jsonIcons(true) + jsonIcons(false)) for (size in listOf(24, 48, 64)) {
            assertTrue("$id $size", File(band, "assets/band7/i_${id}_$size.png").isFile)
        }
    }

    @Test fun everyUserIconHasAPhonePicture() {
        val dir = File("src/main/res/drawable-nodpi")
        for (id in BandIcons.ids) assertTrue("bi_$id.png", File(dir, "bi_$id.png").isFile)
    }

    @Test fun oldIconIdsStillResolve() {
        for (id in listOf("power", "lock", "unlock", "light", "fan", "garage", "star", "bell", "home", "play", "bolt"))
            assertTrue(id, id in BandIcons.ids)
    }
}
