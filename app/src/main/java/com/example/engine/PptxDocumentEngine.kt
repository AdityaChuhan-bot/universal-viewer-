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

data class SlideBounds(val x: Long, val y: Long, val width: Long, val height: Long)

data class SlideLayoutElement(
    val bounds: SlideBounds,
    val text: String = "",
    val image: ByteArray? = null,
    val fontSizePt: Float = 18f,
    val bold: Boolean = false,
    val textColorHex: String? = null,
    val fillHex: String? = null,
    val placeholderKey: String? = null,
    val placeholderType: String? = null,
)

data class PptxSlide(
    val number: Int,
    val title: String?,
    val paragraphs: List<SlideParagraph>,
    val tables: List<List<List<String>>>,
    val imageBytesList: List<ByteArray>,
    val speakerNotes: String?,
    val layoutElements: List<SlideLayoutElement> = emptyList(),
)

data class PptxPresentation(
    val slides: List<PptxSlide>,
    val aspectRatio: Float = 16f / 9f,
    val truncated: Boolean = false,
    val slideWidthEmu: Long = 12_192_000L,
    val slideHeightEmu: Long = 6_858_000L,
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
                    path.startsWith("ppt/slideLayouts/") ||
                    path.startsWith("ppt/slideMasters/") ||
                    path.startsWith("ppt/media/")
            },
        )

        val presXml = entries["ppt/presentation.xml"]
        val presRels = SafeArchiveSupport.parseRelationships(entries["ppt/_rels/presentation.xml.rels"])

        var aspectRatio = 16f / 9f
        var slideWidthEmu = 12_192_000L
        var slideHeightEmu = 6_858_000L
        val orderedSlidePaths = mutableListOf<String>()

        if (presXml != null) {
            val parser = SafeArchiveSupport.newSecureXmlPullParser(presXml)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (parser.name) {
                        "sldSz" -> {
                            val cx = attrVal(parser, "cx")?.toLongOrNull()
                            val cy = attrVal(parser, "cy")?.toLongOrNull()
                            if (cx != null && cy != null && cx > 0L && cy > 0L) {
                                slideWidthEmu = cx
                                slideHeightEmu = cy
                                aspectRatio = (cx.toFloat() / cy).coerceIn(0.4f, 2.4f)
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
        val layoutCache = mutableMapOf<String, Map<String, SlideBounds>>()
        val slides = orderedSlidePaths.take(MAX_SLIDES).mapIndexed { index, slidePath ->
            val slideXml = entries[slidePath] ?: ByteArray(0)
            val fileName = slidePath.substringAfterLast('/')
            val relsPath = "ppt/slides/_rels/$fileName.rels"
            val slideRels = SafeArchiveSupport.parseRelationships(entries[relsPath])
            val layoutPath = slideRels.values.firstOrNull { it.contains("slideLayout", ignoreCase = true) }
                ?.let { SafeArchiveSupport.resolveRelativeTarget("ppt/slides", it) }
            val inheritedBounds = layoutPath?.let { path -> layoutCache.getOrPut(path) { readLayoutBounds(path, entries) } }.orEmpty()
            parseSlide(
                slideNumber = index + 1,
                slideXml = slideXml,
                slideRels = slideRels,
                entries = entries,
                inheritedBounds = inheritedBounds,
            )
        }

        return PptxPresentation(
            slides = slides,
            aspectRatio = aspectRatio,
            truncated = truncated,
            slideWidthEmu = slideWidthEmu,
            slideHeightEmu = slideHeightEmu,
        )
    }

    private fun parseSlide(
        slideNumber: Int,
        slideXml: ByteArray,
        slideRels: Map<String, String>,
        entries: Map<String, ByteArray>,
        inheritedBounds: Map<String, SlideBounds>,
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
            layoutElements = parseVisualElements(slideXml, slideRels, entries, inheritedBounds),
        )
    }

    private fun readLayoutBounds(layoutPath: String, entries: Map<String, ByteArray>): Map<String, SlideBounds> {
        val xml = entries[layoutPath] ?: return emptyMap()
        val fileName = layoutPath.substringAfterLast('/')
        val layoutRels = SafeArchiveSupport.parseRelationships(entries["ppt/slideLayouts/_rels/$fileName.rels"])
        val masterPath = layoutRels.values.firstOrNull { it.contains("slideMaster", ignoreCase = true) }
            ?.let { SafeArchiveSupport.resolveRelativeTarget("ppt/slideLayouts", it) }
        val master = masterPath?.let { entries[it] }?.let { masterXml ->
            placeholderBounds(parseVisualElements(masterXml, emptyMap(), entries, emptyMap(), includePlaceholders = true))
        }.orEmpty()
        val layout = placeholderBounds(parseVisualElements(xml, emptyMap(), entries, master, includePlaceholders = true))
        return master + layout
    }

    private fun placeholderBounds(elements: List<SlideLayoutElement>): Map<String, SlideBounds> {
        val result = mutableMapOf<String, SlideBounds>()
        for (element in elements) {
            element.placeholderKey?.let { result[it] = element.bounds }
            element.placeholderType?.let { result.putIfAbsent(it, element.bounds) }
        }
        return result
    }

    private fun placeholderType(raw: String?): String = when (raw?.lowercase(Locale.US)) {
        "title", "ctrtitle" -> "type:title"
        "body", "obj", null -> "type:content"
        else -> "type:${raw.orEmpty().lowercase(Locale.US)}"
    }

    /** Best-effort visual layout of explicitly positioned top-level text boxes and images.
     * Inherited placeholder positions are best effort. Grouped/rotated objects, charts and custom vectors remain
     * in the structured fallback. This does not pretend to be a full PowerPoint renderer.
     */
    private fun parseVisualElements(
        xml: ByteArray,
        relationships: Map<String, String>,
        entries: Map<String, ByteArray>,
        inheritedBounds: Map<String, SlideBounds>,
        includePlaceholders: Boolean = false,
    ): List<SlideLayoutElement> {
        val result = mutableListOf<SlideLayoutElement>()
        val parser = SafeArchiveSupport.newSecureXmlPullParser(xml)
        var treeDepth = -1
        var event = parser.eventType
        var imageCount = 0
        while (event != XmlPullParser.END_DOCUMENT && result.size < 80) {
            if (event == XmlPullParser.START_TAG) {
                if (parser.name == "spTree") treeDepth = parser.depth
                else if (treeDepth >= 0 && parser.depth == treeDepth + 1 && parser.name in setOf("sp", "pic")) {
                    val element = parseVisualElement(parser, relationships, entries, imageCount < MAX_IMAGES_PER_SLIDE, inheritedBounds, includePlaceholders)
                    if (element != null) {
                        result.add(element)
                        if (element.image != null) imageCount++
                    }
                }
            } else if (event == XmlPullParser.END_TAG && parser.name == "spTree") treeDepth = -1
            event = parser.next()
        }
        return result
    }

    private fun parseVisualElement(
        parser: XmlPullParser,
        relationships: Map<String, String>,
        entries: Map<String, ByteArray>,
        allowImage: Boolean,
        inheritedBounds: Map<String, SlideBounds>,
        includePlaceholders: Boolean,
    ): SlideLayoutElement? {
        val outerDepth = parser.depth
        val isPicture = parser.name == "pic"
        var transformDepth = -1
        var shapePropsDepth = -1
        var runPropsDepth = -1
        var x: Long? = null
        var y: Long? = null
        var width: Long? = null
        var height: Long? = null
        var fontPt: Float? = null
        var bold = false
        var title = false
        var phKey: String? = null
        var phType: String? = null
        var rotation = 0L
        var fill: String? = null
        var textColor: String? = null
        var image: ByteArray? = null
        val text = StringBuilder()
        while (true) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "spPr" -> shapePropsDepth = parser.depth
                    "xfrm" -> if (shapePropsDepth >= 0 && parser.depth == shapePropsDepth + 1) {
                        transformDepth = parser.depth
                        rotation = attrVal(parser, "rot")?.toLongOrNull() ?: 0L
                    }
                    "off" -> if (transformDepth >= 0 && parser.depth == transformDepth + 1) {
                        x = attrVal(parser, "x")?.toLongOrNull()
                        y = attrVal(parser, "y")?.toLongOrNull()
                    }
                    "ext" -> if (transformDepth >= 0 && parser.depth == transformDepth + 1) {
                        width = attrVal(parser, "cx")?.toLongOrNull()
                        height = attrVal(parser, "cy")?.toLongOrNull()
                    }
                    "ph" -> {
                        val type = attrVal(parser, "type")
                        title = type?.lowercase(Locale.US) in setOf("title", "ctrtitle")
                        phType = placeholderType(type)
                        phKey = attrVal(parser, "idx")?.let { "idx:$it" } ?: phType
                    }
                    "rPr", "defRPr" -> {
                        runPropsDepth = parser.depth
                        if (fontPt == null) fontPt = attrVal(parser, "sz")?.toFloatOrNull()?.div(100f)?.coerceIn(5f, 120f)
                        val b = attrVal(parser, "b")
                        if (b == "1" || b.equals("true", true)) bold = true
                    }
                    "srgbClr" -> {
                        val color = attrVal(parser, "val")?.takeIf { it.matches(Regex("[0-9a-fA-F]{6}")) }
                        if (runPropsDepth >= 0) { if (textColor == null) textColor = color }
                        else if (shapePropsDepth >= 0 && fill == null) fill = color
                    }
                    "t" -> if (!isPicture && text.length < 16_000) text.append(readElementText(parser).take(16_000 - text.length))
                    "br" -> if (text.length < 16_000) text.append('\n')
                    "blip" -> if (isPicture && allowImage) {
                        val id = attrVal(parser, "embed")
                        val path = id?.let { relationships[it] }?.let { SafeArchiveSupport.resolveRelativeTarget("ppt/slides", it) }
                        image = path?.let { entries[it] }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.depth == outerDepth) break
                    if (parser.depth == transformDepth) transformDepth = -1
                    if (parser.depth == shapePropsDepth) shapePropsDepth = -1
                    if (parser.depth == runPropsDepth) runPropsDepth = -1
                    if (parser.name == "p" && text.length < 16_000) text.append('\n')
                }
                XmlPullParser.END_DOCUMENT -> break
            }
        }
        val inherited = phKey?.let { inheritedBounds[it] } ?: phType?.let { inheritedBounds[it] }
        val bx = x ?: inherited?.x ?: return null
        val by = y ?: inherited?.y ?: return null
        val bw = width?.takeIf { it > 0 } ?: inherited?.width ?: return null
        val bh = height?.takeIf { it > 0 } ?: inherited?.height ?: return null
        if (rotation != 0L) return null
        val plain = text.toString().trim()
        if (plain.isEmpty() && image == null && fill == null && !(includePlaceholders && phKey != null)) return null
        return SlideLayoutElement(SlideBounds(bx, by, bw, bh), plain, image, fontPt ?: if (title) 30f else 18f, bold || title, textColor, fill, phKey, phType)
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
