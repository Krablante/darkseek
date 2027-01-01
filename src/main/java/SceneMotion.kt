package com.krablante.darkseek

import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

// A short sideways look from the gallery. Leave the left edge to the history drawer.
@Composable internal fun WorksScene(yard: Boolean, modifier: Modifier, animate: Boolean) {
    val hall = ImageBitmap.imageResource(if (yard) R.drawable.works_yard else R.drawable.works_mill)
    val walk = ImageBitmap.imageResource(if (yard) R.drawable.works_ramp else R.drawable.works_walk)
    val near = ImageBitmap.imageResource(if (yard) R.drawable.works_quay else R.drawable.works_beams)
    var drag by remember { mutableFloatStateOf(0f) }
    val look by animateFloatAsState(drag, if (drag == 0f) tween(300) else snap(), label = "gallery")
    val pan = if (!animate) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.position.x < 72.dp.toPx() || !android.animation.ValueAnimator.areAnimatorsEnabled()) {
                return@awaitEachGesture
            }
            val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                ?: return@awaitEachGesture
            try {
                horizontalDrag(start.id) { change ->
                    drag = ((change.position.x - down.position.x) * 2 / size.width).coerceIn(-1f, 1f)
                    change.consume()
                }
            } finally { drag = 0f }
        }
    }
    Box(modifier.clipToBounds().then(pan)) {
        Canvas(Modifier.matchParentSize().graphicsLayer()) {
            gallery(look, 12f) {
                drawImage(hall, dstOffset = IntOffset.Zero, filterQuality = FilterQuality.None)
                if (yard && !animate) hoist(0)
            }
        }
        if (animate) SceneMotion(Theme.Works, yard) { look }
        Canvas(Modifier.matchParentSize().graphicsLayer()) {
            gallery(look, 25f) { drawImage(walk, dstOffset = IntOffset.Zero, filterQuality = FilterQuality.None) }
            gallery(look, 56f) { drawImage(near, dstOffset = IntOffset.Zero, filterQuality = FilterQuality.None) }
        }
    }
}

private inline fun DrawScope.gallery(look: Float, depth: Float, draw: DrawScope.() -> Unit) {
    val zoom = maxOf(size.width / 788, size.height / 360)
    withTransform({
        translate((size.width - 900 * zoom) / 2 + look * depth * zoom, (size.height - 360 * zoom) / 2)
        scale(zoom, zoom, Offset.Zero)
    }, draw)
}

// Only this transparent layer redraws while the viewpoint is still.
@Composable internal fun SceneMotion(theme: Theme, alternate: Boolean, look: () -> Float = { 0f }) {
    val window = LocalWindowInfo.current
    var frame by remember { mutableIntStateOf(-1) }
    LaunchedEffect(theme, alternate) {
        val motion = coroutineContext[MotionDurationScale]
        snapshotFlow { window.isWindowFocused && motion?.scaleFactor != 0f }.collectLatest { enabled ->
            if (!enabled) {
                frame = -1
                return@collectLatest
            }
            while (true) {
                delay(100)
                withFrameMillis { frame++ }
            }
        }
    }
    val drives = if (theme == Theme.Works) ImageBitmap.imageResource(R.drawable.works_drives) else null
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        if (frame < 0) {
            if (theme == Theme.Works && alternate) gallery(look(), 12f) { hoist(0) }
            return@Canvas
        }
        if (drives != null) {
            gallery(look(), 12f) {
                if (alternate) shipyard(frame) else mill(frame)
                // Twelve 48 px columns. The smaller winch drive sits below the mill drive.
                val side = if (alternate) 32 else 48
                drawImage(drives, srcOffset = IntOffset(frame % 12 * 48, if (alternate) 48 else 0),
                    srcSize = IntSize(side, side), dstSize = IntSize(side, side),
                    dstOffset = if (alternate) IntOffset(528, 249) else IntOffset(320, 126),
                    filterQuality = FilterQuality.None)
            }
            return@Canvas
        }
        val width = if (theme == Theme.Frost) 160 else 200
        val height = width / 2
        val zoom = maxOf(size.width / width, size.height / height)
        withTransform({
            translate((size.width - width * zoom) / 2, (size.height - height * zoom) / 2)
            scale(zoom, zoom, Offset.Zero)
        }) {
            when (theme) {
                Theme.Terra -> if (alternate) grotto(frame) else forest(frame)
                Theme.Frost -> frost(frame, alternate)
                Theme.Charms -> if (alternate) alley(frame) else castle(frame)
                else -> Unit
            }
        }
    }
}

