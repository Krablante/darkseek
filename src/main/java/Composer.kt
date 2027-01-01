package com.krablante.darkseek

import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.*
import androidx.core.net.toUri
import kotlinx.coroutines.*

@Composable fun Composer(vm: ChatModel, effort: String, size: Float, searchEnabled: Boolean?, available: Dp) {
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia(10)) { if (it.isNotEmpty()) vm.attach(it, photosOnly = true) }
    val documents = rememberLauncherForActivityResult(OpenMultipleDocuments()) { if (it.isNotEmpty()) vm.attach(it) }
    var adding by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    var menu by remember { mutableStateOf(false) }
    val chat = vm.chat
    val voice = vm.voice
    val focusManager = LocalFocusManager.current
    var denied by remember { mutableStateOf(false) }
    var explain by remember { mutableStateOf(false) }
    if (explain) AlertDialog({ explain = false }, title = { Text("Поиск в интернете") },
        text = { Text("Поиск останется включённым во всех чатах даже после перезапуска. Чтобы отключить его, нажмите Search ещё раз.\n\nПоисковые фразы и ссылки получит Parallel, а при необходимости — Exa. Не отправляйте личные ссылки. Поиск может потребовать нескольких обращений к модели.") },
        confirmButton = { TextButton({ explain = false; vm.set(searchKey, true) }) { Text("Включить") } },
        dismissButton = { TextButton({ explain = false }) { Text("Отмена") } })
    val permission = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        if (granted) vm.dictate() else denied = true
    }
    fun startVoice() {
        focusManager.clearFocus()
        keyboard?.hide()
        permission.launch(android.Manifest.permission.RECORD_AUDIO)
    }
    if (denied) AlertDialog({ denied = false }, title = { Text("Доступ к микрофону") },
        text = { Text("Разрешите darkseek использовать микрофон для диктовки. Аудио остаётся на телефоне.") },
        confirmButton = { TextButton({
            denied = false
            vm.app.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                "package:${vm.app.packageName}".toUri()).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }) { Text("Настройки") } }, dismissButton = { TextButton({ denied = false }) { Text("Отмена") } })
    BackHandler(voice.active) { voice.stop(true) }
    vm.importError?.let { error ->
        AlertDialog({ vm.importError = null }, title = { Text("Не удалось прикрепить") },
            text = { Text(error, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton({ vm.importError = null }) { Text("Понятно") } })
    }
    val ready = !vm.busy && (chat.draft.isNotBlank() || chat.attachments.isNotEmpty())
    val shape = LocalTheme.current.composerShape
    val terra = LocalTheme.current == Theme.Terra
    var focused by remember { mutableStateOf(false) }
    val edge by animateColorAsState(when {
        voice.active -> Accent
        focused && terra -> if (LocalAlternate.current) Color(0xff75f9e5) else Accent
        focused -> if (LocalTheme.current == Theme.Black) Color(0xff515563) else LocalTheme.current.outline
        else -> SlotEdge
    }, tween(180), label = "composer")
    val auxiliary = (if (chat.attachments.isEmpty()) 0.dp else 80.dp) + (if (vm.editing == null) 0.dp else 40.dp)
    val line = with(LocalDensity.current) { (size * 1.35f).chatSp.toDp() }
    // Leave room for at least the action row above the composer. Otherwise the
    // two-row layout can leave only a few pixels of a message above the IME.
    val fieldSpace = available - auxiliary - 48.dp.coerceAtLeast(38.deviceDp) - 34.dp - 44.dp
    val inline = fieldSpace < line.coerceAtLeast(24.dp) && !voice.active
    val lines = (fieldSpace / line).toInt().coerceIn(1, 6)
    val inset = if (inline) 3.dp else 5.dp
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = inset).clip(shape)
        .background(Panel).border(if (terra) 2.dp else 1.dp, edge, shape)
        .panelFinish(shape, voice.active || focused).padding(inset)) {
        if (!inline) AnimatedVisibility(vm.editing != null) {
            Row(Modifier.fillMaxWidth().background(Raised, Round).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Glyph.Edit, null, Modifier.size(17.dp), tint = Accent)
                Text("Редактирование", Modifier.padding(start = 8.dp).weight(1f), color = Accent, fontSize = 14.sp)
                Action(Glyph.Close, "Отмена", enabled = !vm.busy, diameter = 40.dp) { vm.edit(null) }
            }
        }
        if (!inline) Attachments(vm.dir, chat.attachments, size, remove = vm::detach)
        if (vm.importing) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 14.dp))
        if (voice.active) {
            VoiceInput(vm, size)
            return@Column
        }
        var field by remember(chat.id, vm.editing) {
            mutableStateOf(TextFieldValue(chat.draft, TextRange(chat.draft.length)))
        }
        LaunchedEffect(vm.editing, voice.paused) {
            if (vm.editing != null || voice.paused) { focus.requestFocus(); keyboard?.show() }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(field.copy(text = chat.draft), {
                field = it
                if (it.text != chat.draft) vm.change(it.text)
            }, Modifier.weight(1f).focusRequester(focus).onFocusChanged { focused = it.isFocused }
                .heightIn(min = 36.dp).padding(horizontal = 13.dp, vertical = if (inline) 0.dp else 7.dp),
                enabled = !vm.busy || vm.streaming, textStyle = TextStyle(color = Ink, fontSize = size.chatSp, lineHeight = (size*1.35f).chatSp),
                maxLines = if (inline) 1 else lines, cursorBrush = SolidColor(Accent), decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (chat.draft.isEmpty()) Text("Сообщение", color = Muted, fontSize = size.chatSp, lineHeight = (size * 1.35f).chatSp)
                        field()
                    }
                })
            if (inline) Send(vm, ready)
            else if (LocalTheme.current == Theme.Works && chat.draft.isNotEmpty()) {
                val count = remember(chat.draft) { chat.draft.codePointCount(0, chat.draft.length) }
                Text("$count зн.", Modifier.padding(end = 11.dp).semantics { contentDescription = "Символов: $count" },
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, color = Accent, fontSize = 12.sp)
            } else if (LocalTheme.current == Theme.Frost && chat.draft.isEmpty()) {
                Ornament(Modifier.padding(end = 14.dp).size(44.dp, 13.dp))
            }
        }
        if (inline) return@Column
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1f)) {
                val thinking = effort != THINK_OFF
                val label = effort.replaceFirstChar { it.uppercase() }
                val style = toolStyle()
                val measurer = rememberTextMeasurer()
                val density = LocalDensity.current
                fun width(text: String) = with(density) { measurer.measure(text, style).size.width.toDp() }
                val full = " Think · $label"
                val space = maxWidth - 16.dp * 2 - 14.dp
                val labels = space >= width(" Think") + width(" Search") + 24.dp
                val caption = when {
                    space >= width(full) + width(" Search") + 24.dp -> full
                    labels -> " Think"
                    space >= width(" $label") + 40.dp -> " $label"
                    else -> ""
                }
                val search = if (labels) " Search" else ""
                val padding = ((space - width(caption) - width(search)) / 4).coerceIn(2.dp, 10.dp)
                Row(Modifier.padding(start = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box {
                        ToolChip(Glyph.Think, caption, thinking, padding, Modifier.semantics { contentDescription = "Think · $label" }
                            .clickable(role = Role.Button) { menu = true })
                        PopupMenu(menu, { menu = false }) {
                            efforts.forEach { level ->
                                val title = if (level == THINK_OFF) "Без рассуждений" else level.replaceFirstChar { it.uppercase() }
                                Choice(title, level == effort) { vm.set(effortKey, level); menu = false }
                            }
                        }
                    }
                    ToolChip(Glyph.Globe, search, searchEnabled == true, padding, Modifier.semantics { contentDescription = "Search" }
                        .toggleable(searchEnabled == true, enabled = !vm.busy, role = Role.Checkbox) {
                            if (it && searchEnabled == null) explain = true else vm.set(searchKey, it)
                        })
                }
            }
            Box {
                Action(Glyph.Plus, "Прикрепить", enabled = !vm.busy) { adding = true }
                PopupMenu(adding, { adding = false }) {
                    Option("Фото", Glyph.Photo) {
                        adding = false
                        picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                    }
                    Option("Файлы", Glyph.File) {
                        adding = false
                        documents.launch(arrayOf("*/*"))
                    }
                }
            }
            if (voice.paused) {
                Row(Modifier.padding(horizontal = 3.dp).pill(true).clickable(enabled = !vm.busy, role = Role.Button) { startVoice() }
                    .heightIn(min = 34.dp).padding(start = 5.dp, end = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Glyph.Play, "Продолжить диктовку", Modifier.size(18.dp), tint = Accent)
                    Text(voice.duration(), fontSize = 13.sp, color = Accent, maxLines = 1)
                }
            } else Action(Glyph.Mic, "Диктовка", enabled = !vm.busy, click = ::startVoice)
            Send(vm, ready)
        }
    }
}

