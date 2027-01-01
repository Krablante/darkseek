package com.krablante.darkseek

import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt

@Composable private fun Group(label: String, body: @Composable ColumnScope.() -> Unit) {
    val theme = LocalTheme.current
    Row(Modifier.padding(start = 10.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Ornament(Modifier.padding(end = 8.dp).size(30.dp, 11.dp))
        Text(if (theme == Theme.Works) label.uppercase() else label,
            fontSize = if (theme == Theme.Frost || theme == Theme.Charms) 17.sp else 14.sp,
            fontWeight = FontWeight.Medium, fontFamily = theme.titleFont, color = if (theme.illustrated) Accent else Muted)
    }
    Column(Modifier.fillMaxWidth().clip(Round).background(Panel).slotFrame().panelFinish(Round).padding(horizontal = 16.dp, vertical = 9.dp), content = body)
}

@Composable private fun PreferenceChip(text: String, active: Boolean, choose: () -> Unit) {
    Box(Modifier.padding(vertical = 4.dp).pill(active).selectable(active, role = Role.RadioButton, onClick = choose)
        .heightIn(min = 38.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (active) Accent else Ink)
    }
}

@Composable fun NameDialog(current: String?, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val firstRun = current == null
    var name by rememberSaveable { mutableStateOf(current.orEmpty()) }
    val focus = remember { FocusRequester() }
    val trimmed = name.trim()
    val changed = trimmed != current.orEmpty()
    fun save() { if (changed) onSave(trimmed) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = Panel,
        icon = if (firstRun) ({ Whale(Modifier.size(48.dp)) }) else null,
        title = { Text(if (firstRun) "Как вас зовут?" else "Имя в меню", fontSize = 21.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(if (firstRun) "Имя появится внизу бокового меню. Его можно изменить в настройках."
                    else "Имя хранится на устройстве. Чтобы убрать его из меню, очистите поле.", color = Muted)
                OutlinedTextField(name, { name = it.replace('\n', ' ').replace('\r', ' ') },
                    Modifier.fillMaxWidth().focusRequester(focus), singleLine = true, shape = Inset,
                    label = { Text("Ваше имя") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    trailingIcon = { if (name.isNotEmpty()) Action(Glyph.Close, "Очистить", Muted) { name = "" } })
            }
            LaunchedEffect(Unit) { focus.requestFocus() }
        },
        confirmButton = { TextButton(::save, enabled = changed) { Text(if (!firstRun && trimmed.isEmpty()) "Убрать имя" else "Сохранить") } },
        dismissButton = { TextButton(onDismiss) { Text(if (firstRun) "Пропустить" else "Отмена") } })
}

@Composable fun Settings(vm: ChatModel) {
    val config = vm.prefs.collectAsState().value ?: return
    val name = config[displayNameKey].orEmpty()
    var editingName by rememberSaveable { mutableStateOf(false) }
    val p = vm.provider
    val apiKey = remember(p) { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    var forget by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    fun back() { focus.clearFocus(); vm.settings = false }
    BackHandler { back() }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Row(Modifier.padding(horizontal = 6.dp).heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
            Action(Glyph.Back, "Назад") { back() }
            Text("Настройки", Modifier.weight(1f).padding(start = 6.dp),
                fontSize = 20.sp, fontWeight = FontWeight.Medium)
        }
        Box(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
            Preferences(vm, scroll, apiKey, { editingName = true }, { deleting = true }, { forget = true })
        }
    }
    if (editingName) NameDialog(name, onDismiss = { editingName = false }) {
        vm.set(displayNameKey, it)
        editingName = false
    }
    if (deleting) Confirm("Удалить все чаты и вложения?", { deleting = false }) { vm.remove(null) }
    if (forget) Confirm("Удалить ключ ${p.label}?", { forget = false }) { vm.saveKey(p, "") }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun PromptEditor(vm: ChatModel, draft: PromptDraft) {
    val local = draft.chatId != null
    val focus = LocalFocusManager.current
    val picker = rememberLauncherForActivityResult(OpenDocument()) { uri -> uri?.let(vm::readPrompt) }
    var discard by remember { mutableStateOf(false) }
    val changed = draft.value?.ifBlank { null } != draft.initial
    fun back() {
        if (draft.saving) return
        focus.clearFocus()
        if (changed) discard = true else vm.promptDraft = null
    }
    BackHandler { back() }
    if (discard) AlertDialog({ discard = false }, title = { Text("Выйти без сохранения?", fontSize = 19.sp) },
        dismissButton = { TextButton({ discard = false }) { Text("Остаться") } },
        confirmButton = { TextButton({ discard = false; vm.promptDraft = null }) { Text("Выйти", color = Danger) } })
    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        val compact = maxHeight < 260.dp && WindowInsets.isImeVisible
        val fieldOnly = compact && maxHeight < 130.dp
        val showHint = maxHeight >= 270.dp
        Column(Modifier.fillMaxSize()) {
            if (!fieldOnly) Row(Modifier.padding(horizontal = 6.dp).heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
                Action(Glyph.Back, "Назад") { back() }
                Text(if (local) "Промпт чата" else "Общий промпт", Modifier.weight(1f).padding(start = 6.dp),
                    fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Action(Glyph.Check, "Сохранить", Accent, changed && !draft.saving && (draft.inherit || draft.text.isNotBlank())) {
                    focus.clearFocus(); vm.savePrompt(draft)
                }
            }
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                if (!compact) {
                    if (local) Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(CircleShape).background(Panel)
                        .padding(4.dp).selectableGroup()) {
                        for (common in listOf(true, false)) {
                            val selected = draft.inherit == common
                            Box(Modifier.weight(1f).clip(CircleShape).background(if (selected) Selected else Color.Transparent)
                                .selectable(selected, role = Role.RadioButton) { focus.clearFocus(); draft.inherit = common }
                                .heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
                                Text(if (common) "Общий" else "Свой", fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium, color = if (selected) Accent else Muted)
                            }
                        }
                    }
                    if (showHint) Text(when {
                        !local -> "Действует во всех чатах без своего промпта."
                        draft.inherit -> "Этот чат использует общий промпт из настроек."
                        else -> "Только для этого чата и всех его веток."
                    }, Modifier.padding(vertical = 14.dp), color = Muted, fontSize = 14.sp)
                    else Spacer(Modifier.height(8.dp))
                }
                key(draft.inherit) {
                    val background = if (draft.inherit) Panel else Color.Transparent
                    OutlinedTextField(if (draft.inherit) draft.common else draft.text, { draft.text = it },
                        Modifier.fillMaxWidth().weight(1f), readOnly = draft.inherit, shape = Round,
                        textStyle = LocalTextStyle.current.copy(fontSize = 16.sp),
                        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = background,
                            unfocusedContainerColor = background, unfocusedBorderColor = if (draft.inherit) Panel else Line),
                        placeholder = { Text("Например, объясняй простыми словами и приводи короткие примеры.", color = Muted) })
                }
                if (!compact) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton({ picker.launch(arrayOf("*/*")) }) { Text("Импорт .md") }
                    when {
                        !local -> TextButton({ draft.text = DEFAULT_PROMPT }) { Text("Сбросить") }
                        draft.inherit || draft.text.isEmpty() -> TextButton({
                            draft.text = draft.common; draft.inherit = false
                        }) { Text("Взять за основу") }
                        else -> TextButton({ draft.text = "" }) { Text("Очистить") }
                    }
                }
            }
        }
    }
}

