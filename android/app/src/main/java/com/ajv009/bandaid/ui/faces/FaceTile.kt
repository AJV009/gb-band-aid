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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ajv009.bandaid.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Decodes the PNG in the file [load] returns, off the main thread; null until ready or when there is none. */
@Composable
fun rememberPreview(key: Any?, load: suspend () -> File?): State<ImageBitmap?> = produceState<ImageBitmap?>(null, key) {
    value = load()?.let { f -> withContext(Dispatchers.IO) { BitmapFactory.decodeFile(f.path)?.asImageBitmap() } }
}

/** Bundled preview of a built-in face (0 for other ids); referenced directly so release builds keep the images. */
fun builtinDrawable(id: Int): Int = when (id) {
    0x2CF1 -> R.drawable.face_2cf1; 0x2CF2 -> R.drawable.face_2cf2; 0x2CF3 -> R.drawable.face_2cf3
    0x2CF4 -> R.drawable.face_2cf4; 0x2CF5 -> R.drawable.face_2cf5; 0x2CF6 -> R.drawable.face_2cf6
    0x2CF7 -> R.drawable.face_2cf7; 0x2CF8 -> R.drawable.face_2cf8
    else -> 0
}

/** Smallest column width of a face grid; the grid fits as many columns as the screen allows. */
val FACE_COLUMN = 76.dp

/**
 * A portrait face preview (band screen 194x368, tile as wide as its grid column) with a [title] and [subtitle] underneath. [highlighted] outlines it in the accent colour;
 * [placeholder] fills the box while there is neither [bitmap] nor [drawable].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FaceTile(
    title: String, subtitle: String, placeholder: String, bitmap: ImageBitmap?, drawable: Int,
    highlighted: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(10.dp)
    val outline = if (highlighted) BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    Column(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(194f / 368f).clip(shape).border(outline, shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            when {
                bitmap != null -> Image(bitmap, title, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                drawable != 0 -> Image(painterResource(drawable), title, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                else -> Text(placeholder, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(title, Modifier.padding(top = 4.dp, start = 2.dp), style = MaterialTheme.typography.labelMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        Text(subtitle, Modifier.padding(start = 2.dp, bottom = 2.dp), style = MaterialTheme.typography.labelSmall,
            maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
