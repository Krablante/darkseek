package com.krablante.darkseek

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*

val Blue = Color(0xff4d6bfe)
val Accent = Color(0xffa1baff)
val Selected = Color(0xff20345a)
val Panel = Color(0xff1b1c20)
val HistoryBackground = Color(0xff101114)
val Raised = Color(0xff292b31)
val Line = Color(0xff393b43)
val Ink = Color(0xfff3f4f7)
val Muted = Color(0xffa7abb6)
val Danger = Color(0xffff918c)
val Round = RoundedCornerShape(20.dp)
val Inset = RoundedCornerShape(14.dp)

// One 5% step per two text sizes. At 12 sp the controls use 80%, at 16 sp 90%.
fun interfacePercent(size: Int, manual: Int): Int = if (manual > 0) manual.coerceIn(70, 110)
    else (50 + (size + 1) / 2 * 5).coerceIn(70, 95)

// Keep the system's sp conversion for message text, including Android's nonlinear font scaling.
val LocalDeviceDensity = staticCompositionLocalOf<Density> { error("Missing device density") }

@Composable fun InterfaceScale(percent: Int, content: @Composable () -> Unit) {
    val device = LocalDeviceDensity.current
    val density = remember(device, percent) { Density(device.density * percent / 100f, device.fontScale) }
    CompositionLocalProvider(LocalDensity provides density, content = content)
}

val Float.chatSp: TextUnit
    @Composable @ReadOnlyComposable get() {
        val px = with(LocalDeviceDensity.current) { this@chatSp.sp.toPx() }
        return with(LocalDensity.current) { px.toSp() }
    }

// Small glyphs still need room for a finger. Do not scale the minimum hit area down with the artwork.
val Int.deviceDp: Dp
    @Composable @ReadOnlyComposable get() = (this * LocalDeviceDensity.current.density / LocalDensity.current.density).dp

val Night = darkColorScheme(
    primary = Accent, onPrimary = Color(0xff0c2044), primaryContainer = Selected, onPrimaryContainer = Accent,
    secondary = Accent, secondaryContainer = Selected, onSecondaryContainer = Accent,
    background = Color.Black, onBackground = Ink, surface = Color.Black, onSurface = Ink,
    surfaceContainer = Panel, surfaceContainerHigh = Panel, surfaceContainerHighest = Raised,
    surfaceVariant = Raised, onSurfaceVariant = Muted, outline = Color(0xff666974), outlineVariant = Line,
    error = Danger
)

