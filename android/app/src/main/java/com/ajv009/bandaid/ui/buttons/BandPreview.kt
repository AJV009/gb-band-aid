package com.ajv009.bandaid.ui.buttons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.ajv009.bandaid.trigger.Outcome
import com.ajv009.bandaid.tree.Action
import com.ajv009.bandaid.tree.Folder
import com.ajv009.bandaid.tree.Layout

private const val W = 194f
private const val H = 368f
private val BAND_BG = Color.Black
private val GREY = Color(0xFF959595)
private val OK = Color(0xFF21C96D)
private val BAD = Color(0xFFFE394E)

/**
 * Draws [folder] the way the band does, on its 194 x 368 screen (numbers from the band UI spec): title at the
 * top, then rows (x 4, w 186, h 64, gap 8, from y 48) or two columns of 92 x 88 tiles on a 96 px pitch.
 * [scale] shrinks the whole picture to fit the phone page.
 */
@Composable
fun BandPreview(folder: Folder, scale: Float = 0.7f, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val painters = BandIcons.all.mapValues { rememberVectorPainter(it.value) }
    val chevron = rememberVectorPainter(Icons.AutoMirrored.Filled.KeyboardArrowRight)
    val folderIcon = rememberVectorPainter(Icons.Filled.Folder)
    val density = LocalDensity.current
    val unit = { px: Float -> with(density) { px.toSp() } }
    Canvas(modifier.size((W * scale).dp, (H * scale).dp).clip(RoundedCornerShape((24 * scale).dp))) {
        // Draw in band units: the whole 194 x 368 screen is scaled to the canvas width
        val k = size.width / W
        scale(k, k, pivot = Offset.Zero) {
            drawRect(BAND_BG, size = Size(W, H))
            label(measurer, folder.label, Offset(0f, 14f), W, unit(18f), GREY, center = true)
            clipRect(0f, 0f, W, H) {
                if (folder.layout == Layout.TILES) tiles(folder, measurer, unit, painters, chevron, folderIcon)
                else rows(folder, measurer, unit, painters, chevron, folderIcon)
            }
        }
    }
}

private fun DrawScope.rows(
    f: Folder, m: TextMeasurer, unit: (Float) -> androidx.compose.ui.unit.TextUnit, icons: Map<String, Painter>,
    chevron: Painter, folderIcon: Painter,
) {
    f.children.forEachIndexed { i, n ->
        val y = 48f + i * 72f
        val color = (n as? Action)?.color
        drawRoundRect(BandIcons.color(color), Offset(4f, y), Size(186f, 64f), CornerRadius(16f))
        val icon = if (n is Action) icons[n.icon] else folderIcon
        val textX = if (icon != null) 44f else 14f
        icon?.let { glyph(it, Offset(10f, y + 20f), 24f) }
        label(m, n.label, Offset(textX, y + 15f), (if (n is Folder) 140f else 170f) - (textX - 14f), unit(28f), Color.White)
        if (n is Folder) glyph(chevron, Offset(162f, y + 20f), 24f)
    }
}

private fun DrawScope.tiles(
    f: Folder, m: TextMeasurer, unit: (Float) -> androidx.compose.ui.unit.TextUnit, icons: Map<String, Painter>,
    chevron: Painter, folderIcon: Painter,
) {
    f.children.forEachIndexed { i, n ->
        val x = if (i % 2 == 0) 3f else 99f
        val y = 48f + (i / 2) * 96f
        drawRoundRect(BandIcons.color((n as? Action)?.color), Offset(x, y), Size(92f, 88f), CornerRadius(16f))
        (if (n is Action) icons[n.icon] else folderIcon)?.let { glyph(it, Offset(x + 30f, y + 6f), 32f) }
        if (n is Folder) glyph(chevron, Offset(x + 66f, y + 2f), 24f)
        label(m, n.label, Offset(x + 4f, y + 48f), 84f, unit(18f), Color.White, center = true, lines = 2)
    }
}

private fun DrawScope.glyph(p: Painter, at: Offset, size: Float) {
    translate(at.x, at.y) { with(p) { draw(Size(size, size), colorFilter = ColorFilter.tint(Color.White)) } }
}

private fun DrawScope.label(
    m: TextMeasurer, text: String, at: Offset, width: Float, fontSize: androidx.compose.ui.unit.TextUnit,
    color: Color, center: Boolean = false, lines: Int = 1,
) {
    val result = m.measure(
        text, TextStyle(color = color, fontSize = fontSize, textAlign = if (center) TextAlign.Center else TextAlign.Start),
        overflow = TextOverflow.Ellipsis, maxLines = lines, constraints = Constraints(minWidth = if (center) width.toInt() else 0, maxWidth = width.toInt().coerceAtLeast(1)),
    )
    drawText(result, topLeft = at)
}

/** What the band's result page would show for [outcome]: the mark, the title and the reply text, on black. */
@Composable
fun ResultPreview(outcome: Outcome, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(BAND_BG).height(180.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(16.dp))
        androidx.compose.material3.Icon(
            if (outcome.ok) Icons.Filled.Check else Icons.Filled.Close, if (outcome.ok) "Done" else "Failed",
            tint = if (outcome.ok) OK else BAD, modifier = Modifier.size(64.dp),
        )
        if (outcome.title.isNotBlank()) Text(outcome.title, color = GREY, style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
        Text(
            outcome.text.ifBlank { if (outcome.ok) "Done" else "Failed" }, color = Color.White, textAlign = TextAlign.Center,
            style = androidx.compose.material3.MaterialTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}