private val gold = Color(0xffffe377)
private val ember = Color(0xfff58035)
private val mint = Color(0xff75f9e5)
private val ice = Color(0xffe0fff4)

private fun DrawScope.block(x: Int, y: Int, color: Color, w: Int = 1, h: Int = 1) =
    drawRect(color, Offset(x.toFloat(), y.toFloat()), Size(w.toFloat(), h.toFloat()))

private fun DrawScope.spark(x: Int, y: Int, age: Int, light: Color) {
    if (age !in 0..8) return
    val r = (4 - kotlin.math.abs(4 - age)) / 2
    block(x - r, y, light, 2 * r + 1)
    block(x, y - r, light, 1, 2 * r + 1)
    block(x, y, ice)
}

private fun DrawScope.forest(t: Int) {
    spark(44, 31, t % 39, mint)
    spark(127, 24, (t + 15) % 43, mint)
    spark(167, 30, (t + 9) % 32, ice)
    val flight = (t + 80) % 96
    if (flight < 19) {
        for (i in 0..22) {
            val d = flight * 5 - i
            if (d !in 0..65) continue
            block(112 - d, 8 + d / 3, ice.copy((23 - i) / 24f))
        }
        spark(47, 29, flight - 12, gold)
    }
    for (i in 0..2) {
        val age = (t + 7 * i) % 21
        val x = 93 + age / 2 + age * age / 55
        val y = 36 - age * 4 / 3
        val smoke = Color(0xffa6b6e3).copy((21 - age) * .028f)
        val r = 1 + age / 5
        block(x - r, y - 1, smoke, 2 * r + 1, 3)
        block(x - r + 1, y - 2, smoke, 2 * r - 1)
    }
    // Taper each tongue and bend its tip as it rises.
    for (i in -1..1) {
        val phase = (t + 3 * i + 8) % 8
        val h = (if (i == 0) 12 else 8) - kotlin.math.abs(4 - phase)
        for (j in 0 until h) {
            val x = 121 + i * 3 + (phase - 3) * j * j / (h * h)
            val r = (h - j) * 2 / h
            block(x - r, 73 - j, if (j < h / 2) gold else ember, 2 * r + 1)
            if (j < h - 2) block(x, 73 - j, if (j < h / 3) ice else gold)
        }
    }
    for (i in 0..4) {
        val age = (t + 5 * i) % 23
        val x = 117 + i * 2 + age * age / 48 + age % 3
        block(x, 67 - age, (if (age < 8) gold else ember).copy(1f - age / 24f), 1, 2)
    }
}

private fun DrawScope.grotto(t: Int) {
    spark(17, 68, t % 41, Color(0xfff391ff))
    spark(144, 40, (t + 12) % 34, mint)
    spark(182, 67, (t + 30) % 53, Color(0xfff391ff))
    for (i in 0..6) {
        val y = 60 + (t * 2 + i * 5) % 11
        block(130 + i, y, mint, 1, 2)
        block(127 + i * 2, 71 - (t + i * 2) % 3, ice)
    }
    for (i in 0..2) {
        val r = (t + i * 4) % 12
        block(131 - r, 72 + r / 2, mint.copy(1f - r / 12f), 4)
        block(133 + r, 72 + r / 2, mint.copy(1f - r / 12f), 4)
    }
    for (i in 0..6) {
        val phase = (t + i * 7) % 16
        block(86 + kotlin.math.abs(8 - phase), 70 + i * 2, gold.copy(.72f), 5 - i / 2)
    }
    // The chest opens briefly and a little cut gem rises out of it.
    val age = (t + 61) % 82
    if (age >= 31) return
    val lift = minOf(age, 30 - age, 4)
    block(76, 46 - lift, Color(0xff5c3440), 9, 4 + lift)
    block(76, 46 - lift, gold, 9)
    block(76, 50 - lift, gold, 9, lift)
    if (lift < 4) return
    val y = 47 - minOf(age - 4, 26 - age, 9)
    val width = 1 + kotlin.math.abs(age % 10 - 5) / 2
    for (j in -4..4) {
        val r = (4 - kotlin.math.abs(j)) * width / 4
        block(80 - r, y + j, if (j < 0) mint else Color(0xff27bfc3), 2 * r + 1)
        block(80 - r, y + j, if (j < 0) ice else mint)
    }
    spark(75, 37, age - 10, gold)
    spark(85, 35, age - 15, gold)
}

