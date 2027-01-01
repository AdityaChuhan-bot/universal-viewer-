package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.TextPreview
import com.example.engine.TextPreviewEngine
import com.example.model.ViewerFileItem
import com.example.ui.components.GlassHeader
import kotlinx.coroutines.CancellationException

@Composable
fun TextViewerScreen(file: ViewerFileItem, onBack: () -> Unit) {
    val context = LocalContext.current
    var preview by remember(file.id) { mutableStateOf<TextPreview?>(null) }
    var error by remember(file.id) { mutableStateOf<String?>(null) }
    var search by remember(file.id) { mutableStateOf("") }
    var fontSize by remember(file.id) { mutableIntStateOf(14) }
    var retry by remember(file.id) { mutableIntStateOf(0) }
    LaunchedEffect(file.id, file.uriString, file.localFilePath, retry) {
        preview = null
        error = null
        try {
            preview = TextPreviewEngine.load(context, file.uriString, file.localFilePath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.localizedMessage ?: "Could not read this file."
        }
    }
    val result = preview
    val visible = remember(result, search) {
        result?.lines.orEmpty().filter { search.isBlank() || it.text.contains(search, ignoreCase = true) }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).navigationBarsPadding()) {
        GlassHeader(
            title = file.name,
            subtitle = "${file.extension} · ${file.sizeLabel} · Read-only",
            leadingIcon = Icons.AutoMirrored.Outlined.ArrowBack,
            onBackClick = onBack,
        )
        if (error != null) {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                Button(onClick = { retry++ }) { Text("Retry") }
            }
        } else if (result == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = search, onValueChange = { search = it }, singleLine = true,
                    label = { Text("Find text") }, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { fontSize = (fontSize - 2).coerceAtLeast(10) }) { Text("A−") }
                TextButton(onClick = { fontSize = (fontSize + 2).coerceAtMost(26) }) { Text("A+") }
            }
            Text(
                text = "${result.encoding} · ${if (search.isBlank()) "${result.lines.size} preview rows" else "${visible.size} matches"}${if (result.truncated) " · Preview limited to 1 MB / 12,000 rows" else ""}",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (visible.isEmpty()) Text("No matching text", Modifier.padding(16.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
              SelectionContainer {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
                    itemsIndexed(visible) { _, line ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)) {
                            Text(line.lineNumber.toString(), Modifier.width(46.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                            Text(line.text.ifEmpty { " " }, Modifier.weight(1f), fontFamily = FontFamily.Monospace, fontSize = fontSize.sp, lineHeight = (fontSize + 5).sp, color = MaterialTheme.colorScheme.onBackground)
                        }
                    }
                }
              }
            }
        }
    }
}