@Composable private fun Preferences(vm: ChatModel, scroll: ScrollState, apiKey: MutableState<String>, editName: () -> Unit,
    deleteChats: () -> Unit, forgetKey: () -> Unit) {
    val config = vm.prefs.collectAsState().value ?: return
    val name = config[displayNameKey].orEmpty()
    val p = vm.provider
    val exists = config[tokenKey(p)] != null
    var key by apiKey
    val invalidKey = key.any { it !in '!'..'~' }
    var menu by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    Column(Modifier.verticalScroll(scroll)) {
        Group("Боковое меню") {
            AvatarSetting(vm)
            HorizontalDivider(color = Raised)
            Row(Modifier.fillMaxWidth().clip(Inset).clickable(onClick = editName).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Glyph.User, null, Modifier.padding(end = 12.dp).size(21.dp), tint = Muted)
                Text("Имя")
                Text(name.ifBlank { "Не указано" }, Modifier.weight(1f).padding(horizontal = 12.dp),
                    color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End)
                Icon(Glyph.Right, null, Modifier.size(18.dp), tint = Muted)
            }
        }
        Group("DeepSeek V4.1 Flash") {
            Box {
                Row(Modifier.fillMaxWidth().clip(Inset).clickable { focus.clearFocus(); menu = true }.heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Glyph.Globe, null, Modifier.padding(end = 12.dp).size(21.dp), tint = Muted)
                    Text(p.label, Modifier.weight(1f)); Icon(Glyph.Expand, "Провайдер", Modifier.size(18.dp), tint = Muted)
                }
                PopupMenu(menu, { menu = false }) {
                    Provider.entries.forEach { candidate -> Choice(candidate.label, candidate == p) {
                        menu = false; vm.set(providerKey, candidate.name)
                    } }
                }
            }
            OutlinedTextField(key, { key = it.trim() }, Modifier.fillMaxWidth(), singleLine = true, isError = invalidKey,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), visualTransformation = PasswordVisualTransformation(),
                label = { Text(if (exists) "Ключ сохранён · заменить" else "API-ключ") })
            if (invalidKey) Text("В ключе есть пробелы или недопустимые символы", color = Danger, fontSize = 13.sp)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (exists) TextButton(forgetKey, enabled = !vm.busy) { Text("Удалить", color = Danger) }
                TextButton({ focus.clearFocus(); vm.saveKey(p,key); key = "" }, enabled = key.isNotBlank() && !invalidKey && !vm.busy) { Text("Сохранить ключ") }
            }
            Text("Сервис получит промпт и текущую ветку чата, включая фото и текст файлов.", Modifier.padding(bottom = 6.dp), fontSize = 13.sp, lineHeight = 18.sp, color = Muted)
        }
        Group("Ответы") {
            Row(Modifier.fillMaxWidth().clip(Inset).clickable { focus.clearFocus(); vm.editPrompt(forChat = false) }
                .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Glyph.File, null, Modifier.padding(end = 12.dp).size(21.dp), tint = Muted)
                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    Text("Системный промпт")
                    Text("Общий для чатов без своего промпта", fontSize = 13.sp, color = Muted)
                }
                Icon(Glyph.Right, null, Modifier.size(18.dp), tint = Muted)
            }
            HorizontalDivider(color = Raised)
            Text("Рассуждения", Modifier.padding(top = 12.dp, bottom = 5.dp))
            FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                efforts.forEach { level -> PreferenceChip(if (level == THINK_OFF) "Выкл." else level.replaceFirstChar { it.uppercase() },
                    (config[effortKey] ?: "high") == level) { vm.set(effortKey, level) } }
            }
        }
        Group("Язык диктовки") {
            FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                languages.forEach { (code, label) ->
                    PreferenceChip(label, (config[languageKey] ?: "ru") == code) { vm.set(languageKey, code) }
                }
            }
            Text("Речь распознаётся на телефоне. Аудио не сохраняется.", Modifier.padding(vertical = 6.dp), color = Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Appearance(vm, (config[sizeKey] ?: 16f).roundToInt(), config[scaleKey] ?: 0)
        if (!BuildConfig.DEBUG) Group("Обновления") { UpdateRow(vm) }
        TextButton(deleteChats, enabled = !vm.busy, modifier = Modifier.padding(vertical = 14.dp)) {
            Icon(Glyph.Delete, null, Modifier.padding(end = 9.dp).size(19.dp), tint = Danger)
            Text("Удалить все чаты", color = Danger)
        }
    }
}

