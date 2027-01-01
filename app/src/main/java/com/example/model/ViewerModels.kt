package com.example.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.ui.graphics.vector.ImageVector

enum class FidelityLevel {
    FULL,
    PARTIAL,
    BASIC,
    EXCLUDED,
}

enum class ViewerKind {
    PDF,
    DOCX,
    PPTX,
    SPREADSHEET,
    IMAGE,
    VIDEO,
    AUDIO,
    TEXT,
    EPUB,
    UNSUPPORTED,
}

enum class FormatCategory(
    val label: String,
    val icon: ImageVector,
) {
    PDFS("PDFs", Icons.Outlined.PictureAsPdf),
    DOCUMENTS("Documents", Icons.Outlined.Description),
    SLIDES("Slides", Icons.Outlined.Slideshow),
    SHEETS("Sheets", Icons.Outlined.TableChart),
    IMAGES("Images", Icons.Outlined.Image),
    VIDEOS("Videos", Icons.Outlined.Movie),
    AUDIO("Audio", Icons.Outlined.AudioFile),
    EBOOKS("E-books", Icons.Outlined.MenuBook),
    OTHER("Other", Icons.Outlined.Code),
}

enum class StorageVolume(val label: String) {
    SAF_FOLDERS("Mounted Folders"),
    RECENTS("Opened Files"),
    SD_CARD("External / SD"),
}

enum class SortOption(val label: String) {
    NAME("Name"),
    SIZE("Size"),
    DATE("Date"),
    FIDELITY("Fidelity"),
}

data class BrowserFolder(
    val id: String,
    val name: String,
    val itemCount: Int,
    val dateLabel: String,
    val lastModifiedMillis: Long = 0L,
    val volume: StorageVolume = StorageVolume.SAF_FOLDERS,
    val parentId: String? = null,
    val safTreeUri: String? = null,
    val safDocumentId: String? = null,
    val isAccessible: Boolean = true,
)

data class ViewerFileItem(
    val id: String,
    val name: String,
    val extension: String,
    val mimeType: String? = null,
    val category: FormatCategory,
    val viewerKind: ViewerKind,
    val fidelity: FidelityLevel,
    val sizeLabel: String,
    val sizeBytes: Long,
    val dateLabel: String,
    val lastModifiedMillis: Long = 0L,
    val openedAtMillis: Long = 0L,
    val timeAgoLabel: String,
    val isPinned: Boolean = false,
    val folderId: String = "saf_imports",
    val volume: StorageVolume = StorageVolume.SAF_FOLDERS,
    val uriString: String? = null,
    val localFilePath: String? = null,
    val totalPages: Int = 1,
    val lastPage: Int = 1,
    val cacheSubtitle: String = "Local Read-Only",
    val isAccessible: Boolean = true,
) {
    val isPdf: Boolean
        get() = viewerKind == ViewerKind.PDF

    val isSupportedRenderer: Boolean
        get() = viewerKind != ViewerKind.UNSUPPORTED

    fun homeMetaSummary(): String {
        val status = when {
            !isAccessible -> "Unavailable"
            isPinned -> "Pinned"
            else -> timeAgoLabel
        }
        return "${extension.uppercase()} · $sizeLabel · $status"
    }
}
