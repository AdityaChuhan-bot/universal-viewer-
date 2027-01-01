package com.example.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.io.InputStream
import java.net.URLDecoder
import java.util.Locale

data class EpubChapter(val title: String, val paragraphs: List<String>)
data class EpubDocument(val title: String, val chapters: List<EpubChapter>, val truncated: Boolean)

/** Basic local, text-only EPUB 2/3 reading in declared spine order. No HTML is executed. */
object EpubDocumentEngine {
    private const val MAX_CHAPTERS = 160
    private const val MAX_CHARS_PER_CHAPTER = 80_000
    private const val MAX_TOTAL_CHARS = 1_500_000
    private val blockTags = setOf("p", "div", "section", "article", "h1", "h2", "h3", "h4", "h5", "h6", "li", "blockquote", "br", "tr", "pre")

    suspend fun load(context: Context, uri: String?, localPath: String?): EpubDocument = withContext(Dispatchers.IO) {
        SafeArchiveSupport.openReadOnlyStream(context, uri, localPath).use { parse(it) }
    }

    fun parse(input: InputStream): EpubDocument {
        val entries = SafeArchiveSupport.readZipEntries(input, { raw ->
            val path = raw.lowercase(Locale.US)
            path == "meta-inf/container.xml" || path.endsWith(".opf") || path.endsWith(".xhtml") || path.endsWith(".html") || path.endsWith(".htm")
        })
        val container = entries["META-INF/container.xml"] ?: throw IOException("Invalid EPUB: missing container.xml.")
        val containerParser = SafeArchiveSupport.newSecureXmlPullParser(container)
        var packagePath: String? = null
        while (containerParser.eventType != XmlPullParser.END_DOCUMENT) {
            if (containerParser.eventType == XmlPullParser.START_TAG && containerParser.name == "rootfile") {
                packagePath = attr(containerParser, "full-path")?.let { localTarget("", it) }
                if (packagePath != null) break
            }
            containerParser.next()
        }
        val path = packagePath ?: throw IOException("Invalid EPUB: no package document.")
        val opf = entries[path] ?: throw IOException("EPUB package document is missing.")
        val base = path.substringBeforeLast('/', "")
        val manifest = mutableMapOf<String, String>()
        val spine = mutableListOf<String>()
        var title = "EPUB Book"
        val parser = SafeArchiveSupport.newSecureXmlPullParser(opf)
        while (parser.eventType != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG) when (parser.name) {
                "item" -> {
                    val id = attr(parser, "id")
                    val type = attr(parser, "media-type")
                    val target = attr(parser, "href")?.let { localTarget(base, it) }
                    if (id != null && target != null && type in setOf("application/xhtml+xml", "text/html")) manifest[id] = target
                }
                "itemref" -> attr(parser, "idref")?.let { spine.add(it) }
                "title" -> if (title == "EPUB Book") { title = textElement(parser).trim().ifBlank { title }.take(250) }
            }
            parser.next()
        }
        val chapterPaths = spine.mapNotNull { manifest[it] }
        if (chapterPaths.isEmpty()) throw IOException("No readable EPUB chapters found. DRM-protected books are not supported.")
        val chapters = mutableListOf<EpubChapter>()
        var totalChars = 0
        var truncated = chapterPaths.size > MAX_CHAPTERS
        for ((index, chapterPath) in chapterPaths.take(MAX_CHAPTERS).withIndex()) {
            val bytes = entries[chapterPath]
            if (bytes == null) { truncated = true; continue }
            val remaining = (MAX_TOTAL_CHARS - totalChars).coerceAtLeast(0)
            if (remaining == 0) { truncated = true; break }
            val limit = minOf(remaining, MAX_CHARS_PER_CHAPTER)
            val parsed = readChapter(bytes, limit)
            totalChars += parsed.first.length
            if (parsed.second) truncated = true
            val blocks = parsed.first.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.flatMap { it.chunked(2048).asSequence() }.toList()
            if (blocks.isNotEmpty()) chapters.add(EpubChapter(parsed.third.ifBlank { "Chapter ${index + 1}" }.take(160), blocks))
        }
        if (chapters.isEmpty()) throw IOException("No readable chapter text found. DRM or scanned image-only EPUBs are unsupported.")
        return EpubDocument(title, chapters, truncated)
    }

    private fun readChapter(bytes: ByteArray, limit: Int): Triple<String, Boolean, String> {
        val text = StringBuilder()
        var heading = ""
        var headingDepth = -1
        val headingText = StringBuilder()
        var skipDepth = -1
        var bodyDepth = -1
        var truncated = false
        val parser = SafeArchiveSupport.newSecureXmlPullParser(bytes)
        try {
            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.lowercase(Locale.US)
                        if (skipDepth < 0 && tag in setOf("script", "style", "head", "svg")) skipDepth = parser.depth
                        if (skipDepth < 0) {
                            if (tag == "body") bodyDepth = parser.depth
                            if (bodyDepth >= 0 && tag in blockTags && text.isNotEmpty() && text.last() != '\n') text.append('\n')
                            if (bodyDepth >= 0 && heading.isEmpty() && tag in setOf("h1", "h2", "h3")) { headingDepth = parser.depth; headingText.clear() }
                            if (bodyDepth >= 0 && tag == "img") attr(parser, "alt")?.takeIf { it.isNotBlank() }?.let { text.append("[Image: ${it.take(200)}]") }
                        }
                    }
                    XmlPullParser.TEXT, XmlPullParser.CDSECT -> if (skipDepth < 0 && bodyDepth >= 0) {
                        val part = parser.text.orEmpty().replace(Regex("[\\t\\r\\n ]+"), " ")
                        text.append(part.take((limit - text.length).coerceAtLeast(0)))
                        if (headingDepth >= 0 && headingText.length < 160) headingText.append(part.take(160 - headingText.length))
                        if (text.length >= limit) { truncated = true; break }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.depth == skipDepth) skipDepth = -1
                        else if (skipDepth < 0 && bodyDepth >= 0) {
                            if (parser.depth == headingDepth) { heading = headingText.toString().trim(); headingDepth = -1 }
                            if (parser.name.lowercase(Locale.US) in blockTags && text.isNotEmpty() && text.last() != '\n') text.append('\n')
                            if (parser.depth == bodyDepth) bodyDepth = -1
                        }
                    }
                }
                if (text.length >= limit) { truncated = true; break }
                parser.next()
            }
        } catch (_: Exception) {
            // XHTML can be malformed or use undefined HTML entities. Return only parsed text,
            // never raw markup; report incomplete extraction honestly.
            truncated = true
        }
        return Triple(text.toString().take(limit), truncated, heading)
    }

    private fun localTarget(base: String, raw: String): String? {
        val target = raw.substringBefore('#').substringBefore('?')
        if (target.isBlank()) return null
        val decoded = runCatching { URLDecoder.decode(target.replace("+", "%2B"), "UTF-8") }.getOrNull() ?: return null
        if (decoded.contains('\u0000') || decoded.startsWith("//") || Regex("^[A-Za-z][A-Za-z0-9+.-]*:").containsMatchIn(decoded)) return null
        return SafeArchiveSupport.resolveRelativeTarget(base, decoded)
    }

    private fun attr(parser: XmlPullParser, name: String): String? = (0 until parser.attributeCount)
        .firstOrNull { parser.getAttributeName(it) == name }?.let { parser.getAttributeValue(it) }

    private fun textElement(parser: XmlPullParser): String {
        val text = StringBuilder()
        while (true) when (parser.next()) {
            XmlPullParser.TEXT, XmlPullParser.CDSECT -> text.append(parser.text)
            XmlPullParser.END_TAG, XmlPullParser.END_DOCUMENT -> return text.toString()
        }
    }
}
