package com.example

import com.example.data.FileRepository
import com.example.model.FormatCategory
import com.example.pdf.PdfOpenFailureClassifier
import com.example.pdf.PdfOpenStatus
import com.example.pdf.ProgressivePageWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ExampleUnitTest {

    @Test
    fun `progressive window keeps only visible page and immediate neighbors on 60 page pdf`() {
        // Viewing page 1 (index 0) of a 60-page PDF -> keep {0, 1}
        val startWindow = ProgressivePageWindow.computeKeepPages(
            firstVisible = 0,
            lastVisible = 0,
            totalPages = 60,
        )
        assertEquals(setOf(0, 1), startWindow)

        // Scrolling to page 30 (index 29) -> keep only {28, 29, 30}
        val midWindow = ProgressivePageWindow.computeKeepPages(
            firstVisible = 29,
            lastVisible = 29,
            totalPages = 60,
        )
        assertEquals(setOf(28, 29, 30), midWindow)

        // Evictions drop previously rendered pages immediately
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
    fun `file classification and byte formatting`() {
        assertEquals(FormatCategory.PDFS, FileRepository.classifyCategory("PDF", "application/pdf"))
        assertEquals(FormatCategory.SHEETS, FileRepository.classifyCategory("XLSX", ""))
        assertEquals(FormatCategory.IMAGES, FileRepository.classifyCategory("HEIC", "image/heic"))
        assertEquals("4.0 MB", FileRepository.formatBytes(4L * 1024L * 1024L))
        assertEquals("512 KB", FileRepository.formatBytes(512L * 1024L))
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
}

