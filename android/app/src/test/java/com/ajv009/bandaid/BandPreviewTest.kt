package com.ajv009.bandaid

import androidx.compose.ui.graphics.Color
import com.ajv009.bandaid.ui.buttons.outline
import org.junit.Assert.assertEquals
import org.junit.Test

/** The risky outline must stay visible: white on a red tile, red elsewhere (mirrors band layout.outlineColor). */
class BandPreviewTest {
    @Test fun outlineWhiteOnRedRedElsewhere() {
        assertEquals(Color.White, outline(Color(0xFFFE394E)))
        assertEquals(Color.White, outline(Color(0xFFE53935)))
        assertEquals(Color(0xFFFE394E), outline(Color(0xFF1F1F20)))
        assertEquals(Color(0xFFFE394E), outline(Color(0xFF0061FE)))
    }
}
