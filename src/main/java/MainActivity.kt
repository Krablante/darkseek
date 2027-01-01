package com.krablante.darkseek

import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class MainActivity : ComponentActivity() {
    private val model by viewModels<ChatModel>()
    override fun onStop() {
        model.saveOnStop()
        super.onStop()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(0), navigationBarStyle = SystemBarStyle.dark(0))
        setContent {
            val prefs = model.prefs.collectAsState().value ?: return@setContent
            val theme = Theme.entries.firstOrNull { it.id == prefs[themeKey] } ?: Theme.Black
            LaunchedEffect(theme) {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = theme == Theme.White
                    isAppearanceLightNavigationBars = theme == Theme.White
                }
            }
            val alternate = theme.illustrated && prefs[theme.artKey] == true
            CompositionLocalProvider(LocalTheme provides theme, LocalAlternate provides alternate) {
                Home(model, prefs)
            }
        }
    }
}

@Composable private fun Home(vm: ChatModel, prefs: Preferences) {
    val size = prefs[sizeKey] ?: 16f
    val scale = interfacePercent(size.toInt(), prefs[scaleKey] ?: 0)
    MaterialTheme(colorScheme = LocalTheme.current.scheme, shapes = Shapes(extraSmall = Inset, small = Inset, medium = Round)) {
        Surface(Modifier.fillMaxSize()) {
            // A fixed Material line height leaves very large gaps in smaller text.
            ProvideTextStyle(LocalTextStyle.current.copy(lineHeight = 1.35.em, letterSpacing = 0.01.em)) {
                CompositionLocalProvider(LocalDeviceDensity provides LocalDensity.current) {
                    InterfaceScale(scale) { ChatScreen(vm, prefs, size) }
                }
            }
        }
    }
}

