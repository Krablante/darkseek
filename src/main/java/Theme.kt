package com.krablante.darkseek

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

enum class Theme(
    val id: String, val label: String,
    val paper: Color, val history: Color, val panel: Color, val raised: Color, val line: Color,
    val ink: Color, val muted: Color, val accent: Color, val action: Color, val selected: Color,
    val outline: Color, val danger: Color, radius: Int, inset: Int, composer: Int
) {
    Black("black", "Чёрная",
        Color.Black, Color(0xff101114), Color(0xff1b1c20), Color(0xff292b31), Color(0xff393b43),
        Color(0xfff3f4f7), Color(0xffa7abb6), Color(0xffa1baff), Color(0xff4d6bfe), Color(0xff20345a),
        Color(0xff666974), Color(0xffff918c), 20, 14, 24),
    White("white", "Белая",
        Color.White, Color(0xfff7f8fc), Color(0xfff1f3f8), Color(0xffe3e7f0), Color(0xffc5cbd9),
        Color(0xff151923), Color(0xff50596c), Color(0xff173ea9), Color(0xff3859dc), Color(0xffd4e1ff),
        Color(0xff747c90), Color(0xffb21c32), 20, 14, 24),
    Frost("frost", "Иней",
        Color(0xff15121c), Color(0xff1c1824), Color(0xff292333), Color(0xff3b3044), Color(0xff57495f),
        Color(0xfffaf5ff), Color(0xffc8bed2), Color(0xffe1d5ff), Color(0xffa34569), Color(0xff5d2946),
        Color(0xff9789a9), Color(0xffffa5b9), 28, 21, 32),
    Works("works", "Цех",
        Color(0xff101922), Color(0xff15232c), Color(0xff1d303b), Color(0xff2b414b), Color(0xff49616b),
        Color(0xfffff3d5), Color(0xffc1ceca), Color(0xffffcf7c), Color(0xffbe2822), Color(0xff702522),
        Color(0xff8ea7a8), Color(0xffff9480), 3, 2, 4),
    Terra("terra", "Терра",
        Color(0xff0f1736), Color(0xff141f48), Color(0xff1e3068), Color(0xff2c4389), Color(0xff5474c4),
        Color(0xfffff9e9), Color(0xffc5d5ff), Color(0xffffdb73), Color(0xff287443), Color(0xff244c44),
        Color(0xff92afff), Color(0xffffaaa1), 6, 4, 7),
    Charms("charms", "Чары",
        Color(0xff151015), Color(0xff20171a), Color(0xff30201c), Color(0xff442b22), Color(0xff755039),
        Color(0xfffff2d9), Color(0xffd9c1a3), Color(0xffffd183), Color(0xff247059), Color(0xff16453b),
        Color(0xffca995d), Color(0xffff9f91), 16, 10, 18);

    val groupShape = RoundedCornerShape(radius.dp)
    val insetShape = RoundedCornerShape(inset.dp)
    val composerShape = RoundedCornerShape(composer.dp)
    val bubble = RoundedCornerShape((radius - 1).dp, (radius - 1).dp, (radius / 3 + 1).dp, (radius - 1).dp)
    val titleFont get() = when (this) {
        Frost, Charms -> FontFamily.Serif
        Works -> FontFamily.SansSerif
        Terra -> FontFamily.Monospace
        else -> null
    }
    val scheme by lazy {
        val base = if (this == White) lightColorScheme() else darkColorScheme()
        base.copy(primary = accent, onPrimary = if (this == Black) Color(0xff0c2044) else paper,
            primaryContainer = selected, onPrimaryContainer = accent, secondary = accent,
            secondaryContainer = selected, onSecondaryContainer = accent,
            background = paper, onBackground = ink, surface = paper, onSurface = ink, surfaceTint = accent,
            surfaceContainerLow = history, surfaceContainer = panel, surfaceContainerHigh = panel,
            surfaceContainerHighest = raised, surfaceVariant = raised, onSurfaceVariant = muted,
            outline = outline, outlineVariant = line, error = danger)
    }
}

val LocalTheme = staticCompositionLocalOf { Theme.Black }
val Paper @Composable get() = LocalTheme.current.paper
val ActionFill @Composable get() = LocalTheme.current.action
val Accent @Composable get() = LocalTheme.current.accent
val Selected @Composable get() = LocalTheme.current.selected
val Panel @Composable get() = LocalTheme.current.panel
val HistoryBackground @Composable get() = LocalTheme.current.history
val Raised @Composable get() = LocalTheme.current.raised
val Line @Composable get() = LocalTheme.current.line
val Ink @Composable get() = LocalTheme.current.ink
val Muted @Composable get() = LocalTheme.current.muted
val Danger @Composable get() = LocalTheme.current.danger
val Round @Composable get() = LocalTheme.current.groupShape
val Inset @Composable get() = LocalTheme.current.insetShape

val SlotEdge @Composable get() = if (LocalTheme.current == Theme.Terra && LocalAlternate.current)
    Color(0xff8475d5) else Line

val SendShape @Composable get() = when (LocalTheme.current) {
    Theme.Works, Theme.Terra -> Inset
    else -> androidx.compose.foundation.shape.CircleShape
}

@Composable fun Modifier.slotFrame(active: Boolean = false): Modifier {
    if (LocalTheme.current != Theme.Terra) return this
    val rim = if (active) Accent else SlotEdge
    val glass = if (LocalAlternate.current) Color(0xff8748bc) else Color(0xff689eff)
    return background(Brush.verticalGradient(listOf(glass.copy(.22f), Color.Transparent, Color.Black.copy(.17f))))
        .border(2.dp, rim, Inset)
}

@Composable fun BiomeIcon(modifier: Modifier, cave: Boolean = LocalAlternate.current) {
    val icon = if (cave) R.drawable.crystal else R.drawable.turf
    Image(ImageBitmap.imageResource(icon), null, modifier, filterQuality = FilterQuality.None)
}

@Composable fun WorksMark(modifier: Modifier) {
    Image(ImageBitmap.imageResource(R.drawable.works_mark), null, modifier, filterQuality = FilterQuality.None)
}

@Composable fun Whale(modifier: Modifier, description: String? = null) {
    val theme = LocalTheme.current
    val mark = when (theme) {
        Theme.Frost -> modifier.drawBehind {
            drawCircle(Brush.radialGradient(listOf(theme.accent.copy(alpha = .2f), Color.Transparent),
                radius = size.width * 1.6f), radius = size.width * 1.6f)
        }
        Theme.Works -> modifier.drawBehind {
            for (side in listOf(-1, 1)) for (x in 0..5) for (y in -2..2) {
                drawCircle(if (x == 0 && y == 0) theme.accent else theme.line, 1.4.dp.toPx(),
                    center + Offset(side * (size.width * .75f + (x * 7).dp.toPx()), (y * 7).dp.toPx()))
            }
        }
        else -> modifier
    }
    Image(painterResource(R.drawable.whale), description, mark,
        colorFilter = if (theme == Theme.Frost || theme == Theme.Works) ColorFilter.tint(theme.accent) else null)
}
