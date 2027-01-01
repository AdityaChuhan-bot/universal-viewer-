package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EpubDocument
import com.example.engine.EpubDocumentEngine
import com.example.model.ViewerFileItem
import com.example.ui.components.GlassHeader
import kotlinx.coroutines.CancellationException

@Composable
fun EpubViewerScreen(file: ViewerFileItem, onBack: () -> Unit, onChapterChanged: (Int, Int) -> Unit) {
    val context = LocalContext.current
    var document by remember(file.id) { mutableStateOf<EpubDocument?>(null) }
    var error by remember(file.id) { mutableStateOf<String?>(null) }
    var chapterIndex by remember(file.id) { mutableIntStateOf((file.lastPage - 1).coerceAtLeast(0)) }
    var fontSize by remember(file.id) { mutableIntStateOf(18) }
    var showChapters by remember(file.id) { mutableStateOf(false) }
    var retry by remember(file.id) { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    LaunchedEffect(file.id, retry) {
        document = null
        error = null
        try {
            val book = EpubDocumentEngine.load(context, file.uriString, file.localFilePath)
            chapterIndex = chapterIndex.coerceIn(0, book.chapters.lastIndex)
            document = book
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { error = e.localizedMessage ?: "Unable to read EPUB." }
    }
    val book = document
    val chapter = book?.chapters?.getOrNull(chapterIndex)
    LaunchedEffect(book, chapterIndex) {
        if (book != null) {
            listState.scrollToItem(0)
            onChapterChanged(chapterIndex + 1, book.chapters.size)
        }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).navigationBarsPadding()) {
        GlassHeader(book?.title ?: file.name, "EPUB · Text-only local reader", Icons.AutoMirrored.Outlined.ArrowBack, onBackClick = onBack)
        when {
            error != null -> Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                Button(onClick = { retry++ }) { Text("Retry") }
            }
            book == null || chapter == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else -> {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { chapterIndex-- }, enabled = chapterIndex > 0) { Text("Previous") }
                    TextButton(onClick = { showChapters = true }) { Text("${chapterIndex + 1} / ${book.chapters.size}") }
                    TextButton(onClick = { chapterIndex++ }, enabled = chapterIndex < book.chapters.lastIndex) { Text("Next") }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(chapter.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { fontSize = (fontSize - 2).coerceAtLeast(12) }) { Text("A−") }
                    TextButton(onClick = { fontSize = (fontSize + 2).coerceAtMost(30) }) { Text("A+") }
                }
                if (book.truncated) Text("Some content could not be extracted or exceeds preview limits.", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.labelSmall)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    SelectionContainer {
                        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(chapter.paragraphs) { paragraph -> Text(paragraph, fontSize = fontSize.sp, lineHeight = (fontSize * 1.45f).sp, color = MaterialTheme.colorScheme.onBackground) }
                        }
                    }
                }
                if (showChapters) AlertDialog(onDismissRequest = { showChapters = false }, title = { Text("Chapters") }, text = {
                    LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(book.chapters.indices.toList()) { index ->
                            TextButton(onClick = { chapterIndex = index; showChapters = false }) { Text("${index + 1}. ${book.chapters[index].title}") }
                        }
                    }
                }, confirmButton = { TextButton(onClick = { showChapters = false }) { Text("Close") } })
            }
        }
    }
}
