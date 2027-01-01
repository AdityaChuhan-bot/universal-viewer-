package com.example.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.io.InputStream
import java.util.Locale

enum class DocTextAlign {
    START,
    CENTER,
    END,
}

data class StyledTextRun(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val hexColor: String? = null,
)

sealed interface DocxBlock {
    data class Heading(
        val level: Int,
        val runs: List<StyledTextRun>,
        val align: DocTextAlign = DocTextAlign.START,
    ) : DocxBlock

    data class Paragraph(
        val runs: List<StyledTextRun>,
        val isListItem: Boolean = false,
        val listDepth: Int = 0,
        val align: DocTextAlign = DocTextAlign.START,
    ) : DocxBlock

    data class Table(
        val rows: List<List<String>>,
    ) : DocxBlock

    data class EmbeddedImage(
        val mediaPath: String,
        val bytes: ByteArray,
    ) : DocxBlock
}

data class DocxDocument(
    val blocks: List<DocxBlock>,
    val wordCount: Int,
    val tableCount: Int,
    val imageCount: Int,
    val truncated: Boolean = false,
)

/**
 * Lightweight, local-first OOXML (.docx) document parser using Android's built-in XmlPullParser.
 * Renders headings, formatted text runs, lists, tables, and embedded images with strict memory bounds.
 */
object DocxDocumentEngine {

    private const val MAX_BLOCKS = 3_000
    private const val MAX_IMAGES = 24

    suspend fun load(
        context: Context,
        uriString: String?,
        localFilePath: String?,
    ): DocxDocument = withContext(Dispatchers.IO) {
        SafeArchiveSupport.openReadOnlyStream(context, uriString, localFilePath).use { stream ->
            parseStream(stream)
        }
    }

