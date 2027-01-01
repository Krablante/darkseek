package com.krablante.darkseek

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.booleanPreferencesKey

val Theme.illustrated get() = this != Theme.Black && this != Theme.White
val Theme.artKey get() = booleanPreferencesKey("art_$id")
val LocalAlternate = staticCompositionLocalOf { false }

@Composable private fun PixelScene(theme: Theme, alternate: Boolean, modifier: Modifier, alpha: Float = 1f) {
    val art = when (theme) {
        Theme.Frost -> if (alternate) R.drawable.frost_garden else R.drawable.frost_window
        Theme.Charms -> if (alternate) R.drawable.charms_alley else R.drawable.charms_castle
        Theme.Terra -> if (alternate) R.drawable.terra_grotto else R.drawable.terra
        else -> if (alternate) R.drawable.works_train else R.drawable.works_sunset
    }
    Image(ImageBitmap.imageResource(art), null, modifier, contentScale = ContentScale.Crop,
        filterQuality = FilterQuality.None, alpha = alpha)
}

@Composable fun ArtworkStrip(modifier: Modifier, footer: Boolean = false) {
    val theme = LocalTheme.current
    if (!theme.illustrated) return
    val shade = if (footer) theme.history else theme.paper
    Box(modifier) {
        PixelScene(theme, LocalAlternate.current, Modifier.matchParentSize(), alpha = .34f)
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(shade.copy(.75f),
            Color.Transparent, shade.copy(.7f)))))
        if (!footer) Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to shade, .38f to Color.Transparent, 1f to shade)))
    }
}

// All texture is drawn behind the welcome screen. No clock or frame loop while idle.
@Composable fun Backdrop(modifier: Modifier) {
    val theme = LocalTheme.current
    if (!theme.illustrated) return
    val alternate = LocalAlternate.current
    val candles = if (theme == Theme.Charms) ImageBitmap.imageResource(R.drawable.charms_candles) else null
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val radius = minOf(w, h) * .84f
        if (h < 120.dp.toPx() || radius < 1f) return@Canvas
        if (theme == Theme.Terra) {
            val random = kotlin.random.Random(if (alternate) 67 else 41)
            val light = if (alternate) Color(0xff75f9e5) else Color(0xffb4d7ff)
            val step = 1.6.dp.toPx()
            repeat(65) { i ->
                val x = random.nextFloat() * w
                val y = random.nextFloat() * h
                if (y < h * .2f || x < w * .13f || x > w * .87f) {
                    drawRect(light.copy(.55f), Offset(x, y), Size(step, step))
                    if (i % 5 == 0) {
                        drawRect(light.copy(.38f), Offset(x - step, y), Size(3 * step, step))
                        drawRect(light.copy(.38f), Offset(x, y - 2 * step), Size(step, 5 * step))
                    }
                }
            }
            return@Canvas
        }
        val light = if (theme == Theme.Charms) Color(0xffc7661d) else if (alternate) theme.accent else theme.action
        drawRect(Brush.radialGradient(listOf(light.copy(.24f), Color.Transparent), center, minOf(radius, h / 2)))
        if (candles != null) {
            if (h >= 370.dp.toPx()) {
                val width = minOf(w, h * .86f, 560.dp.toPx()).toInt()
                drawImage(candles, dstOffset = androidx.compose.ui.unit.IntOffset((w.toInt() - width) / 2, 0),
                    dstSize = androidx.compose.ui.unit.IntSize(width, width * candles.height / candles.width),
                    filterQuality = FilterQuality.None)
            }
        } else if (theme == Theme.Frost) {
            val random = kotlin.random.Random(if (alternate) 29 else 17)
            repeat(90) { i ->
                val x = random.nextFloat() * w
                val y = random.nextFloat() * h
                if (y < h * .24f || y > h * .8f || x < w * .1f || x > w * .9f) {
                    if (i % 7 == 0) glint(x, y, 2.dp.toPx())
                    else drawCircle(theme.accent.copy(.42f), (.4f + random.nextFloat()).dp.toPx(), Offset(x, y))
                }
            }
            val stroke = Stroke(.8.dp.toPx())
            for (scale in listOf(.51f, .54f)) {
                drawCircle(theme.accent.copy(.16f), radius * scale, center, style = stroke)
            }
            val top = center.y - radius * .54f
            glint(center.x, top, 6.dp.toPx())
            for (side in listOf(-1, 1)) {
                drawCircle(theme.accent.copy(.65f), 2.dp.toPx(), Offset(center.x + side * 21.dp.toPx(), top + 2.dp.toPx()))
            }
        } else {
            val step = 30.dp.toPx()
            val ink = theme.muted.copy(.09f)
            for (x in 0..(w / step).toInt()) {
                for (y in 0..(h / step).toInt()) {
                    val p = Offset((x + .5f) * step, (y + .5f) * step)
                    if (p.y > h - step) continue
                    drawLine(ink, p - Offset(3.dp.toPx(), 0f), p + Offset(3.dp.toPx(), 0f), 1.dp.toPx())
                    drawLine(ink, p - Offset(0f, 3.dp.toPx()), p + Offset(0f, 3.dp.toPx()), 1.dp.toPx())
                }
            }
            val tick = 9.dp.toPx()
            for (i in 1 until (w / tick).toInt()) {
                val height = if (i % 5 == 0) tick else tick * .4f
                drawLine(if (i % 5 == 0) theme.accent else theme.outline,
                    Offset(i * tick, h - tick), Offset(i * tick, h - tick - height), 1.dp.toPx())
            }
        }
    }
}

