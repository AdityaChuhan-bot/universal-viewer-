package com.example

import com.example.data.FileRepository
import com.example.data.SemVerComparator
import com.example.engine.EpubDocumentEngine
import com.example.engine.DocxBlock
import com.example.engine.DocxDocumentEngine
import com.example.engine.PptxDocumentEngine
import com.example.engine.SafeArchiveSupport
import com.example.engine.SpreadsheetEngine
import com.example.engine.TextPreviewEngine
import com.example.model.FormatCategory
import com.example.model.ViewerKind
import com.example.pdf.PdfOpenFailureClassifier
import com.example.pdf.PdfOpenStatus
import com.example.pdf.PdfPageRenderError
import com.example.pdf.PdfRasterBudget
import com.example.pdf.ProgressivePageWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt

class ExampleUnitTest {

    // --- PDF progressive window & password classification ---

    @Test
    fun `pdf bitmap budget limits resolution and resident pages on smaller heaps`() {
        val small = PdfRasterBudget.plan(2048, 64)
        val large = PdfRasterBudget.plan(2048, 256)
        assertTrue(small.widthPx < large.widthPx)
        assertTrue(small.maxResident in 1..5)
        assertTrue(large.maxResident in 1..5)
        val smallWorstHeight = (small.widthPx / 0.45f).toInt().coerceAtMost(3072)
        assertTrue(small.widthPx.toLong() * smallWorstHeight * 4 * small.maxResident <= 16L * 1024 * 1024)
    }

    @Test
    fun `three visible PDF pages all get queued even at a 64 MiB heap`() {
        val plan = PdfRasterBudget.plan(1080, 64, visiblePageCount = 3)
        assertTrue(plan.widthPx < 1080)
        val keep = ProgressivePageWindow.computeKeepPages(10, 12, 60, maxResident = plan.maxResident)
        assertTrue(keep.containsAll(setOf(10, 11, 12)))
        val queue = ProgressivePageWindow.orderedRenderQueue(10, 12, keep, emptySet())
        assertEquals(setOf(10, 11, 12), queue.take(3).toSet())
        val worstHeight = (plan.widthPx / 0.45f).roundToInt().coerceIn(320, 3072)
        assertTrue(plan.widthPx.toLong() * worstHeight * 4L * (plan.maxResident + 1) <= 16L * 1024 * 1024)
    }

    @Test
    fun `dense visible PDF window trades raster resolution for coverage`() {
        val plan = PdfRasterBudget.plan(1080, 32, visiblePageCount = 9)
        val keep = ProgressivePageWindow.computeKeepPages(10, 18, 60, maxResident = plan.maxResident)
        assertTrue(keep.containsAll((10..18).toSet()))
        val worstHeight = (plan.widthPx / 0.45f).roundToInt().coerceIn(320, 3072)
        assertTrue(plan.widthPx.toLong() * worstHeight * 4L * (plan.maxResident + 1) <= 8L * 1024 * 1024)
    }

    @Test
    fun `failed upscale does not block a different raster request`() {
        val error = PdfPageRenderError("Not enough memory", 1500)
        assertTrue(error.blocks(1500))
        assertTrue(error.blocks(1450))
        assertFalse(error.blocks(1080))
        assertFalse(error.blocks(2048))
        val oldBitmapWidth = 1080
        val newWidth = 1200
        val oldBitmapFresh = kotlin.math.abs(oldBitmapWidth - newWidth) <= 64
        val blocked = if (oldBitmapFresh || error.blocks(newWidth)) setOf(2) else emptySet()
        assertEquals(listOf(2), ProgressivePageWindow.orderedRenderQueue(2, 2, setOf(2), blocked))
    }

