package com.example.pdf

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.PdfRendererPreV
import android.graphics.pdf.RenderParams
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.os.ext.SdkExtensions
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import androidx.annotation.RequiresApi
import androidx.annotation.RequiresExtension
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure-Kotlin progressive window calculator for multi-page PDF rendering.
 * Keeps only the visible page(s) and immediate neighbors (n-1, n+1) resident in memory,
 * capped at [maxResident] pages even when zoomed out.
 */
object ProgressivePageWindow {

    fun computeKeepPages(
        firstVisible: Int,
        lastVisible: Int,
        totalPages: Int,
        neighborRadius: Int = 1,
        maxResident: Int = 5,
    ): Set<Int> {
        if (totalPages <= 0) return emptySet()
        val safeFirst = firstVisible.coerceIn(0, totalPages - 1)
        val safeLast = lastVisible.coerceIn(safeFirst, totalPages - 1)

        val rawStart = (safeFirst - neighborRadius).coerceAtLeast(0)
        val rawEnd = (safeLast + neighborRadius).coerceAtMost(totalPages - 1)
        val candidates = (rawStart..rawEnd).toList()

        if (candidates.size <= maxResident) {
            return candidates.toSet()
        }

        val center = (safeFirst + safeLast) / 2.0
        return candidates
            .sortedWith(compareBy<Int> { abs(it - center) }.thenBy { it })
            .take(maxResident)
            .toSet()
    }

    fun computeEvictions(
        cachedPages: Set<Int>,
        keepPages: Set<Int>,
    ): Set<Int> {
        return cachedPages - keepPages
    }

    fun orderedRenderQueue(
        firstVisible: Int,
        lastVisible: Int,
        keepPages: Set<Int>,
        alreadyCached: Set<Int>,
    ): List<Int> {
        val center = (firstVisible + lastVisible) / 2.0
        return keepPages
            .filter { it !in alreadyCached }
            .sortedWith(
                compareBy<Int> { page ->
                    when {
                        page in firstVisible..lastVisible -> 0
                        page > lastVisible -> 1 // prefetch forward neighbor before backward
                        else -> 2
                    }
                }.thenBy { abs(it - center) },
            )
    }
}

sealed interface PdfOpenStatus {
    data object Loading : PdfOpenStatus
    data object Ready : PdfOpenStatus
    data class PasswordRequired(
        val isSubmitting: Boolean = false,
        val errorMessage: String? = null,
        val supportsNativeUnlock: Boolean = true,
    ) : PdfOpenStatus
    data class Error(val message: String) : PdfOpenStatus
}

/**
 * Pure-Kotlin helper that maps PdfRenderer open failures into [PdfOpenStatus].
 * Note: Android's PdfRenderer throws SecurityException for missing/wrong passwords
 * (and unsupported security handlers), whereas corrupt/unreadable PDFs throw IOException.
 */
object PdfOpenFailureClassifier {
    fun classifyRendererFailure(
        throwable: Throwable,
        attemptedPassword: Boolean,
        supportsNativeUnlock: Boolean,
    ): PdfOpenStatus {
        return when (throwable) {
            is SecurityException -> {
                val inlineError = when {
                    !supportsNativeUnlock ->
                        "This Android version does not support unlocking password-protected PDFs natively (requires Android 11+ with PDF extension or Android 15+)."
                    attemptedPassword ->
                        "Incorrect password. Please try again."
                    else -> null
                }
                PdfOpenStatus.PasswordRequired(
                    isSubmitting = false,
                    errorMessage = inlineError,
                    supportsNativeUnlock = supportsNativeUnlock,
                )
            }
            is IOException -> PdfOpenStatus.Error(
                throwable.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Corrupted or unreadable PDF document.",
            )
            else -> PdfOpenStatus.Error(
                throwable.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Unsupported or corrupted PDF document.",
            )
        }
    }
}

data class PdfRasterPlan(val widthPx: Int, val maxResident: Int)