@Composable fun Confirm(title: String, close: () -> Unit, yes: () -> Unit) {
    AlertDialog(close, title = { Text(title, fontSize = 19.sp) }, confirmButton = {
        TextButton({ close(); yes() }) { Text("Удалить", color = Danger) }
    }, dismissButton = { TextButton(close) { Text("Отмена") } })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ChatScreen(vm: ChatModel, prefs: Preferences, size: Float) {
    val displayName = prefs[displayNameKey]
    if (displayName == null) NameDialog(null, onDismiss = { vm.set(displayNameKey, "") }) {
        vm.set(displayNameKey, it)
    }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val list = rememberLazyListState()
    var menu by remember { mutableStateOf(false) }
    val root = LocalView.current
    val overlay = vm.settings || vm.promptDraft != null
    LaunchedEffect(overlay, menu, drawer.targetValue) {
        if (overlay || menu || drawer.targetValue == DrawerValue.Open) {
            // Native selection handles live in separate windows above Compose overlays.
            (root.rootView.findFocus() as? android.widget.TextView)?.takeIf { it.isTextSelectable }?.clearFocus()
        }
        if (overlay) focus.clearFocus()
    }
    val export = rememberLauncherForActivityResult(CreateDocument("text/markdown")) { it?.let(vm::export) }
    fun close() { scope.launch { drawer.close() }; keyboard?.hide() }
    BackHandler(drawer.isOpen || vm.editing != null) { if (drawer.isOpen) close() else vm.edit(null) }
    vm.discardEdit?.let { proceed ->
        AlertDialog({ vm.discardEdit = null }, title = { Text("Отменить правки вопроса?", fontSize = 19.sp) },
            text = { Text("Изменения текста и вложений пропадут. Исходный вопрос и черновик сохранятся.") },
            dismissButton = { TextButton({ vm.discardEdit = null }) { Text("Остаться") } },
            confirmButton = { TextButton({ vm.discardEdit = null; proceed() }) { Text("Отменить правки", color = Danger) } })
    }
    // Anchor the visible text at the top. Only follow a growing answer while at the end.
    var follow by remember(vm.chat.id, vm.chat.leaf) { mutableStateOf(true) }
    LaunchedEffect(list, vm.chat.id, vm.chat.leaf) {
        snapshotFlow { Triple(list.layoutInfo, list.isScrollInProgress, follow) }.collect { (layout, moving, pinned) ->
            if (moving) {
                follow = !list.canScrollForward
            } else if (pinned && list.canScrollForward) {
                val last = layout.totalItemsCount - 1
                val visible = layout.visibleItemsInfo.lastOrNull()
                if (last >= 0) list.requestScrollToItem(last, if (visible?.index == last) visible.size else 0)
            }
        }
    }
    LaunchedEffect(drawer.targetValue) { if (drawer.targetValue == DrawerValue.Open) keyboard?.hide() }
    var width by remember { mutableIntStateOf(0) }
    fun slide(): Float {
        val offset = drawer.currentOffset
        return if (offset.isNaN() || width == 0) 0f else (width + offset).coerceIn(0f, width.toFloat())
    }
    val visible by remember { derivedStateOf { drawer.isOpen || slide() > 0f } }
    // Lay out once at the larger viewport. Follow the system IME in placement only until it settles.
    val bars = WindowInsets.systemBars
    val source = WindowInsets.imeAnimationSource.exclude(bars)
    val target = WindowInsets.imeAnimationTarget.exclude(bars)
    val ime = WindowInsets.ime.exclude(bars)
    val density = LocalDensity.current
    val reserved by remember(source, target, density) {
        derivedStateOf { minOf(source.getBottom(density), target.getBottom(density)) }
    }
    val bottom = reserved
    fun lift() = (ime.getBottom(density) - bottom).coerceAtLeast(0)
    // Focusing selectable text dismisses the IME. Keep the line under the finger
    // until the gesture ends, even if Android has already hidden the keyboard.
    var pressedIme by remember { mutableIntStateOf(0) }
    val heldIme = animateIntAsState(pressedIme, if (pressedIme == 0) tween(180) else snap(), label = "selection")
    val trackPress = Modifier.pointerInput(ime) {
        try {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pressedIme = ime.getBottom(this)
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                } while (event.changes.any { it.pressed })
                pressedIme = 0
            }
        } finally { pressedIme = 0 }
    }
    ModalNavigationDrawer(modifier = Modifier.background(HistoryBackground), drawerState = drawer,
        scrimColor = Color.Black.copy(alpha = .48f), gesturesEnabled = !vm.voice.active && !overlay, drawerContent = {
        Column(Modifier.widthIn(max = 448.deviceDp).fillMaxWidth(.78f).fillMaxHeight().onSizeChanged { width = it.width }
            .background(HistoryBackground).systemBarsPadding().then(if (visible) Modifier.imePadding() else Modifier)) {
            if (visible) Sidebar(vm, displayName.orEmpty(), ::close)
        }
    }) {
        BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer {
            translationX = slide()
            val fraction = translationX / width.coerceAtLeast(1)
            transformOrigin = TransformOrigin(0f, .5f)
            scaleX = 1f - fraction * .05f
            scaleY = scaleX
            shape = RoundedCornerShape((32 * fraction).dp)
            clip = fraction > 0f
        }.background(Paper).systemBarsPadding().padding(bottom = with(density) { bottom.toDp() })) {
            val short = maxHeight < 185.deviceDp
            val header = 50.dp.coerceAtLeast(42.deviceDp)
            val available = if (short) maxHeight else maxHeight - header
            val theme = LocalTheme.current
            val terra = theme == Theme.Terra
            if (!short && vm.messages.isNotEmpty()) ArtworkStrip(Modifier.fillMaxWidth().height(header + 28.dp))
            Column(Modifier.fillMaxSize()) {
                if (!short) Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp).heightIn(min = header), verticalAlignment = Alignment.CenterVertically) {
                    Action(Glyph.Menu, "История", enabled = !vm.voice.active) { scope.launch { drawer.open() } }
                    if (terra && vm.chat.title.isNotBlank()) BiomeIcon(Modifier.size(21.dp))
                    if (theme == Theme.Works && vm.chat.title.isNotBlank()) WorksMark(Modifier.size(22.dp))
                    Text(vm.chat.title, Modifier.weight(1f).padding(horizontal = 5.dp), maxLines = 1,
                        fontFamily = if (theme.illustrated) theme.titleFont else null,
                        overflow = TextOverflow.Ellipsis, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Action(Glyph.NewChat, "Новый чат", enabled = !vm.busy) { vm.open() }
                    Box {
                        Action(Glyph.More, "Меню", enabled = !vm.voice.active) { menu = true }
                        PopupMenu(menu, { menu = false }) {
                            if (!vm.busy || vm.streaming) Option("Промпт чата", Glyph.File, if (vm.chat.prompt != null) Accent else Ink) {
                                menu = false; vm.editPrompt(forChat = true)
                            }
                            Option("Настройки", Glyph.Settings) { menu = false; vm.settings = true }
                            if (vm.path.isNotEmpty() && !vm.busy) Option("Экспорт в Markdown", Glyph.Export) {
                                menu = false; export.launch(vm.chat.title.replace('/', '-') + ".md")
                            }
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                    if (vm.messages.isEmpty()) Backdrop(Modifier.matchParentSize())
                    if (vm.messages.isEmpty()) BoxWithConstraints(Modifier.align(Alignment.Center).offset { IntOffset(0, -lift() / 2) }) {
                        val showPrompt = maxHeight >= 190.dp
                        val sceneHeight = maxHeight - 190.dp
                        val animateCover = !overlay && !visible && !menu && displayName != null && !vm.voice.active
                        if (maxHeight >= 120.dp) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            when {
                                terra -> BiomePicker(vm)
                                theme.illustrated -> {
                                    if (sceneHeight >= 110.dp) {
                                        Cover(vm, Modifier.padding(horizontal = 18.dp)
                                            .widthIn(max = minOf(510.dp, sceneHeight * 2)).fillMaxWidth().aspectRatio(2f),
                                            animate = animateCover)
                                    }
                                    Ornament(Modifier.padding(top = 14.dp).size(112.dp, if (theme == Theme.Works) 24.dp else 14.dp))
                                }
                                else -> Whale(Modifier.size(62.dp), "DeepSeek")
                            }
                            Text(if (theme == Theme.Works) "ЧЕМ МОГУ ПОМОЧЬ?" else "Чем могу помочь?", fontFamily = theme.titleFont,
                                fontSize = 22.sp, fontWeight = if (theme == Theme.Works) FontWeight.Black else FontWeight.Medium,
                                letterSpacing = if (theme == Theme.Works) .45.sp else (-.45).sp,
                                modifier = Modifier.padding(top = 10.dp))
                            if (showPrompt) {
                                val custom = vm.chat.prompt != null
                                val tint = if (custom) Accent else Muted
                                val chip = if (terra || theme == Theme.Works) Inset else CircleShape
                                Row(Modifier.padding(top = 12.dp).clip(chip)
                                    .background(if (custom) Selected else Panel).slotFrame(custom).panelFinish(chip, custom)
                                    .clickable(enabled = !vm.voice.active && !vm.busy, role = Role.Button) { vm.editPrompt(forChat = true) }
                                    .heightIn(min = 38.dp).padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Glyph.File, null, Modifier.size(16.dp), tint = tint)
                                    Text(if (custom) "Свой промпт" else "Промпт чата", fontSize = 14.sp, color = tint)
                                }
                            }
                            if (terra && sceneHeight >= 110.dp) {
                                Cover(vm, Modifier.padding(top = 18.dp)
                                    .widthIn(max = minOf(540.dp, sceneHeight * 2)).fillMaxWidth().aspectRatio(2f),
                                    animate = animateCover)
                            }
                        }
                    } else LazyColumn(Modifier.fillMaxSize().then(trackPress).anchorChat(list, follow,
                        { (heldIme.value - bottom).coerceAtLeast(0) }, ::lift), list,
                        contentPadding = PaddingValues(horizontal = 17.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        if (vm.path.size > vm.messages.size) item { LaunchedEffect(vm.chat.leaf, vm.messages.size) { vm.older() } }
                        items(vm.messages.asReversed(), key = { it.id }) { msg ->
                            Message(vm, msg, size) { follow = false }
                        }
                    }
                    if (vm.forking) {
                        var slow by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) { delay(250); slow = true }
                        if (slow) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
                    }
                    androidx.compose.animation.AnimatedVisibility(!follow && list.canScrollForward,
                        Modifier.align(Alignment.BottomCenter).offset { IntOffset(0, -lift()) },
                        enter = fadeIn(tween(130)) + slideInVertically { it / 3 }, exit = fadeOut(tween(110))) {
                        FilledIconButton({ follow = true }, Modifier.padding(bottom = 6.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Raised)) {
                            Icon(Glyph.Down, "В конец", Modifier.size(20.dp), tint = Ink)
                        }
                    }
                }
                Box(Modifier.offset { IntOffset(0, -lift()) }.background(Paper)) {
                    Composer(vm, prefs[effortKey] ?: "high", size, prefs[searchKey], available)
                }
            }
        }
    }
    // Keep the chat mounted so that closing settings preserves the cursor and reading position.
    AnimatedVisibility(vm.settings, enter = fadeIn(tween(160)) + slideInHorizontally(tween(230)) { it / 5 },
        exit = fadeOut(tween(150)) + slideOutHorizontally(tween(180)) { it / 6 }) {
        // Keep the sliders under the user's finger until they leave settings.
        val settingsPercent = remember { interfacePercent(size.toInt(), prefs[scaleKey] ?: 0) }
        InterfaceScale(settingsPercent) { Surface(Modifier.fillMaxSize()) { Settings(vm) } }
    }
    AnimatedContent(vm.promptDraft, transitionSpec = {
        ((fadeIn(tween(140)) + slideInHorizontally(tween(190)) { it / 6 }) togetherWith fadeOut(tween(130))).using(null)
    }, label = "prompt") { draft ->
        if (draft != null) Surface(Modifier.fillMaxSize()) { PromptEditor(vm, draft) }
    }
}

