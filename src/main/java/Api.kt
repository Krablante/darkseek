package com.krablante.darkseek

import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okio.BufferedSink
import org.json.*
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

enum class Provider(val label: String, val base: String, val model: String = "deepseek-v4.1-flash") {
    COMMAND("Command Code", "https://api.commandcode.ai/provider/v1", "deepseek/deepseek-v4.1-flash"),
    DEEPSEEK("DeepSeek", "https://api.deepseek.com", "deepseek-flash"),
    GO("OpenCode Go", "https://opencode.ai/zen/go/v1"),
    ZEN("OpenCode Zen", "https://opencode.ai/zen/v1")
}

const val THINK_OFF = "off"
val efforts = listOf(THINK_OFF, "low", "high", "max")
private val http = OkHttpClient.Builder().readTimeout(180, TimeUnit.SECONDS)
    .writeTimeout(120, TimeUnit.SECONDS).followRedirects(false).retryOnConnectionFailure(false).build()

class ProviderError(message: String) : IOException(message)

// Providers sometimes put DeepSeek's internal tool syntax in content instead of tool_calls.
// Never execute text as a tool. Hold only a possible marker split across SSE events.
private val dsml = java.util.regex.Pattern.compile("""<\s*/?\s*[|｜]\s*DSML\s*[|｜]""", java.util.regex.Pattern.CASE_INSENSITIVE)
fun containsToolMarkup(text: String) = '<' in text && dsml.matcher(text).find()
private class UnexpectedCall : IOException()

private class WebText {
    private var pending = ""
    fun append(delta: String): String {
        if (delta.isEmpty()) return ""
        if (pending.isEmpty() && '<' !in delta) return delta
        val text = pending + delta
        pending = ""
        val matcher = dsml.matcher(text)
        var start = text.indexOf('<')
        while (start >= 0) {
            if (matcher.region(start, text.length).lookingAt()) throw UnexpectedCall()
            if (matcher.hitEnd()) {
                pending = text.substring(start)
                return text.substring(0, start)
            }
            start = text.indexOf('<', start + 1)
        }
        return text
    }

    fun finish(): String {
        if ('｜' in pending || '|' in pending) throw UnexpectedCall()
        return pending
    }
}

private class FunctionCall {
    var id = ""
    var name = ""
    val arguments = StringBuilder()

    fun append(delta: JSONObject) {
        (delta.opt("id") as? String)?.let { id = it }
        val function = delta.optJSONObject("function") ?: return
        (function.opt("name") as? String)?.let { name += it }
        (function.opt("arguments") as? String)?.let { arguments.append(it) }
    }

    fun json(): JSONObject {
        if (id.isBlank() || name != "web") throw UnexpectedCall()
        return JSONObject().put("id", id).put("type", "function").put("function",
            JSONObject().put("name", name).put("arguments", arguments.toString()))
    }
}

class Stream {
    @Volatile private var call: Call? = null
    fun stop() { call?.cancel() }

