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

enum class FormatCategory(
    val label: String,
    val icon: ImageVector,
) {
    DOCUMENTS("Documents", Icons.Outlined.Description),
    PDFS("PDFs", Icons.Outlined.PictureAsPdf),
    SLIDES("Slides", Icons.Outlined.Slideshow),
    SHEETS("Sheets", Icons.Outlined.TableChart),
    IMAGES("Images", Icons.Outlined.Image),
    VIDEOS("Videos", Icons.Outlined.Movie),
    AUDIO("Audio", Icons.Outlined.AudioFile),
    EBOOKS("E-books", Icons.Outlined.MenuBook),
    OTHER("Other", Icons.Outlined.Code),
}

enum class StorageVolume(val label: String) {
    INTERNAL("Internal"),
    SD_CARD("SD Card"),
    SAF_FOLDERS("SAF Folders"),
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
    val volume: StorageVolume = StorageVolume.INTERNAL,
    val parentId: String? = null,
    val safTreeUri: String? = null,
    val safDocumentId: String? = null,
)

data class ViewerFileItem(
    val id: String,
    val name: String,
    val extension: String,
    val mimeType: String? = null,
    val category: FormatCategory,
    val fidelity: FidelityLevel,
    val sizeLabel: String,
    val sizeBytes: Long,
    val dateLabel: String,
    val lastModifiedMillis: Long = 0L,
    val timeAgoLabel: String,
    val isPinned: Boolean = false,
    val folderId: String = "workspace",
    val volume: StorageVolume = StorageVolume.INTERNAL,
    val uriString: String? = null,
    val localFilePath: String? = null,
    val totalPages: Int = 1,
    val lastPage: Int = 1,
    val cacheSubtitle: String = "Local PdfRenderer · 60 FPS",
) {
    val isPdf: Boolean
        get() = extension.equals("PDF", ignoreCase = true) ||
            mimeType.equals("application/pdf", ignoreCase = true)

    val isSupportedRenderer: Boolean
        get() = isPdf

    fun homeMetaSummary(): String {
        val tail = if (isPinned) "Pinned" else timeAgoLabel
        return "${extension.uppercase()} · $sizeLabel · $tail"
    }
}