/** Conservative bitmap budgeting: fit every visible page before allowing neighbor prefetch. */
object PdfRasterBudget {
    fun plan(desiredWidthPx: Int, memoryClassMb: Int, visiblePageCount: Int = 1): PdfRasterPlan {
        val budgetBytes = (memoryClassMb.coerceAtLeast(32).toLong() * 1024 * 1024 / 4)
            .coerceIn(8L * 1024 * 1024, 64L * 1024 * 1024)
        val visible = visiblePageCount.coerceAtLeast(1)
        val slots = visible.toLong() + 1L // one replacement bitmap in flight
        val perPageBytes = budgetBytes / slots
        fun worstPageBytes(width: Int): Long =
            width.toLong() * (width / 0.45f).roundToInt().coerceIn(320, 3072) * 4L

        // The minimum raster height is 320 px even for small widths. Lower the
        // resolution rather than permanently dropping a visible page.
        val safeWidth = minOf(
            sqrt(perPageBytes / 4.0 * 0.45).toInt(),
            (perPageBytes / (320L * 4L)).toInt(),
        ).coerceAtLeast(1)
        var width = minOf(desiredWidthPx.coerceIn(540, 2048), safeWidth)
        while (width > 1 && worstPageBytes(width) > perPageBytes) width--
        val resident = (budgetBytes / worstPageBytes(width) - 1L)
            .coerceIn(visible.toLong(), maxOf(5, visible).toLong()).toInt()
        return PdfRasterPlan(width, resident)
    }
}

/** Failures are specific to the requested raster tier, not the whole page. */
data class PdfPageRenderError(val message: String, val attemptedWidthPx: Int) {
    fun blocks(targetWidthPx: Int): Boolean = abs(attemptedWidthPx - targetWidthPx) <= 64
}

data class RenderedPageEntry(
    val bitmap: Bitmap,
    val renderWidthPx: Int,
)

data class PdfSessionState(
    val status: PdfOpenStatus = PdfOpenStatus.Loading,
    val pageCount: Int = 0,
    val defaultAspectRatio: Float = 612f / 792f,
    val pageAspectRatios: Map<Int, Float> = emptyMap(),
    val bitmaps: Map<Int, RenderedPageEntry> = emptyMap(),
    val pageErrors: Map<Int, PdfPageRenderError> = emptyMap(),
    val lastRenderMs: Long = 0L,
    val totalRenders: Int = 0,
    val isClosed: Boolean = false,
) {
    val isLoading: Boolean
        get() = status is PdfOpenStatus.Loading

    val isReady: Boolean
        get() = status is PdfOpenStatus.Ready

    val passwordPrompt: PdfOpenStatus.PasswordRequired?
        get() = status as? PdfOpenStatus.PasswordRequired

    val errorMessage: String?
        get() = (status as? PdfOpenStatus.Error)?.message

    val cachedPageNumbersOneBased: List<Int>
        get() = bitmaps.keys.map { it + 1 }.sorted()

    val cachedMemoryBytes: Long
        get() = bitmaps.values.sumOf { it.bitmap.allocationByteCount.toLong() }
}

private interface NativePdfBackend {
    val pageCount: Int
    fun readPageAspectRatio(pageIndex: Int): Float
    fun renderPage(pageIndex: Int, targetWidthPx: Int): Pair<Bitmap, Float>
    fun close()
}

private class StandardPdfRendererBackend(
    private val renderer: PdfRenderer,
) : NativePdfBackend {
    override val pageCount: Int
        get() = renderer.pageCount

    override fun readPageAspectRatio(pageIndex: Int): Float {
        return renderer.openPage(pageIndex).use { page ->
            if (page.height > 0) (page.width.toFloat() / page.height.toFloat()).coerceIn(0.45f, 2.2f)
            else 612f / 792f
        }
    }

    override fun renderPage(pageIndex: Int, targetWidthPx: Int): Pair<Bitmap, Float> {
        return renderer.openPage(pageIndex).use { page ->
            val ratio = if (page.height > 0) {
                (page.width.toFloat() / page.height.toFloat()).coerceIn(0.45f, 2.2f)
            } else {
                612f / 792f
            }
            val renderH = (targetWidthPx / ratio).roundToInt().coerceIn(320, 3072)
            val bitmap = Bitmap.createBitmap(targetWidthPx, renderH, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap to ratio
            } catch (e: Throwable) { bitmap.recycle(); throw e }
        }
    }

    override fun close() {
        renderer.close()
    }
}