@Composable private fun toolStyle() = LocalTextStyle.current.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium)

@Composable fun ToolChip(icon: ImageVector, title: String, active: Boolean, padding: Dp, modifier: Modifier = Modifier) {
    val tint by animateColorAsState(if (active) Accent else Ink, tween(155), label = "tool")
    Row(Modifier.pill(active).then(modifier).padding(horizontal = padding).heightIn(min = 34.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(16.dp), tint = tint)
        if (title.isNotEmpty()) Text(title, color = tint, style = toolStyle(), maxLines = 1)
    }
}

@Composable private fun Send(vm: ChatModel, ready: Boolean) {
    val keyboard = LocalSoftwareKeyboardController.current
    val idle = if (LocalTheme.current == Theme.Terra) Panel else Line
    val sendColor by animateColorAsState(if (ready || vm.streaming) ActionFill else idle, tween(160), label = "send")
    IconButton({ if (vm.streaming) vm.stop() else { keyboard?.hide(); vm.send() } },
        Modifier.size(48.dp.coerceAtLeast(38.deviceDp)), enabled = vm.streaming || ready) {
        Box(Modifier.size(35.dp).clip(SendShape).background(sendColor).slotFrame(ready || vm.streaming), contentAlignment = Alignment.Center) {
            Crossfade(vm.streaming, animationSpec = tween(150), label = "send or stop") { stop ->
                Icon(if (stop) Glyph.Stop else Glyph.Up, if (stop) "Остановить" else "Отправить", Modifier.size(20.dp),
                    tint = if (stop || ready) Color.White else Muted)
            }
        }
    }
}