    @Test
    fun `progressive window keeps only visible page and immediate neighbors on 60 page pdf`() {
        val startWindow = ProgressivePageWindow.computeKeepPages(
            firstVisible = 0,
            lastVisible = 0,
            totalPages = 60,
        )
        assertEquals(setOf(0, 1), startWindow)

        val midWindow = ProgressivePageWindow.computeKeepPages(
            firstVisible = 29,
            lastVisible = 29,
            totalPages = 60,
        )
        assertEquals(setOf(28, 29, 30), midWindow)

        val evicted = ProgressivePageWindow.computeEvictions(
            cachedPages = setOf(0, 1, 28, 29, 30),
            keepPages = midWindow,
        )
        assertEquals(setOf(0, 1), evicted)
    }

    @Test
    fun `progressive window enforces strict maxResident memory cap when zoomed out`() {
        val wideWindow = ProgressivePageWindow.computeKeepPages(
            firstVisible = 10,
            lastVisible = 18,
            totalPages = 60,
            neighborRadius = 1,
            maxResident = 5,
        )
        assertEquals(5, wideWindow.size)
        assertTrue(14 in wideWindow)
    }

    @Test
    fun `render queue prioritizes visible page then forward neighbor then backward neighbor`() {
        val keep = setOf(28, 29, 30)
        val queue = ProgressivePageWindow.orderedRenderQueue(
            firstVisible = 29,
            lastVisible = 29,
            keepPages = keep,
            alreadyCached = emptySet(),
        )
        assertEquals(listOf(29, 30, 28), queue)
    }

    @Test
    fun `password protected pdf surfaces distinct PasswordRequired state and inline wrong password error`() {
        val initialLocked = PdfOpenFailureClassifier.classifyRendererFailure(
            throwable = SecurityException("password required or incorrect password"),
            attemptedPassword = false,
            supportsNativeUnlock = true,
        )
        assertTrue(initialLocked is PdfOpenStatus.PasswordRequired)
        assertNull((initialLocked as PdfOpenStatus.PasswordRequired).errorMessage)

        val wrongPassword = PdfOpenFailureClassifier.classifyRendererFailure(
            throwable = SecurityException("password required or incorrect password"),
            attemptedPassword = true,
            supportsNativeUnlock = true,
        )
        assertTrue(wrongPassword is PdfOpenStatus.PasswordRequired)
        assertEquals(
            "Incorrect password. Please try again.",
            (wrongPassword as PdfOpenStatus.PasswordRequired).errorMessage,
        )

        val corruptFailure = PdfOpenFailureClassifier.classifyRendererFailure(
            throwable = IOException("file not in PDF format or corrupted"),
            attemptedPassword = false,
            supportsNativeUnlock = true,
        )
        assertTrue(corruptFailure is PdfOpenStatus.Error)
    }

    // --- Format routing & classification ---

    @Test
    fun `viewer kind resolves all 12 supported formats and routes unknown formats to UNSUPPORTED`() {
        assertEquals(ViewerKind.PDF, FileRepository.resolveViewerKind("PDF", "application/pdf"))
        assertEquals(ViewerKind.DOCX, FileRepository.resolveViewerKind("DOCX", ""))
        assertEquals(ViewerKind.PPTX, FileRepository.resolveViewerKind("PPTX", ""))
        assertEquals(ViewerKind.SPREADSHEET, FileRepository.resolveViewerKind("XLSX", ""))
        assertEquals(ViewerKind.SPREADSHEET, FileRepository.resolveViewerKind("XLS", ""))
        assertEquals(ViewerKind.SPREADSHEET, FileRepository.resolveViewerKind("CSV", "text/csv"))
        assertEquals(ViewerKind.IMAGE, FileRepository.resolveViewerKind("JPG", ""))
        assertEquals(ViewerKind.IMAGE, FileRepository.resolveViewerKind("JPEG", ""))
        assertEquals(ViewerKind.IMAGE, FileRepository.resolveViewerKind("PNG", ""))
        assertEquals(ViewerKind.IMAGE, FileRepository.resolveViewerKind("WEBP", ""))
        assertEquals(ViewerKind.IMAGE, FileRepository.resolveViewerKind("HEIC", "image/heic"))
        assertEquals(ViewerKind.IMAGE, FileRepository.resolveViewerKind("HEIF", "image/heif"))
        assertEquals(ViewerKind.VIDEO, FileRepository.resolveViewerKind("MP4", "video/mp4"))
        assertEquals(ViewerKind.VIDEO, FileRepository.resolveViewerKind("MOV", "video/quicktime"))

        // Unsupported formats never falsely route to a viewer
        assertEquals(ViewerKind.UNSUPPORTED, FileRepository.resolveViewerKind("ZIP", "application/zip"))
        assertEquals(ViewerKind.UNSUPPORTED, FileRepository.resolveViewerKind("PSD", ""))
        assertEquals(ViewerKind.EPUB, FileRepository.resolveViewerKind("EPUB", ""))
        assertEquals(ViewerKind.UNSUPPORTED, FileRepository.resolveViewerKind("BIN", "application/octet-stream"))
    }

