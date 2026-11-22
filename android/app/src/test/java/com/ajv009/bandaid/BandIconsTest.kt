package com.ajv009.bandaid

import com.ajv009.bandaid.ui.buttons.BandIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The phone offers exactly the icons the band app ships, each with 24 and 48 px pictures. */
class BandIconsTest {
    private val band = File("../../band")

    private fun bandUserIcons(): List<String> {
        val src = File(band, "lib/icons.js").readText()
        val list = Regex("USER_ICONS\\s*=\\s*\\[([^\\]]*)]").find(src)?.groupValues?.get(1) ?: error("USER_ICONS not found")
        return Regex("'([a-z]+)'").findAll(list).map { it.groupValues[1] }.toList()
    }

    @Test fun phoneAndBandShareOneIconList() {
        assertEquals(bandUserIcons().toSet(), BandIcons.all.keys)
        assertFalse("car" in BandIcons.all.keys)
    }

    @Test fun everyIconHasBandPictures() {
        for (id in BandIcons.all.keys) for (size in listOf(24, 48)) {
            assertTrue("$id $size", File(band, "assets/band7/i_${id}_$size.png").isFile)
        }
    }
}
