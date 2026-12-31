package com.krablante.darkseek

import android.os.SystemClock.elapsedRealtime
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import java.io.*
import java.net.*

// One in-flight reply, including any tool rounds and the last durable checkpoint.
class Reply(private val msg: Msg) {
    private val api = Stream()
    private var generation: Job? = null
    private var stopped = false
    var partial by mutableStateOf(msg.copy(status = ""))
        private set
    var searchStage by mutableStateOf("")
        private set

    fun stop() {
        stopped = true
        generation?.cancel()
        api.stop()
    }

    suspend fun generate(p: Provider, token: String, effort: String, prompt: String, question: String?,
        dir: File, ids: List<Long>, history: History, notice: (String) -> Unit): Msg {
        val thought = StringBuilder()
        var renderedThought = ""
        val text = StringBuilder()
        var ignoredOff = false
        var seconds = 0
        var status = ""
        var sources = ""
        fun snapshot(web: Web? = null): Msg {
            val answer = text.toString()
            if (thought.length != renderedThought.length) renderedThought = thought.toString()
            return msg.copy(text = web?.link(answer) ?: answer, thought = renderedThought, seconds = seconds, status = status, sources = sources)
        }
        val web = if (question != null) {
            searchStage = "Готовлю запрос…"
            Web(question) { stage, refs ->
                text.clear()
                sources = refs
                searchStage = stage
                partial = snapshot()
            }
        } else null
        supervisorScope {
            val job = async {
                val start = elapsedRealtime()
                var last = start
                var saved = start
                api.run(p, token, msg.chat, effort, prompt, dir, ids, history, web) { reasoning, content ->
                    val now = elapsedRealtime()
                    if (text.isEmpty()) seconds = ((now - start) / 1000).toInt()
                    if (effort != THINK_OFF) thought.append(reasoning)
                    else if (reasoning.isNotBlank()) ignoredOff = true
                    text.append(content)
                    if (now - last >= 75) {
                        val frame = snapshot(web)
                        partial = frame
                        last = now
                        if (now - saved >= 2500) {
                            history.update(frame.copy(status = "Ответ прерван"))
                            saved = now
                        }
                    }
                }
            }
            generation = job
            try { job.await(); if (text.isEmpty()) status = "Пустой ответ" }
            catch (_: CancellationException) { status = "Остановлено" }
            catch (_: FileNotFoundException) { status = "Вложение недоступно. Проверьте файлы в этой ветке" }
            catch (_: UnknownHostException) { status = "Нет подключения" }
            catch (_: SocketTimeoutException) { status = "Истекло время ожидания" }
            catch (e: ProviderError) { status = e.message ?: "Ошибка генерации" }
            catch (_: IOException) { status = "Соединение прервано" }
            catch (_: Exception) { status = "Не удалось прочитать ответ" }
            finally { generation = null }
        }
        // Cancelling a blocking OkHttp read can surface as IOException before coroutine cancellation.
        if (stopped) status = "Остановлено"
        if (ignoredOff && status.isEmpty()) notice("${p.label} вернул рассуждения, хотя они отключены")
        return withContext(Dispatchers.Default) { snapshot(web) }
    }
}
