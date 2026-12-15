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
import com.example.pdf.SamplePdfGenerator
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SafDirectoryListing(
    val folders: List<BrowserFolder>,
    val files: List<ViewerFileItem>,
)

object FileRepository {

    private val shortDateFormat = SimpleDateFormat("MMM d", Locale.US)

    fun getAvailableStorageLabel(): String {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val freeGb = stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
            String.format(Locale.US, "%.1f GB FREE · LOCAL", freeGb)
        } catch (_: Exception) {
            "68.4 GB FREE · LOCAL"
        }
    }

    val initialFolders: List<BrowserFolder> = listOf(
        BrowserFolder(
            id = "docs",
            name = "Documents",
            itemCount = 3,
            dateLabel = "Dec 14",
            lastModifiedMillis = 1734192000000L,
            volume = StorageVolume.INTERNAL,
        ),
        BrowserFolder(
            id = "dcim",
            name = "DCIM / Camera",
            itemCount = 1,
            dateLabel = "Dec 13",
            lastModifiedMillis = 1734105600000L,
            volume = StorageVolume.INTERNAL,
        ),
        BrowserFolder(
            id = "downloads",
            name = "Downloads",
            itemCount = 2,
            dateLabel = "Dec 12",
            lastModifiedMillis = 1734019200000L,
            volume = StorageVolume.INTERNAL,
        ),
    )

    fun buildInitialFiles(specPdfFile: File? = null): List<ViewerFileItem> {
        val pdfBytes = specPdfFile?.takeIf { it.exists() }?.length() ?: 262_144L
        val pdfSizeLabel = if (specPdfFile != null && specPdfFile.exists()) {
            formatBytes(pdfBytes)
        } else {
            "4.2 MB"
        }

        return listOf(
            ViewerFileItem(
                id = "arch_spec_pdf",
                name = "Architecture_Spec_v3.pdf",
                extension = "PDF",
                mimeType = "application/pdf",
                category = FormatCategory.PDFS,
                fidelity = FidelityLevel.FULL,
                sizeLabel = pdfSizeLabel,
                sizeBytes = pdfBytes,
                dateLabel = "Dec 14",
                lastModifiedMillis = System.currentTimeMillis() - 14 * 60_000L,
                timeAgoLabel = "14m ago",
                isPinned = true,
                folderId = "workspace",
                localFilePath = specPdfFile?.absolutePath,
                totalPages = SamplePdfGenerator.DEFAULT_SPEC_PAGE_COUNT,
                lastPage = 3,
                cacheSubtitle = "Local PdfRenderer · 60 FPS",
            ),
            ViewerFileItem(
                id = "img_4821_heic",
                name = "IMG_4821.HEIC",
                extension = "HEIC",
                mimeType = "image/heic",
                category = FormatCategory.IMAGES,
                fidelity = FidelityLevel.EXCLUDED,
                sizeLabel = "3.8 MB",
                sizeBytes = 3_984_588L,
                dateLabel = "Dec 14",
                lastModifiedMillis = System.currentTimeMillis() - 2 * 3_600_000L,
                timeAgoLabel = "2h ago",
                isPinned = false,
                folderId = "dcim",
            ),
            ViewerFileItem(
                id = "q4_budget_xlsx",
                name = "Q4_Budget_Model.xlsx",
                extension = "XLSX",
                mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                category = FormatCategory.SHEETS,
                fidelity = FidelityLevel.EXCLUDED,
                sizeLabel = "1.4 MB",
                sizeBytes = 1_468_006L,
                dateLabel = "Dec 13",
                lastModifiedMillis = System.currentTimeMillis() - 5 * 3_600_000L,
                timeAgoLabel = "5h ago",
                isPinned = true,
                folderId = "docs",
            ),
            ViewerFileItem(
                id = "brand_lockup_psd",
                name = "Brand_Lockup_Master.psd",
                extension = "PSD",
                mimeType = "image/vnd.adobe.photoshop",
                category = FormatCategory.OTHER,
                fidelity = FidelityLevel.EXCLUDED,
                sizeLabel = "28.6 MB",
                sizeBytes = 29_989_273L,
                dateLabel = "Dec 11",
                lastModifiedMillis = System.currentTimeMillis() - 72 * 3_600_000L,
                timeAgoLabel = "Dec 11",
                isPinned = false,
                folderId = "docs",
            ),
            ViewerFileItem(
                id = "product_review_pptx",
                name = "Product_Review_Q4.pptx",
                extension = "PPTX",
                mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                category = FormatCategory.SLIDES,
                fidelity = FidelityLevel.EXCLUDED,
                sizeLabel = "12.6 MB",
                sizeBytes = 13_212_057L,
                dateLabel = "Dec 12",
                lastModifiedMillis = System.currentTimeMillis() - 48 * 3_600_000L,
                timeAgoLabel = "Dec 12",
                isPinned = false,
                folderId = "workspace",
            ),
            ViewerFileItem(
                id = "designing_data_epub",
                name = "Designing_Data_Systems.epub",
                extension = "EPUB",
                mimeType = "application/epub+zip",
                category = FormatCategory.EBOOKS,
                fidelity = FidelityLevel.EXCLUDED,
                sizeLabel = "3.1 MB",
                sizeBytes = 3_250_585L,
                dateLabel = "Dec 10",
                lastModifiedMillis = System.currentTimeMillis() - 96 * 3_600_000L,
                timeAgoLabel = "Dec 10",
                isPinned = true,
                folderId = "workspace",
            ),
            ViewerFileItem(
                id = "backup_bundle_zip",
                name = "backup_bundle.zip",
                extension = "ZIP",
                mimeType = "application/zip",
                category = FormatCategory.OTHER,
                fidelity = FidelityLevel.EXCLUDED,
                sizeLabel = "184.0 MB",
                sizeBytes = 192_937_984L,
                dateLabel = "Dec 09",
                lastModifiedMillis = System.currentTimeMillis() - 120 * 3_600_000L,
                timeAgoLabel = "Dec 09",
                isPinned = false,
                folderId = "workspace",
            ),
            ViewerFileItem(
                id = "release_notes_docx",
                name = "Release_Notes_v1.docx",
                extension = "DOCX",
                mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                category = FormatCategory.DOCUMENTS,
                fidelity = FidelityLevel.EXCLUDED,
                sizeLabel = "48 KB",
                sizeBytes = 49_152L,
                dateLabel = "Dec 14",
                lastModifiedMillis = System.currentTimeMillis() - 3 * 3_600_000L,
                timeAgoLabel = "3h ago",
                isPinned = false,
                folderId = "docs",
            ),
            ViewerFileItem(
                id = "field_recording_mp4",
                name = "Coast_Timelapse_4K.mp4",
                extension = "MP4",
                mimeType = "video/mp4",
                category = FormatCategory.VIDEOS,
                fidelity = FidelityLevel.EXCLUDED,
                sizeLabel = "64.2 MB",
                sizeBytes = 67_318_579L,
                dateLabel = "Dec 12",
                lastModifiedMillis = System.currentTimeMillis() - 50 * 3_600_000L,
                timeAgoLabel = "2d ago",
                isPinned = false,
                folderId = "downloads",
            ),
            ViewerFileItem(
                id = "ambient_waves_flac",
                name = "Pacific_Surf_Master.flac",
                extension = "FLAC",
                mimeType = "audio/flac",
                category = FormatCategory.AUDIO,
                fidelity = FidelityLevel.EXCLUDED,
                sizeLabel = "22.4 MB",
                sizeBytes = 23_488_102L,
                dateLabel = "Dec 11",
                lastModifiedMillis = System.currentTimeMillis() - 75 * 3_600_000L,
                timeAgoLabel = "3d ago",
                isPinned = false,
                folderId = "downloads",
            ),
        )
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

        try {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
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
                                itemCount = -1, // dynamic subfolder
                                dateLabel = dateLabel,
                                lastModifiedMillis = lastMod,
                                volume = StorageVolume.SAF_FOLDERS,
                                parentId = parentFolderId,
                                safTreeUri = treeUri.toString(),
                                safDocumentId = docId,
                            ),
                        )
                    } else {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        files.add(
                            buildSafFileItem(
                                uri = docUri,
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
            // Provider rejected or revoked permission
        }

        return SafDirectoryListing(
            folders = folders.sortedBy { it.name.lowercase(Locale.US) },
            files = files,
        )
    }

    fun fromDocumentUri(context: Context, uri: Uri): ViewerFileItem {
        var displayName = "Imported_Document"
        var sizeBytes = 0L
        var lastModified = System.currentTimeMillis()
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    if (nameIdx >= 0) {
                        displayName = cursor.getString(nameIdx) ?: displayName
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
            displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Imported_Document"
        }

        val mime = context.contentResolver.getType(uri).orEmpty()
        return buildSafFileItem(
            uri = uri,
            displayName = displayName,
            mimeType = mime,
            sizeBytes = sizeBytes,
            lastModifiedMillis = lastModified,
            folderId = "saf_imports",
        )
    }

    private fun buildSafFileItem(
        uri: Uri,
        displayName: String,
        mimeType: String,
        sizeBytes: Long,
        lastModifiedMillis: Long,
        folderId: String,
    ): ViewerFileItem {
        val lowerMime = mimeType.lowercase(Locale.US)
        val ext = displayName.substringAfterLast('.', "")
            .takeIf { it.isNotBlank() && it != displayName }
            ?.uppercase(Locale.US)
            ?: when {
                lowerMime.contains("pdf") -> "PDF"
                lowerMime.startsWith("image/") -> lowerMime.substringAfter("image/").uppercase(Locale.US)
                lowerMime.startsWith("video/") -> "MP4"
                lowerMime.startsWith("audio/") -> "AUDIO"
                lowerMime.contains("word") -> "DOCX"
                lowerMime.contains("spreadsheet") || lowerMime.contains("excel") -> "XLSX"
                lowerMime.contains("presentation") || lowerMime.contains("powerpoint") -> "PPTX"
                lowerMime.contains("text") -> "TXT"
                else -> "FILE"
            }

        val category = classifyCategory(ext, lowerMime)
        val isPdf = ext == "PDF" || lowerMime == "application/pdf"
        val fidelity = if (isPdf) FidelityLevel.FULL else FidelityLevel.EXCLUDED

        return ViewerFileItem(
            id = "saf_${uri.toString().hashCode()}",
            name = displayName,
            extension = ext,
            mimeType = mimeType.ifBlank { null },
            category = category,
            fidelity = fidelity,
            sizeLabel = formatBytes(sizeBytes),
            sizeBytes = sizeBytes,
            dateLabel = formatDate(lastModifiedMillis),
            lastModifiedMillis = lastModifiedMillis,
            timeAgoLabel = formatDate(lastModifiedMillis),
            isPinned = false,
            folderId = folderId,
            volume = StorageVolume.SAF_FOLDERS,
            uriString = uri.toString(),
            totalPages = 1,
            lastPage = 1,
            cacheSubtitle = if (isPdf) "SAF Local PDF · PdfRenderer" else "Unsupported — no renderer yet",
        )
    }

    fun classifyCategory(ext: String, lowerMime: String): FormatCategory {
        return when {
            ext == "PDF" || lowerMime.contains("pdf") -> FormatCategory.PDFS
            ext in setOf("JPG", "JPEG", "PNG", "WEBP", "HEIC", "HEIF", "GIF", "BMP", "SVG") ||
                lowerMime.startsWith("image/") -> FormatCategory.IMAGES
            ext in setOf("XLS", "XLSX", "CSV", "ODS") -> FormatCategory.SHEETS
            ext in setOf("PPT", "PPTX", "ODP", "KEY") -> FormatCategory.SLIDES
            ext in setOf("DOC", "DOCX", "TXT", "MD", "RTF", "ODT") ||
                lowerMime.startsWith("text/") -> FormatCategory.DOCUMENTS
            ext in setOf("MP4", "MOV", "MKV", "WEBM", "AVI") ||
                lowerMime.startsWith("video/") -> FormatCategory.VIDEOS
            ext in setOf("MP3", "FLAC", "WAV", "M4A", "OGG", "AAC") ||
                lowerMime.startsWith("audio/") -> FormatCategory.AUDIO
            ext in setOf("EPUB", "MOBI", "AZW3") -> FormatCategory.EBOOKS
            else -> FormatCategory.OTHER
        }
    }

    fun formatDate(millis: Long): String {
        if (millis <= 0L) return "Local"
        return synchronized(shortDateFormat) {
            shortDateFormat.format(Date(millis))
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
