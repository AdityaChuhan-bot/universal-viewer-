package com.example.engine

import android.content.Context
import jxl.Workbook
import jxl.WorkbookSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.util.Locale

data class SpreadsheetSheet(
    val name: String,
    val rows: List<List<String>>,
    val columnCount: Int,
    val totalRowsFound: Int,
    val truncated: Boolean = false,
    val rowNumbers: List<Int> = rows.indices.map { it + 1 },
)

data class SpreadsheetDocument(
    val sheets: List<SpreadsheetSheet>,
    val formatLabel: String,
    val truncated: Boolean = false,
)

/**
 * Local-first spreadsheet engine for CSV, XLSX (OOXML), and XLS (BIFF8).
 * Enforces strict row/column/byte limits so oversized spreadsheets remain responsive on 4-8 GB devices.
 */
object SpreadsheetEngine {

    const val MAX_ROWS_PER_SHEET = 2_500
    const val MAX_COLS_PER_SHEET = 80
    private const val MAX_XLS_BYTES = 25 * 1024 * 1024 // 25 MB

    suspend fun load(
        context: Context,
        uriString: String?,
        localFilePath: String?,
        extension: String,
    ): SpreadsheetDocument = withContext(Dispatchers.IO) {
        val ext = extension.uppercase(Locale.US)
        SafeArchiveSupport.openReadOnlyStream(context, uriString, localFilePath).use { stream ->
            when (ext) {
                "CSV" -> parseCsv(stream)
                "XLS" -> parseXls(stream)
                else -> parseXlsx(stream)
            }
        }
    }