private fun Dictation.duration() = "%d:%02d".format(seconds / 60, seconds % 60)

@Composable private fun VoiceInput(vm: ChatModel, size: Float) {
    val voice = vm.voice
    val text = vm.withSpeech(voice.preview)
    val scroll = rememberScrollState()
    LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Text(text.ifEmpty { if (voice.listening) "Говорите…" else "Включаю микрофон…" },
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
            .heightIn(max = with(LocalDensity.current) { (size * 8.1f).chatSp.toDp() }).verticalScroll(scroll),
        fontSize = size.chatSp, lineHeight = (size * 1.35f).chatSp, color = if (text.isEmpty()) Muted else Ink)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Action(Glyph.Close, "Отменить диктовку") { voice.stop(true) }
        if (voice.finishing) {
            Text("Уточняю текст…", Modifier.weight(1f), color = Accent)
            CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
        } else {
            Text(voice.duration(), color = Accent, fontSize = 14.sp)
            val bars = remember { mutableStateListOf<Float>() }
            LaunchedEffect(Unit) {
                while (true) {
                    if (bars.size == 64) bars.removeAt(0)
                    bars.add(voice.level)
                    delay(90)
                }
            }
            val wave = Accent
            Canvas(Modifier.weight(1f).padding(horizontal = 14.dp).height(28.dp)) {
                val step = 5.dp.toPx()
                val count = (this.size.width / step).toInt().coerceAtMost(64)
                for (i in 0 until count) {
                    val x = (i + .5f) * step
                    val h = 1.dp.toPx() + (bars.getOrNull(bars.size - count + i) ?: 0f) * center.y * .88f
                    drawLine(wave, androidx.compose.ui.geometry.Offset(x, center.y - h),
                        androidx.compose.ui.geometry.Offset(x, center.y + h), 2.5.dp.toPx(), StrokeCap.Round)
                }
            }
            IconButton(voice::pause) {
                Box(Modifier.size(35.dp).background(Raised, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Glyph.Pause, "Приостановить диктовку и изменить текст", Modifier.size(20.dp), tint = Ink)
                }
            }
            IconButton({ voice.stop() }) {
                Box(Modifier.size(35.dp).background(ActionFill, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Glyph.Check, "Завершить диктовку", Modifier.size(20.dp), tint = Color.White)
                }
            }
        }
    }
}
