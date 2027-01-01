package com.krablante.darkseek

import android.content.*
import android.text.Spannable
import android.text.SpannableString
import android.text.method.ArrowKeyMovementMethod
import android.text.style.ClickableSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LineHeightSpan
import android.view.MotionEvent
import android.view.textclassifier.TextClassifier
import android.widget.TextView
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import io.noties.markwon.*
import io.noties.markwon.core.MarkwonTheme
import io.noties.markwon.ext.latex.JLatexMathPlugin
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.ext.tables.TableTheme
import io.noties.markwon.inlineparser.MarkwonInlineParserPlugin
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.conflate
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.Node

private val tokens = Regex("""(?m)(//[^\n]*|#[^\n]*|"[^"\n]*"|'[^'\n]*')|\b(fun|val|var|if|else|while|for|return|true|false|null|in|def|class|import|from|async|await|function|const|let|new|public|private|int|void|print|SELECT|WHERE|FROM)\b|\b\d+\b""")
private val mathPool = java.util.concurrent.Executors.newFixedThreadPool(2)
// Markwon inserts blank lines between blocks and NBSP padding around fenced code.
// Shrink only these separators, keeping the original text and code indentation intact.
private fun blockSpacing(code: Boolean) = LineHeightSpan { text, start, end, _, _, metrics ->
    val spacer = if (code) (start == 0 || start == text.lastIndex) && text.getOrNull(start) == '\u00a0'
        else end == start + 1 && text[start] == '\n'
    if (spacer) {
        metrics.ascent = (metrics.ascent * .42f).toInt()
        metrics.descent = (metrics.descent * .42f).toInt()
        metrics.top = metrics.ascent
        metrics.bottom = metrics.descent
    }
}

private val Theme.codePaper get() = if (this == Theme.Black) Color(0xff181819) else panel

private fun renderer(context: Context, sizePx: Float, theme: Theme) = Markwon.builder(context)
    .usePlugin(MarkwonInlineParserPlugin.create())
    .usePlugin(StrikethroughPlugin.create())
    .usePlugin(TablePlugin.create(TableTheme.buildWithDefaults(context).tableCellPadding((sizePx * .25f).toInt()).build()))
    .usePlugin(JLatexMathPlugin.create(sizePx) {
        it.executorService(mathPool).inlinesEnabled(true).errorHandler { _, _ -> null }.theme().textColor(theme.ink.toArgb())
    })
    .usePlugin(object : AbstractMarkwonPlugin() {
        override fun afterRender(node: Node, visitor: MarkwonVisitor) {
            if (visitor.length() > 0) visitor.builder().setSpan(blockSpacing(node.firstChild is FencedCodeBlock), 0)
        }
        override fun configureTheme(builder: MarkwonTheme.Builder) {
            builder.blockMargin((sizePx * 1.2f).toInt()).bulletWidth((sizePx * .32f).toInt().coerceAtLeast(2))
                .linkColor(if (theme == Theme.Black) 0xff91afff.toInt() else theme.accent.toArgb())
                .codeBackgroundColor(if (theme == Theme.Black) 0xff28282a.toInt() else theme.raised.toArgb())
                .codeBlockBackgroundColor(theme.codePaper.toArgb()).headingBreakHeight(0)
                .headingTextSizeMultipliers(floatArrayOf(1.35f,1.24f,1.15f,1.1f,1f,1f))
            if (theme != Theme.Black) builder.blockQuoteColor(theme.accent.copy(alpha = .65f).toArgb())
        }
        override fun configureConfiguration(builder: MarkwonConfiguration.Builder) {
            builder.linkResolver { view, link -> openLink(view.context, link) }
            builder.syntaxHighlight { _, code -> SpannableString(code).apply {
                for (match in tokens.findAll(code)) {
                    val light = theme == Theme.White
                    val color = when {
                        match.groups[1] != null -> if (light) 0xff116638 else 0xffa9d99c
                        match.groups[2] != null -> if (light) 0xff6234ad else 0xffb9a2ff
                        light -> 0xff963814
                        theme == Theme.Frost -> 0xffffa5cb
                        else -> 0xffffb684
                    }
                    setSpan(ForegroundColorSpan(color.toInt()), match.range.first, match.range.last + 1, 33)
                }
            } }
        }
    }).build()

private val fences = Regex("(?ms)^```([^`\\n]*)(?:\\n|\\z)(.*?)(?:^```[ \\t]*$|\\z)")
private val markdownSyntax = Regex("""[\n`*_~#<>\[\\]|^\s*(?:[-+]|\d+[.)])\s""")