@Composable fun BiomePicker(vm: ChatModel) {
    val current = LocalAlternate.current
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (cave in listOf(false, true)) {
            val active = current == cave
            Row(Modifier.clip(Inset).background(if (active) Selected else Panel).slotFrame(active)
                .selectable(active, role = Role.RadioButton) { vm.set(Theme.Terra.artKey, cave) }
                .heightIn(min = 44.deviceDp).padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                BiomeIcon(Modifier.size(28.dp), cave)
                Text(if (cave) "Грот" else "Лес", fontFamily = FontFamily.Monospace,
                    color = if (active) Accent else Ink, fontSize = 14.sp)
            }
        }
    }
}

@Composable fun Cover(vm: ChatModel, modifier: Modifier, compact: Boolean = false, animate: Boolean = false) {
    val theme = LocalTheme.current
    val frost = theme == Theme.Frost
    val other = LocalAlternate.current
    val name = when (theme) {
        Theme.Frost -> if (other) "Лунный сад" else "Зимнее окно"
        Theme.Charms -> if (other) "Косой переулок" else "Хогвартс"
        Theme.Terra -> if (other) "Кристальный грот" else "Ночной лес"
        else -> if (other) "ЭЛЕКТРИЧКА" else "ПРОМЗОНА"
    }
    if (theme == Theme.Terra && !compact) {
        Crossfade(other, modifier.clickable(role = Role.Button, onClickLabel = "Сменить локацию") {
            vm.set(theme.artKey, !other)
        }.semantics { contentDescription = name }, label = "biome") { cave ->
            Box(Modifier.fillMaxSize()) {
                PixelScene(theme, cave, Modifier.matchParentSize())
                if (animate && cave == other) SceneMotion(theme, cave)
            }
        }
        return
    }
    val frame = when {
        compact -> Inset
        frost -> RoundedCornerShape(46, 46, 9, 9)
        theme == Theme.Charms -> RoundedCornerShape(26, 26, 6, 6)
        else -> CutCornerShape(topStart = 18.dp, bottomEnd = 18.dp)
    }
    Box(modifier.clip(frame).border(1.dp, Accent.copy(alpha = .52f), frame)
        .clickable(role = Role.Button, onClickLabel = "Сменить иллюстрацию") { vm.set(theme.artKey, !other) }) {
        Crossfade(other, Modifier.matchParentSize(), label = "illustration") { alternate ->
            Box(Modifier.fillMaxSize()) {
                PixelScene(theme, alternate, Modifier.matchParentSize())
                if (animate && alternate == other) SceneMotion(theme, alternate)
            }
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(.82f))))
        if (!compact) Canvas(Modifier.matchParentSize()) {
            if (frost) {
                for (i in 1..6) {
                    val x = size.width * i / 24f
                    val y = size.height * (.55f - i * .046f)
                    val r = (if (i % 3 == 1) 5 else 2).dp.toPx()
                    glint(x, y, r); glint(size.width - x, y, r)
                }
            } else if (theme == Theme.Works) {
                val step = 16.dp.toPx()
                for (i in 1 until (size.width / step).toInt()) {
                    drawRect(Color.Black.copy(.8f), Offset(i * step, 6.dp.toPx()), Size(9.dp.toPx(), 5.dp.toPx()))
                }
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(name, Modifier.weight(1f), color = Color.White, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                fontFamily = theme.titleFont, fontSize = if (theme == Theme.Works) 13.sp else 17.sp)
            Text(if (other) "02 / 02" else "01 / 02", color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Icon(Glyph.Right, null, Modifier.size(17.dp), tint = Color.White)
        }
    }
}

