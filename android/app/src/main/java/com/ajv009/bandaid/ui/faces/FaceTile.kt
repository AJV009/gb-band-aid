package com.ajv009.bandaid.ui.faces

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Decodes the PNG in the file [load] returns, off the main thread; null until ready or when there is none. */
@Composable
fun rememberPreview(key: Any?, load: suspend () -> File?): State<ImageBitmap?> = produceState<ImageBitmap?>(null, key) {
    value = load()?.let { f -> withContext(Dispatchers.IO) { BitmapFactory.decodeFile(f.path)?.asImageBitmap() } }
}

/** Looks up a bundled drawable by name (0 when missing). */
@Composable
fun drawableId(name: String): Int {
    val ctx = LocalContext.current
    return ctx.resources.getIdentifier(name, "drawable", ctx.packageName)
}

/**
 * A portrait face preview (152x288) with a [title] and [subtitle] underneath. [highlighted] outlines it in the accent colour;
 * [placeholder] fills the box while there is neither [bitmap] nor [drawable].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FaceTile(
    title: String, subtitle: String, placeholder: String, bitmap: ImageBitmap?, drawable: Int,
    highlighted: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    val outline = if (highlighted) BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
        else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    Column(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(152f / 288f).clip(shape).border(outline, shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            when {
                bitmap != null -> Image(bitmap, title, Modifier.fillMaxWidth(), contentScale = ContentScale.Fit)
                drawable != 0 -> Image(painterResource(drawable), title, Modifier.fillMaxWidth(), contentScale = ContentScale.Fit)
                else -> Text(placeholder, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(title, Modifier.padding(top = 6.dp, start = 4.dp), style = MaterialTheme.typography.labelLarge,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        Text(subtitle, Modifier.padding(start = 4.dp, bottom = 4.dp), style = MaterialTheme.typography.bodySmall,
            maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
