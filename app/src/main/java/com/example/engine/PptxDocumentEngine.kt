package com.example.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.io.InputStream
import java.util.Locale

data class SlideParagraph(
    val text: String,
    val isBold: Boolean = false,
    val level: Int = 0,
    val isTitle: Boolean = false,
)

data class PptxSlide(
    val number: Int,
    val title: String?,
    val paragraphs: List<SlideParagraph>,
    val tables: List<List<List<String>>>,
    val imageBytesList: List<ByteArray>,
    val speakerNotes: String?,
)

data class PptxPresentation(
    val slides: List<PptxSlide>,
    val aspectRatio: Float = 16f / 9f,
    val truncated: Boolean = false,
)

/**
 * Lightweight, local-first OOXML (.pptx) slide presentation parser.
 * Parses slide order from ppt/presentation.xml, slide text frames, bullet hierarchies,
 * tables, embedded slide images, and speaker notes safely within low-RAM bounds.
 */
object PptxDocumentEngine {

    private const val MAX_SLIDES = 200
    private const val MAX_IMAGES_PER_SLIDE = 6

    suspend fun load(
        context: Context,
        uriString: String?,
        localFilePath: String?,
    ): PptxPresentation = withContext(Dispatchers.IO) {
        SafeArchiveSupport.openReadOnlyStream(context, uriString, localFilePath).use { stream ->
            parseStream(stream)
        }
    }

