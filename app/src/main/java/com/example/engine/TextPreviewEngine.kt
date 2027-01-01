package com.example.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

data class TextPreviewLine(val lineNumber: Int, val text: String)

data class TextPreview(val lines: List<TextPreviewLine>, val encoding: String, val truncated: Boolean)

/** Bounded, local, non-executable plain-text preview for text, Markdown and source files. */
object TextPreviewEngine {
    const val MAX_BYTES = 1024 * 1024
    private const val MAX_LINE_CHARS = 2048
    private const val MAX_ROWS = 12_000

    suspend fun load(context: Context, uri: String?, localPath: String?): TextPreview =
        withContext(Dispatchers.IO) {
            SafeArchiveSupport.openReadOnlyStream(context, uri, localPath).use { parse(it) }
        }

    fun parse(input: InputStream, maxBytes: Int = MAX_BYTES): TextPreview {
        require(maxBytes in 1..MAX_BYTES)
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var remaining = maxBytes
        while (remaining > 0) {
            val count = input.read(buffer, 0, minOf(remaining, buffer.size))
            if (count < 0) break
            if (count == 0) continue
            out.write(buffer, 0, count)
            remaining -= count
        }
        val truncatedBytes = remaining == 0 && input.read() != -1
        val bytes = out.toByteArray()
        fun starts(vararg prefix: Int): Boolean = prefix.size <= bytes.size &&
            prefix.indices.all { (bytes[it].toInt() and 255) == prefix[it] }
        var offset = 0
        var charset = Charsets.UTF_8
        when {
            starts(0xEF, 0xBB, 0xBF) -> offset = 3
            starts(0xFF, 0xFE) -> { offset = 2; charset = Charsets.UTF_16LE }
            starts(0xFE, 0xFF) -> { offset = 2; charset = Charsets.UTF_16BE }
        }
        val text = try {
            val decoder = charset.newDecoder()
                .onMalformedInput(if (truncatedBytes) CodingErrorAction.REPLACE else CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes, offset, bytes.size - offset)).toString()
        } catch (e: CharacterCodingException) {
            if (offset != 0) throw IOException("Could not decode text using its declared encoding.", e)
            charset = java.nio.charset.Charset.forName("windows-1252")
            String(bytes, charset)
        }
        // Avoid treating a disguised binary file as text. No HTML/JS is ever executed.
        if (text.any { it == '\u0000' } || text.count { it.isISOControl() && it !in "\n\r\t\u000c" } > maxOf(4, text.length / 50)) {
            throw IOException("This appears to contain binary data rather than a text document.")
        }
        val lines = ArrayList<TextPreviewLine>()
        var truncatedRows = false
        outer@ for ((index, line) in text.lineSequence().withIndex()) {
            val chunks = if (line.isEmpty()) listOf("") else line.chunked(MAX_LINE_CHARS)
            for (chunk in chunks) {
                if (lines.size >= MAX_ROWS) { truncatedRows = true; break@outer }
                lines.add(TextPreviewLine(index + 1, chunk))
            }
        }
        return TextPreview(lines, charset.name(), truncatedBytes || truncatedRows)
    }
}