@RequiresApi(Build.VERSION_CODES.R)
@RequiresExtension(extension = Build.VERSION_CODES.S, version = 13)
private class PreVPdfRendererBackend(
    private val renderer: PdfRendererPreV,
) : NativePdfBackend {
    override val pageCount: Int
        get() = renderer.pageCount

    override fun readPageAspectRatio(pageIndex: Int): Float {
        return renderer.openPage(pageIndex).use { page ->
            if (page.height > 0) (page.width.toFloat() / page.height.toFloat()).coerceIn(0.45f, 2.2f)
            else 612f / 792f
        }
    }

    override fun renderPage(pageIndex: Int, targetWidthPx: Int): Pair<Bitmap, Float> {
        return renderer.openPage(pageIndex).use { page ->
            val ratio = if (page.height > 0) {
                (page.width.toFloat() / page.height.toFloat()).coerceIn(0.45f, 2.2f)
            } else {
                612f / 792f
            }
            val renderH = (targetWidthPx / ratio).roundToInt().coerceIn(320, 3072)
            val bitmap = Bitmap.createBitmap(targetWidthPx, renderH, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(Color.WHITE)
                val renderParams = RenderParams.Builder(RenderParams.RENDER_MODE_FOR_DISPLAY).build()
                page.render(bitmap, null, null, renderParams)
                bitmap to ratio
            } catch (e: Throwable) { bitmap.recycle(); throw e }
        }
    }

    override fun close() {
        renderer.close()
    }
}

/**
 * Thread-safe native [PdfRenderer] session with progressive n±1 window rasterization,
 * native password-protected PDF unlocking via [LoadParams], and deterministic cleanup on [close].
 */
