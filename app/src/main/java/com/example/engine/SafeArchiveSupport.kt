package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream
import kotlin.math.max

/**
 * Security-hardened local I/O, ZIP archive, and XML parsing helpers for read-only document engines.
 * Enforces entry count, single-entry byte cap, total uncompressed byte cap (zip-bomb defense),
 * path normalization (zip-slip defense), and disables DTD/DOCDECL processing (XXE defense).
 */
object SafeArchiveSupport {

    const val MAX_ZIP_ENTRIES = 600
    const val MAX_SINGLE_ENTRY_BYTES = 10 * 1024 * 1024 // 10 MB
    const val MAX_TOTAL_UNCOMPRESSED_BYTES = 35 * 1024 * 1024 // 35 MB

    fun openReadOnlyStream(
        context: Context,
        uriString: String?,
        localFilePath: String?,
    ): InputStream {
        if (uriString != null) {
            val uri = Uri.parse(uriString)
            if (uri.scheme.equals("file", ignoreCase = true)) {
                val path = uri.path ?: throw IOException("Invalid file URI.")
                val file = File(path)
                if (!file.exists() || !file.canRead()) {
                    throw IOException("File was moved, deleted, or cannot be read.")
                }
                return FileInputStream(file)
            }
            return context.contentResolver.openInputStream(uri)
                ?: throw IOException("Could not open read-only stream for this file.")
        }
        if (localFilePath != null) {
            val file = File(localFilePath)
            if (!file.exists() || !file.canRead()) {
                throw IOException("File was moved, deleted, or cannot be read.")
            }
            return FileInputStream(file)
        }
        throw IOException("No valid file source provided.")
    }

