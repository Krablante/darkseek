package com.krablante.darkseek

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

// Only this transparent layer redraws. Both covers use a 200 × 100 pixel grid.
@Composable internal fun TerraMotion(cave: Boolean) {
    val window = LocalWindowInfo.current
    var frame by remember { mutableIntStateOf(-1) }
    LaunchedEffect(cave) {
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
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        if (frame < 0) return@Canvas
        scale(size.width / 200, size.height / 100, Offset.Zero) {
            if (cave) grotto(frame) else forest(frame)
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