private fun DrawScope.frost(t: Int, garden: Boolean) {
    val snow = Color(0xfffff6ff)
    for (i in 0 until 35) {
        val y = (i * 23 + t / (1 + i % 3)) % 64
        val x = (i * 47 + 5 + kotlin.math.abs((t / 2 + i) % 14 - 7)) % 160
        if (garden || (x !in 55..60 && x !in 99..104 && y < 55)) {
            block(x, y, snow.copy(if (i % 3 == 0) .95f else .6f))
            if (i % 9 == 0) block(x - 1, y, snow.copy(.4f), 3)
        }
    }
    if (!garden) {
        for (i in 0..2) {
            val x = if (i == 2) 110 else 96 + i * 6
            val y = when (i) { 0 -> 43; 1 -> 51; else -> 39 }
            val phase = (t / 2 + i * 3) % 7
            block(x - 2, y - 5, Color(0xffffafdb).copy(.09f + phase * .02f), 5, 5)
            block(x + phase / 3 - 1, y - 5 - phase % 3, snow, 1, 3)
        }
        spark(87, 25, t % 57, snow)
        spark(36, 41, (t + 15) % 64, snow)
        return
    }
    for (side in -1..1 step 2) {
        for (i in 0..3) {
            val d = (t + i * 6) % 24
            if (d < 21) block(80 + side * d, (23 - d * .83 + d * d * .09).toInt() + 1, snow, 1, 2)
        }
        for (i in 0..5) {
            val drop = (t + i * 5) % 13
            val x = 80 + side * (4 + i * 3)
            block(x, 44 + drop, Color(0xffc1f4ff), 1, 2)
            if (i < 3) block(x, 32 + (drop + 5) % 11, snow)
        }
    }
    spark(80, 12, t % 31, snow)
    spark(28, 28, (t + 15) % 47, snow)
    spark(132, 28, (t + 23) % 49, snow)
}

private fun DrawScope.mill(t: Int) {
    for (i in 0..2) {
        val step = (t + i * 6) % 18
        block(355 - step * 2, 162 + step * 2 + step * step / 27, Color(0xffd38b87), 9 + step * 2 / 3, 1)
    }
    val heat = .06f + .015f * (t * 7 % 5)
    drawCircle(ember.copy(heat), 26f, Offset(482f, 229f))
    for (i in 0..15) {
        val fall = (t * 5 + i * 17) % 92
        block(471 + fall / 10 + i % 7, 135 + fall, if (i % 2 == 0) Color.White else gold, 2, 6)
    }
    for (i in 0..43) {
        val age = (t + i * 7) % 21
        val y = 231 - age * (16 + i % 6 - age) / 3
        if (y < 232) block(482 + (i % 11 - 5) * age / 2, y, if (age < 9) Color.White else ember, 2, 2)
    }
    for (i in 0..8) {
        val d = (t + i * 9) % 38
        block(466 + i * 7 + d / 3, 223 - d * 3, Color.White.copy((38 - d) / 45f), 1, 2)
    }
}

private fun DrawScope.hoist(t: Int) {
    // Ease into each stop, leaving the beam suspended above the deck.
    val y = 94 + (24 * kotlin.math.cos((t % 96) * Math.PI / 48)).toInt()
    val dark = Color(0xff080f16)
    val steel = Color(0xff688da0)
    for (side in -1..1 step 2) {
        block(442 + side * 2, 56, dark, 1, y - 56)
        drawLine(dark, Offset(442f, y + 5f), Offset(442f + side * 16, y + 17f), 1.5f)
    }
    block(438, y, dark, 9, 7)
    block(439, y + 1, Color(0xffb7af79), 7, 3)
    block(419, y + 17, dark, 47, 8)
    block(420, y + 18, steel, 45, 1)
    block(422, y + 20, Color(0xff304658), 41, 3)
    block(420, y + 23, steel, 45, 1)
}