    /**
     * Reads selected entries from a ZIP stream with strict zip-bomb and path-traversal limits.
     */
    fun readZipEntries(
        inputStream: InputStream,
        entryFilter: (normalizedPath: String) -> Boolean,
        maxEntries: Int = MAX_ZIP_ENTRIES,
        maxSingleEntryBytes: Int = MAX_SINGLE_ENTRY_BYTES,
        maxTotalBytes: Int = MAX_TOTAL_UNCOMPRESSED_BYTES,
        maxScannedBytes: Long = 128L * 1024 * 1024,
    ): Map<String, ByteArray> {
        val result = LinkedHashMap<String, ByteArray>()
        var totalEntries = 0
        var totalBytesRead = 0L
        var scannedBytes = 0L
        val buffer = ByteArray(8192)

        ZipInputStream(inputStream).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                totalEntries++
                if (totalEntries > maxEntries) {
                    throw IOException("Archive exceeds safe entry limit ($maxEntries entries).")
                }
                val normalized = normalizeZipPath(entry.name)
                val selected = !entry.isDirectory && normalized != null && entryFilter(normalized)
                val out = if (selected) ByteArrayOutputStream() else null
                var entryBytes = 0L
                // ZipInputStream.closeEntry() inflates skipped content too. Count it explicitly,
                // so a huge ignored entry cannot bypass the work limit and hang the viewer.
                while (true) {
                    val read = zis.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    scannedBytes += read
                    if (scannedBytes > maxScannedBytes) throw IOException("Archive exceeds safe scan size limit.")
                    if (out != null) {
                        entryBytes += read
                        totalBytesRead += read
                        if (entryBytes > maxSingleEntryBytes) throw IOException("Archive entry '$normalized' exceeds safe memory limit.")
                        if (totalBytesRead > maxTotalBytes) throw IOException("Archive exceeds safe decompressed size limit (${maxTotalBytes / (1024 * 1024)} MB).")
                        out.write(buffer, 0, read)
                    }
                }
                if (out != null && normalized != null) result[normalized] = out.toByteArray()
                zis.closeEntry()
            }
        }
        return result
    }

    /**
     * Rejects path traversal segments (`..`) and leading slashes, normalizing separators to `/`.
     */
    fun normalizeZipPath(rawName: String?): String? {
        if (rawName.isNullOrBlank()) return null
        val cleaned = rawName.replace('\\', '/').trimStart('/')
        if (cleaned.isBlank()) return null
        val segments = cleaned.split('/')
        if (segments.any { it == ".." || it.contains('\u0000') }) return null
        return segments.filter { it.isNotEmpty() && it != "." }.joinToString("/")
    }

    /**
     * Resolves an OOXML relationship target relative to a base directory (e.g. `word/` or `ppt/slides/`).
     */
    fun resolveRelativeTarget(baseDir: String, target: String): String? {
        val cleanedTarget = target.replace('\\', '/')
        if (cleanedTarget.startsWith("http://", ignoreCase = true) ||
            cleanedTarget.startsWith("https://", ignoreCase = true) ||
            cleanedTarget.startsWith("mailto:", ignoreCase = true)
        ) {
            return null
        }
        val combined = if (cleanedTarget.startsWith("/")) {
            cleanedTarget.trimStart('/')
        } else {
            val prefix = baseDir.trimEnd('/')
            if (prefix.isEmpty()) cleanedTarget else "$prefix/$cleanedTarget"
        }
        val stack = ArrayDeque<String>()
        for (part in combined.split('/')) {
            when {
                part.isEmpty() || part == "." -> continue
                part == ".." -> {
                    if (stack.isEmpty()) return null
                    stack.removeLast()
                }
                else -> stack.addLast(part)
            }
        }
        return stack.joinToString("/")
    }

    /**
     * Creates a namespace-aware [XmlPullParser] with external DTD/entity processing disabled.
     * Uses Android's native [Xml.newPullParser] at runtime and falls back to an XXE-hardened
     * standard JVM [javax.xml.parsers.DocumentBuilderFactory] adapter when running on pure JVM
     * (unit tests or future desktop targets).
     */
    fun newSecureXmlPullParser(bytes: ByteArray): XmlPullParser {
        return try {
            val parser = Xml.newPullParser()
            runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true) }
            runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
            parser.setInput(bytes.inputStream(), "UTF-8")
            parser
        } catch (_: Throwable) {
            DomXmlPullParser(bytes)
        }
    }

    /**
     * Parses a standard OOXML `.rels` XML file into a map of `rId -> Target`.
     */
    fun parseRelationships(relsBytes: ByteArray?): Map<String, String> {
        if (relsBytes == null || relsBytes.isEmpty()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        try {
            val parser = newSecureXmlPullParser(relsBytes)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "Relationship") {
                    val id = parser.getAttributeValue(null, "Id")
                    val target = parser.getAttributeValue(null, "Target")
                    if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                        map[id] = target
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
            // Best-effort relationships parsing
        }
        return map
    }

    /**
     * Decodes an embedded image byte array safely with downsampling so low-RAM devices do not OOM.
     */
    fun decodeDownsampledBitmap(bytes: ByteArray, maxDimension: Int = 1440): Bitmap? {
        if (bytes.isEmpty()) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val longest = max(bounds.outWidth, bounds.outHeight)
            while (longest / sampleSize > maxDimension) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Minimal XXE-hardened [XmlPullParser] backed by JDK DOM for non-Android JVM environments.
     */
    private class DomXmlPullParser(bytes: ByteArray) : XmlPullParser {

        private data class XmlEvent(
            val type: Int,
            val name: String? = null,
            val text: String? = null,
            val attrs: List<Pair<String, String>> = emptyList(),
            val depth: Int = 0,
        )

        private val events: List<XmlEvent>
        private var cursor = 0

        init {
            val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                isXIncludeAware = false
                isExpandEntityReferences = false
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            }
            val doc = factory.newDocumentBuilder().parse(bytes.inputStream())
            val out = ArrayList<XmlEvent>()
            out.add(XmlEvent(XmlPullParser.START_DOCUMENT, depth = 0))
            fun walk(node: org.w3c.dom.Node, depth: Int) {
                when (node.nodeType) {
                    org.w3c.dom.Node.ELEMENT_NODE -> {
                        val local = node.localName ?: node.nodeName.substringAfter(':')
                        val attrList = ArrayList<Pair<String, String>>()
                        val map = node.attributes
                        if (map != null) {
                            for (i in 0 until map.length) {
                                val attr = map.item(i)
                                val attrName = attr.localName ?: attr.nodeName.substringAfter(':')
                                if (attr.nodeName != "xmlns" && !attr.nodeName.startsWith("xmlns:")) {
                                    attrList.add(attrName to attr.nodeValue.orEmpty())
                                }
                            }
                        }
                        out.add(XmlEvent(XmlPullParser.START_TAG, name = local, attrs = attrList, depth = depth))
                        val children = node.childNodes
                        for (i in 0 until children.length) {
                            walk(children.item(i), depth + 1)
                        }
                        out.add(XmlEvent(XmlPullParser.END_TAG, name = local, depth = depth))
                    }
                    org.w3c.dom.Node.TEXT_NODE, org.w3c.dom.Node.CDATA_SECTION_NODE -> {
                        val content = node.nodeValue
                        if (!content.isNullOrEmpty()) {
                            out.add(XmlEvent(XmlPullParser.TEXT, text = content, depth = depth))
                        }
                    }
                }
            }
            doc.documentElement?.let { walk(it, 1) }
            out.add(XmlEvent(XmlPullParser.END_DOCUMENT, depth = 0))
            events = out
        }

        private val current: XmlEvent get() = events[cursor.coerceIn(0, events.lastIndex)]

        override fun getEventType(): Int = current.type
        override fun next(): Int {
            if (cursor < events.lastIndex) cursor++
            return current.type
        }
        override fun getName(): String? = current.name
        override fun getText(): String? = current.text
        override fun getDepth(): Int = current.depth
        override fun getAttributeCount(): Int = current.attrs.size
        override fun getAttributeName(index: Int): String = current.attrs[index].first
        override fun getAttributeValue(index: Int): String = current.attrs[index].second
        override fun getAttributeValue(namespace: String?, name: String?): String? =
            current.attrs.firstOrNull { it.first == name }?.second

        override fun setFeature(name: String?, state: Boolean) = Unit
        override fun getFeature(name: String?): Boolean = false
        override fun setProperty(name: String?, value: Any?) = Unit
        override fun getProperty(name: String?): Any? = null
        override fun setInput(inReader: java.io.Reader?) = Unit
        override fun setInput(inputStream: InputStream?, inputEncoding: String?) = Unit
        override fun getInputEncoding(): String = "UTF-8"
        override fun defineEntityReplacementText(entityName: String?, replacementText: String?) = Unit
        override fun getNamespaceCount(depth: Int): Int = 0
        override fun getNamespacePrefix(pos: Int): String? = null
        override fun getNamespaceUri(pos: Int): String? = null
        override fun getNamespace(prefix: String?): String? = null
        override fun getPositionDescription(): String = "DomXmlPullParser[$cursor]"
        override fun getLineNumber(): Int = -1
        override fun getColumnNumber(): Int = -1
        override fun isWhitespace(): Boolean = current.text?.isBlank() == true
        override fun getTextCharacters(holderForStartAndLength: IntArray?): CharArray? = current.text?.toCharArray()
        override fun getNamespace(): String = ""
        override fun getPrefix(): String? = null
        override fun isEmptyElementTag(): Boolean = false
        override fun getAttributeNamespace(index: Int): String = ""
        override fun getAttributePrefix(index: Int): String? = null
        override fun getAttributeType(index: Int): String = "CDATA"
        override fun isAttributeDefault(index: Int): Boolean = false
        override fun nextToken(): Int = next()
        override fun require(type: Int, namespace: String?, name: String?) = Unit
        override fun nextText(): String = ""
        override fun nextTag(): Int = next()
    }
}
