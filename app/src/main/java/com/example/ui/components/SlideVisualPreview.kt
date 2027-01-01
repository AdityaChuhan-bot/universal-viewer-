package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.example.engine.PptxSlide
import com.example.engine.PptxPresentation

/** Approximate layout using explicit OOXML slide coordinates, not an Office rendering engine. */
@Composable
fun SlideVisualPreview(slide: PptxSlide, deck: PptxPresentation, modifier: Modifier = Modifier) {
    val slideW = deck.slideWidthEmu.coerceAtLeast(1L).toDouble()
    val slideH = deck.slideHeightEmu.coerceAtLeast(1L).toDouble()
    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(deck.aspectRatio).clipToBounds().background(Color.White)) {
        val canvasW = maxWidth
        val canvasH = maxHeight
        for (element in slide.layoutElements) {
            val b = element.bounds
            if (b.x.toDouble() + b.width <= 0 || b.y.toDouble() + b.height <= 0 || b.x >= slideW || b.y >= slideH) continue
            val x = canvasW * (b.x / slideW).toFloat().coerceIn(-2f, 2f)
            val y = canvasH * (b.y / slideH).toFloat().coerceIn(-2f, 2f)
            val w = canvasW * (b.width / slideW).toFloat().coerceIn(0.002f, 2f)
            val h = canvasH * (b.height / slideH).toFloat().coerceIn(0.002f, 2f)
            val fill = element.fillHex?.let { parseSlideColor(it) } ?: Color.Transparent
            val textColor = element.textColorHex?.let { parseSlideColor(it) }
                ?: if (fill.alpha > 0f && fill.luminance() < 0.35f) Color.White else Color.Black
            val size = (canvasW.value.toDouble() * element.fontSizePt * 12_700.0 / slideW).toFloat().coerceIn(5f, 48f)
            Box(Modifier.offset(x, y).size(w, h).clipToBounds().background(fill)) {
                val image = element.image
                if (image != null) EmbeddedImagePreview(image, "Slide image", Modifier.fillMaxSize(), ContentScale.FillBounds, maxDimension = 800)
                if (element.text.isNotEmpty()) Text(
                    element.text, Modifier.fillMaxSize(), color = textColor,
                    fontSize = size.sp, lineHeight = (size * 1.12f).sp,
                    fontWeight = if (element.bold) FontWeight.Bold else FontWeight.Normal,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}

private fun parseSlideColor(hex: String): Color? = runCatching { Color(android.graphics.Color.parseColor("#$hex")) }.getOrNull()