    @Test
    fun `supported filename wins over a conflicting generic or incorrect MIME`() {
        assertEquals(ViewerKind.SPREADSHEET, FileRepository.resolveViewerKind("CSV", "application/pdf"))
        assertEquals(ViewerKind.DOCX, FileRepository.resolveViewerKind("DOCX", "application/octet-stream"))
        assertEquals("CSV", FileRepository.extractExtension("download.bin", "text/csv"))
        assertEquals("PPTX", FileRepository.extractExtension("Document", "application/vnd.openxmlformats-officedocument.presentationml.presentation"))
        assertEquals("ZIP", FileRepository.extractExtension("archive.zip", "application/zip"))
    }

    @Test
    fun `file classification and byte formatting`() {
        assertEquals(FormatCategory.PDFS, FileRepository.classifyCategory("PDF", "application/pdf"))
        assertEquals(FormatCategory.DOCUMENTS, FileRepository.classifyCategory("DOCX", ""))
        assertEquals(FormatCategory.SLIDES, FileRepository.classifyCategory("PPTX", ""))
        assertEquals(FormatCategory.SHEETS, FileRepository.classifyCategory("XLSX", ""))
        assertEquals(FormatCategory.SHEETS, FileRepository.classifyCategory("CSV", "text/csv"))
        assertEquals(FormatCategory.IMAGES, FileRepository.classifyCategory("HEIC", "image/heic"))
        assertEquals(FormatCategory.VIDEOS, FileRepository.classifyCategory("MOV", "video/quicktime"))
        assertEquals("4.0 MB", FileRepository.formatBytes(4L * 1024L * 1024L))
        assertEquals("512 KB", FileRepository.formatBytes(512L * 1024L))
    }

    @Test
    fun `text and audio routes match supported file formats`() {
        assertEquals(ViewerKind.TEXT, FileRepository.resolveViewerKind("TXT", "text/plain"))
        assertEquals(ViewerKind.TEXT, FileRepository.resolveViewerKind("JSON", "application/octet-stream"))
        assertEquals(ViewerKind.AUDIO, FileRepository.resolveViewerKind("MP3", "audio/mpeg"))
        assertEquals("M4A", FileRepository.extractExtension("Document", "audio/mp4"))
        assertEquals(ViewerKind.IMAGE, FileRepository.resolveViewerKind("GIF", ""))
        assertEquals(ViewerKind.VIDEO, FileRepository.resolveViewerKind("MKV", ""))
        assertEquals(ViewerKind.UNSUPPORTED, FileRepository.resolveViewerKind("SVG", "image/svg+xml"))
    }