    fun parseStream(inputStream: InputStream): DocxDocument {
        val entries = SafeArchiveSupport.readZipEntries(
            inputStream = inputStream,
            entryFilter = { path ->
                path == "word/document.xml" ||
                    path == "word/_rels/document.xml.rels" ||
                    path.startsWith("word/media/")
            },
        )

        val documentXml = entries["word/document.xml"]
            ?: throw IOException("Invalid DOCX file: missing word/document.xml.")
        val rels = SafeArchiveSupport.parseRelationships(entries["word/_rels/document.xml.rels"])

        val blocks = mutableListOf<DocxBlock>()
        var wordCount = 0
        var tableCount = 0
        var imageCount = 0
        var truncated = false

        val parser = SafeArchiveSupport.newSecureXmlPullParser(documentXml)
        var event = parser.eventType

        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "p" -> {
                        if (blocks.size >= MAX_BLOCKS) {
                            truncated = true
                            break
                        }
                        val parsed = parseParagraph(parser, rels, entries, (MAX_IMAGES - imageCount).coerceAtLeast(0))
                        for (block in parsed) {
                            if (blocks.size >= MAX_BLOCKS) {
                                truncated = true
                                break
                            }
                            blocks.add(block)
                            when (block) {
                                is DocxBlock.Heading -> wordCount += countWords(block.runs)
                                is DocxBlock.Paragraph -> wordCount += countWords(block.runs)
                                is DocxBlock.EmbeddedImage -> imageCount++
                                is DocxBlock.Table -> Unit
                            }
                        }
                    }
                    "tbl" -> {
                        if (blocks.size >= MAX_BLOCKS) {
                            truncated = true
                            break
                        }
                        val table = parseTable(parser)
                        if (table.rows.isNotEmpty()) {
                            blocks.add(table)
                            tableCount++
                            wordCount += table.rows.sumOf { row ->
                                row.sumOf { cell ->
                                    cell.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
                                }
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }

        return DocxDocument(
            blocks = blocks,
            wordCount = wordCount,
            tableCount = tableCount,
            imageCount = imageCount,
            truncated = truncated,
        )
    }

    private fun parseParagraph(
        parser: XmlPullParser,
        rels: Map<String, String>,
        entries: Map<String, ByteArray>,
        remainingImages: Int,
    ): List<DocxBlock> {
        val runs = mutableListOf<StyledTextRun>()
        val embeddedImages = mutableListOf<DocxBlock.EmbeddedImage>()

        var headingLevel = 0
        var isListItem = false
        var listDepth = 0
        var align = DocTextAlign.START

        var inRun = false
        var bold = false
        var italic = false
        var underline = false
        var strike = false
        var hexColor: String? = null
        val runText = StringBuilder()

        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> {
                    depth++
                    when (parser.name) {
                        "pStyle" -> {
                            val styleVal = attrVal(parser, "val").orEmpty()
                            headingLevel = resolveHeadingLevel(styleVal)
                            if (styleVal.contains("List", ignoreCase = true)) {
                                isListItem = true
                            }
                        }
                        "numPr" -> isListItem = true
                        "ilvl" -> {
                            listDepth = attrVal(parser, "val")?.toIntOrNull()?.coerceIn(0, 4) ?: 0
                        }
                        "jc" -> {
                            align = when (attrVal(parser, "val")?.lowercase(Locale.US)) {
                                "center" -> DocTextAlign.CENTER
                                "right", "end" -> DocTextAlign.END
                                else -> DocTextAlign.START
                            }
                        }
                        "r" -> {
                            inRun = true
                            bold = false
                            italic = false
                            underline = false
                            strike = false
                            hexColor = null
                            runText.clear()
                        }
                        "b" -> if (inRun && attrVal(parser, "val") != "0" && attrVal(parser, "val") != "false") bold = true
                        "i" -> if (inRun && attrVal(parser, "val") != "0" && attrVal(parser, "val") != "false") italic = true
                        "u" -> if (inRun && attrVal(parser, "val") != "none") underline = true
                        "strike" -> if (inRun && attrVal(parser, "val") != "0" && attrVal(parser, "val") != "false") strike = true
                        "color" -> if (inRun) {
                            val c = attrVal(parser, "val")
                            if (c != null && c.length == 6 && !c.equals("auto", ignoreCase = true)) {
                                hexColor = c
                            }
                        }
                        "tab" -> if (inRun) runText.append("    ")
                        "br", "cr" -> if (inRun) runText.append("\n")
                        "t" -> if (inRun) {
                            val text = readElementText(parser)
                            depth-- // readElementText consumes END_TAG
                            runText.append(text)
                        }
                        "blip" -> if (embeddedImages.size < remainingImages) {
                            val relId = attrVal(parser, "embed") ?: attrVal(parser, "link")
                            val target = relId?.let { rels[it] }
                            val resolved = target?.let { SafeArchiveSupport.resolveRelativeTarget("word", it) }
                            val bytes = resolved?.let { entries[it] }
                            if (resolved != null && bytes != null && bytes.isNotEmpty()) {
                                embeddedImages.add(DocxBlock.EmbeddedImage(resolved, bytes))
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "r" && inRun) {
                        if (runText.isNotEmpty()) {
                            runs.add(
                                StyledTextRun(
                                    text = runText.toString(),
                                    bold = bold,
                                    italic = italic,
                                    underline = underline,
                                    strikethrough = strike,
                                    hexColor = hexColor,
                                ),
                            )
                        }
                        inRun = false
                    }
                    depth--
                }
                XmlPullParser.END_DOCUMENT -> break
            }
        }

        val result = mutableListOf<DocxBlock>()
        val combinedText = runs.joinToString("") { it.text }.trim()
        if (combinedText.isNotEmpty()) {
            if (headingLevel > 0) {
                result.add(DocxBlock.Heading(level = headingLevel, runs = runs, align = align))
            } else {
                result.add(
                    DocxBlock.Paragraph(
                        runs = runs,
                        isListItem = isListItem,
                        listDepth = listDepth,
                        align = align,
                    ),
                )
            }
        }
        result.addAll(embeddedImages)
        return result
    }

    private fun parseTable(parser: XmlPullParser): DocxBlock.Table {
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
                        "p" -> if (inCell && currentCell.isNotEmpty()) {
                            currentCell.append("\n")
                        }
                        "t" -> if (inCell) {
                            val text = readElementText(parser)
                            depth--
                            currentCell.append(text)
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
                            if (currentRow.any { it.isNotEmpty() } && rows.size < 200) {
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
        return DocxBlock.Table(rows)
    }

    private fun resolveHeadingLevel(styleVal: String): Int {
        val lower = styleVal.lowercase(Locale.US)
        return when {
            lower == "title" || lower == "heading1" || lower == "heading 1" || lower == "1" -> 1
            lower == "subtitle" || lower == "heading2" || lower == "heading 2" || lower == "2" -> 2
            lower == "heading3" || lower == "heading 3" || lower == "3" -> 3
            lower.startsWith("heading") -> 4
            else -> 0
        }
    }

    private fun countWords(runs: List<StyledTextRun>): Int {
        val text = runs.joinToString("") { it.text }.trim()
        if (text.isEmpty()) return 0
        return text.split(Regex("\\s+")).count { it.isNotEmpty() }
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