private fun DrawScope.glint(x: Float, y: Float, r: Float) {
    val light = Color(0xfff7ebff)
    drawLine(light, Offset(x - r, y), Offset(x + r, y), .9.dp.toPx())
    drawLine(light, Offset(x, y - r * 1.5f), Offset(x, y + r * 1.5f), .9.dp.toPx())
    drawCircle(light, r * .32f, Offset(x, y))
}

@Composable fun Ornament(modifier: Modifier) {
    val theme = LocalTheme.current
    if (!theme.illustrated) return
    if (theme == Theme.Terra) {
        Box(modifier, contentAlignment = Alignment.Center) {
            HorizontalDivider(color = Line)
            BiomeIcon(Modifier.fillMaxHeight().aspectRatio(1f))
        }
        return
    }
    Canvas(modifier) {
        val unit = minOf(size.height / 2, size.width / 6)
        if (theme == Theme.Charms) {
            for (side in listOf(-1, 1)) {
                val end = center.x + side * unit * 1.2f
                drawLine(theme.outline, Offset(end, center.y), Offset(if (side == 1) size.width else 0f, center.y), 1.dp.toPx())
                drawCircle(theme.accent, unit * .21f, Offset(end, center.y))
                drawLine(theme.accent, center - Offset(0f, unit * .92f), center + Offset(side * unit * .55f, 0f), 1.dp.toPx())
                drawLine(theme.accent, center + Offset(0f, unit * .92f), center + Offset(side * unit * .55f, 0f), 1.dp.toPx())
            }
        } else if (theme == Theme.Frost) {
            for (side in listOf(-1, 1)) {
                val x = center.x + side * unit * 1.6f
                val edge = if (side == 1) size.width else 0f
                drawLine(theme.outline, Offset(x, center.y), Offset(edge, center.y), 1.dp.toPx())
                if (size.width > 8 * unit) for (i in 1..3) {
                    val stem = Offset(x + (edge - x) * i / 5f, center.y)
                    for (up in listOf(-1, 1)) drawLine(theme.accent, stem,
                        stem + Offset(side * unit * .65f, up * unit * .46f), 1.dp.toPx(), StrokeCap.Round)
                }
                drawCircle(theme.accent, unit * .16f, Offset(center.x + side * unit, center.y))
            }
            glint(center.x, center.y, unit * .56f)
        } else {
            val step = unit * .72f
            for (x in 0 until (size.width / step).toInt()) for (y in -1..1) {
                drawCircle(if (x < 2) theme.accent else theme.outline.copy(.6f), unit * .18f,
                    Offset((x + .5f) * step, center.y + y * step))
            }
        }
    }
}

@Composable fun Modifier.panelFinish(shape: Shape, highlighted: Boolean = false): Modifier {
    val theme = LocalTheme.current
    return when (theme) {
        Theme.Charms -> {
            val brass = if (highlighted) theme.accent else theme.outline
            background(Brush.verticalGradient(listOf(brass.copy(.08f), Color.Transparent, Color.Black.copy(.16f))))
                .border(1.dp, Brush.linearGradient(listOf(brass, theme.line, brass, theme.line)), shape)
        }
        Theme.Frost -> {
            val rim = if (highlighted) Color(0xffedb9db) else Color(0xffb8add6)
            background(Brush.linearGradient(listOf(rim.copy(.16f), Color.Transparent, Color(0xff903560).copy(.27f))))
                .border(1.dp, Brush.linearGradient(listOf(rim.copy(.75f), rim.copy(.12f), rim.copy(.55f))), shape)
        }
        Theme.Works -> border(1.dp, if (highlighted) theme.action else theme.line, shape).drawBehind {
            val step = 5.dp.toPx()
            for (i in 1..3) {
                val x = size.width - (i + 1) * step
                drawLine(if (highlighted) theme.accent else theme.outline, Offset(x, step * .6f),
                    Offset(x - step * .6f, step * 1.55f), 1.5.dp.toPx())
            }
        }
        else -> this
    }
}
