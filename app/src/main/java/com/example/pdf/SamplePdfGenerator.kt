package com.example.pdf

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Generates real, standards-compliant multi-page PDF documents on local app storage using
 * Android's PdfDocument API so that android.graphics.pdf.PdfRenderer can render genuine
 * 50+ page PDFs right out of the box (in addition to any real device PDF opened via SAF).
 */
object SamplePdfGenerator {

    private const val PAGE_WIDTH_PT = 612  // US Letter 8.5" at 72 dpi
    private const val PAGE_HEIGHT_PT = 792 // US Letter 11" at 72 dpi
    const val DEFAULT_SPEC_PAGE_COUNT = 54

    suspend fun ensureArchitectureSpecPdf(context: Context): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "workspace").apply { mkdirs() }
        val file = File(dir, "Architecture_Spec_v3.pdf")
        if (file.exists() && file.length() > 16_000L) {
            return@withContext file
        }
        generateMultiPageSpecPdf(file, DEFAULT_SPEC_PAGE_COUNT)
        file
    }

    private fun generateMultiPageSpecPdf(outputFile: File, pageCount: Int) {
        val pdfDocument = PdfDocument()

        val bgPaint = Paint().apply { color = Color.WHITE }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#C3C6D2")
            strokeWidth = 1.2f
            style = Paint.Style.STROKE
        }
        val tableHeaderBgPaint = Paint().apply {
            color = Color.parseColor("#F3F3F9")
            style = Paint.Style.FILL
        }
        val accentChipPaint = Paint().apply {
            color = Color.parseColor("#00376F")
            style = Paint.Style.FILL
        }
        val barFillPaint = Paint().apply {
            color = Color.parseColor("#D6E3FF")
            style = Paint.Style.FILL
        }
        val monoMutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#434750")
            textSize = 11f
            typeface = Typeface.MONOSPACE
        }
        val monoDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1A1C20")
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
        }
        val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1A1C20")
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subHeadingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00376F")
            textSize = 14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1A1C20")
            textSize = 13f
            typeface = Typeface.SANS_SERIF
        }
        val tableHeaderTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1A1C20")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val chapterTitles = listOf(
            "Executive Architecture",
            "Fidelity Classification",
            "Progressive Rendering",
            "Memory & Tile Eviction",
            "SAF Permission Isolation",
            "Hardware Blur & Haze Pipeline",
            "Continuous Scroll Mechanics",
            "Bitmap Pool & GC Prevention",
            "DPI Scaling & Zoom Tiers",
        )

        try {
            for (pageNum in 1..pageCount) {
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH_PT, PAGE_HEIGHT_PT, pageNum).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas

                // Clean white page background
                canvas.drawRect(0f, 0f, PAGE_WIDTH_PT.toFloat(), PAGE_HEIGHT_PT.toFloat(), bgPaint)

                val margin = 48f
                val contentWidth = PAGE_WIDTH_PT - margin * 2

                // Top header bar
                canvas.drawText("UNIVERSAL VIEWER · SPEC v3.0", margin, 64f, monoMutedPaint)
                val pageTag = "PAGE $pageNum"
                val tagWidth = monoMutedPaint.measureText(pageTag)
                canvas.drawText(pageTag, PAGE_WIDTH_PT - margin - tagWidth, 64f, monoMutedPaint)
                canvas.drawLine(margin, 76f, PAGE_WIDTH_PT - margin, 76f, dividerPaint)

                // Title
                val sectionTitle = if (pageNum <= chapterTitles.size) {
                    chapterTitles[pageNum - 1]
                } else {
                    val base = chapterTitles[(pageNum - 1) % chapterTitles.size]
                    "$base — Part ${(pageNum - 1) / chapterTitles.size + 1}"
                }
                canvas.drawText(sectionTitle, margin, 118f, headingPaint)

                // Body paragraph (wrapped cleanly)
                val paragraph = when (pageNum) {
                    3 -> "Only the active viewport page and its immediate neighbors (n-1, n+1) are rasterized at full display DPI, sustaining smooth 60 FPS scrolling on mid-range Android hardware."
                    1 -> "Universal Viewer provides zero-upload, local-first inspection of device PDFs directly through Android Storage Access Framework (SAF) file descriptors with hardware-accelerated frosted glass chrome."
                    2 -> "Every opened file is inspected locally via ContentResolver metadata and magic headers in under 100 ms, assigning a deterministic fidelity badge before allocating any native decoder buffers."
                    else -> "Page $pageNum validates progressive native PdfRenderer rasterization across 50+ page technical documents. Only the active visible page range plus immediate neighbors (n-1, n+1) remain resident in RAM; off-screen bitmaps are recycled immediately."
                }
                var y = drawWrappedText(canvas, paragraph, margin, 150f, contentWidth, 20f, bodyPaint)
                y += 18f

                // Spec metrics table (matches Stitch Page 3 layout)
                val tableTop = y
                val rowHeight = 32f
                val rows = when (pageNum) {
                    3 -> listOf(
                        Triple("Cold Start", "< 2.0 s", "Native Compose"),
                        Triple("File ID", "< 100 ms", "SAF Resolver"),
                        Triple("PDF Page", "< 180 ms", "PdfRenderer"),
                    )
                    else -> listOf(
                        Triple("Window Size", "n-1 .. n+1", "LRU Eviction"),
                        Triple("Raster Target", "Display DPI", "PdfRenderer"),
                        Triple("Memory Cleanup", "On Close", "Bitmap.recycle"),
                    )
                }
                val tableHeight = rowHeight * (rows.size + 1)
                val tableRect = RectF(margin, tableTop, PAGE_WIDTH_PT - margin, tableTop + tableHeight)

                canvas.drawRect(margin, tableTop, PAGE_WIDTH_PT - margin, tableTop + rowHeight, tableHeaderBgPaint)
                val col1X = margin + 12f
                val col2X = margin + contentWidth * 0.36f
                val col3X = margin + contentWidth * 0.68f
                canvas.drawText("Metric", col1X, tableTop + 21f, tableHeaderTextPaint)
                canvas.drawText("Target", col2X, tableTop + 21f, tableHeaderTextPaint)
                canvas.drawText("Engine", col3X, tableTop + 21f, tableHeaderTextPaint)

                rows.forEachIndexed { idx, (metric, target, engine) ->
                    val rowY = tableTop + rowHeight * (idx + 1)
                    canvas.drawLine(margin, rowY, PAGE_WIDTH_PT - margin, rowY, dividerPaint)
                    canvas.drawText(metric, col1X, rowY + 21f, monoDarkPaint)
                    canvas.drawText(target, col2X, rowY + 21f, monoDarkPaint)
                    canvas.drawText(engine, col3X, rowY + 21f, monoDarkPaint)
                }
                canvas.drawRoundRect(tableRect, 6f, 6f, dividerPaint)

                y = tableTop + tableHeight + 36f

                // Visual section block + bar visualization so every page is visually distinct when scrolling
                canvas.drawText("Section $pageNum.1 — Raster Buffer Telemetry", margin, y, subHeadingPaint)
                y += 22f
                val detail = "Active page $pageNum allocates a single ARGB_8888 surface sized to viewport width and zoom scale. Neighbor pre-fetching keeps continuous vertical scrolling stutter-free without retaining all $pageCount pages simultaneously."
                y = drawWrappedText(canvas, detail, margin, y, contentWidth, 19f, bodyPaint)
                y += 22f

                // Decorative architectural bars unique to each page number
                val barLabels = listOf(
                    "Decode Latency" to (0.28f + (pageNum % 7) * 0.06f),
                    "Cache Hit Rate" to (0.72f + (pageNum % 5) * 0.05f),
                    "Heap Efficiency" to (0.80f + (pageNum % 4) * 0.04f),
                )
                barLabels.forEach { (label, ratio) ->
                    canvas.drawText(label, margin, y, monoMutedPaint)
                    val pctText = "${(ratio * 100).toInt()}%"
                    canvas.drawText(pctText, PAGE_WIDTH_PT - margin - monoDarkPaint.measureText(pctText), y, monoDarkPaint)
                    y += 8f
                    val trackRect = RectF(margin, y, PAGE_WIDTH_PT - margin, y + 10f)
                    canvas.drawRoundRect(trackRect, 5f, 5f, barFillPaint)
                    val fillRect = RectF(margin, y, margin + contentWidth * ratio.coerceIn(0.1f, 0.96f), y + 10f)
                    canvas.drawRoundRect(fillRect, 5f, 5f, accentChipPaint)
                    y += 30f
                }

                // Footer matching Stitch Page 3
                val footerY = PAGE_HEIGHT_PT - 52f
                canvas.drawLine(margin, footerY - 22f, PAGE_WIDTH_PT - margin, footerY - 22f, dividerPaint)
                val cacheRange = "Pages ${maxOf(1, pageNum - 1)}–${minOf(pageCount, pageNum + 1)} Cached"
                canvas.drawText(cacheRange, margin, footerY, monoMutedPaint)
                val counter = "$pageNum / $pageCount"
                val counterWidth = monoDarkPaint.measureText(counter)
                canvas.drawText(counter, PAGE_WIDTH_PT - margin - counterWidth, footerY, monoDarkPaint)

                pdfDocument.finishPage(page)
            }

            FileOutputStream(outputFile).use { fos ->
                pdfDocument.writeTo(fos)
            }
        } finally {
            pdfDocument.close()
        }
    }

    private fun drawWrappedText(
        canvas: android.graphics.Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxWidth: Float,
        lineHeight: Float,
        paint: Paint,
    ): Float {
        val words = text.split(" ")
        var line = StringBuilder()
        var y = startY
        for (word in words) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(candidate) <= maxWidth) {
                line = StringBuilder(candidate)
            } else {
                canvas.drawText(line.toString(), x, y, paint)
                y += lineHeight
                line = StringBuilder(word)
            }
        }
        if (line.isNotEmpty()) {
            canvas.drawText(line.toString(), x, y, paint)
            y += lineHeight
        }
        return y
    }
}
