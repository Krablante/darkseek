package com.krablante.darkseek

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
import androidx.compose.runtime.*
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import okhttp3.*
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private const val repo = "Krablante/darkseek"
private val client by lazy { OkHttpClient.Builder().followSslRedirects(false).readTimeout(30, TimeUnit.SECONDS).build() }

data class Release(val version: String, val size: Long, val digest: String) {
    val url get() = "https://github.com/$repo/releases/download/v$version/darkseek-$version.apk"
}

private fun latest(json: JSONObject): Release? {
    val tag = json.getString("tag_name")
    require(tag.matches(Regex("v[0-9]+\\.[0-9]+\\.[0-9]+")) && !json.getBoolean("prerelease") && !json.getBoolean("draft"))
    val version = tag.drop(1)
    val installed = BuildConfig.VERSION_NAME.split('.').map(String::toInt)
    val next = version.split('.').map(String::toInt)
    val i = next.indices.firstOrNull { next[it] != installed[it] } ?: return null
    if (next[i] < installed[i]) return null
    val assets = json.getJSONArray("assets")
    val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
        .single { it.optString("name") == "darkseek-$version.apk" && it.optString("state") == "uploaded" }
    val size = apk.getLong("size")
    require(size in 1L..256L * 1024 * 1024)
    return Release(version, size, apk.optString("digest", ""))
}

class Updates(private val app: Application, private val scope: CoroutineScope) {
    private val apk = File(app.cacheDir, "updates/darkseek.apk")
    private var call: Call? = null
    var status by mutableStateOf("Проверка через GitHub")
        private set
    var release by mutableStateOf<Release?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var ready by mutableStateOf(false)
        private set
    var percent by mutableIntStateOf(0)
        private set

    init {
        scope.launch(Dispatchers.IO) {
            if (apk.lastModified() < app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime) apk.delete()
        }
    }

    fun cancel() { call?.cancel() }

    fun start() {
        if (busy) return
        val asset = release
        val url = asset?.url ?: "https://api.github.com/repos/$repo/releases/latest"
        val request = Request.Builder().url(url).header("User-Agent", "darkseek/${BuildConfig.VERSION_NAME}").build()
        val active = client.newCall(request)
        call = active
        busy = true
        percent = 0
        status = if (asset == null) "Проверяю GitHub…" else "Загрузка ${asset.version}"
        scope.launch {
            try {
                val found = withContext(Dispatchers.IO) {
                    active.execute().use { response ->
                        if (response.code in listOf(403, 429)) throw ProviderError("GitHub ограничил доступ. Попробуйте позже")
                        if (!response.isSuccessful) throw IOException()
                        val source = response.body!!.source()
                        if (asset == null) {
                            if (source.request(1024L * 1024)) throw IOException()
                            latest(JSONObject(source.readUtf8()))
                        } else {
                            apk.parentFile!!.mkdirs()
                            apk.outputStream().use { out ->
                                val buffer = ByteArray(64 * 1024)
                                var total = 0L
                                while (true) {
                                    val n = source.read(buffer)
                                    if (n < 0) break
                                    total += n
                                    if (total > asset.size) throw IOException()
                                    out.write(buffer, 0, n)
                                    percent = (100 * total / asset.size).toInt()
                                }
                            }
                            asset
                        }
                    }
                }
                val verified = found != null && withContext(Dispatchers.IO) { verify(found) }
                if (active.isCanceled()) throw IOException()
                ready = verified
                if (asset != null && !ready) throw ProviderError("APK не прошёл проверку. Повторите загрузку")
                release = found
                status = when {
                    found == null -> "Установлена последняя версия"
                    ready -> "Версия ${found.version} готова к установке"
                    else -> "Доступна ${found.version} · ${"%.1f".format(found.size / 1048576.0)} МиБ"
                }
            } catch (e: CancellationException) { throw e }
              catch (e: Exception) {
                if (asset != null) withContext(Dispatchers.IO) { apk.delete() }
                status = when {
                    active.isCanceled() -> if (asset == null) "Проверка отменена" else "Загрузка ${asset.version} отменена"
                    e is ProviderError -> e.message.orEmpty()
                    asset == null -> "Не удалось проверить обновления"
                    else -> "Проверьте подключение и свободное место"
                }
            } finally {
                busy = false
                call = null
            }
        }
    }

    private fun verify(asset: Release): Boolean {
        if (apk.length() != asset.size) return false
        if (asset.digest.isNotEmpty()) {
            val hash = MessageDigest.getInstance("SHA-256")
            apk.inputStream().use { input ->
                val bytes = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(bytes)
                    if (n < 0) break
                    hash.update(bytes, 0, n)
                }
            }
            if (hash.digest().joinToString("", "sha256:") { "%02x".format(it) } != asset.digest) return false
        }
        val pm = app.packageManager
        val info = pm.getPackageArchiveInfo(apk.path, GET_SIGNING_CERTIFICATES) ?: return false
        val current = pm.getPackageInfo(app.packageName, GET_SIGNING_CERTIFICATES)
        val signer = current.signingInfo?.apkContentsSigners?.singleOrNull() ?: return false
        return info.packageName == app.packageName && info.versionName == asset.version &&
            info.longVersionCode > current.longVersionCode && info.signingInfo?.apkContentsSigners?.singleOrNull() == signer
    }

    fun install() {
        if (!ready) return
        if (!apk.isFile) {
            ready = false
            status = "Загрузите обновление ещё раз"
            return
        }
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.updates", apk)
        app.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
