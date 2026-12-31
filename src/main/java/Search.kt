package com.krablante.darkseek

import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.*
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// No model credentials, chat headers, cookies or redirects on this client.
private val client = OkHttpClient.Builder().followRedirects(false).callTimeout(10, TimeUnit.SECONDS).build()

internal object Search {
    private val parallel = Mcp("https://mcp.parallel.ai/mcp")
    private val exa = Mcp("https://mcp.exa.ai/mcp")

    fun limited() = parallel.limited && exa.limited

    suspend fun find(queries: List<String>): List<Page> {
        if (queries.isEmpty()) return emptyList()
        val args = JSONObject().put("objective", queries.joinToString(". ")).put("search_queries", JSONArray(queries))
        val hits = parallel.call("web_search", args) { parallelPages(it, false, queries) }
        if (hits.isNotEmpty()) return hits.distinctBy { it.text }.take(6)
        return coroutineScope {
            val batches = queries.map { query -> async {
                val request = JSONObject().put("query", query).put("objective", query).put("numResults", 4)
                exa.call("web_search_exa", request) { exaPages(it, false) }
            } }.awaitAll()
            // Keep the top result of each query even when the combined list is long.
            (batches.mapNotNull { it.firstOrNull() } + batches.flatten()).distinctBy { it.url }.distinctBy { it.text }.take(6)
        }
    }

    suspend fun read(urls: List<String>, queries: List<String>, focus: String? = null): List<Page> {
        if (urls.isEmpty()) return emptyList()
        val args = JSONObject().put("urls", JSONArray(urls))
        if (focus != null) args.put("objective", focus)
        if (queries.isNotEmpty()) args.put("search_queries", JSONArray(queries))
        val found = parallel.call("web_fetch", args) { parallelPages(it, true, listOfNotNull(focus) + queries) }
        val missing = urls.filter { raw -> found.none { it.url == raw } }
        if (missing.isEmpty()) return found
        val request = JSONObject().put("urls", JSONArray(missing)).put("maxCharacters", 9000)
        return (found + exa.call("web_fetch_exa", request) { exaPages(it, true) }).distinctBy { it.url }
    }
}

private fun page(title: String, raw: String, text: String, read: Boolean): Page? {
    val url = webUrl(raw) ?: return null
    if (text.isBlank() || text.startsWith("Error fetching")) return null
    val label = title.trim().takeUnless { it.isBlank() || it == "N/A" || it == "null" }
        ?: (url.host + url.encodedPath.removeSuffix("/"))
    return Page(label.take(150), url.toString(), text.take(if (read) 9000 else 2000), read)
}

private val word = Regex("[\\p{L}\\p{N}.-]{3,}")

private fun parallelPages(text: String, read: Boolean, queries: List<String>): List<Page> {
    val results = JSONObject(text).getJSONArray("results")
    val terms = word.findAll(queries.joinToString(" ").lowercase()).map { it.value }.distinct().take(24).toSet()
    return (0 until results.length()).mapNotNull { i ->
        val item = results.optJSONObject(i) ?: return@mapNotNull null
        val excerpts = item.optJSONArray("excerpts") ?: return@mapNotNull null
        // Rank whole paragraphs before clipping so a match near the end can survive.
        val parts = (0 until excerpts.length()).asSequence().mapNotNull { excerpts.opt(it) as? String }
            .flatMap { it.splitToSequence("\n\n") }.map { it.trim() }.filter { it.isNotEmpty() }.distinct().toList()
        val ranked = if (terms.isEmpty()) parts else parts.map { part ->
            val lower = part.lowercase()
            part to terms.count { it in lower }
        }.sortedByDescending { it.second }.map { it.first }
        page(item.optString("title"), item.optString("url"), ranked.joinToString("\n\n"), read)
    }.distinctBy { it.url }
}

private val resultHeader = Regex("""(?m)^(?:Title: |# )([^\n]*)\nURL: (https?://\S+)\s*$""")

private fun exaPages(text: String, read: Boolean): List<Page> {
    val headers = resultHeader.findAll(text).take(7).toList()
    return headers.mapIndexedNotNull { i, h ->
        val passage = text.substring(h.range.last + 1, headers.getOrNull(i+1)?.range?.first ?: text.length)
            .trim().removeSuffix("---").trim()
        page(h.groupValues[1], h.groupValues[2], passage, read)
    }
}

private class Mcp(private val endpoint: String) {
    private val retryAt = AtomicLong()
    val limited get() = System.currentTimeMillis() < retryAt.get()

    private fun pause(header: String?) {
        val now = System.currentTimeMillis()
        val until = header?.toLongOrNull()?.let { now + it * 1000 } ?: header?.let {
            runCatching { ZonedDateTime.parse(it, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()
        } ?: (now + 60_000)
        retryAt.updateAndGet { maxOf(it, until) }
    }

    suspend fun call(name: String, args: JSONObject, parse: (String) -> List<Page>): List<Page> {
        currentCoroutineContext().ensureActive()
        if (limited) return emptyList()
        val rpc = JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", "tools/call")
            .put("params", JSONObject().put("name", name).put("arguments", args))
        val request = Request.Builder().url(endpoint).header("Accept", "application/json, text/event-stream")
            .post(rpc.toString().toRequestBody("application/json".toMediaType())).build()
        return try {
            val (raw, retry) = execute(request)
            val data = raw.lineSequence().firstOrNull { it.startsWith("data:") && it.contains("\"id\"") }
                ?.substringAfter(':') ?: raw
            val message = JSONObject(data)
            val result = message.optJSONObject("result")
            if (result == null || result.optBoolean("isError")) {
                if (data.contains("rate limit", true) || data.contains("too many requests", true) ||
                    message.optJSONObject("error")?.optInt("code") == 429) pause(retry)
                emptyList()
            } else {
                val content = result.getJSONArray("content")
                parse((0 until content.length()).joinToString("\n") { content.getJSONObject(it).optString("text") })
            }
        } catch (_: IOException) { emptyList() }
          catch (_: JSONException) { emptyList() }
    }

    private suspend fun execute(request: Request) = suspendCancellableCoroutine<Pair<String, String?>> { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)
            override fun onResponse(call: Call, response: Response) {
                try {
                    val body = response.use {
                        val retry = it.header("Retry-After")
                        if (it.code == 429) pause(retry)
                        if (!it.isSuccessful) throw IOException()
                        val source = it.body!!.source()
                        if (source.request(512 * 1024L)) throw IOException()
                        source.readUtf8() to retry
                    }
                    continuation.resume(body)
                } catch (e: IOException) { continuation.resumeWithException(e) }
            }
        })
    }
}
