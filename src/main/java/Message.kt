package com.krablante.darkseek

import android.content.*
import androidx.core.net.toUri
import androidx.compose.ui.text.style.TextOverflow
import org.json.JSONArray
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@OptIn(ExperimentalFoundationApi::class)
@Composable fun Message(vm: ChatModel, saved: Msg, size: Float, onExpand: () -> Unit) {
    // Keep both the text and the space below it stable until selection ends.
    // The final action row would otherwise move the line under the finger.
    var frozen by remember { mutableStateOf<Msg?>(null) }
    val live = if (saved.id == vm.leaf) vm.partial else null
    val ongoing = live != null || frozen != null
    val m = frozen ?: live ?: saved
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var selectionText by remember { mutableStateOf<String?>(null) }
    var cut by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    val siblings = vm.tree.children[m.parent].orEmpty()
    fun copy(text: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("darkseek", text))
        menu = false
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (m.user) Alignment.End else Alignment.Start) {
        Attachments(vm.dir, m.attachments, size, onLongClick = { menu = true })
        val stage = if (ongoing && m.text.isEmpty()) vm.searchStage else ""
        if (stage.isNotEmpty() || m.sources.isNotBlank()) Sources(stage, m.sources)
        if (ongoing && m.text.isEmpty() && m.thought.isBlank() && stage.isEmpty()) {
            Row(Modifier.heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text("Отвечаю…", color = Muted, fontSize = 14.sp)
            }
        }
        if (!m.user && m.thought.isNotBlank() && stage.isEmpty()) {
            val thinking = ongoing && m.text.isEmpty()
            val angle = animateFloatAsState(if (expanded) 180f else 0f, tween(180), label = "reasoning")
            val illustrated = LocalTheme.current.illustrated
            Row(Modifier.clip(Inset).then(if (illustrated) Modifier.background(if (expanded) Selected else Panel) else Modifier)
                .clickable { if (!expanded) onExpand(); expanded = !expanded }.heightIn(min = 34.dp)
                .padding(horizontal = if (illustrated) 10.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Glyph.Think, null, Modifier.size(16.dp), tint = if (thinking || illustrated) Accent else Muted)
                Text(if (thinking) "Думаю…" else "Размышления · ${m.seconds} с", color = if (expanded && illustrated) Accent else Muted,
                    fontFamily = if (illustrated) LocalTheme.current.titleFont else null, fontSize = 13.sp)
                Icon(Glyph.Expand, null, Modifier.size(15.dp).graphicsLayer { rotationZ = angle.value }, tint = Muted)
            }
            AnimatedVisibility(expanded, enter = expandVertically(tween(190), expandFrom = Alignment.Top) + fadeIn(tween(150)),
                exit = shrinkVertically(tween(160), shrinkTowards = Alignment.Top) + fadeOut(tween(115))) {
                Reasoning(m.thought, (size - 2).coerceAtLeast(6f))
            }
        }
        Box {
            if (m.user && m.text.isNotEmpty()) {
                var full by remember { mutableStateOf(false) }
                val long = m.text.length > 450 || m.text.count { it == '\n' } > 9
                Column(Modifier.widthIn(max = 340.deviceDp).clip(LocalTheme.current.bubble).background(Raised).slotFrame()
                    .panelFinish(LocalTheme.current.bubble, highlighted = true)
                    .combinedClickable(onLongClick = { menu = true }, onClick = {
                        if (long) { if (!full) onExpand(); full = !full } else menu = true
                    })
                    .padding(horizontal = 14.dp, vertical = (size * .6f).coerceIn(6f, 10f).dp)) {
                    Text(m.text, fontSize = size.chatSp, lineHeight = (size * 1.35f).chatSp,
                        maxLines = if (long && !full) 8 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
                    if (long) Text(if (full) "Свернуть" else "Показать ещё", color = Accent, fontSize = 13.sp)
                }
            } else if (m.text.isNotEmpty()) {
                Markdown(m.text, size, if (ongoing) { active -> frozen = if (active) m else null } else null)
            }
            PopupMenu(menu, { menu = false }) {
                if (m.text.isNotEmpty()) {
                    Option("Копировать", Glyph.Copy) { copy(m.text) }
                    Option("Выделить текст", Glyph.Text) { menu = false; selectionText = m.text }
                }
                if (!vm.busy) {
                    if (m.user) Option("Редактировать", Glyph.Edit) { menu = false; vm.edit(m) }
                    Option("Ответить заново", Glyph.Retry) { menu = false; vm.send(m) }
                    if (!vm.voice.active && vm.editing == null) {
                        Option("Продолжить в новом чате", Glyph.Fork, Accent) { menu = false; vm.fork(m) }
                    }
                    if (vm.tree.children.containsKey(m.id)) Option("Удалить всё после", Glyph.Delete, Danger) { menu = false; cut = true }
                }
            }
        }
        if (m.status.isNotEmpty()) Text(m.status, color = if (m.status == "Остановлено") Muted else Danger, fontSize = 14.sp)
        if (!ongoing && (!m.user || siblings.size > 1)) FlowRow(Modifier.padding(top = 3.dp)) {
            if (!m.user) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Action(Glyph.Copy, "Копировать", Muted, m.text.isNotEmpty(), 44.dp) { copy(m.text) }
                    Action(Glyph.Retry, "Повторить", Muted, !vm.busy, 44.dp) { vm.send(m) }
                    Action(Glyph.More, "Действия с ответом", Muted, diameter = 44.dp) { menu = true }
                    if (siblings.size == 1 && LocalTheme.current.illustrated) {
                        Spacer(Modifier.weight(1f))
                        Ornament(Modifier.size(76.dp, 14.dp))
                    }
                }
            }
            if (siblings.size > 1) Row(verticalAlignment = Alignment.CenterVertically) {
                val i = siblings.indexOf(m.id)
                Action(Glyph.Left, "Предыдущий", Muted, !vm.busy && i > 0, 44.dp) { vm.switch(siblings[i-1]) }
                Text("${i+1} / ${siblings.size}", fontSize = 13.sp, color = Muted)
                Action(Glyph.Right, "Следующий", Muted, !vm.busy && i < siblings.lastIndex, 44.dp) { vm.switch(siblings[i+1]) }
            }
        }
        if (m.id == vm.forkAt) vm.chat.forkedFrom?.let { ForkPoint(vm, it) }
        if (m.user && vm.leaf == m.id && !vm.busy) {
            FilledTonalButton({ vm.send(m) }, Modifier.align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                Icon(Glyph.Up, null, Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Получить ответ")
            }
        }
    }
    if (cut) Confirm("Удалить все продолжения этого сообщения?", { cut = false }) { vm.switch(m.id, true) }
    selectionText?.let { text ->
        // A short AlertDialog leaves no room above the selection for Android's toolbar.
        Dialog({ selectionText = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = Paper) {
                Column(Modifier.systemBarsPadding()) {
                    Row(Modifier.heightIn(min = 54.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Выделить текст", Modifier.weight(1f))
                        TextButton({ selectionText = null }) { Text("Готово") }
                    }
                    HorizontalDivider(color = Raised)
                    Box(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                        SelectionContainer { Text(text, fontSize = size.chatSp, lineHeight = (size * 1.35f).chatSp) }
                    }
                }
            }
        }
    }
}

