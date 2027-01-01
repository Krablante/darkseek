package com.krablante.darkseek

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.NumberFormat

@Composable fun Attachments(dir: File, files: List<Attachment>, size: Float,
    remove: ((Attachment) -> Unit)? = null, onLongClick: (() -> Unit)? = null) {
    if (files.isEmpty()) return
    var preview by remember(dir) { mutableStateOf<Attachment?>(null) }
    preview?.let { item ->
        val file = File(dir, item.id)
        if (item.photo) Dialog({ preview = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding(), contentAlignment = Alignment.Center) {
                AsyncImage(file, "Фото", Modifier.fillMaxSize().clickable { preview = null })
                Box(Modifier.align(Alignment.TopEnd).padding(8.dp).background(Panel.copy(alpha = .8f), CircleShape)) {
                    Action(Glyph.Close, "Закрыть") { preview = null }
                }
            }
        } else DocumentPreview(file, item.name, size) { preview = null }
    }
    val row = rememberLazyListState()
    var previousCount by remember(dir) { mutableIntStateOf(files.size) }
    LaunchedEffect(files.size) {
        if (remove != null && files.size > previousCount) row.animateScrollToItem(files.lastIndex)
        previousCount = files.size
    }
    LazyRow(Modifier.fillMaxWidth().padding(bottom = 6.dp), state = row, verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, if (remove == null) Alignment.End else Alignment.Start)) {
        items(files, key = { it.id }) { item ->
            val open = Modifier.combinedClickable(onLongClick = onLongClick, onClick = { preview = item })
            if (item.photo) {
                Box {
                    AsyncImage(File(dir, item.id), "Фото", Modifier.size(if (remove == null) 112.dp else 74.dp)
                        .clip(Round).then(open), contentScale = ContentScale.Crop)
                    if (remove != null) IconButton({ remove(item) }, Modifier.align(Alignment.TopEnd).size(38.dp)) {
                        Icon(Glyph.Close, "Убрать фото", Modifier.size(25.dp).background(Color.Black.copy(alpha = .78f), CircleShape)
                            .padding(5.dp), tint = Color.White)
                    }
                }
            } else {
                Row(Modifier.widthIn(max = 254.dp).clip(Round).background(Raised)
                    .then(open).padding(start = 10.dp, end = if (remove == null) 14.dp else 0.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Glyph.File, null, Modifier.size(36.dp).background(Selected, RoundedCornerShape(11.dp))
                        .padding(6.dp), tint = Accent)
                    Column(Modifier.padding(start = 9.dp).weight(1f, fill = false)) {
                        Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                        val info = remember(item) {
                            val type = item.name.substringAfterLast('.', "").takeIf { it.length in 1..8 }?.uppercase() ?: "Текст"
                            "$type · ${NumberFormat.getIntegerInstance().format(item.chars)} зн."
                        }
                        Text(info, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (remove != null) IconButton({ remove(item) }, Modifier.size(38.dp)) {
                        Icon(Glyph.Close, "Убрать ${item.name}", Modifier.size(18.dp), tint = Muted)
                    }
                }
            }
        }
    }
}

@Composable private fun DocumentPreview(file: File, name: String, size: Float, close: () -> Unit) {
    var source by remember(file) { mutableStateOf(false) }
    val markdown = name.substringAfterLast('.').lowercase() in setOf("md", "markdown", "мд")
    val chunks by produceState<List<String>?>(null, file) {
        value = withContext(Dispatchers.IO) {
            try {
                val text = file.readText()
                // Keep large imports paged even if the source is a single line.
                if (markdown && text.length <= 32_000) return@withContext listOf(text)
                buildList {
                    var start = 0
                    while (start < text.length) {
                        var end = minOf(start + 3000, text.length)
                        if (end < text.length) {
                            val line = text.lastIndexOf('\n', end)
                            if (line > start) end = line
                            else if (text[end].isLowSurrogate()) end--
                        }
                        add(text.substring(start, end))
                        start = if (text.getOrNull(end) == '\n') end + 1 else end
                    }
                }
            } catch (_: IOException) { emptyList() }
        }
    }
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Paper) {
            Column(Modifier.systemBarsPadding()) {
                val parts = chunks
                val canFormat = markdown && parts?.size == 1
                Row(Modifier.heightIn(min = 54.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (canFormat) TextButton({ source = !source }) { Text(if (source) "Вид" else "Исходник") }
                    Action(Glyph.Close, "Закрыть", click = close)
                }
                HorizontalDivider(color = Raised)
                when {
                    parts == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    parts.isEmpty() -> Text("Не удалось открыть файл", Modifier.padding(16.dp))
                    canFormat && !source -> Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                        Markdown(parts.single(), size)
                    }
                    else -> SelectionContainer {
                        LazyColumn(contentPadding = PaddingValues(16.dp)) {
                            items(parts) { Text(it, fontSize = size.chatSp, lineHeight = (size * 1.35f).chatSp) }
                        }
                    }
                }
            }
        }
    }
}