    fun parseStream(inputStream: InputStream): PptxPresentation {
        val entries = SafeArchiveSupport.readZipEntries(
            inputStream = inputStream,
            entryFilter = { path ->
                path == "ppt/presentation.xml" ||
                    path == "ppt/_rels/presentation.xml.rels" ||
                    path.startsWith("ppt/slides/") ||
                    path.startsWith("ppt/notesSlides/") ||
                    path.startsWith("ppt/media/")
            },
        )

        val presXml = entries["ppt/presentation.xml"]
        val presRels = SafeArchiveSupport.parseRelationships(entries["ppt/_rels/presentation.xml.rels"])

        var aspectRatio = 16f / 9f
        val orderedSlidePaths = mutableListOf<String>()

        if (presXml != null) {
            val parser = SafeArchiveSupport.newSecureXmlPullParser(presXml)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (parser.name) {
                        "sldSz" -> {
                            val cx = attrVal(parser, "cx")?.toFloatOrNull()
                            val cy = attrVal(parser, "cy")?.toFloatOrNull()
                            if (cx != null && cy != null && cy > 0f) {
                                aspectRatio = (cx / cy).coerceIn(0.4f, 2.4f)
                            }
                        }
                        "sldId" -> {
                            // p:sldId also has a numeric, unqualified id. Resolve the relationship id,
                            // not that numeric id, for correct ordering of edited/rearranged slides.
                            val target = (0 until parser.attributeCount)
                                .filter { parser.getAttributeName(it) == "id" }
                                .firstNotNullOfOrNull { presRels[parser.getAttributeValue(it)] }
                            val resolved = target?.let { SafeArchiveSupport.resolveRelativeTarget("ppt", it) }
                            if (resolved != null && entries.containsKey(resolved)) {
                                orderedSlidePaths.add(resolved)
                            }
                        }
                    }
                }
                event = parser.next()
            }
        }

        // Fallback to numeric sorting of ppt/slides/slide*.xml if sldIdLst wasn't resolved
        if (orderedSlidePaths.isEmpty()) {
            val regex = Regex("^ppt/slides/slide(\\d+)\\.xml$", RegexOption.IGNORE_CASE)
            orderedSlidePaths.addAll(
                entries.keys
                    .mapNotNull { path ->
                        val match = regex.matchEntire(path) ?: return@mapNotNull null
                        val num = match.groupValues[1].toIntOrNull() ?: Int.MAX_VALUE
                        num to path
                    }
                    .sortedBy { it.first }
                    .map { it.second },
            )
        }

        if (orderedSlidePaths.isEmpty()) {
            throw IOException("Invalid PPTX file: no slides found.")
        }

        val truncated = orderedSlidePaths.size > MAX_SLIDES
        val slides = orderedSlidePaths.take(MAX_SLIDES).mapIndexed { index, slidePath ->
            val slideXml = entries[slidePath] ?: ByteArray(0)
            val fileName = slidePath.substringAfterLast('/')
            val relsPath = "ppt/slides/_rels/$fileName.rels"
            val slideRels = SafeArchiveSupport.parseRelationships(entries[relsPath])
            parseSlide(
                slideNumber = index + 1,
                slideXml = slideXml,
                slideRels = slideRels,
                entries = entries,
            )
        }

        return PptxPresentation(
            slides = slides,
            aspectRatio = aspectRatio,
            truncated = truncated,
        )
    }

    private fun parseSlide(
        slideNumber: Int,
        slideXml: ByteArray,
        slideRels: Map<String, String>,
        entries: Map<String, ByteArray>,
    ): PptxSlide {
        if (slideXml.isEmpty()) {
            return PptxSlide(slideNumber, null, emptyList(), emptyList(), emptyList(), null)
        }

        var slideTitle: String? = null
        val paragraphs = mutableListOf<SlideParagraph>()
        val tables = mutableListOf<List<List<String>>>()
        val images = mutableListOf<ByteArray>()

        val parser = SafeArchiveSupport.newSecureXmlPullParser(slideXml)
        var event = parser.eventType

        var inShape = false
        var isTitleShape = false
        var inParagraph = false
        var paraLevel = 0
        var paraBold = false
        val paraText = StringBuilder()

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "sp" -> {
                            inShape = true
                            isTitleShape = false
                        }
                        "ph" -> if (inShape) {
                            val type = attrVal(parser, "type")?.lowercase(Locale.US).orEmpty()
                            if (type == "title" || type == "ctrtitle" || type == "subtitle") {
                                isTitleShape = true
                            }
                        }
                        "tbl" -> {
                            val parsedTable = parseSlideTable(parser)
                            if (parsedTable.isNotEmpty()) {
                                tables.add(parsedTable)
                            }
                        }
                        "p" -> if (inShape) {
                            inParagraph = true
                            paraLevel = 0
                            paraBold = false
                            paraText.clear()
                        }
                        "pPr" -> if (inParagraph) {
                            paraLevel = attrVal(parser, "lvl")?.toIntOrNull()?.coerceIn(0, 4) ?: 0
                        }
                        "rPr" -> if (inParagraph) {
                            val b = attrVal(parser, "b")
                            if (b == "1" || b.equals("true", ignoreCase = true)) paraBold = true
                        }
                        "br" -> if (inParagraph) paraText.append("\n")
                        "t" -> if (inParagraph) {
                            paraText.append(readElementText(parser))
                        }
                        "blip" -> if (images.size < MAX_IMAGES_PER_SLIDE) {
                            val rId = attrVal(parser, "embed") ?: attrVal(parser, "link")
                            val target = rId?.let { slideRels[it] }
                            val resolved = target?.let { SafeArchiveSupport.resolveRelativeTarget("ppt/slides", it) }
                            val bytes = resolved?.let { entries[it] }
                            if (bytes != null && bytes.isNotEmpty()) {
                                images.add(bytes)
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "p" -> if (inParagraph) {
                            val text = paraText.toString().trim()
                            if (text.isNotEmpty()) {
                                if (isTitleShape && slideTitle == null) {
                                    slideTitle = text
                                } else {
                                    paragraphs.add(
                                        SlideParagraph(
                                            text = text,
                                            isBold = paraBold || isTitleShape,
                                            level = paraLevel,
                                            isTitle = isTitleShape,
                                        ),
                                    )
                                }
                            }
                            inParagraph = false
                        }
                        "sp" -> {
                            inShape = false
                            isTitleShape = false
                        }
                    }
                }
            }
            event = parser.next()
        }

        // Resolve optional speaker notes via slide relationship
        val notesTarget = slideRels.values.firstOrNull { it.contains("notesSlide", ignoreCase = true) }
        val notesPath = notesTarget?.let { SafeArchiveSupport.resolveRelativeTarget("ppt/slides", it) }
        val speakerNotes = notesPath?.let { entries[it] }?.let { extractPlainText(it) }?.takeIf { it.isNotBlank() }

        return PptxSlide(
            number = slideNumber,
            title = slideTitle,
            paragraphs = paragraphs,
            tables = tables,
            imageBytesList = images,
            speakerNotes = speakerNotes,
        )
    }

    private fun parseSlideTable(parser: XmlPullParser): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        var currentCell = StringBuilder()
        var inRow = false
        var inCell = false
        var depth = 1

        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> {
                    depth++
                    when (parser.name) {
                        "tr" -> {
                            inRow = true
                            currentRow = mutableListOf()
                        }
                        "tc" -> if (inRow) {
                            inCell = true
                            currentCell = StringBuilder()
                        }
                        "t" -> if (inCell) {
                            currentCell.append(readElementText(parser))
                            depth--
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "tc" -> if (inCell) {
                            currentRow.add(currentCell.toString().trim())
                            inCell = false
                        }
                        "tr" -> if (inRow) {
                            if (currentRow.any { it.isNotEmpty() } && rows.size < 50) {
                                rows.add(currentRow)
                            }
                            inRow = false
                        }
                    }
                    depth--
                }
                XmlPullParser.END_DOCUMENT -> break
            }
        }
        return rows
    }

    private fun extractPlainText(xmlBytes: ByteArray): String {
        val lines = mutableListOf<String>()
        val current = StringBuilder()
        try {
            val parser = SafeArchiveSupport.newSecureXmlPullParser(xmlBytes)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        if (parser.name == "p") current.clear()
                        else if (parser.name == "t") current.append(readElementText(parser))
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "p") {
                            val trimmed = current.toString().trim()
                            if (trimmed.isNotEmpty() && !trimmed.all { it.isDigit() }) {
                                lines.add(trimmed)
                            }
                        }
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
            return ""
        }
        return lines.joinToString("\n")
    }

    private fun attrVal(parser: XmlPullParser, localName: String): String? {
        for (i in 0 until parser.attributeCount) {
            if (parser.getAttributeName(i) == localName) {
                return parser.getAttributeValue(i)
            }
        }
        return null
    }

    private fun readElementText(parser: XmlPullParser): String {
        val sb = StringBuilder()
        while (true) {
            when (parser.next()) {
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> sb.append(parser.text)
                XmlPullParser.END_TAG, XmlPullParser.END_DOCUMENT -> break
            }
        }
        return sb.toString()
    }
}