    @Test
    fun `epub uses declared chapter order and skips active content`() {
        val container = """<container xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OPS/book.opf"/></rootfiles></container>"""
        val opf = """<package xmlns="http://www.idpf.org/2007/opf" xmlns:dc="http://purl.org/dc/elements/1.1/"><metadata><dc:title>Sample Book</dc:title></metadata><manifest><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/><item id="b" href="b.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="b"/><itemref idref="a"/></spine></package>"""
        fun chapter(title: String) = """<html xmlns="http://www.w3.org/1999/xhtml"><head><title>Hidden</title></head><body><h1>$title</h1><script>never execute or display</script><p>Hello chapter.</p></body></html>"""
        val zip = buildZip(mapOf("META-INF/container.xml" to container.toByteArray(), "OPS/book.opf" to opf.toByteArray(), "OPS/a.xhtml" to chapter("First").toByteArray(), "OPS/b.xhtml" to chapter("Second").toByteArray()))
        val book = EpubDocumentEngine.parse(ByteArrayInputStream(zip))
        assertEquals("Sample Book", book.title)
        assertEquals(listOf("Second", "First"), book.chapters.map { it.title })
        assertEquals(listOf("Second", "Hello chapter."), book.chapters.first().paragraphs)
        assertFalse(book.truncated)
    }

