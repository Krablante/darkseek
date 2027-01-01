package com.krablante.darkseek

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.*

@OptIn(ExperimentalFoundationApi::class)
@Composable fun Sidebar(vm: ChatModel, displayName: String, close: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var manage by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf<Summary?>(null) }
    var remove by remember { mutableStateOf<Summary?>(null) }
    val results by produceState(emptyList<Summary>(), query.trim()) {
        val term = query.trim()
        val rows = if (term.isEmpty()) vm.history.chats() else {
            delay(220)
            vm.history.search(term)
        }
        rows.collect { value = it }
    }
    val focus = LocalFocusManager.current
    val height = 46.dp.coerceAtLeast(40.deviceDp)
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        BasicTextField(query, { query = it }, Modifier.weight(1f)
            .clip(CircleShape).background(Raised).heightIn(min = height), singleLine = true,
            textStyle = TextStyle(color = Ink, fontSize = 15.sp), cursorBrush = SolidColor(Accent),
            decorationBox = { field ->
                Row(Modifier.padding(start = 11.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Glyph.Search, null, Modifier.size(20.dp), tint = Muted)
                    Box(Modifier.weight(1f).padding(start = 9.dp, end = 4.dp)) {
                        if (query.isEmpty()) Text("Поиск по чатам", fontSize = 15.sp, color = Muted, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        field()
                    }
                    if (query.isNotEmpty()) IconButton({ query = "" }, Modifier.size(32.dp)) {
                        Icon(Glyph.Close, "Очистить поиск", Modifier.size(18.dp), tint = Muted)
                    }
                }
            })
        FilledIconButton({ focus.clearFocus(); vm.open(); close() }, Modifier.size(height), enabled = !vm.busy,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = ActionFill, contentColor = Color.White)) {
            Icon(Glyph.NewChat, "Новый чат", Modifier.size(21.dp))
        }
    }
    val theme = LocalTheme.current
    val today = LocalDate.now()
    val groups = remember(results, today) { results.groupBy {
        val day = Instant.ofEpochMilli(it.updated).atZone(ZoneId.systemDefault()).toLocalDate()
        when { day >= today -> "Сегодня"; day >= today.minusDays(7) -> "7 дней"; day >= today.minusDays(30) -> "30 дней"
            else -> day.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("ru"))) }
    } }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            if (groups.isEmpty()) item {
                Text(if (query.isBlank()) "Здесь появятся ваши чаты" else "Ничего не найдено",
                    Modifier.padding(22.dp), color = Muted, fontSize = 14.sp)
            }
            groups.forEach { (date, chats) ->
                val first = date == groups.keys.first()
                item(key = date) {
                    Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp, top = 6.dp)
                        .heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                        Ornament(Modifier.padding(end = 8.dp).size(32.dp, 11.dp))
                        Text(if (theme == Theme.Works) date.uppercase() else date, Modifier.weight(1f),
                            color = if (theme.illustrated) Accent else Muted, fontSize = if (theme == Theme.Frost || theme == Theme.Charms) 16.sp else 13.sp,
                            fontFamily = if (theme.illustrated) theme.titleFont else null, fontWeight = FontWeight.Medium)
                        if (first) Action(if (manage) Glyph.Check else Glyph.List, if (manage) "Готово" else "Управление чатами",
                            if (manage) Accent else Muted, diameter = 40.dp) {
                            focus.clearFocus(); manage = !manage
                        }
                    }
                }
                items(chats, key = { it.id }) { chat ->
                    var menu by remember { mutableStateOf(false) }
                    fun actions() { focus.clearFocus(); menu = true }
                    val current = chat.id == vm.chat.id
                    Row(Modifier.fillMaxWidth().padding(horizontal = 9.dp).clip(Inset)
                        .background(if (current) Raised else Color.Transparent)
                        .then(if (current) Modifier.panelFinish(Inset, true) else Modifier).semantics { selected = current }
                        .combinedClickable(enabled = !vm.busy,
                        onLongClickLabel = "Действия с чатом", onLongClick = ::actions,
                        onClick = { if (manage) actions() else { vm.open(chat.id); close() } })
                        .heightIn(min = 46.dp).padding(horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(chat.title.ifBlank { "Черновик" }, Modifier.weight(1f), color = Ink,
                            fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (chat.custom) Icon(Glyph.File, "Свой промпт", Modifier.padding(start = 6.dp).size(16.dp), tint = Accent)
                        Box {
                            androidx.compose.animation.AnimatedVisibility(manage) {
                                Icon(Glyph.More, null, Modifier.padding(start = 8.dp).size(20.dp), tint = Muted)
                            }
                            PopupMenu(menu, { menu = false }) {
                                Option("Переименовать", Glyph.Edit) { rename = chat; menu = false }
                                Option("Удалить", Glyph.Delete, Danger) { remove = chat; menu = false }
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = Raised)
        Box {
            ArtworkStrip(Modifier.matchParentSize(), footer = true)
            Row(Modifier.fillMaxWidth()
                .clickable(onClickLabel = "Настройки") { close(); vm.settings = true }
                .padding(start = if (vm.avatar == null) 20.dp else 14.dp, end = 24.dp).heightIn(min = 60.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                vm.avatar?.let { Avatar(it, 34.dp) }
                Text(displayName.ifBlank { "Настройки" }, Modifier.weight(1f),
                    color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Glyph.Settings, "Настройки", Modifier.size(21.dp), tint = Muted)
            }
        }
    }
    remove?.let { Confirm("Удалить чат со всеми вариантами?", { remove = null }) { vm.remove(it.id) } }
    rename?.let { chat ->
        var title by remember { mutableStateOf(chat.title) }
        AlertDialog({ rename = null }, title = { Text("Название чата", fontSize = 20.sp) },
            text = { OutlinedTextField(title, { title = it }, singleLine = true) },
            dismissButton = { TextButton({ rename = null }) { Text("Отмена") } }, confirmButton = {
            TextButton({ vm.rename(chat.id, title.trim()); rename = null }, enabled = title.isNotBlank()) { Text("Сохранить") }
        })
    }
}