@Composable private fun ForkPoint(vm: ChatModel, source: String) {
    val title by remember(source) { vm.history.title(source) }.collectAsState(initial = null)
    val tint = if (title == null) Muted else Accent
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        HorizontalDivider(color = Raised)
        Row(Modifier.widthIn(max = 304.deviceDp).background(Paper).padding(horizontal = 8.dp)
            .clip(Inset).clickable(enabled = title != null && !vm.busy && !vm.voice.active && vm.editing == null,
                onClickLabel = "Открыть исходный чат") { vm.open(source) }
            .heightIn(min = 38.deviceDp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Glyph.Fork, null, Modifier.size(16.dp), tint = tint)
            Text(title?.let { "Ветка из «$it»" } ?: "Начало ветки", Modifier.weight(1f, fill = false),
                fontSize = 13.sp, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (title != null) Icon(Glyph.Right, null, Modifier.size(14.dp), tint = tint)
        }
    }
}

private val paragraphBreak = Regex("""\r?\n(?:[ \t]*\r?\n)+""")

@Composable private fun Reasoning(text: String, size: Float) {
    val paragraphs = remember(text) { text.trim().split(paragraphBreak) }
    val gap = with(LocalDensity.current) { (size * .55f).chatSp.toDp() }
    SelectionContainer {
        val rule = if (LocalTheme.current.illustrated) Accent else Line
        Column(Modifier.padding(start = 8.dp, bottom = gap).drawBehind {
            drawLine(rule, Offset.Zero, Offset(0f, this.size.height), 2.dp.toPx(), StrokeCap.Round)
        }.padding(start = 13.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
            for (paragraph in paragraphs) {
                Text(paragraph, color = Muted, fontSize = size.chatSp, lineHeight = (size * 1.35f).chatSp)
            }
        }
    }
}

fun openLink(context: Context, address: String) {
    val url = webUrl(address) ?: return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toString().toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
    } catch (_: ActivityNotFoundException) {
        android.widget.Toast.makeText(context, "Установите браузер для открытия ссылки", android.widget.Toast.LENGTH_SHORT).show()
    }
}

@Composable private fun Sources(stage: String, data: String) {
    val context = LocalContext.current
    val sources = remember(data) { if (data.isBlank()) JSONArray() else JSONArray(data) }
    val count = sources.length()
    if (count == 0 && stage.isEmpty()) return
    var show by remember { mutableStateOf(false) }
    Row(Modifier.clip(Inset).clickable(enabled = count > 0) { show = true }.heightIn(min = 34.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (stage.isNotEmpty()) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        else Icon(Glyph.Globe, null, Modifier.size(16.dp), tint = Accent)
        Text(if (stage.isEmpty()) "Источники · $count" else if (count == 0) stage else "$stage · $count", color = Accent, fontSize = 13.sp)
        if (count > 0) Icon(Glyph.Right, null, Modifier.size(16.dp), tint = Accent)
    }
    if (show) AlertDialog({ show = false }, title = { Text("Источники · $count") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            repeat(count) { i ->
                val item = sources.getJSONObject(i)
                val url = item.getString("url")
                if (i > 0) HorizontalDivider(color = Line)
                Row(Modifier.fillMaxWidth().clip(Inset).clickable { openLink(context, url) }.heightIn(min = 48.dp).padding(vertical = 10.dp)) {
                    Text("${i+1}", Modifier.width(28.dp), color = Accent)
                    Column {
                        Text(item.getString("title"), color = Ink, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${url.toUri().host} · " + if (item.getBoolean("read")) "страница" else "фрагмент",
                            color = Muted, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }, confirmButton = { TextButton({ show = false }) { Text("Закрыть") } })
}