    /**
     * Streaming RFC-4180 CSV parser with delimiter auto-detection (comma, semicolon, tab).
     */
    fun parseCsv(inputStream: InputStream, sheetName: String = "CSV Table"): SpreadsheetDocument {
        val reader = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8), 16_384)
        val rows = mutableListOf<List<String>>()
        var maxCols = 0
        var totalRows = 0
        var truncated = false
        var delimiter: Char? = null

        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var isFirstChar = true

        while (true) {
            val rawLine = readBoundedCsvLine(reader) ?: break
            val line = if (isFirstChar) {
                isFirstChar = false
                rawLine.removePrefix("\uFEFF")
            } else {
                rawLine
            }

            if (delimiter == null) {
                delimiter = detectDelimiter(line)
            }
            val sep = delimiter ?: ','

            var i = 0
            while (i < line.length) {
                val ch = line[i]
                if (field.length >= 256 * 1024) throw IOException("CSV cell exceeds safe preview length.")
                if (inQuotes) {
                    if (ch == '"') {
                        if (i + 1 < line.length && line[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(ch)
                    }
                } else {
                    when (ch) {
                        '"' -> if (field.isEmpty()) inQuotes = true else field.append(ch)
                        sep -> {
                            if (currentRow.size < MAX_COLS_PER_SHEET) {
                                currentRow.add(field.toString())
                            }
                            field.clear()
                        }
                        else -> field.append(ch)
                    }
                }
                i++
            }

            if (inQuotes) {
                field.append('\n')
            } else {
                if (currentRow.size < MAX_COLS_PER_SHEET) {
                    currentRow.add(field.toString())
                }
                field.clear()
                totalRows++
                if (rows.size < MAX_ROWS_PER_SHEET) {
                    val copy = currentRow.toList()
                    if (copy.size > maxCols) maxCols = copy.size
                    rows.add(copy)
                } else {
                    truncated = true
                    break
                }
                currentRow.clear()
            }
        }

        if (inQuotes) throw IOException("CSV contains an unterminated quoted field.")
        val sheet = SpreadsheetSheet(
            name = sheetName,
            rows = rows,
            columnCount = maxCols.coerceAtLeast(1),
            totalRowsFound = totalRows,
            truncated = truncated,
        )
        return SpreadsheetDocument(
            sheets = listOf(sheet),
            formatLabel = "CSV",
            truncated = truncated,
        )
    }

    /**
     * Pure-Kotlin OOXML (.xlsx) parser reading workbook metadata, shared strings, and worksheets.
     */
    fun parseXlsx(inputStream: InputStream): SpreadsheetDocument {
        val entries = SafeArchiveSupport.readZipEntries(
            inputStream = inputStream,
            entryFilter = { path ->
                path == "xl/workbook.xml" ||
                    path == "xl/_rels/workbook.xml.rels" ||
                    path == "xl/sharedStrings.xml" ||
                    (path.startsWith("xl/worksheets/") && path.endsWith(".xml"))
            },
        )

        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val rels = SafeArchiveSupport.parseRelationships(entries["xl/_rels/workbook.xml.rels"])
        val sheetSpecs = parseWorkbookSheets(entries["xl/workbook.xml"], rels, entries)

        if (sheetSpecs.isEmpty()) {
            throw IOException("Invalid XLSX file: no worksheets found.")
        }

        val parsedSheets = sheetSpecs.map { (sheetName, sheetPath) ->
            val xml = entries[sheetPath] ?: ByteArray(0)
            parseXlsxWorksheet(sheetName, xml, sharedStrings)
        }

        return SpreadsheetDocument(
            sheets = parsedSheets,
            formatLabel = "XLSX",
            truncated = parsedSheets.any { it.truncated },
        )
    }

    /**
     * Legacy BIFF8 (.xls) parser via lightweight JExcelApi with strict size & row caps.
     */
    fun parseXls(inputStream: InputStream): SpreadsheetDocument {
        val bounded = readBoundedBytes(inputStream, MAX_XLS_BYTES)
        val settings = WorkbookSettings().apply {
            setSuppressWarnings(true)
            gcDisabled = true
        }
        val workbook = try {
            Workbook.getWorkbook(ByteArrayInputStream(bounded), settings)
        } catch (e: Exception) {
            throw IOException(
                "Unable to parse legacy XLS workbook (may be password-protected, BIFF5, or corrupted).",
                e,
            )
        }

        return try {
            val sheets = workbook.sheets.map { jxlSheet ->
                val rawRows = jxlSheet.rows
                val rawCols = jxlSheet.columns.coerceAtMost(MAX_COLS_PER_SHEET)
                val rowLimit = rawRows.coerceAtMost(MAX_ROWS_PER_SHEET)
                val truncated = rawRows > MAX_ROWS_PER_SHEET || jxlSheet.columns > MAX_COLS_PER_SHEET

                val rows = ArrayList<List<String>>(rowLimit)
                var maxCols = 1
                val rowNumbers = mutableListOf<Int>()
                for (r in 0 until rowLimit) {
                    val rowValues = ArrayList<String>(rawCols)
                    var lastNonEmpty = -1
                    for (c in 0 until rawCols) {
                        val content = runCatching { jxlSheet.getCell(c, r).contents.orEmpty() }.getOrDefault("")
                        rowValues.add(content)
                        if (content.isNotEmpty()) lastNonEmpty = c
                    }
                    if (lastNonEmpty >= 0) {
                        val trimmed = rowValues.subList(0, lastNonEmpty + 1).toList()
                        if (trimmed.size > maxCols) maxCols = trimmed.size
                        rows.add(trimmed)
                        rowNumbers.add(r + 1)
                    }
                }

                SpreadsheetSheet(
                    name = jxlSheet.name.ifBlank { "Sheet" },
                    rows = rows,
                    columnCount = maxCols,
                    totalRowsFound = rawRows,
                    truncated = truncated,
                    rowNumbers = rowNumbers,
                )
            }

            if (sheets.isEmpty()) {
                throw IOException("XLS workbook contains no sheets.")
            }

            SpreadsheetDocument(
                sheets = sheets,
                formatLabel = "XLS",
                truncated = sheets.any { it.truncated },
            )
        } finally {
            runCatching { workbook.close() }
        }
    }

    private fun parseWorkbookSheets(
        workbookXml: ByteArray?,
        rels: Map<String, String>,
        entries: Map<String, ByteArray>,
    ): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        if (workbookXml != null) {
            try {
                val parser = SafeArchiveSupport.newSecureXmlPullParser(workbookXml)
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                        val name = attrVal(parser, "name") ?: "Sheet ${result.size + 1}"
                        val rId = attrVal(parser, "id")
                        val target = rId?.let { rels[it] }
                        val resolved = target?.let { SafeArchiveSupport.resolveRelativeTarget("xl", it) }
                        if (resolved != null && entries.containsKey(resolved)) {
                            result.add(name to resolved)
                        }
                    }
                    event = parser.next()
                }
            } catch (_: Exception) {
                // Fall back below
            }
        }
        if (result.isEmpty()) {
            entries.keys
                .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
                .sorted()
                .forEachIndexed { idx, path ->
                    result.add("Sheet ${idx + 1}" to path)
                }
        }
        return result
    }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val strings = mutableListOf<String>()
        val sb = StringBuilder()
        var inSi = false
        try {
            val parser = SafeArchiveSupport.newSecureXmlPullParser(xmlBytes)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name) {
                            "si" -> {
                                inSi = true
                                sb.clear()
                            }
                            "t" -> if (inSi) sb.append(readElementText(parser))
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "si" && inSi) {
                            strings.add(sb.toString())
                            inSi = false
                        }
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
            // Return strings collected so far
        }
        return strings
    }

    private fun parseXlsxWorksheet(
        sheetName: String,
        xmlBytes: ByteArray,
        sharedStrings: List<String>,
    ): SpreadsheetSheet {
        if (xmlBytes.isEmpty()) {
            return SpreadsheetSheet(sheetName, emptyList(), 1, 0, false)
        }

        val rows = mutableListOf<List<String>>()
        val rowNumbers = mutableListOf<Int>()
        var rowNumber = 0
        var maxCols = 1
        var totalRows = 0
        var truncated = false

        val parser = SafeArchiveSupport.newSecureXmlPullParser(xmlBytes)
        var event = parser.eventType

        var inRow = false
        var currentRow = mutableMapOf<Int, String>()
        var nextAutoCol = 0

        var inCell = false
        var cellCol = 0
        var cellType = ""
        var cellValue = StringBuilder()

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> {
                            inRow = true
                            val declaredRow = attrVal(parser, "r")?.toIntOrNull()
                            rowNumber = declaredRow?.takeIf { it > rowNumber } ?: (rowNumber + 1)
                            currentRow = mutableMapOf()
                            nextAutoCol = 0
                        }
                        "c" -> if (inRow) {
                            inCell = true
                            val ref = attrVal(parser, "r")
                            cellCol = ref?.let { columnLettersToIndex(it) } ?: nextAutoCol
                            nextAutoCol = cellCol + 1
                            cellType = attrVal(parser, "t").orEmpty()
                            cellValue = StringBuilder()
                        }
                        "v", "t" -> if (inCell) {
                            cellValue.append(readElementText(parser))
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "c" -> if (inCell) {
                            val raw = cellValue.toString()
                            val display = when (cellType) {
                                "s" -> raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                                "b" -> when (raw) { "1" -> "TRUE"; "0" -> "FALSE"; else -> raw }
                                else -> raw
                            }
                            if (display.isNotEmpty() && cellCol >= MAX_COLS_PER_SHEET) truncated = true
                            if (display.isNotEmpty() && cellCol in 0 until MAX_COLS_PER_SHEET) {
                                currentRow[cellCol] = display
                            }
                            inCell = false
                        }
                        "row" -> if (inRow) {
                            totalRows = maxOf(totalRows, rowNumber)
                            if (currentRow.isNotEmpty()) {
                                if (rows.size < MAX_ROWS_PER_SHEET) {
                                    val highestCol = (currentRow.keys.maxOrNull() ?: 0).coerceAtMost(MAX_COLS_PER_SHEET - 1)
                                    val dense = List(highestCol + 1) { col -> currentRow[col].orEmpty() }
                                    if (dense.size > maxCols) maxCols = dense.size
                                    rows.add(dense)
                                    rowNumbers.add(rowNumber)
                                } else {
                                    truncated = true
                                }
                            }
                            inRow = false
                        }
                    }
                }
            }
            event = parser.next()
        }

        return SpreadsheetSheet(
            name = sheetName,
            rows = rows,
            columnCount = maxCols,
            totalRowsFound = totalRows,
            truncated = truncated,
            rowNumbers = rowNumbers,
        )
    }

    /**
     * Converts Excel cell coordinate (e.g. "A1" -> 0, "C12" -> 2, "AA5" -> 26).
     */
    fun columnLettersToIndex(cellRef: String): Int {
        var col = 0
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (col - 1).coerceAtLeast(0)
    }

    fun columnIndexToLetters(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    // BufferedReader.readLine can allocate an arbitrarily large string for a malformed file.
    private fun readBoundedCsvLine(reader: BufferedReader): String? {
        val line = StringBuilder()
        while (true) {
            val next = reader.read()
            if (next == -1) return if (line.isEmpty()) null else line.toString()
            val ch = next.toChar()
            if (ch == '\n') return line.toString()
            if (ch == '\r') {
                reader.mark(1)
                if (reader.read() != '\n'.code) reader.reset()
                return line.toString()
            }
            if (line.length >= 1024 * 1024) throw IOException("CSV row exceeds safe preview length.")
            line.append(ch)
        }
    }

    private fun detectDelimiter(firstLine: String): Char {
        val candidates = listOf(',', ';', '\t')
        var best = ','
        var bestCount = 0
        for (delim in candidates) {
            var count = 0
            var inQuotes = false
            for (ch in firstLine) {
                if (ch == '"') inQuotes = !inQuotes
                else if (ch == delim && !inQuotes) count++
            }
            if (count > bestCount) {
                bestCount = count
                best = delim
            }
        }
        return best
    }

    private fun readBoundedBytes(inputStream: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = inputStream.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IOException("XLS file exceeds safe size limit (${maxBytes / (1024 * 1024)} MB).")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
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