    suspend fun run(provider: Provider, token: String, session: String, effort: String,
        prompt: String, dir: File, ids: List<Long>, history: History, web: Web?,
        emit: suspend (String, String) -> Unit) = withContext(Dispatchers.IO) {
        val enabled = effort != THINK_OFF
        val options = JSONObject().put("model", provider.model).put("stream", true)
            .put("thinking", JSONObject().put("type", if (enabled) "enabled" else "disabled"))
        // Command Code ignores thinking.type alone. DeepSeek only accepts effort levels when enabled.
        if (enabled || provider == Provider.COMMAND) options.put("reasoning_effort", effort)
        var system = if (web == null) prompt else "$prompt\n\n${web.instructions}"
        val extra = mutableListOf<String>()
        // Stream the history in small batches so old attachments never accumulate in RAM.
        val body = object : RequestBody() {
            override fun contentType() = "application/json; charset=utf-8".toMediaType()
            override fun isOneShot() = true
            override fun writeTo(sink: BufferedSink) {
                sink.writeUtf8(options.toString().dropLast(1) + ",\"messages\":[")
                sink.writeUtf8(JSONObject().put("role", "system").put("content", system).toString())
                for (part in ids.asSequence().chunked(32)) {
                    ensureActive()
                    for (m in runBlocking { history.content(part) }) sink.message(m, dir)
                }
                extra.forEach { sink.writeUtf8(",").writeUtf8(it) }
                sink.writeUtf8("]}")
            }
        }
        val request = Request.Builder().url(provider.base + "/chat/completions")
            .header("User-Agent", "darkseek/${BuildConfig.VERSION_NAME}")
            .header("Authorization", "Bearer $token").header("Accept", "text/event-stream")
            .apply {
                when (provider) {
                    Provider.COMMAND -> header("CommandCode-Session-Id", session)
                    Provider.GO, Provider.ZEN -> header("x-opencode-session", session)
                    Provider.DEEPSEEK -> Unit
                }
            }
            .post(body).build()
        if (web == null) {
            try { read(provider, request, false, emit) }
            catch (_: UnexpectedCall) { throw ProviderError("Модель вернула неожиданный вызов инструмента") }
            return@withContext
        }
        options.put("tools", web.tools)
        if (provider == Provider.COMMAND) options.put("tool_choice", "required")
        for (round in 0 until 3) {
            val thinking = StringBuilder()
            val answer = StringBuilder()
            val calls = try {
                read(provider, request, true) { reasoning, content ->
                    if (enabled) thinking.append(reasoning)
                    answer.append(content)
                    emit(reasoning, if (web.hasEvidence) content else "")
                }
            } catch (_: UnexpectedCall) {
                if (web.hasEvidence) break
                if (round == 0) continue
                throw ProviderError("Модель не смогла запустить поиск. Повторите запрос")
            }
            if (calls.isEmpty()) {
                web.requireEvidence()
                if (answer.isNotBlank()) return@withContext
                break
            }
            options.remove("tool_choice")
            // Thinking models need the exact reasoning for every tool turn in this request only.
            extra.add(JSONObject().put("role", "assistant").put("content", answer.toString())
                .apply { if (enabled) put("reasoning_content", thinking.toString()) }
                .put("tool_calls", JSONArray(calls)).toString())
            val results = web.run(calls, last = round == 2)
            calls.forEachIndexed { i, call ->
                extra.add(JSONObject().put("role", "tool").put("tool_call_id", call.getString("id"))
                    .put("content", results[i]).toString())
            }
            if (enabled) emit("\n\n", "")
        }
        // Synthesize once from numbered evidence alone. Replaying the tool transcript
        // without its schema can make Flash continue the protocol as plain text.
        web.requireEvidence()
        options.remove("tool_choice")
        options.remove("tools")
        system = "$prompt\n\n${web.answerInstructions}"
        extra.clear()
        extra.add(JSONObject().put("role", "user").put("content", web.evidence()).toString())
        var answered = false
        try {
            val calls = read(provider, request, true) { reasoning, content ->
                if (content.isNotBlank()) answered = true
                emit(reasoning, content)
            }
            if (!answered || calls.isNotEmpty()) throw UnexpectedCall()
        } catch (_: UnexpectedCall) {
            throw ProviderError("Источники найдены, но модель не дала ответ. Нажмите «Повторить»")
        }
    }

    private suspend fun read(provider: Provider, request: Request, search: Boolean,
        emit: suspend (String, String) -> Unit): List<JSONObject> {
        val calls = sortedMapOf<Int, FunctionCall>()
        val answer = if (search) WebText() else null
        val thought = if (search) WebText() else null
        val active = http.newCall(request)
        call = active
        currentCoroutineContext().ensureActive()
        active.execute().use { response ->
            if (!response.isSuccessful) throw ProviderError(when (response.code) {
                401,403 -> "Проверьте ключ и доступ к Flash у ${provider.label}"
                402 -> "Проверьте баланс или подписку"
                413 -> "Слишком большой запрос"
                429 -> "Достигнут лимит запросов. Попробуйте позже"
                else -> "${provider.label} · HTTP ${response.code}"
            })
            val source = response.body!!.source()
            var finished = false
            while (true) {
                currentCoroutineContext().ensureActive()
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.substringAfter(':').trim()
                if (data == "[DONE]") { finished = true; break }
                if (data.isBlank()) continue
                val event = JSONObject(data)
                if (event.has("error")) throw ProviderError("Ошибка генерации")
                val choice = event.optJSONArray("choices")?.optJSONObject(0) ?: continue
                choice.optJSONObject("delta")?.let { d ->
                    d.optJSONArray("tool_calls")?.let { deltas ->
                        for (i in 0 until deltas.length()) {
                            val delta = deltas.getJSONObject(i)
                            calls.getOrPut(delta.optInt("index", i)) { FunctionCall() }.append(delta)
                        }
                    }
                    val reasoning = d.opt("reasoning_content") as? String ?: ""
                    val content = d.opt("content") as? String ?: ""
                    emit(thought?.append(reasoning) ?: reasoning, answer?.append(content) ?: content)
                }
                when (choice.optString("finish_reason")) {
                    "stop", "tool_calls" -> finished = true
                    "length" -> throw ProviderError("Достигнут лимит ответа")
                    "content_filter" -> throw ProviderError("Ответ остановлен провайдером")
                }
            }
            if (!finished) throw ProviderError("Поток прерван")
            if (search) emit(thought!!.finish(), answer!!.finish())
        }
        return calls.values.map { it.json() }
    }
}