class PdfDocumentSession(
    private val context: Context,
    private val uriString: String?,
    private val localFilePath: String?,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val renderMutex = Mutex()

    private var fileDescriptor: ParcelFileDescriptor? = null
    private var backend: NativePdfBackend? = null
    private var currentWindowJob: Job? = null
    private val memoryClassMb = (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.memoryClass ?: 128
    private data class WindowRequest(val first: Int, val last: Int, val width: Int, val zoom: Float)
    private var lastWindow: WindowRequest? = null

    private val _state = MutableStateFlow(PdfSessionState())
    val state: StateFlow<PdfSessionState> = _state.asStateFlow()

    private fun supportsNativePasswordUnlock(): Boolean {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM -> true
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13
            else -> false
        }
    }

    private suspend fun openParcelFileDescriptor(): ParcelFileDescriptor {
        val uri = uriString?.let(Uri::parse)
        if (uri == null || uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri?.path ?: localFilePath ?: throw IOException("No valid PDF file location provided.")
            val file = File(path)
            if (!file.isFile || !file.canRead()) throw IOException("This PDF file is no longer accessible.")
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }
        val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw IOException("Could not open PDF file descriptor.")
        // PdfRenderer requires a seekable descriptor. Some SAF providers return a pipe.
        try {
            Os.lseek(descriptor.fileDescriptor, 0L, OsConstants.SEEK_CUR)
            return descriptor
        } catch (_: ErrnoException) {
            // Copy only the non-seekable stream into private, temporary storage.
        }
        val temp = try {
            File.createTempFile("pdf-preview-", ".pdf", context.cacheDir)
        } catch (e: Exception) {
            descriptor.close()
            throw e
        }
        try {
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > 512L * 1024 * 1024) throw IOException("PDF exceeds the 512 MB temporary preview limit.")
                        output.write(buffer, 0, count)
                    }
                }
            }
            return ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
        } finally {
            // Android retains the opened descriptor even after unlinking the temporary file.
            temp.delete()
        }
    }

    private fun createNativeBackend(
        pfd: ParcelFileDescriptor,
        password: String?,
    ): NativePdfBackend {
        if (password == null) {
            return StandardPdfRendererBackend(PdfRenderer(pfd))
        }
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM -> {
                val loadParams = LoadParams.Builder().setPassword(password).build()
                StandardPdfRendererBackend(PdfRenderer(pfd, loadParams))
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13 -> {
                val loadParams = LoadParams.Builder().setPassword(password).build()
                PreVPdfRendererBackend(PdfRendererPreV(pfd, loadParams))
            }
            else -> throw SecurityException("Native PDF password unlock requires Android 11+ (SDK ext 13) or Android 15+.")
        }
    }

    suspend fun open(password: String? = null) = withContext(Dispatchers.IO) {
        val supportsUnlock = supportsNativePasswordUnlock()
        if (password != null) {
            _state.update { current ->
                if (current.isClosed) current
                else current.copy(
                    status = PdfOpenStatus.PasswordRequired(
                        isSubmitting = true,
                        errorMessage = null,
                        supportsNativeUnlock = supportsUnlock,
                    ),
                )
            }
        }

        renderMutex.withLock {
            if (_state.value.isClosed) return@withLock

            // Close any previous descriptor/backend before attempting open/retry
            releaseHandlesLocked()

            // Isolate FD open from PdfRenderer so SAF URI permission SecurityExceptions
            // are not misclassified as password-protected PDF prompts.
            val pfd = try {
                openParcelFileDescriptor()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: SecurityException) {
                _state.value = PdfSessionState(
                    status = PdfOpenStatus.Error(
                        "Storage permission for this PDF is no longer granted. Re-open it from the file browser.",
                    ),
                )
                return@withLock
            } catch (e: Exception) {
                _state.value = PdfSessionState(
                    status = PdfOpenStatus.Error(
                        e.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "Unable to access PDF file.",
                    ),
                )
                return@withLock
            }

            try {
                val nativeBackend = createNativeBackend(pfd, password)
                val count = nativeBackend.pageCount
                if (count <= 0) {
                    nativeBackend.close()
                    pfd.close()
                    throw IOException("PDF contains 0 pages.")
                }

                // Measure page 0 ratio cleanly without rasterizing any bitmap
                val firstRatio = nativeBackend.readPageAspectRatio(0)

                fileDescriptor = pfd
                backend = nativeBackend

                _state.value = PdfSessionState(
                    status = PdfOpenStatus.Ready,
                    pageCount = count,
                    defaultAspectRatio = firstRatio,
                    pageAspectRatios = mapOf(0 to firstRatio),
                )
            } catch (e: Throwable) {
                try {
                    pfd.close()
                } catch (_: Exception) {
                }
                val failureStatus = PdfOpenFailureClassifier.classifyRendererFailure(
                    throwable = e,
                    attemptedPassword = password != null,
                    supportsNativeUnlock = supportsUnlock,
                )
                _state.value = PdfSessionState(status = failureStatus)
            }
        }
    }

    fun unlockWithPassword(password: String) {
        if (_state.value.isClosed) return
        scope.launch {
            open(password = password)
        }
    }

    fun clearPasswordError() {
        _state.update { current ->
            val prompt = current.status as? PdfOpenStatus.PasswordRequired ?: return@update current
            if (prompt.errorMessage == null) current
            else current.copy(status = prompt.copy(errorMessage = null))
        }
    }

    /**
     * Updates the active visible range, evicts any out-of-window bitmaps immediately,
     * and rasterizes only missing/stale pages inside the n±1 window.
     */
    fun updateVisibleWindow(
        firstVisible: Int,
        lastVisible: Int,
        viewportWidthPx: Int,
        zoomScale: Float,
    ) {
        val currentState = _state.value
        if (currentState.isClosed || !currentState.isReady || currentState.pageCount <= 0) return

        lastWindow = WindowRequest(firstVisible, lastVisible, viewportWidthPx, zoomScale)

        // Quantize render width so smooth pinch gestures don't thrash bitmap allocations
        val zoomTier = when {
            zoomScale >= 1.85f -> 2.0f
            zoomScale >= 1.35f -> 1.5f
            else -> 1.0f
        }
        val requestedWidth = (viewportWidthPx.coerceIn(480, 1440) * zoomTier)
            .roundToInt()
            .coerceIn(540, 2048)
        val safeFirst = firstVisible.coerceIn(0, currentState.pageCount - 1)
        val safeLast = lastVisible.coerceIn(safeFirst, currentState.pageCount - 1)
        val plan = PdfRasterBudget.plan(requestedWidth, memoryClassMb, safeLast - safeFirst + 1)
        val targetWidth = plan.widthPx

        val keepPages = ProgressivePageWindow.computeKeepPages(
            firstVisible = firstVisible,
            lastVisible = lastVisible,
            totalPages = currentState.pageCount,
            neighborRadius = 1,
            maxResident = plan.maxResident,
        )

        // Cancel the outgoing queue before pruning. Drop oversized stale rasters
        // when the visible set grows so a downscale is not blocked by old allocations.
        currentWindowJob?.cancel()
        _state.update { state ->
            state.copy(
                bitmaps = state.bitmaps.filter { (page, entry) ->
                    page in keepPages && entry.renderWidthPx <= targetWidth + 64
                },
                pageErrors = state.pageErrors.filter { (page, error) ->
                    page in keepPages && error.blocks(targetWidth)
                },
            )
        }

        val freshCached = _state.value.bitmaps
            .filterValues { abs(it.renderWidthPx - targetWidth) <= 64 }
            .keys

        val queue = ProgressivePageWindow.orderedRenderQueue(
            firstVisible = firstVisible,
            lastVisible = lastVisible,
            keepPages = keepPages,
            alreadyCached = freshCached + _state.value.pageErrors.keys,
        )
        if (queue.isEmpty()) return
        currentWindowJob = scope.launch {
            for (pageIndex in queue) {
                if (_state.value.isClosed) break
                renderSinglePage(pageIndex, targetWidth, keepPages)
            }
        }
    }

    fun retryPage(pageIndex: Int) {
        _state.update { it.copy(pageErrors = it.pageErrors - pageIndex) }
        val window = lastWindow ?: return
        updateVisibleWindow(window.first, window.last, window.width, window.zoom)
    }

    private suspend fun renderSinglePage(
        pageIndex: Int,
        targetWidthPx: Int,
        keepPages: Set<Int>,
    ) {
        renderMutex.withLock {
            val activeBackend = backend ?: return
            if (_state.value.isClosed || pageIndex !in 0 until activeBackend.pageCount) return
            if (pageIndex !in keepPages) return

            val existing = _state.value.bitmaps[pageIndex]
            if (existing != null && abs(existing.renderWidthPx - targetWidthPx) <= 64) return

            val startMs = SystemClock.elapsedRealtime()
            try {
                val (bitmap, ratio) = activeBackend.renderPage(pageIndex, targetWidthPx)
                // Do not publish a bitmap from a cancelled/outdated visible window.
                try { currentCoroutineContext().ensureActive() } catch (e: kotlinx.coroutines.CancellationException) {
                    bitmap.recycle()
                    throw e
                }
                val renderW = targetWidthPx

                val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)

                _state.update { s ->
                    if (s.isClosed) {
                        bitmap.recycle()
                        s
                    } else {
                        val updatedBitmaps = s.bitmaps
                            .filterKeys { it in keepPages }
                            .toMutableMap()
                        updatedBitmaps[pageIndex] = RenderedPageEntry(bitmap, renderW)
                        s.copy(
                            bitmaps = updatedBitmaps,
                            pageErrors = s.pageErrors - pageIndex,
                            pageAspectRatios = s.pageAspectRatios + (pageIndex to ratio),
                            lastRenderMs = elapsed,
                            totalRenders = s.totalRenders + 1,
                        )
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: OutOfMemoryError) {
                currentCoroutineContext().ensureActive()
                _state.update { state -> if (state.isClosed) state else state.copy(
                    pageErrors = state.pageErrors + (pageIndex to PdfPageRenderError("Not enough memory. Zoom out and retry.", targetWidthPx)),
                ) }
            } catch (_: Exception) {
                currentCoroutineContext().ensureActive()
                _state.update { state -> if (state.isClosed) state else state.copy(
                    pageErrors = state.pageErrors + (pageIndex to PdfPageRenderError("This page could not be rendered.", targetWidthPx)),
                ) }
            }
        }
    }

    private fun releaseHandlesLocked() {
        try {
            backend?.close()
        } catch (_: Exception) {
        }
        try {
            fileDescriptor?.close()
        } catch (_: Exception) {
        }
        backend = null
        fileDescriptor = null
    }

    /**
     * Releases all cached page bitmaps, closes the native renderer, and closes [ParcelFileDescriptor].
     */
    fun close() {
        currentWindowJob?.cancel()
        // Clear state references immediately so Compose stops drawing bitmaps
        _state.update {
            it.copy(
                bitmaps = emptyMap(),
                pageErrors = emptyMap(),
                isClosed = true,
            )
        }
        scope.launch {
            renderMutex.withLock {
                releaseHandlesLocked()
            }
            scope.cancel()
        }
    }
}

