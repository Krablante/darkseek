package com.krablante.darkseek

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import kotlin.math.roundToInt

@Composable fun Avatar(image: Bitmap, diameter: Dp) {
    Image(image.asImageBitmap(), null, Modifier.size(diameter).clip(CircleShape).background(Color.Black))
}

@Composable fun AvatarSetting(vm: ChatModel) {
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { it?.let(vm::chooseAvatar) }
    var removing by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clip(Inset).clickable(enabled = !vm.avatarBusy) {
            picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        }.heightIn(min = 48.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            val photo = vm.avatar
            if (photo == null) Icon(Glyph.Photo, null, Modifier.size(21.dp), tint = Muted) else Avatar(photo, 42.dp)
            Spacer(Modifier.width(12.dp))
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Аватар")
                Text(if (photo == null) "Выбрать фото" else "Заменить", color = Accent, fontSize = 14.sp)
            }
        }
        if (vm.avatarBusy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        else if (vm.avatar != null) Action(Glyph.Delete, "Удалить аватар", Muted) { removing = true }
    }
    if (removing) Confirm("Удалить аватар?", { removing = false }) { vm.saveAvatar(null) }
    vm.avatarDraft?.let { CropAvatar(it, vm) }
}

@Composable private fun CropAvatar(image: Bitmap, vm: ChatModel) {
    val bitmap = remember(image) { image.asImageBitmap() }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var x by rememberSaveable { mutableFloatStateOf(image.width / 2f) }
    var y by rememberSaveable { mutableFloatStateOf(image.height / 2f) }
    val shortSide = minOf(image.width, image.height)
    fun clampCenter() {
        val half = shortSide / zoom / 2f
        x = x.coerceIn(half, image.width - half)
        y = y.coerceIn(half, image.height - half)
    }
    fun cancel() { if (!vm.avatarBusy) vm.avatarDraft = null }
    val side = (shortSide / zoom).roundToInt().coerceAtLeast(1)
    val left = (x - side / 2f).roundToInt().coerceIn(0, image.width - side)
    val top = (y - side / 2f).roundToInt().coerceIn(0, image.height - side)
    Dialog(::cancel) {
        Column(Modifier.background(Panel, Round).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Аватар", fontSize = 20.sp)
            Spacer(Modifier.height(16.dp))
            Canvas(Modifier.weight(1f, fill = false).widthIn(max = 260.dp).aspectRatio(1f)
                .clip(CircleShape).background(Color.Black).pointerInput(image) {
                    detectTransformGestures { _, pan, scale, _ ->
                        val ratio = shortSide / zoom / size.width
                        x -= pan.x * ratio
                        y -= pan.y * ratio
                        zoom = (zoom * scale).coerceIn(1f, 5f)
                        clampCenter()
                    }
                }) {
                drawImage(bitmap, IntOffset(left, top), IntSize(side, side), dstSize = IntSize(size.width.toInt(), size.height.toInt()))
            }
            Spacer(Modifier.height(12.dp))
            SlimSlider(zoom, { zoom = it; clampCenter() }, "Масштаб", 1f..5f)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(::cancel, enabled = !vm.avatarBusy) { Text("Отмена") }
                Button({ vm.saveAvatar(Rect(left, top, left + side, top + side)) }, enabled = !vm.avatarBusy) { Text("Сохранить") }
            }
        }
    }
}
