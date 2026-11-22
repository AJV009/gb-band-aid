package com.ajv009.bandaid.ui.buttons

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Garage
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Toys
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The small built-in icon set and button colours. The names are what the tree stores and the band app draws:
 * exactly the band's USER_ICONS (band/lib/icons.js), which ships a 24 and 48 px picture for each (BandIconsTest).
 */
object BandIcons {
    /** Icon name to the picture shown on the phone. Generic shapes only. */
    val all: Map<String, ImageVector> = linkedMapOf(
        "lock" to Icons.Filled.Lock, "unlock" to Icons.Filled.LockOpen, "light" to Icons.Filled.Lightbulb,
        "power" to Icons.Filled.PowerSettingsNew, "bell" to Icons.Filled.Notifications, "home" to Icons.Filled.Home,
        "play" to Icons.Filled.PlayArrow, "star" to Icons.Filled.Star, "bolt" to Icons.Filled.Bolt,
        "fan" to Icons.Filled.Toys, "garage" to Icons.Filled.Garage,
    )

    /** Button colours as stored (hex text); null is the band's default tile colour. */
    val colors: List<String?> = listOf(null, "#0061FE", "#21C96D", "#7A4DFF", "#F9BF39", "#FE394E")

    /** The band's default tile colour. */
    const val DEFAULT_COLOR = "#1F1F20"

    /** [hex] ("#RRGGBB") as a colour; the default tile colour when null or unreadable. */
    fun color(hex: String?): Color = runCatching { Color(android.graphics.Color.parseColor(hex ?: DEFAULT_COLOR)) }
        .getOrDefault(Color(0xFF1F1F20))
}