// All paths use the same 24 dp grid and round terminals. Build once, outside composition.
object Glyph {
    private fun icon(path: String, solid: Boolean = false) = ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f
    ).addPath(addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = 1.85f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        fill = if (solid) SolidColor(Color.Black) else null).build()

    val Menu = icon("M3 8H21 M3 16H15")
    val NewChat = icon("M12 4H8Q3 4 3 9V16Q3 21 8 21H15Q20 21 20 16V12 M10 14L11 10L18 3Q19.5 1.5 21 3Q22.5 4.5 21 6L14 13Z")
    val Fork = icon("M6 3V16 M3.5 18.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0 M6 16C6 9 18 15 18 7V3 M14 7L18 3L22 7")
    val More = icon("M4.5 11.4a.6 .6 0 1 1 0 1.2a.6 .6 0 1 1 0 -1.2 M12 11.4a.6 .6 0 1 1 0 1.2a.6 .6 0 1 1 0 -1.2 M19.5 11.4a.6 .6 0 1 1 0 1.2a.6 .6 0 1 1 0 -1.2", true)
    val Settings = icon("M3 7H6 M12 7H21 M3 17H12 M18 17H21 M6 7a3 3 0 1 0 6 0a3 3 0 1 0 -6 0 M12 17a3 3 0 1 0 6 0a3 3 0 1 0 -6 0")
    val List = icon("M4 6H5 M4 12H5 M4 18H5 M10 6H21 M10 12H21 M10 18H21")
    val Export = icon("M12 15V3 M7 8L12 3L17 8 M4 13V17Q4 21 8 21H16Q20 21 20 17V13")
    val Up = icon("M12 20V4 M5 11L12 4L19 11")
    val Down = icon("M12 4V20 M5 13L12 20L19 13")
    val Back = icon("M20 12H4 M11 5L4 12L11 19")
    val Left = icon("M15 6L9 12L15 18")
    val Right = icon("M9 6L15 12L9 18")
    val Expand = icon("M6 9L12 15L18 9")
    val Check = icon("M4 12L9.5 17.5L20 6.5")
    val Close = icon("M5 5L19 19 M19 5L5 19")
    val Plus = icon("M12 3V21 M3 12H21")
    val Think = icon("M9 17C8 14 5 14 5 9A7 7 0 0 1 19 9C19 14 16 14 15 17Z M10 21H14 M12 17V12L9.5 9.5 M12 12L14.5 9.5")
    val Globe = icon("M2.5 12a9.5 9.5 0 1 0 19 0a9.5 9.5 0 1 0 -19 0 M2.5 12H21.5 M12 2.5C6.5 7 6.5 17 12 21.5C17.5 17 17.5 7 12 2.5")
    val Search = icon("M3 10.5a7.5 7.5 0 1 0 15 0a7.5 7.5 0 1 0 -15 0 M16 16L21 21")
    val Mic = icon("M8.5 6a3.5 3.5 0 1 1 7 0V11a3.5 3.5 0 1 1 -7 0Z M5 11a7 7 0 0 0 14 0 M12 18V21.5")
    val Play = icon("M7 5Q7 3 9 4L20 11Q21.5 12 20 13L9 20Q7 21 7 19Z", true)
    val Pause = icon("M8 5H9V19H8Z M15 5H16V19H15Z", true)
    val Stop = icon("M8 6H16Q18 6 18 8V16Q18 18 16 18H8Q6 18 6 16V8Q6 6 8 6Z", true)
    val File = icon("M14 2.5H8Q4.5 2.5 4.5 6V18Q4.5 21.5 8 21.5H16Q19.5 21.5 19.5 18V8Z M14 3V6Q14 8 16 8H19 M8.5 12H15.5 M8.5 16H13")
    val Photo = icon("M3 8Q3 3 8 3H16Q21 3 21 8V16Q21 21 16 21H8Q3 21 3 16Z M4 18L8 14Q9 13 10 14L12 16L16 12Q17 11 18 12L21 15 M8 8.5a1 1 0 1 0 2 0a1 1 0 1 0 -2 0")
    val Edit = icon("M3 21L4.5 15.5L16.5 3.5Q18.5 1.5 20.5 3.5Q22.5 5.5 20.5 7.5L8.5 19.5Z M14 6L18 10")
    val Delete = icon("M3 6H21 M9 6V4Q9 2.5 11 2.5H13Q15 2.5 15 4V6 M5.5 6L6.4 18.5Q6.6 21.5 10 21.5H14Q17.4 21.5 17.6 18.5L18.5 6 M10 10V17 M14 10V17")
    val Copy = icon("M8 12Q8 8 12 8H17Q21 8 21 12V17Q21 21 17 21H12Q8 21 8 17Z M4 15Q3 14 3 12V7Q3 3 7 3H12Q14 3 15 4")
    val Retry = icon("M3 10A9.2 9.2 0 0 1 19.7 7L21 9 M21 4V9H16 M21 14A9.2 9.2 0 0 1 4.3 17L3 15 M3 20V15H8")
    val Text = icon("M4 8V5H20V8 M12 5V19 M8 19H16")
    val User = icon("M8 7a4 4 0 1 0 8 0a4 4 0 1 0 -8 0 M4 21C4 12 20 12 20 21")
}

@Composable fun Action(icon: ImageVector, label: String, color: Color = Ink, enabled: Boolean = true,
    diameter: Dp = 48.dp, click: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) .86f else 1f, spring(stiffness = 950f), label = "press")
    IconButton(click, Modifier.size(diameter.coerceAtLeast(38.deviceDp)), enabled = enabled, interactionSource = interaction) {
        Icon(icon, label, Modifier.size(if (diameter < 48.dp) 18.dp else 21.dp)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }, tint = if (enabled) color else Muted.copy(alpha = .43f))
    }
}

@Composable fun PopupMenu(open: Boolean, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    // A popup has a separate Android view which supplies the system density again.
    val density = LocalDensity.current
    DropdownMenu(open, dismiss, shape = Round, containerColor = Raised, border = BorderStroke(1.dp, Line)) {
        CompositionLocalProvider(LocalDensity provides density) { content() }
    }
}

@Composable fun Option(text: String, icon: ImageVector, color: Color = Ink, click: () -> Unit) {
    DropdownMenuItem({ Text(text, color = color, fontSize = 15.sp) }, click, Modifier.heightIn(min = 40.deviceDp),
        leadingIcon = { Icon(icon, null, Modifier.size(21.dp), tint = color) })
}

@Composable fun Choice(text: String, selected: Boolean, click: () -> Unit) {
    DropdownMenuItem({ Text(text, color = if (selected) Accent else Ink, fontSize = 15.sp) }, click, Modifier.heightIn(min = 40.deviceDp),
        trailingIcon = { if (selected) Icon(Glyph.Check, null, Modifier.size(20.dp), tint = Accent) })
}

@Composable fun Modifier.pill(active: Boolean): Modifier {
    val color by animateColorAsState(if (active) Selected else Raised, tween(155), label = "selection")
    return clip(CircleShape).background(color)
}