@Composable private fun Modifier.anchorChat(list: LazyListState, follow: Boolean, hold: () -> Int, lift: () -> Int): Modifier {
    if (!follow) return padding(bottom = with(LocalDensity.current) { hold().toDp() })
    return layout { measurable, constraints ->
        // When the viewport shrinks, anchor this measure, before LazyColumn clips its children.
        // Observing layoutInfo here would trigger another measure on every scroll.
        Snapshot.withoutReadObservation {
            val previous = list.layoutInfo
            val last = previous.visibleItemsInfo.lastOrNull()
            if (!list.isScrollInProgress && previous.viewportSize.height > constraints.maxHeight &&
                last != null && last.index == previous.totalItemsCount - 1) {
                list.requestScrollToItem(last.index, last.size)
            }
        }
        val content = measurable.measure(constraints)
        layout(content.width, content.height) {
            // During the animation, consume the gap below a short conversation first.
            val travel = maxOf(lift(), hold())
            val gap = if (travel > 0) list.bottomGap() else 0
            content.placeWithLayer(0, (gap - travel).coerceAtMost(0))
        }
    }
}

private fun LazyListState.bottomGap(): Int {
    val info = layoutInfo
    val last = info.visibleItemsInfo.lastOrNull() ?: return 0
    return (info.viewportEndOffset - info.afterContentPadding - last.offset - last.size).coerceAtLeast(0)
}
