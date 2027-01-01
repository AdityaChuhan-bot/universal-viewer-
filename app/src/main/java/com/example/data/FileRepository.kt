package com.example.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.model.BrowserFolder
import com.example.model.FidelityLevel
import com.example.model.FormatCategory
import com.example.model.StorageVolume
import com.example.model.ViewerFileItem
import com.example.model.ViewerKind
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SafDirectoryListing(
    val folders: List<BrowserFolder>,
    val files: List<ViewerFileItem>,
    val isAccessible: Boolean = true,
)

object FileRepository {

    private val shortDateFormat = SimpleDateFormat("MMM d", Locale.US)

    fun getAvailableStorageLabel(): String {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val freeGb = stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
            String.format(Locale.US, "%.1f GB FREE · LOCAL", freeGb)
        } catch (_: Exception) {
            "LOCAL STORAGE"
        }
    }

    fun computeCacheSizeBytes(context: Context): Long {
        return directorySizeBytes(context.cacheDir)
    }

    fun clearCacheDir(context: Context): Long {
        val before = directorySizeBytes(context.cacheDir)
        context.cacheDir.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
        val after = directorySizeBytes(context.cacheDir)
        return (before - after).coerceAtLeast(0L)
    }

    private fun directorySizeBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { f ->
            if (f.isFile) total += f.length()
        }
        return total
    }

    /**
     * Lightweight read-only accessibility check for a file reference (SAF content URI or local file).
     */
    fun checkFileAccessible(context: Context, file: ViewerFileItem): Boolean {
        if (file.uriString != null) {
            val uri = runCatching { Uri.parse(file.uriString) }.getOrNull() ?: return false
            if (uri.scheme.equals("file", ignoreCase = true)) {
                val path = uri.path ?: return false
                return File(path).let { it.exists() && it.canRead() }
            }
            return try {
                context.contentResolver.openInputStream(uri)?.use { true } ?: false
            } catch (_: Exception) {
                false
            }
        }
        if (file.localFilePath != null) {
            val local = File(file.localFilePath)
            return local.exists() && local.canRead()
        }
        return false
    }

    /**
     * Reads real subfolders and real files inside any SAF granted tree URI + document ID.
     */
    fun listSafDirectory(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        parentFolderId: String,
    ): SafDirectoryListing {
        val folders = mutableListOf<BrowserFolder>()
        val files = mutableListOf<ViewerFileItem>()

        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )

        var accessible = false
        try {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                accessible = true
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "Unnamed" else "Unnamed"
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                    val sizeBytes = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                    val lastMod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                    val dateLabel = formatDate(lastMod)

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        folders.add(
                            BrowserFolder(
                                id = "saf_dir_${treeUri.hashCode()}_${docId.hashCode()}",
                                name = name,
                                itemCount = -1,
                                dateLabel = dateLabel,
                                lastModifiedMillis = lastMod,
                                volume = StorageVolume.SAF_FOLDERS,
                                parentId = parentFolderId,
                                safTreeUri = treeUri.toString(),
                                safDocumentId = docId,
                                isAccessible = true,
                            ),
                        )
                    } else {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        files.add(
                            buildFileItem(
                                uriString = docUri.toString(),
                                localFilePath = null,
                                displayName = name,
                                mimeType = mime,
                                sizeBytes = sizeBytes,
                                lastModifiedMillis = lastMod,
                                folderId = parentFolderId,
                            ),
                        )
                    }
                }
            }
        } catch (_: Exception) {
            accessible = false
        }

        return SafDirectoryListing(
            folders = folders.sortedBy { it.name.lowercase(Locale.US) },
            files = files,
            isAccessible = accessible,
        )
    }

    fun fromDocumentUri(
        context: Context,
        uri: Uri,
        explicitMimeType: String? = null,
    ): ViewerFileItem {
        var displayName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "Document" } ?: "Document"
        var sizeBytes = 0L
        var lastModified = System.currentTimeMillis()
        var localPath: String? = null

        if (uri.scheme.equals("file", ignoreCase = true)) {
            val file = uri.path?.let { File(it) }
            if (file != null) {
                displayName = file.name.ifBlank { displayName }
                sizeBytes = if (file.exists()) file.length() else 0L
                lastModified = if (file.exists()) file.lastModified() else lastModified
                localPath = file.absolutePath
            }
        } else {
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                        if (nameIdx >= 0) {
                            displayName = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: displayName
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx)
                        }
                        if (modIdx >= 0 && !cursor.isNull(modIdx)) {
                            lastModified = cursor.getLong(modIdx)
                        }
                    }
                }
            } catch (_: Exception) {
                displayName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { displayName } ?: displayName
            }
        }

        val providerMime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        val mime = listOf(providerMime, explicitMimeType).firstOrNull {
            !it.isNullOrBlank() && it != "*/*" && it != "application/octet-stream"
        }.orEmpty()

        return buildFileItem(
            uriString = uri.toString(),
            localFilePath = localPath,
            displayName = displayName,
            mimeType = mime,
            sizeBytes = sizeBytes,
            lastModifiedMillis = lastModified,
            folderId = "saf_imports",
            openedAtMillis = System.currentTimeMillis(),
        )
    }

    fun fromPersistedRecent(
        record: PersistedRecentFile,
        isAccessible: Boolean,
    ): ViewerFileItem {
        val lowerMime = record.mimeType.orEmpty().lowercase(Locale.US)
        val ext = extractExtension(record.name, lowerMime).takeUnless { it == "FILE" } ?: record.extension.uppercase(Locale.US)
        val viewerKind = resolveViewerKind(ext, lowerMime)
        val fidelity = resolveFidelity(viewerKind, ext)
        return ViewerFileItem(
            id = record.id,
            name = record.name,
            extension = ext,
            mimeType = record.mimeType,
            category = when (viewerKind) {
                ViewerKind.PDF -> FormatCategory.PDFS
                ViewerKind.DOCX -> FormatCategory.DOCUMENTS
                ViewerKind.PPTX -> FormatCategory.SLIDES
                ViewerKind.SPREADSHEET -> FormatCategory.SHEETS
                ViewerKind.IMAGE -> FormatCategory.IMAGES
                ViewerKind.VIDEO -> FormatCategory.VIDEOS
                ViewerKind.AUDIO -> FormatCategory.AUDIO
                ViewerKind.TEXT -> FormatCategory.DOCUMENTS
                ViewerKind.EPUB -> FormatCategory.EBOOKS
                ViewerKind.UNSUPPORTED -> classifyCategory(ext, lowerMime)
            },
            viewerKind = viewerKind,
            fidelity = fidelity,
            sizeLabel = formatBytes(record.sizeBytes),
            sizeBytes = record.sizeBytes,
            dateLabel = formatDate(record.lastModifiedMillis),
            lastModifiedMillis = record.lastModifiedMillis,
            openedAtMillis = record.openedAtMillis,
            timeAgoLabel = formatRelativeTime(record.openedAtMillis.takeIf { it > 0L } ?: record.lastModifiedMillis),
            isPinned = record.isPinned,
            folderId = "saf_imports",
            volume = StorageVolume.RECENTS,
            uriString = record.uriString,
            localFilePath = record.localFilePath,
            totalPages = record.totalPages,
            lastPage = record.lastPage,
            cacheSubtitle = engineSubtitle(viewerKind, ext),
            isAccessible = isAccessible,
        )
    }

    fun toPersistedRecent(item: ViewerFileItem): PersistedRecentFile {
        return PersistedRecentFile(
            id = item.id,
            uriString = item.uriString,
            localFilePath = item.localFilePath,
            name = item.name,
            extension = item.extension,
            mimeType = item.mimeType,
            sizeBytes = item.sizeBytes,
            lastModifiedMillis = item.lastModifiedMillis,
            openedAtMillis = item.openedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis(),
            isPinned = item.isPinned,
            lastPage = item.lastPage,
            totalPages = item.totalPages,
        )
    }

    fun buildFileItem(
        uriString: String?,
        localFilePath: String?,
        displayName: String,
        mimeType: String,
        sizeBytes: Long,
        lastModifiedMillis: Long,
        folderId: String,
        openedAtMillis: Long = 0L,
    ): ViewerFileItem {
        val lowerMime = mimeType.lowercase(Locale.US)
        val ext = extractExtension(displayName, lowerMime)
        val viewerKind = resolveViewerKind(ext, lowerMime)
        val category = when (viewerKind) {
            ViewerKind.PDF -> FormatCategory.PDFS
            ViewerKind.DOCX -> FormatCategory.DOCUMENTS
            ViewerKind.PPTX -> FormatCategory.SLIDES
            ViewerKind.SPREADSHEET -> FormatCategory.SHEETS
            ViewerKind.IMAGE -> FormatCategory.IMAGES
            ViewerKind.VIDEO -> FormatCategory.VIDEOS
                ViewerKind.AUDIO -> FormatCategory.AUDIO
                ViewerKind.TEXT -> FormatCategory.DOCUMENTS
                ViewerKind.EPUB -> FormatCategory.EBOOKS
            ViewerKind.UNSUPPORTED -> classifyCategory(ext, lowerMime)
        }
        val fidelity = resolveFidelity(viewerKind, ext)
        val stableId = "doc_${(uriString ?: localFilePath ?: displayName).hashCode()}"

        return ViewerFileItem(
            id = stableId,
            name = displayName,
            extension = ext,
            mimeType = mimeType.ifBlank { null },
            category = category,
            viewerKind = viewerKind,
            fidelity = fidelity,
            sizeLabel = formatBytes(sizeBytes),
            sizeBytes = sizeBytes,
            dateLabel = formatDate(lastModifiedMillis),
            lastModifiedMillis = lastModifiedMillis,
            openedAtMillis = openedAtMillis,
            timeAgoLabel = if (openedAtMillis > 0L) formatRelativeTime(openedAtMillis) else formatDate(lastModifiedMillis),
            isPinned = false,
            folderId = folderId,
            volume = StorageVolume.SAF_FOLDERS,
            uriString = uriString,
            localFilePath = localFilePath,
            totalPages = 1,
            lastPage = 1,
            cacheSubtitle = engineSubtitle(viewerKind, ext),
            isAccessible = true,
        )
    }

    fun extractExtension(displayName: String, lowerMime: String): String {
        val fromName = displayName.substringAfterLast('.', "")
            .takeIf { it.isNotBlank() && it != displayName && it.length <= 10 }
            ?.uppercase(Locale.US)
        if (fromName != null && resolveViewerKind(fromName, "") != ViewerKind.UNSUPPORTED) return fromName

        return when {
            lowerMime == "application/pdf" -> "PDF"
            lowerMime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "DOCX"
            lowerMime == "application/vnd.openxmlformats-officedocument.presentationml.presentation" -> "PPTX"
            lowerMime == "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "XLSX"
            lowerMime == "application/vnd.ms-excel" -> "XLS"
            lowerMime == "text/csv" || lowerMime == "text/comma-separated-values" -> "CSV"
            lowerMime == "image/jpeg" -> "JPG"
            lowerMime == "image/png" -> "PNG"
            lowerMime == "image/webp" -> "WEBP"
            lowerMime == "image/heic" -> "HEIC"
            lowerMime == "image/heif" -> "HEIF"
            lowerMime == "video/mp4" -> "MP4"
            lowerMime == "video/quicktime" -> "MOV"
            lowerMime in setOf("audio/mpeg", "audio/mp3") -> "MP3"
            lowerMime in setOf("audio/mp4", "audio/x-m4a") -> "M4A"
            lowerMime in setOf("audio/flac", "audio/x-flac") -> "FLAC"
            lowerMime in setOf("audio/wav", "audio/x-wav", "audio/wave") -> "WAV"
            lowerMime == "audio/ogg" || lowerMime == "application/ogg" -> "OGG"
            lowerMime == "audio/aac" -> "AAC"
            lowerMime == "video/x-matroska" -> "MKV"
            lowerMime == "video/webm" -> "WEBM"
            lowerMime == "video/3gpp" -> "3GP"
            lowerMime == "application/epub+zip" -> "EPUB"
            lowerMime == "application/json" -> "JSON"
            lowerMime in setOf("application/xml", "text/xml") -> "XML"
            lowerMime == "text/markdown" -> "MD"
            lowerMime == "text/plain" -> "TXT"
            lowerMime.startsWith("image/") -> lowerMime.substringAfter("image/").uppercase(Locale.US)
            lowerMime.startsWith("video/") -> lowerMime.substringAfter("video/").uppercase(Locale.US)
            else -> fromName ?: "FILE"
        }
    }

    fun resolveViewerKind(ext: String, lowerMime: String): ViewerKind {
        val upperExt = ext.uppercase(Locale.US)
        val mime = lowerMime.lowercase(Locale.US)
        val extensionKind = when (upperExt) {
            "PDF" -> ViewerKind.PDF
            "DOCX" -> ViewerKind.DOCX
            "PPTX" -> ViewerKind.PPTX
            "XLSX", "XLS", "CSV" -> ViewerKind.SPREADSHEET
            "JPG", "JPEG", "PNG", "WEBP", "HEIC", "HEIF", "GIF", "BMP" -> ViewerKind.IMAGE
            "MP4", "MOV", "MKV", "WEBM", "3GP", "M4V" -> ViewerKind.VIDEO
            "MP3", "M4A", "WAV", "FLAC", "OGG", "OPUS", "AAC" -> ViewerKind.AUDIO
            "EPUB" -> ViewerKind.EPUB
            "TXT", "MD", "MARKDOWN", "JSON", "XML", "LOG", "INI", "YAML", "YML", "HTML", "HTM", "CSS", "JS", "KT", "JAVA", "PY" -> ViewerKind.TEXT
            else -> null
        }
        return extensionKind ?: when (mime) {
            "application/pdf" -> ViewerKind.PDF
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> ViewerKind.DOCX
            "application/vnd.openxmlformats-officedocument.presentationml.presentation" -> ViewerKind.PPTX
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.ms-excel",
            "text/csv", "text/comma-separated-values" -> ViewerKind.SPREADSHEET
            "image/jpeg", "image/png", "image/webp", "image/heic", "image/heif", "image/gif", "image/bmp", "image/x-ms-bmp" -> ViewerKind.IMAGE
            "video/mp4", "video/quicktime", "video/x-matroska", "video/webm", "video/3gpp" -> ViewerKind.VIDEO
            "audio/mpeg", "audio/mp3", "audio/mp4", "audio/x-m4a", "audio/flac", "audio/x-flac", "audio/wav", "audio/x-wav", "audio/wave", "audio/ogg", "application/ogg", "audio/aac", "audio/opus" -> ViewerKind.AUDIO
            "application/epub+zip" -> ViewerKind.EPUB
            "text/plain", "text/markdown", "application/json", "application/xml", "text/xml", "text/html", "text/css", "application/javascript", "text/javascript", "application/x-yaml", "text/yaml" -> ViewerKind.TEXT
            else -> ViewerKind.UNSUPPORTED
        }
    }

    fun resolveFidelity(viewerKind: ViewerKind, ext: String): FidelityLevel {
        return when (viewerKind) {
            ViewerKind.PDF -> FidelityLevel.FULL
            ViewerKind.IMAGE -> if (ext.equals("GIF", ignoreCase = true)) FidelityLevel.BASIC else FidelityLevel.FULL
            ViewerKind.VIDEO -> if (ext.equals("MP4", ignoreCase = true)) FidelityLevel.FULL else FidelityLevel.PARTIAL
            ViewerKind.AUDIO -> FidelityLevel.PARTIAL
            ViewerKind.EPUB -> FidelityLevel.BASIC
            ViewerKind.TEXT -> if (ext.equals("TXT", ignoreCase = true)) FidelityLevel.FULL else FidelityLevel.BASIC
            ViewerKind.SPREADSHEET -> if (ext.equals("CSV", ignoreCase = true)) FidelityLevel.FULL else FidelityLevel.PARTIAL
            ViewerKind.DOCX -> FidelityLevel.PARTIAL
            ViewerKind.PPTX -> FidelityLevel.PARTIAL
            ViewerKind.UNSUPPORTED -> FidelityLevel.EXCLUDED
        }
    }

    fun engineSubtitle(viewerKind: ViewerKind, ext: String): String {
        return when (viewerKind) {
            ViewerKind.PDF -> "Native PdfRenderer · Read-Only"
            ViewerKind.DOCX -> "Local OOXML Document Reader"
            ViewerKind.PPTX -> "Local OOXML Slide Reader"
            ViewerKind.SPREADSHEET -> when (ext.uppercase(Locale.US)) {
                "CSV" -> "Streaming CSV Table Viewer"
                "XLS" -> "Local BIFF8 Spreadsheet Viewer"
                else -> "Local OOXML Spreadsheet Viewer"
            }
            ViewerKind.IMAGE -> if (ext.equals("GIF", ignoreCase = true)) "GIF still-frame preview" else "Native ImageDecoder · Zoomable"
            ViewerKind.VIDEO -> "Media3 ExoPlayer · Device codecs"
            ViewerKind.AUDIO -> "Media3 ExoPlayer · Local audio"
            ViewerKind.TEXT -> "Text source · Read-only"
            ViewerKind.EPUB -> "EPUB chapter text · Read-only"
            ViewerKind.UNSUPPORTED -> "Unsupported format"
        }
    }

    fun classifyCategory(ext: String, lowerMime: String): FormatCategory {
        val upper = ext.uppercase(Locale.US)
        val mime = lowerMime.lowercase(Locale.US)
        return when {
            upper == "PDF" || mime.contains("pdf") -> FormatCategory.PDFS
            upper in setOf("JPG", "JPEG", "PNG", "WEBP", "HEIC", "HEIF", "GIF", "BMP", "SVG") ||
                mime.startsWith("image/") -> FormatCategory.IMAGES
            upper in setOf("XLS", "XLSX", "CSV", "ODS") ||
                mime.contains("spreadsheet") || mime.contains("excel") || mime.contains("csv") -> FormatCategory.SHEETS
            upper in setOf("PPT", "PPTX", "ODP", "KEY") ||
                mime.contains("presentation") || mime.contains("powerpoint") -> FormatCategory.SLIDES
            upper in setOf("DOC", "DOCX", "TXT", "MD", "RTF", "ODT") ||
                mime.contains("word") || mime.startsWith("text/") -> FormatCategory.DOCUMENTS
            upper in setOf("MP4", "MOV", "MKV", "WEBM", "AVI") ||
                mime.startsWith("video/") -> FormatCategory.VIDEOS
            upper in setOf("MP3", "FLAC", "WAV", "M4A", "OGG", "AAC") ||
                mime.startsWith("audio/") -> FormatCategory.AUDIO
            upper in setOf("EPUB", "MOBI", "AZW3") -> FormatCategory.EBOOKS
            else -> FormatCategory.OTHER
        }
    }

    fun formatDate(millis: Long): String {
        if (millis <= 0L) return "Local"
        return synchronized(shortDateFormat) {
            shortDateFormat.format(Date(millis))
        }
    }

    fun formatRelativeTime(millis: Long): String {
        if (millis <= 0L) return "Local"
        val delta = (System.currentTimeMillis() - millis).coerceAtLeast(0L)
        val minutes = delta / 60_000L
        val hours = minutes / 60L
        val days = hours / 24L
        return when {
            minutes < 1L -> "Just now"
            minutes < 60L -> "${minutes}m ago"
            hours < 24L -> "${hours}h ago"
            days < 7L -> "${days}d ago"
            else -> formatDate(millis)
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.1f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }
}
