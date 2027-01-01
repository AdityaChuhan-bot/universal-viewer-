package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.engine.SafeArchiveSupport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class EmbeddedImageState(val loading: Boolean, val bitmap: Bitmap?)

/** Decode OOXML images off the main thread and only while composed. */
@Composable
fun EmbeddedImagePreview(
    bytes: ByteArray,
    description: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    maxDimension: Int = 1200,
) {
    val state by produceState(EmbeddedImageState(true, null), bytes, maxDimension) {
        value = EmbeddedImageState(true, null)
        val bitmap = withContext(Dispatchers.IO) { SafeArchiveSupport.decodeDownsampledBitmap(bytes, maxDimension) }
        value = EmbeddedImageState(false, bitmap)
    }
    val bitmap = state.bitmap
    if (bitmap != null) {
        Image(bitmap.asImageBitmap(), description, modifier, contentScale = contentScale)
    } else {
        Box(modifier, contentAlignment = Alignment.Center) {
            if (state.loading) CircularProgressIndicator(Modifier.size(20.dp))
            else Text("Image unavailable", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }
    }
}