private fun DrawScope.shipyard(t: Int) {
    hoist(t)
    for (i in 0..3) {
        block(486, 249 + (t + i * 8) % 32, Color(0xffb7d4df).copy(.46f), 32, 1)
    }
    for (i in 0..2) {
        val x = when (i) { 0 -> 457; 1 -> 548; else -> 586 }
        val y = when (i) { 0 -> 192; 1 -> 219; else -> 133 }
        val age = (t + i * 13) % 42
        if (age >= 19) continue
        spark(x, y, age, ice)
        if (age < 9) drawCircle(Color(0xff80e6ff).copy(.16f), 13f - age, Offset(x.toFloat(), y.toFloat()))
        for (j in 0..10) {
            val d = age - j / 2
            if (d in 1..13) block(x + d * (j % 5 - 2), y + d * d / 4 - d * (j % 3), Color(0xffcbecff), 1, 3)
        }
    }
    if (t % 24 < 8) {
        block(339, 61, Color(0xffec4955), 3, 2)
        block(431, 92, Color(0xffec4955), 3, 2)
    }
}

private fun DrawScope.castle(t: Int) {
    for (i in 0..13) {
        val phase = (t + i * 5) % 18
        val x = (if (i % 2 == 0) 142 else 61) + i * 13 % 23 - 10
        val light = if (i % 2 == 0) ice else gold
        block(x + phase / 2, 76 + i, light.copy((18 - phase) / 22f), 2 + i % 5)
    }
    for (i in 0..5) {
        val age = (t + i * 13) % 78
        val x = 15 + i * 30 + kotlin.math.abs(age % 24 - 12) / 3
        val y = 68 - age
        if (y < 2) continue
        block(x - 2, y - 1, ember.copy(.24f), 5, 5)
        block(x - 1, y, ember, 3, 3)
        block(x, y + 1, gold, 1, 2)
    }
    // A spell arcs from the spire and breaks into a ring of stars.
    val age = (t + 65) % 85
    for (i in 0..9) {
        val d = age - i
        if (d in 0..20) block(74 + d * 2, 16 + d * (d - 17) / 7, gold.copy(1f - i / 10f), 2, 1)
    }
    if (age in 20..38) for (i in 0..9) {
        val d = age - 20
        val a = i * Math.PI / 5
        val x = 114 + (d * kotlin.math.cos(a)).toInt()
        val y = 24 + (d * kotlin.math.sin(a)).toInt() + d * d / 30
        block(x, y, gold.copy(1f - d / 19f))
        spark(x, y, d - 6 - i % 4, gold)
    }
}

private fun DrawScope.alley(t: Int) {
    for (i in 0..3) {
        val age = (t + i * 7) % 28
        val x = 59 + (i * 3 + age / 3) % 7 - 3
        val y = 23 - age / 2
        block(x, y, mint.copy(1f - age / 30f), 2, 2)
        block(x, y, ice)
    }
    spark(136, 25, t % 35, gold)
    for (i in 0..12) {
        val y = 11 + Math.round(16 * kotlin.math.sin(i * Math.PI / 12)).toInt()
        spark(40 + i * 10, y, (t + 56 - i * 3) % 56, gold)
    }
    val age = (t + 77) % 96
    if (age > 70) return
    val x = age * 3 - 6
    val y = 15 + (6 * kotlin.math.sin(age * .21)).toInt()
    for (i in 1..6) block(x - 4 * i, y + i % 3, gold.copy(1f - i / 7f))
    block(x - 6, y - 4, Color(0xff612d32), 13, 9)
    block(x - 5, y - 3, Color(0xffffe5ad), 11, 7)
    for (i in -5..5) block(x + i, y - kotlin.math.abs(i) / 2, Color(0xffad653e))
    block(x - 1, y - 1, Color(0xffa41b31), 3, 3)
    block(x, y - 1, ember)
}
