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
import androidx.compose.ui.res.painterResource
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
import com.ajv009.bandaid.tree.Does
import com.ajv009.bandaid.tree.Label
import com.ajv009.bandaid.tree.Layout
import com.ajv009.bandaid.tree.Node
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.TextUnit

private const val W = 194f
private const val H = 368f
private val BAND_BG = Color.Black
private val GREY = Color(0xFF959595)
private val OK = Color(0xFF21C96D)
private val BAD = Color(0xFFFE394E)
private val RED = Color(0xFFFE394E)
private val DIM = Color(0xFF6A6A6A)

/**
 * Draws [folder] the way the band does, on its 194 x 368 screen (numbers from band/lib/layout.js and ui.js):
 * title at the top, then rows (x 4, w 186, h 64, gap 8, from y 48) or two columns of 92 x 92 tiles on a 96 px
 * pitch. Tile labels wrap to 2 lines at 18 px, rows show 1 line at 28 px, labels are dim, risky items have a
 * red outline. Nothing is drawn outside the item it belongs to.
 * [scale] shrinks the whole picture to fit the phone page.
 */
@Composable
fun BandPreview(folder: Folder, scale: Float = 0.7f, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val painters = BandIcons.res.mapValues { painterResource(it.value) }
    val chevron = rememberVectorPainter(Icons.AutoMirrored.Filled.KeyboardArrowRight)
    val folderIcon = rememberVectorPainter(Icons.Filled.Folder)
    val density = LocalDensity.current
    val unit = { px: Float -> with(density) { px.toSp() } }
    Canvas(modifier.size((W * scale).dp, (H * scale).dp).clip(RoundedCornerShape((24 * scale).dp))) {
        // Draw in band units: the whole 194 x 368 screen is scaled to the canvas width
        val k = size.width / W
        scale(k, k, pivot = Offset.Zero) {
            drawRect(BAND_BG, size = Size(W, H))
            val kit = Kit(measurer, unit, painters, chevron, folderIcon)
            label(kit, folder.label, Offset(0f, 14f), W, 24f, 18f, GREY, center = true, lines = 1)
            clipRect(0f, 0f, W, H) { if (folder.layout == Layout.TILES) tiles(folder, kit) else rows(folder, kit) }
        }
    }
}

/** What the item drawers share: the text measurer, the px-to-sp converter and the painters. */
private class Kit(
    val m: TextMeasurer, val unit: (Float) -> TextUnit, val icons: Map<String, Painter>,
    val chevron: Painter, val folderIcon: Painter,
)

private fun risky(n: Node) = ((n as? Action)?.does as? Does.ServerAction)?.risky == true

/** Outline of a risky item: red, white when the background is itself close to red (band: layout.outlineColor). */
internal fun outline(bg: Color): Color {
    val d = Math.abs(bg.red - RED.red) + Math.abs(bg.green - RED.green) + Math.abs(bg.blue - RED.blue)
    return if (d * 255f < 120f) Color.White else RED
}

/** The item's rounded background, plus the red (or white, on red) outline of a risky one. */
private fun DrawScope.card(n: Node, at: Offset, size: Size) {
    val bg = BandIcons.color((n as? Action)?.color)
    drawRoundRect(bg, at, size, CornerRadius(16f))
    if (risky(n)) drawRoundRect(outline(bg), at + Offset(1f, 1f), Size(size.width - 2f, size.height - 2f), CornerRadius(15f), style = Stroke(2f))
}

/** Rows: icon 24 at (12, 20), one line of 28 px text in a 56 high box at x 46 (14 without icon), 28 px kept for the chevron. */
private fun DrawScope.rows(f: Folder, k: Kit) {
    f.children.forEachIndexed { i, n ->
        val y = 48f + i * 72f
        card(n, Offset(4f, y), Size(186f, 64f))
        val icon = when (n) { is Action -> k.icons[n.icon]; is Folder -> k.folderIcon; is Label -> null }
        icon?.let { glyph(it, Offset(16f, y + 20f), 24f) }
        val x = if (icon != null) 50f else 18f
        val w = if (n is Label) 158f else 186f - (x - 4f) - 28f // a label has no chevron: x+14, w 158
        label(k, n.label, Offset(x, y + 4f), w, 56f, 28f, if (n is Label) DIM else Color.White, center = false, lines = 1)
        if (n is Folder) glyph(k.chevron, Offset(162f, y + 20f), 24f)
    }
}

/** Tiles: 92 x 92 on a 96 pitch, icon 48 at (22, 4), label 18 px in an 88 x 38 box at (2, 52), up to 2 lines. */
private fun DrawScope.tiles(f: Folder, k: Kit) {
    f.children.forEachIndexed { i, n ->
        val x = if (i % 2 == 0) 3f else 99f
        val y = 48f + (i / 2) * 96f
        card(n, Offset(x, y), Size(92f, 92f))
        val icon = when (n) { is Action -> k.icons[n.icon] ?: k.icons["star"]; is Folder -> k.folderIcon; is Label -> null }
        icon?.let { glyph(it, Offset(x + 22f, y + 4f), 48f) }
        if (n is Folder) glyph(k.chevron, Offset(x + 64f, y + 4f), 24f)
        if (n is Label) label(k, n.label, Offset(x + 2f, y + 2f), 88f, 88f, 18f, DIM, center = true, lines = 2)
        else label(k, n.label, Offset(x + 2f, y + 52f), 88f, 38f, 18f, Color.White, center = true, lines = 2)
    }
}

private fun DrawScope.glyph(p: Painter, at: Offset, size: Float) {
    translate(at.x, at.y) { with(p) { draw(Size(size, size), colorFilter = ColorFilter.tint(Color.White)) } }
}

/**
 * Text wrapped at [width], at most [lines] lines (ellipsis only on the last, line height 1.06 x [size], so 2 lines of 18 px are 38 px), centred vertically in a box
 * [height] high at [at], at [size] band px.
 */
private fun DrawScope.label(
    k: Kit, text: String, at: Offset, width: Float, height: Float, size: Float, color: Color, center: Boolean, lines: Int,
) {
    val result = k.m.measure(
        text, TextStyle(color = color, fontSize = k.unit(size), lineHeight = k.unit(kotlin.math.round(size * 1.06f)), textAlign = if (center) TextAlign.Center else TextAlign.Start),
        overflow = TextOverflow.Ellipsis, maxLines = lines,
        constraints = Constraints(minWidth = if (center) width.toInt() else 0, maxWidth = width.toInt().coerceAtLeast(1)),
    )
    drawText(result, topLeft = at + Offset(0f, (height - result.size.height).coerceAtLeast(0f) / 2f))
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