@Composable fun Markdown(text: String, size: Float, holdStream: ((Boolean) -> Unit)? = null) {
    if (holdStream == null && remember(text) { !markdownSyntax.containsMatchIn(text) }) {
        SelectionContainer { Text(text, fontSize = size.chatSp, lineHeight = (size * 1.35f).chatSp) }
        return
    }
    val context = LocalContext.current
    val sizePx = with(LocalDeviceDensity.current) { size.sp.toPx() }
    val theme = LocalTheme.current
    val engine = remember(sizePx, theme) { renderer(context, sizePx, theme) }
    val gap = with(LocalDensity.current) { (size * .55f).coerceIn(4f, 10f).chatSp.toDp() }
    val blocks = remember(text) { fences.findAll(text).toList() }
    Column {
        var start = 0
        // Keep each paragraph in the same Compose slot when the next code fence arrives.
        for (index in 0..blocks.size) {
            val block = blocks.getOrNull(index)
            val prose = text.substring(start, block?.range?.first ?: text.length).trim('\n')
            if (prose.isNotBlank()) RichText(prose, size, engine, holdStream, streaming = holdStream != null && block == null)
            if (block == null) break
            Column(Modifier.fillMaxWidth().padding(top = if (prose.isBlank()) 0.dp else gap).clip(Inset).background(theme.codePaper)) {
                Row(Modifier.fillMaxWidth().background(Raised).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Ornament(Modifier.padding(end = 8.dp).size(27.dp, 11.dp))
                    Text(block.groupValues[1].ifBlank { "Код" }, Modifier.weight(1f), color = if (theme.illustrated) Accent else Ink,
                        fontFamily = if (theme.illustrated) theme.titleFont else null, fontSize = 13.sp)
                    Action(Glyph.Copy, "Копировать код", Muted, diameter = 40.dp) {
                        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("code", block.groupValues[2]))
                    }
                }
                Box(Modifier.padding(horizontal = 8.dp)) { RichText(block.value, size, engine, holdStream, code = true) }
            }
            if (block.range.last < text.lastIndex) Spacer(Modifier.height(gap))
            start = block.range.last + 1
        }
    }
}

// Complete a split emphasis marker for display only. Keep the original Markdown for copy and export.
private fun preview(text: String): String {
    val line = text.substringAfterLast('\n')
    if ('`' in line || "**" !in line) return text
    val parts = line.split("**")
    if (parts.size % 2 != 0) return text
    val tail = parts.last()
    if (tail.isBlank()) return text.dropLast(tail.length + 2)
    return text.trimEnd().removeSuffix("*") + "**"
}

// LinkMovementMethod rewrites the selection on DOWN. Leave the gesture to
// Android's text editor and activate links only on an unselected tap.
private class SelectableText(context: Context) : TextView(context) {
    var hold: ((Boolean) -> Unit)? = null
    var held by mutableStateOf(false)
        private set
    private var touching = false

    init {
        breakStrategy = android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE
        includeFontPadding = false
        setLineSpacing(0f, 1.15f)
        setTextIsSelectable(true)
        setTextClassifier(TextClassifier.NO_OP) // Don't expand a word into a suggested entity.
        movementMethod = object : ArrowKeyMovementMethod() {
            private var down: ClickableSpan? = null
            override fun onTouchEvent(widget: TextView, buffer: Spannable, event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> down = if (hasSelection()) null else linkAt(buffer, event)
                    MotionEvent.ACTION_UP -> down?.let {
                        if (!hasSelection() && it === linkAt(buffer, event)) it.onClick(widget)
                    }
                }
                return super.onTouchEvent(widget, buffer, event)
            }
        }
    }

    private fun linkAt(buffer: Spannable, event: MotionEvent): ClickableSpan? {
        val line = layout.getLineForVertical(event.y.toInt())
        if (event.x !in layout.getLineLeft(line)..layout.getLineRight(line)) return null
        val offset = getOffsetForPosition(event.x, event.y)
        return buffer.getSpans(offset, offset, ClickableSpan::class.java).firstOrNull()
    }

    private fun updateHold() {
        val notify = hold ?: return
        val active = touching || hasSelection()
        if (active == held) return
        held = active
        notify(active)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            touching = true
            updateHold()
        }
        val handled = super.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            touching = false
            updateHold()
        }
        return handled
    }

    override fun onSelectionChanged(start: Int, end: Int) {
        super.onSelectionChanged(start, end)
        updateHold()
    }
}

@Composable private fun RichText(text: String, size: Float, engine: Markwon, hold: ((Boolean) -> Unit)?,
    code: Boolean = false, streaming: Boolean = false) {
    val input by rememberUpdatedState(text to streaming)
    // Keep the last formatted frame while parsing. Slow renders skip superseded chunks.
    val rendered by produceState<android.text.Spanned?>(null, engine, code) {
        snapshotFlow { input }.conflate().collect { (source, live) ->
            value = withContext(Dispatchers.Default) {
                val content = if (live) preview(source) else source
                runCatching {
                    val markdown = if (code) content else content.replace("\\(", "$$").replace("\\)", "$$").replace("\\[", "$$").replace("\\]", "$$")
                    // Blocks share a renderer whose table visitor has mutable per-render state.
                    synchronized(engine) { engine.toMarkdown(markdown) }
                }.getOrElse { SpannableString(source) }
            }
        }
    }
    val result = rendered
    if (result == null) return
    val theme = LocalTheme.current
    AndroidView(factory = ::SelectableText, modifier = Modifier.fillMaxWidth(), update = { view ->
        val ink = if (theme == Theme.Black) 0xffeeeeee.toInt() else theme.ink.toArgb()
        if (view.currentTextColor != ink) view.setTextColor(ink)
        view.highlightColor = theme.accent.copy(alpha = .3f).toArgb()
        view.hold = hold
        view.textSize = size
        // Parsing may have been in flight when the finger went down.
        if (!view.held && view.tag !== result) {
            // A focused TextView scrolls its new cursor (offset zero) into view on setText.
            if (view.isFocused) view.clearFocus()
            engine.setParsedMarkdown(view, result)
            view.tag = result
        }
    })
}