@Composable private fun UpdateRow(vm: ChatModel) {
    val update = vm.updates
    val downloading = update.busy && update.release != null
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
            Text("darkseek ${BuildConfig.VERSION_NAME}")
            Text(update.status + if (downloading) " · ${update.percent}%" else "", fontSize = 13.sp, lineHeight = 18.sp, color = Muted)
        }
        TextButton({
            when {
                update.busy -> update.cancel()
                update.ready -> try { update.install() } catch (_: Exception) { vm.notice("Не удалось открыть установщик Android") }
                else -> update.start()
            }
        }, enabled = !update.ready || !vm.busy) {
            Text(when {
                update.busy -> "Отмена"
                update.ready -> "Установить"
                update.release != null -> "Скачать"
                else -> "Проверить"
            })
        }
    }
    if (downloading) LinearProgressIndicator(progress = { update.percent / 100f }, modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = Raised)
}

@Composable private fun ThemePicker(choose: (Theme) -> Unit) {
    val theme = LocalTheme.current
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup().padding(bottom = 10.dp)) {
        val columns = if (maxWidth >= 160.dp + with(LocalDensity.current) { 110.sp.toDp() }) 2 else 1
        Column {
            for (pair in Theme.entries.chunked(columns)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (item in pair) {
                        val active = item == theme
                        Row(Modifier.weight(1f).padding(vertical = 3.dp).clip(Inset)
                            .background(if (active) Selected else Paper)
                            .border(1.dp, if (active) Accent else Line, Inset)
                            .selectable(active, role = Role.RadioButton) { choose(item) }
                            .heightIn(min = 44.deviceDp).padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            if (item == Theme.Terra) BiomeIcon(Modifier.size(22.dp), cave = active && LocalAlternate.current)
                            else if (item == Theme.Works) WorksMark(Modifier.size(22.dp))
                            else Canvas(Modifier.size(22.dp).border(1.dp, item.outline, CircleShape)) {
                                drawCircle(item.paper)
                                drawArc(item.action, -45f, 180f, useCenter = true)
                                drawArc(item.accent, 135f, 90f, useCenter = true)
                            }
                            Text(item.label, Modifier.weight(1f), color = if (active) Accent else Ink, fontSize = 14.sp)
                            if (active) Icon(Glyph.Check, null, Modifier.size(16.dp), tint = Accent)
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun Appearance(vm: ChatModel, savedSize: Int, savedScale: Int) {
    var size by remember(savedSize) { mutableIntStateOf(savedSize) }
    var manual by remember(savedScale) { mutableIntStateOf(savedScale) }
    val percent = interfacePercent(size, manual)
    Group("Внешний вид") {
        ThemePicker { vm.set(themeKey, it.id) }
        if (LocalTheme.current.illustrated) {
            Cover(vm, Modifier.fillMaxWidth().height(92.dp), compact = true)
            Text("Нажмите на картинку, чтобы сменить иллюстрацию", Modifier.padding(vertical = 8.dp),
                fontSize = 13.sp, color = Muted)
        }
        // Only remeasure the preview as the thumb moves. Apply to the app on release.
        val previewHeight = with(LocalDeviceDensity.current) { 31.sp.toDp().value.roundToInt() + 68 }
        Box(Modifier.fillMaxWidth().height(previewHeight.deviceDp).clip(Inset).background(Paper),
            contentAlignment = Alignment.Center) {
            InterfaceScale(percent) {
                Column(Modifier.padding(horizontal = 13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Сообщение", fontSize = size.toFloat().chatSp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val compact = maxWidth < 226.dp
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            ToolChip(Glyph.Think, if (compact) "" else " Think", true, 10.dp)
                            Spacer(Modifier.weight(1f))
                            Icon(Glyph.Plus, null, Modifier.size(21.dp))
                            Icon(Glyph.Mic, null, Modifier.padding(horizontal = if (compact) 14.dp else 22.dp).size(21.dp))
                            Box(Modifier.size(35.dp).clip(SendShape).background(ActionFill).slotFrame(true), contentAlignment = Alignment.Center) {
                                Icon(Glyph.Up, null, Modifier.size(20.dp), tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
        Text("Размер текста · $size", Modifier.padding(top = 14.dp))
        SlimSlider(size.toFloat(), { size = it.roundToInt() }, "Размер текста", 6f..23f, steps = 16,
            onValueChangeFinished = { vm.set(sizeKey, size.toFloat()) })
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Интерфейс · $percent%", Modifier.weight(1f))
            PreferenceChip("Авто", manual == 0) {
                manual = if (manual == 0) percent else 0
                vm.set(scaleKey, manual)
            }
        }
        SlimSlider(percent.toFloat(), { manual = (it / 5).roundToInt() * 5 }, "Масштаб интерфейса", 70f..110f,
            steps = 7, onValueChangeFinished = { vm.set(scaleKey, manual) })
        Text("«Авто» подбирает размер кнопок и подписей под текст. Передвиньте ползунок, чтобы задать свой масштаб.",
            Modifier.padding(bottom = 6.dp), color = Muted, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun SlimSlider(value: Float, change: (Float) -> Unit, label: String, range: ClosedFloatingPointRange<Float>,
    steps: Int = 0, onValueChangeFinished: (() -> Unit)? = null) {
    Slider(value, change, Modifier.semantics { contentDescription = label }, valueRange = range, steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        thumb = { Box(Modifier.size(20.dp).background(Accent, CircleShape)) },
        track = { state -> SliderDefaults.Track(state, Modifier.height(5.dp), thumbTrackGapSize = 0.dp,
            drawStopIndicator = null, drawTick = { _, _ -> }) })
}