    @Test
    fun `text preview reads unicode and keeps real line numbers`() {
        val text = "नमस्ते\nHello\n\nLast"
        val preview = TextPreviewEngine.parse(ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)))
        assertEquals(listOf("नमस्ते", "Hello", "", "Last"), preview.lines.map { it.text })
        assertEquals(listOf(1, 2, 3, 4), preview.lines.map { it.lineNumber })
        assertFalse(preview.truncated)
        val utf16 = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)
        val second = TextPreviewEngine.parse(ByteArrayInputStream(utf16))
        assertEquals(preview.lines, second.lines)
        assertEquals("UTF-16LE", second.encoding)
    }

    @Test
    fun `text preview bounds file reads and splits extreme lines`() {
        val bounded = TextPreviewEngine.parse(ByteArrayInputStream("a".repeat(5000).toByteArray()), maxBytes = 4096)
        assertTrue(bounded.truncated)
        assertEquals(2, bounded.lines.size)
        assertEquals(listOf(1, 1), bounded.lines.map { it.lineNumber })
        assertEquals(4096, bounded.lines.sumOf { it.text.length })
    }

    @Test(expected = IOException::class)
    fun `text preview rejects binary content`() {
        TextPreviewEngine.parse(ByteArrayInputStream(byteArrayOf(0, 1, 2, 3, 4, 5)))
    }

    // --- Archive security hardening ---

    @Test
    fun `archive path normalization rejects zip-slip traversal and null bytes`() {
        assertNull(SafeArchiveSupport.normalizeZipPath("../secret.txt"))
        assertNull(SafeArchiveSupport.normalizeZipPath("word/../../etc/passwd"))
        assertNull(SafeArchiveSupport.normalizeZipPath("word/doc\u0000.xml"))
        assertEquals("word/document.xml", SafeArchiveSupport.normalizeZipPath("/word\\./document.xml"))

        assertEquals(
            "ppt/media/image1.png",
            SafeArchiveSupport.resolveRelativeTarget("ppt/slides", "../media/image1.png"),
        )
        assertNull(SafeArchiveSupport.resolveRelativeTarget("ppt/slides", "../../../outside.txt"))
        assertNull(SafeArchiveSupport.resolveRelativeTarget("word", "https://evil.example/payload"))
    }

    @Test(expected = IOException::class)
    fun `readZipEntries enforces zip-bomb uncompressed byte cap`() {
        val zipBytes = buildZip(
            mapOf("word/document.xml" to ByteArray(2048) { 'A'.code.toByte() }),
        )
        SafeArchiveSupport.readZipEntries(
            inputStream = ByteArrayInputStream(zipBytes),
            entryFilter = { true },
            maxSingleEntryBytes = 512,
            maxTotalBytes = 1024,
        )
    }

    @Test(expected = IOException::class)
    fun `skipped archive entries are bounded during inflation`() {
        val zip = buildZip(mapOf("ignored.bin" to ByteArray(2048)))
        SafeArchiveSupport.readZipEntries(ByteArrayInputStream(zip), { false }, maxScannedBytes = 512)
    }

    @Test
    fun `csv preserves blank records and leading spaces`() {
        val doc = SpreadsheetEngine.parseCsv(ByteArrayInputStream("A,B\n\n  x,y\n".toByteArray()))
        assertEquals(3, doc.sheets.first().rows.size)
        assertEquals("  x", doc.sheets.first().rows[2][0])
        assertEquals(listOf(1, 2, 3), doc.sheets.first().rowNumbers)
    }

    @Test
    fun `pptx follows relationship order instead of slide filename order`() {
        val presentation = """<p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><p:sldIdLst><p:sldId id="256" r:id="rId2"/><p:sldId id="257" r:id="rId1"/></p:sldIdLst></p:presentation>"""
        val rels = """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Target="slides/slide1.xml"/><Relationship Id="rId2" Target="slides/slide2.xml"/></Relationships>"""
        fun slide(title: String) = """<p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"><p:sp><p:ph type="title"/><a:p><a:r><a:t>$title</a:t></a:r></a:p></p:sp></p:sld>"""
        val zip = buildZip(mapOf("ppt/presentation.xml" to presentation.toByteArray(), "ppt/_rels/presentation.xml.rels" to rels.toByteArray(), "ppt/slides/slide1.xml" to slide("One").toByteArray(), "ppt/slides/slide2.xml" to slide("Two").toByteArray()))
        assertEquals(listOf("Two", "One"), PptxDocumentEngine.parseStream(ByteArrayInputStream(zip)).slides.map { it.title })
    }

    // --- Spreadsheet CSV & column letter engine ---

    @Test
    fun `csv parser handles RFC-4180 quotes, commas inside quotes, and row caps`() {
        val csv = """
            Name,Role,"Notes, Extra"
            "Ada, Lovelace",Engineer,"Quoted ""inline"" text"
            Grace Hopper,Admiral,Compiler pioneer
        """.trimIndent()

        val workbook = SpreadsheetEngine.parseCsv(ByteArrayInputStream(csv.toByteArray()), "team.csv")
        assertEquals(1, workbook.sheets.size)
        val sheet = workbook.sheets.first()
        assertEquals(3, sheet.rows.size)
        assertEquals("Notes, Extra", sheet.rows[0][2])
        assertEquals("Ada, Lovelace", sheet.rows[1][0])
        assertEquals("Quoted \"inline\" text", sheet.rows[1][2])
        assertFalse(sheet.truncated)
    }

    @Test
    fun `spreadsheet column letter conversions work across single and multi-letter columns`() {
        assertEquals(0, SpreadsheetEngine.columnLettersToIndex("A"))
        assertEquals(25, SpreadsheetEngine.columnLettersToIndex("Z"))
        assertEquals(26, SpreadsheetEngine.columnLettersToIndex("AA"))
        assertEquals("A", SpreadsheetEngine.columnIndexToLetters(0))
        assertEquals("Z", SpreadsheetEngine.columnIndexToLetters(25))
        assertEquals("AA", SpreadsheetEngine.columnIndexToLetters(26))
    }

    // --- OOXML DOCX / PPTX / XLSX stream parsing (if XmlPullParserFactory available) ---

    @Test
    fun `docx engine parses heading, styled paragraph, and table from real zip stream`() {
        val documentXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p>
                  <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
                  <w:r><w:t>Architecture Overview</w:t></w:r>
                </w:p>
                <w:p>
                  <w:r><w:rPr><w:b/></w:rPr><w:t>Local-first</w:t></w:r>
                  <w:r><w:t> viewer engine.</w:t></w:r>
                </w:p>
                <w:tbl>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>Format</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Mode</w:t></w:r></w:p></w:tc>
                  </w:tr>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>DOCX</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Read-Only</w:t></w:r></w:p></w:tc>
                  </w:tr>
                </w:tbl>
              </w:body>
            </w:document>
        """.trimIndent()

        val zip = buildZip(mapOf("word/document.xml" to documentXml.toByteArray()))
        val parsed = DocxDocumentEngine.parseStream(ByteArrayInputStream(zip))

        assertEquals(3, parsed.blocks.size)
        val heading = parsed.blocks[0] as DocxBlock.Heading
        assertEquals(1, heading.level)
        assertEquals("Architecture Overview", heading.runs.joinToString("") { it.text })

        val body = parsed.blocks[1] as DocxBlock.Paragraph
        assertEquals("Local-first viewer engine.", body.runs.joinToString("") { it.text })
        assertTrue(body.runs.first().bold)

        val table = parsed.blocks[2] as DocxBlock.Table
        assertEquals(2, table.rows.size)
        assertEquals("Read-Only", table.rows[1][1])
    }

    @Test
    fun `pptx inherits placeholder bounds from its linked slide layout`() {
        val slide = """<p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"><p:cSld><p:spTree><p:sp><p:nvSpPr><p:nvPr><p:ph idx="1"/></p:nvPr></p:nvSpPr><p:txBody><a:p><a:r><a:t>Inherited body</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld></p:sld>"""
        val layout = """<p:sldLayout xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"><p:cSld><p:spTree><p:sp><p:nvSpPr><p:nvPr><p:ph idx="1"/></p:nvPr></p:nvSpPr><p:spPr><a:xfrm><a:off x="111000" y="222000"/><a:ext cx="333000" cy="444000"/></a:xfrm></p:spPr></p:sp></p:spTree></p:cSld></p:sldLayout>"""
        val rels = """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Target="../slideLayouts/slideLayout1.xml"/></Relationships>"""
        val zip = buildZip(mapOf("ppt/slides/slide1.xml" to slide.toByteArray(), "ppt/slides/_rels/slide1.xml.rels" to rels.toByteArray(), "ppt/slideLayouts/slideLayout1.xml" to layout.toByteArray()))
        val element = PptxDocumentEngine.parseStream(ByteArrayInputStream(zip)).slides.single().layoutElements.single()
        assertEquals(111_000L, element.bounds.x)
        assertEquals(444_000L, element.bounds.height)
        assertEquals("Inherited body", element.text)
    }

    @Test
    fun `pptx captures explicitly positioned text boxes in slide units`() {
        val presentation = """<p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"><p:sldSz cx="10000000" cy="5000000"/></p:presentation>"""
        val slide = """<p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"><p:cSld><p:spTree><p:sp><p:spPr><a:xfrm><a:off x="1000000" y="500000"/><a:ext cx="2000000" cy="1000000"/></a:xfrm></p:spPr><p:txBody><a:p><a:r><a:rPr sz="2400" b="1"><a:solidFill><a:srgbClr val="123456"/></a:solidFill></a:rPr><a:t>Positioned title</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld></p:sld>"""
        val zip = buildZip(mapOf("ppt/presentation.xml" to presentation.toByteArray(), "ppt/slides/slide1.xml" to slide.toByteArray()))
        val deck = PptxDocumentEngine.parseStream(ByteArrayInputStream(zip))
        val element = deck.slides.single().layoutElements.single()
        assertEquals(10_000_000L, deck.slideWidthEmu)
        assertEquals(1_000_000L, element.bounds.x)
        assertEquals(2_000_000L, element.bounds.width)
        assertEquals("Positioned title", element.text)
        assertEquals(24f, element.fontSizePt, 0.01f)
        assertEquals("123456", element.textColorHex)
        assertTrue(element.bold)
    }

    @Test
    fun `pptx engine parses ordered slide title, bullets, and speaker notes from real zip stream`() {
        val presentationXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                            xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <p:sldIdLst><p:sldId id="256" r:id="rId1"/></p:sldIdLst>
            </p:presentation>
        """.trimIndent()
        val presRels = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Target="slides/slide1.xml"/>
            </Relationships>
        """.trimIndent()
        val slideXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                   xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld><p:spTree>
                <p:sp>
                  <p:nvSpPr><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr>
                  <p:txBody><a:p><a:r><a:t>Q4 Engineering Review</a:t></a:r></a:p></p:txBody>
                </p:sp>
                <p:sp>
                  <p:txBody><a:p><a:r><a:t>Zero cloud dependencies</a:t></a:r></a:p></p:txBody>
                </p:sp>
              </p:spTree></p:cSld>
            </p:sld>
        """.trimIndent()
        val slideRels = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId2" Target="../notesSlides/notesSlide1.xml"/>
            </Relationships>
        """.trimIndent()
        val notesXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <p:notes xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                     xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld><p:spTree><p:sp>
                <p:txBody><a:p><a:r><a:t>Mention local SAF browsing.</a:t></a:r></a:p></p:txBody>
              </p:sp></p:spTree></p:cSld>
            </p:notes>
        """.trimIndent()

        val zip = buildZip(
            mapOf(
                "ppt/presentation.xml" to presentationXml.toByteArray(),
                "ppt/_rels/presentation.xml.rels" to presRels.toByteArray(),
                "ppt/slides/slide1.xml" to slideXml.toByteArray(),
                "ppt/slides/_rels/slide1.xml.rels" to slideRels.toByteArray(),
                "ppt/notesSlides/notesSlide1.xml" to notesXml.toByteArray(),
            ),
        )
        val deck = PptxDocumentEngine.parseStream(ByteArrayInputStream(zip))
        assertEquals(1, deck.slides.size)
        val slide = deck.slides.first()
        assertEquals("Q4 Engineering Review", slide.title)
        assertEquals(listOf("Zero cloud dependencies"), slide.paragraphs.map { it.text })
        assertEquals("Mention local SAF browsing.", slide.speakerNotes)
    }

    @Test
    fun `xlsx engine parses workbook sheets, shared strings, and numeric cells`() {
        val workbookXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                      xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <sheets><sheet name="Summary" sheetId="1" r:id="rId1"/></sheets>
            </workbook>
        """.trimIndent()
        val wbRels = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
            </Relationships>
        """.trimIndent()
        val sharedStringsXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <si><t>Metric</t></si>
              <si><t>Cold Start</t></si>
            </sst>
        """.trimIndent()
        val sheetXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData>
                <row r="1">
                  <c r="A1" t="s"><v>0</v></c>
                  <c r="B1" t="inlineStr"><is><t>Value (ms)</t></is></c>
                </row>
                <row r="5">
                  <c r="A5" t="s"><v>1</v></c>
                  <c r="B5"><v>420</v></c>
                </row>
              </sheetData>
            </worksheet>
        """.trimIndent()

        val zip = buildZip(
            mapOf(
                "xl/workbook.xml" to workbookXml.toByteArray(),
                "xl/_rels/workbook.xml.rels" to wbRels.toByteArray(),
                "xl/sharedStrings.xml" to sharedStringsXml.toByteArray(),
                "xl/worksheets/sheet1.xml" to sheetXml.toByteArray(),
            ),
        )
        val parsed = SpreadsheetEngine.parseXlsx(ByteArrayInputStream(zip))
        assertEquals(1, parsed.sheets.size)
        assertEquals("Summary", parsed.sheets.first().name)
        assertEquals(listOf("Metric", "Value (ms)"), parsed.sheets.first().rows[0])
        assertEquals(listOf("Cold Start", "420"), parsed.sheets.first().rows[1])
        assertEquals(listOf(1, 5), parsed.sheets.first().rowNumbers)
    }

    // --- GitHub Release version & URL trust validation ---

    @Test
    fun `semantic version comparator and trusted GitHub release URL check`() {
        assertTrue(SemVerComparator.isNewer("v1.0.1", "1.0"))
        assertTrue(SemVerComparator.isNewer("v2.0.0", "1.9.9"))
        assertFalse(SemVerComparator.isNewer("v1.0.0", "1.0"))
        assertFalse(SemVerComparator.isNewer("v0.9.5", "1.0"))

        assertTrue(
            SemVerComparator.isTrustedReleaseUrl(
                "https://github.com/AdityaChuhan-bot/universal-viewer-/releases/tag/v1.0.1",
            ),
        )
        assertFalse(SemVerComparator.isTrustedReleaseUrl("https://evil.example.com/universal-viewer.apk"))
        assertFalse(SemVerComparator.isTrustedReleaseUrl("http://github.com/AdityaChuhan-bot/universal-viewer-/releases"))
        assertFalse(SemVerComparator.isTrustedReleaseUrl("javascript:alert(1)"))
    }

    private fun fixture(name: String) = requireNotNull(javaClass.getResourceAsStream("/fixtures/$name")) { "Missing real-world fixture: $name" }

    @Test
    fun `real Word fixture extracts formatted text table picture and search marker`() {
        val doc = fixture("formatted.docx").use { DocxDocumentEngine.parseStream(it) }
        assertEquals(1, doc.tableCount)
        assertEquals(1, doc.imageCount)
        val paragraphs = doc.blocks.filterIsInstance<DocxBlock.Paragraph>()
        assertTrue(paragraphs.any { p -> p.runs.any { it.bold && it.text == "Bold" } })
        assertTrue(paragraphs.any { p -> p.runs.any { it.text.contains("verification-marker") } })
    }

    @Test
    fun `real PowerPoint fixture retains inherited layout explicit text picture and speaker notes`() {
        val deck = fixture("positioned-slides.pptx").use { PptxDocumentEngine.parseStream(it) }
        assertEquals(2, deck.slides.size)
        assertTrue(deck.slides[0].layoutElements.any { it.text.contains("Inherited template title") })
        assertTrue(deck.slides[1].layoutElements.any { it.text.contains("Explicitly positioned heading") })
        assertTrue(deck.slides[1].layoutElements.any { it.image != null })
        assertTrue(deck.slides[1].speakerNotes.orEmpty().contains("Speaker note verification"))
    }

    @Test
    fun `real Excel fixture retains sparse rows and multiple sheets`() {
        val doc = fixture("sparse-sheets.xlsx").use { SpreadsheetEngine.parseXlsx(it) }
        assertEquals(listOf("Sparse Rows", "Second Sheet"), doc.sheets.map { it.name })
        assertEquals(listOf(1, 5, 7), doc.sheets.first().rowNumbers)
        assertEquals("42", doc.sheets.first().rows[1][1])
    }

    @Test
    fun `real EPUB CSV and UTF16 files use intended engines`() {
        val book = fixture("spine-order.epub").use { EpubDocumentEngine.parse(it) }
        assertEquals("Viewer EPUB test", book.title)
        assertEquals("Chapter two shown first", book.chapters.first().title)
        val csv = fixture("quoted.csv").use { SpreadsheetEngine.parseCsv(it) }
        assertEquals("A, B", csv.sheets.first().rows[1][0])
        assertEquals("  Leading space", csv.sheets.first().rows[3][0])
        val text = fixture("utf16.txt").use { TextPreviewEngine.parse(it) }
        assertEquals("UTF-16LE", text.encoding)
        assertTrue(text.lines.any { it.text == "नमस्ते" })
    }

    private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            entries.forEach { (path, data) ->
                zos.putNextEntry(ZipEntry(path))
                zos.write(data)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
