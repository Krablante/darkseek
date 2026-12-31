package com.krablante.darkseek

import android.Manifest.permission.RECORD_AUDIO
import android.app.Application
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.content.res.AssetManager
import android.media.AudioFormat.*
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.compose.runtime.*
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.*
import org.json.JSONArray
import kotlin.math.sqrt

val languageKey = stringPreferencesKey("dictationLanguage")
val languages = mapOf("ru" to "Русский", "en" to "English", "uk" to "Українська")

private object TinyAsr {
    init { System.loadLibrary("voice") }
    external fun load(assets: AssetManager): Long
    external fun start(models: Long, language: String): Long
    external fun decode(session: Long, block: ShortArray?, count: Int): ByteArray
    external fun end(session: Long)
    external fun unload(models: Long)
}

private class Transcript {
    private val text = StringBuilder()
    private var committed = 0

    private fun append(words: JSONArray) {
        for (i in 0 until words.length()) {
            val word = words.getJSONObject(i)
            if (text.isNotEmpty() && !word.optBoolean("join")) text.append(' ')
            text.append(word.getString("text"))
        }
    }

    fun update(bytes: ByteArray) {
        val events = JSONArray(bytes.decodeToString())
        for (i in 0 until events.length()) {
            val event = events.getJSONObject(i)
            when (event.getString("type")) {
                "commit", "replace" -> {
                    text.setLength(if (event.getString("type") == "replace") 0 else committed)
                    append(event.getJSONArray("words"))
                    committed = text.length
                }
                "partial" -> {
                    text.setLength(committed)
                    append(event.getJSONArray("open"))
                    append(event.getJSONArray("tail"))
                }
            }
        }
    }
    override fun toString() = text.toString()
}

class Dictation(private val app: Application, private val scope: CoroutineScope) {
    private val worker = Dispatchers.IO.limitedParallelism(1)
    private var models = 0L
    private var expiry: Job? = null
    private enum class End { PAUSE, FINISH, CANCEL }
    @Volatile private var end: End? = null
    private var samples = 0L
    var paused by mutableStateOf(false); private set
    var active by mutableStateOf(false); private set
    var finishing by mutableStateOf(false); private set
    var preview by mutableStateOf(""); private set
    var seconds by mutableIntStateOf(0); private set
    var level by mutableFloatStateOf(0f); private set
    var listening by mutableStateOf(false); private set

    fun pause() = request(End.PAUSE)
    fun stop(cancel: Boolean = false) = request(if (cancel) End.CANCEL else End.FINISH)
    fun clearPause() { paused = false }

    private fun request(reason: End) {
        if (!active || (finishing && reason != End.CANCEL)) return
        end = reason
        finishing = true
    }

    private fun release() {
        if (models != 0L) TinyAsr.unload(models)
        models = 0L
    }

    fun close() {
        stop(true)
        expiry?.cancel()
        worker.dispatch(kotlin.coroutines.EmptyCoroutineContext, ::release)
    }

    suspend fun record(language: String, notice: (String) -> Unit): String? {
        expiry?.cancel()
        val continuing = paused
        if (!continuing) samples = 0L
        val start = samples
        paused = false
        end = null
        finishing = false
        listening = false
        preview = ""
        seconds = (samples / 16000).toInt()
        level = 0f
        active = true
        try {
            val result = withContext(worker) { capture(language) }
            if (end == End.CANCEL) return null
            if (result.isBlank() && end != End.PAUSE) notice("Не удалось разобрать речь. Попробуйте ещё раз")
            return result.takeIf { it.isNotBlank() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: LinkageError) {
            notice("Распознавание речи недоступно на этом устройстве")
        } catch (_: Exception) {
            if (end != End.CANCEL) notice("Диктовка прервалась. Проверьте доступ к микрофону")
            return preview.takeIf { end != End.CANCEL && it.isNotBlank() }
        } finally {
            // Each pause commits a separate transcript. Later ASR corrections only affect new speech.
            if (end == End.CANCEL) samples = start
            seconds = (samples / 16000).toInt()
            paused = end == End.PAUSE || (continuing && end == End.CANCEL)
            listening = false
            finishing = false
            active = false
            preview = ""
            expiry = scope.launch(worker) { delay(180_000); release() }
        }
        return null
    }

    private fun capture(language: String): String {
        check(app.checkSelfPermission(RECORD_AUDIO) == PERMISSION_GRANTED)
        val minimum = AudioRecord.getMinBufferSize(16000, CHANNEL_IN_MONO, ENCODING_PCM_16BIT)
        check(minimum > 0)
        // Buffer the first words while the model is loading on a cold start.
        val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000,
            CHANNEL_IN_MONO, ENCODING_PCM_16BIT, maxOf(minimum, 96000))
        var session = 0L
        try {
            if (end != null) return ""
            mic.startRecording()
            check(mic.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            listening = true
            if (models == 0L) models = TinyAsr.load(app.assets)
            check(models != 0L)
            session = TinyAsr.start(models, language)
            check(session != 0L)
            val block = ShortArray(1600)
            val transcript = Transcript()
            while (end == null) {
                val n = mic.read(block, 0, block.size)
                check(n > 0)
                samples += n
                seconds = (samples / 16000).toInt()
                var energy = 0f
                for (i in 0 until n) energy += block[i] * block[i]
                val rms = sqrt(energy / n)
                level = rms / (rms + 1800f)
                val events = TinyAsr.decode(session, block, n)
                if (events.size > 2) {
                    transcript.update(events)
                    preview = transcript.toString()
                }
            }
            // Drain only the audio already queued at stop, even on a slow CPU.
            val tail = if (end == End.CANCEL) null else ShortArray(mic.bufferSizeInFrames)
            val remaining = if (tail == null) 0 else mic.read(tail, 0, tail.size, AudioRecord.READ_NON_BLOCKING)
            mic.stop()
            if (end == End.CANCEL) return ""
            samples += remaining.coerceAtLeast(0)
            for (offset in 0 until remaining step block.size) {
                val count = minOf(block.size, remaining - offset)
                tail!!.copyInto(block, 0, offset, offset + count)
                transcript.update(TinyAsr.decode(session, block, count))
            }
            transcript.update(TinyAsr.decode(session, null, 0))
            return transcript.toString()
        } finally {
            mic.release()
            if (session != 0L) TinyAsr.end(session)
        }
    }
}
