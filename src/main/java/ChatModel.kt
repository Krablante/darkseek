package com.krablante.darkseek

import android.app.Application
import android.graphics.*
import android.net.Uri
import android.util.AtomicFile
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.core.graphics.createBitmap
import androidx.core.util.tryWrite
import androidx.datastore.preferences.core.*
import androidx.lifecycle.*
import androidx.room.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import okio.buffer
import okio.sink
import java.io.*

class PromptDraft(val chatId: String?, val common: String, val initial: String?) {
    var inherit by mutableStateOf(initial == null)
    var text by mutableStateOf(initial.orEmpty())
    var saving by mutableStateOf(false)
    val value get() = if (inherit) null else text.trim()
}

class ChatModel(val app: Application) : AndroidViewModel(app) {
    private val db = Store.get(app)
    val history = db.history()
    val prefs = app.prefs.data.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val provider get() = Provider.valueOf(prefs.value?.get(providerKey) ?: "COMMAND")
    val voice = Dictation(app, viewModelScope)
    fun dictate() = task {
        val words = voice.record(prefs.value?.get(languageKey) ?: "ru", ::notice) ?: return@task
        change(withSpeech(words))
    }
    fun withSpeech(words: String) = when {
        words.isEmpty() -> chat.draft
        chat.draft.isEmpty() || chat.draft.last().isWhitespace() -> chat.draft + words
        else -> "${chat.draft} $words"
    }
    var settings by mutableStateOf(false)
    var promptDraft by mutableStateOf<PromptDraft?>(null)
    var chat by mutableStateOf(Chat())
    // Newest first so older pages can be appended without copying the prefix.
    val messages = mutableStateListOf<Msg>()
    var tree by mutableStateOf(Branch(emptyList()))
    var editing by mutableStateOf<Msg?>(null)
    var busy by mutableStateOf(false)
    var forking by mutableStateOf(false)
        private set
    private var activeReply by mutableStateOf<Reply?>(null)
    val streaming get() = activeReply != null
    val partial get() = activeReply?.partial
    val searchStage get() = activeReply?.searchStage.orEmpty()
    val updates = Updates(app, viewModelScope)
    val path = mutableStateListOf<Long>()
    private var pending: Job? = null
    private var original: Chat? = null
    val leaf by derivedStateOf { chat.leaf }
    val forkAt by derivedStateOf { chat.forkAt }
    val dir by derivedStateOf { File(app.filesDir, chat.id) }

    init { task {
        select(history.chat(app.prefs.data.first()[currentKey].orEmpty()) ?: Chat())
        // Recover files left by an interrupted edit or import once, outside the send path.
        clean()
    } }

    fun notice(s: String) = Toast.makeText(app, s, Toast.LENGTH_SHORT).show()
    private fun launchSafely(block: suspend () -> Unit) = viewModelScope.launch {
        try { block() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { notice("Не удалось выполнить действие. Проверьте файл и свободное место") }
    }
    private fun task(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        launchSafely { try { block() } finally { busy = false } }
    }
    fun <T> set(key: Preferences.Key<T>, value: T) = launchSafely { app.prefs.edit { it[key] = value } }
    fun saveKey(p: Provider, key: String) = task {
        val sealed = withContext(Dispatchers.IO) { if (key.isBlank()) null else Vault.seal(key.trim()) }
        app.prefs.edit { if (sealed == null) it.remove(tokenKey(p)) else it[tokenKey(p)] = sealed }
        notice(if (sealed == null) "Ключ удалён" else "Ключ сохранён")
    }
    private suspend fun select(next: Chat, reload: Boolean = true) {
        val (branch, ids) = withContext(Dispatchers.Default) {
            val branch = if (reload) Branch(history.edges(next.id)) else tree
            branch to branch.path(next.leaf)
        }
        val last = history.load(ids.takeLast(30))
        if (chat.id != next.id) app.prefs.edit { it[currentKey] = next.id }
        voice.clearPause()
        chat = next
        tree = branch
        path.clear()
        path.addAll(ids)
        messages.clear()
        messages.addAll(last.asReversed())
        editing = null
        original = null
    }
    suspend fun older() {
        val snapshot = path.toList()
        val end = snapshot.size - messages.size
        if (end <= 0) return
        try {
            val more = history.load(snapshot.subList(maxOf(0, end - 30), end))
            if (path.toList() === snapshot && snapshot.size - messages.size == end) messages.addAll(more.asReversed())
        } catch (_: android.database.SQLException) {
            notice("Не удалось загрузить сообщения")
        }
    }
    fun change(text: String = chat.draft, attachments: List<Attachment> = chat.attachments) {
        chat = chat.copy(draft = text, attachments = attachments)
        if (editing != null) return
        pending?.cancel()
        pending = launchSafely {
            delay(250)
            persistDraft()
            pending = null
        }
    }
    private suspend fun persistDraft(saved: Chat = original ?: chat) {
        if (saved.leaf != 0L || saved.draft.isNotEmpty() || saved.attachments.isNotEmpty() || saved.prompt != null) history.save(saved)
        else history.delete(saved.id)
    }
    fun saveOnStop() {
        voice.stop()
        if (pending?.isActive == true && (!busy || streaming)) {
            pending?.cancel()
            pending = launchSafely { persistDraft() }
        }
    }
    private suspend fun flush() {
        if (pending == null) return
        pending?.cancelAndJoin()
        persistDraft()
        pending = null
    }
    private suspend fun clean() = withContext(Dispatchers.IO) {
        val files = dir.listFiles() ?: return@withContext
        val used = chat.attachments.mapTo(hashSetOf()) { it.id }
        val codec = AttachmentsCodec()
        history.attachmentRows(chat.id).forEach { row -> codec.decode(row).mapTo(used) { it.id } }
        for (file in files) if (file.name !in used) file.delete()
        if (used.isEmpty()) dir.delete()
    }
    fun open(id: String? = null) = leavingEdit {
        flush()
        select(id?.let { history.chat(it) } ?: Chat())
    }
    fun fork(message: Msg) = task {
        if (message.chat != chat.id || voice.active || editing != null) return@task
        val index = path.indexOf(message.id)
        if (index < 0) return@task
        flush()
        forking = true
        try {
            val next = db.fork(chat, path.subList(0, index + 1), dir)
            select(next)
        } catch (_: NoSuchFileException) {
            notice("Ветка не создана. Одно из вложений не найдено")
        } catch (_: IOException) {
            notice("Не удалось скопировать вложения. Проверьте свободное место")
        } finally { forking = false }
    }
    fun rename(id: String, title: String) = task {
        flush()
        history.chat(id)?.let { history.save(it.copy(title = title)) }
        if (chat.id == id) { chat = chat.copy(title = title); original = original?.copy(title = title) }
    }
    fun remove(id: String?) = task {
        pending?.cancelAndJoin()
        if (id == null) history.clear() else history.delete(id)
        withContext(Dispatchers.IO) {
            if (id == null) app.filesDir.listFiles()?.filter { it.isDirectory && it.name.length == 36 }?.forEach { it.deleteRecursively() }
            else File(app.filesDir, id).deleteRecursively()
        }
        if (id == null || id == chat.id) select(Chat()) else flush()
    }
    var discardEdit by mutableStateOf<(() -> Unit)?>(null)

    // Navigation, retry and editing another question all replace the composer.
    // Keep the ordinary draft separate until the user accepts that replacement.
    private fun leavingEdit(action: suspend () -> Unit) {
        if (busy) return
        val edited = editing
        val changedFiles = edited != null && chat.attachments != edited.attachments
        fun proceed() = task {
            if (edited != null) {
                chat = checkNotNull(original)
                original = null
                editing = null
                voice.clearPause()
                if (changedFiles) { flush(); clean() }
            }
            action()
        }
        if (edited != null && (changedFiles || chat.draft != edited.text)) discardEdit = ::proceed
        else proceed()
    }
    fun edit(msg: Msg?) {
        if (msg == editing) return
        leavingEdit {
            if (msg != null) {
                voice.clearPause()
                original = chat
                chat = chat.copy(draft = msg.text, attachments = msg.attachments)
                editing = msg
            }
        }
    }
    fun switch(id: Long, cut: Boolean = false) = leavingEdit {
        pending?.cancelAndJoin()
        val next = chat.copy(leaf = if (cut) id else tree.latest(id))
        db.withTransaction {
            if (cut) tree.descendants(id).chunked(500).forEach { history.cut(it) }
            history.save(next)
        }
        pending = null
        select(next, reload = cut)
        if (cut) clean()
    }
    private fun decodePhoto(uri: Uri, maxSide: Int) =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(app.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val size = info.size
            val scale = maxOf(size.width, size.height) / maxSide.toFloat()
            if (scale > 1) decoder.setTargetSize((size.width / scale).toInt().coerceAtLeast(1), (size.height / scale).toInt().coerceAtLeast(1))
        }

    private val avatarFile = AtomicFile(File(app.filesDir, "avatar.png"))
    var avatar by mutableStateOf<Bitmap?>(null)
        private set
    var avatarDraft by mutableStateOf<Bitmap?>(null)
    var avatarBusy by mutableStateOf(false)
        private set

    private fun avatarTask(block: suspend () -> Unit) {
        if (avatarBusy) return
        avatarBusy = true
        launchSafely { try { block() } finally { avatarBusy = false } }
    }
    init {
        avatarTask {
            avatar = withContext(Dispatchers.IO) {
                try { avatarFile.openRead().use { BitmapFactory.decodeStream(it) } }
                catch (_: FileNotFoundException) { null }
            }
        }
    }
    fun chooseAvatar(uri: Uri) = avatarTask {
        try { avatarDraft = withContext(Dispatchers.IO) { decodePhoto(uri, 1536) } }
        catch (_: IOException) { notice("Не удалось открыть фото. Попробуйте выбрать другое") }
    }
    fun saveAvatar(crop: Rect?) = avatarTask {
        val draft = avatarDraft
        avatar = withContext(Dispatchers.IO) {
            if (crop == null) {
                avatarFile.delete()
                check(!avatarFile.baseFile.exists())
                null
            } else {
                val image = createBitmap(320, 320)
                val bounds = Rect(0, 0, image.width, image.height)
                Canvas(image).drawBitmap(checkNotNull(draft), crop, bounds, Paint(Paint.FILTER_BITMAP_FLAG))
                avatarFile.tryWrite { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                image
            }
        }
        avatarDraft = null
    }
    var importing by mutableStateOf(false)
        private set
    var importError by mutableStateOf<String?>(null)

    private fun importPhoto(uri: Uri): Attachment {
        val photo = Attachment(uuid() + ".jpg")
        val image = decodePhoto(uri, 1920)
        val file = File(dir, photo.id)
        try {
            dir.mkdirs()
            file.outputStream().use { check(image.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
        } catch (e: Exception) { file.delete(); throw e }
        finally { image.recycle() }
        return photo
    }

    fun attach(uris: List<Uri>, photosOnly: Boolean = false) = task {
        importing = true
        try {
            val errors = mutableListOf<String>()
            for (uri in uris.distinct()) {
                var name = "Файл"
                val remaining = MAX_DOCUMENT_CHARS - chat.attachments.sumOf { it.chars }
                try {
                    val file = withContext(Dispatchers.IO) {
                        val type = if (photosOnly) null else app.contentResolver.getType(uri)
                        if (photosOnly || (type?.startsWith("image/") == true && type != "image/svg+xml")) importPhoto(uri)
                        else {
                            name = app.displayName(uri)
                            app.importDocument(uri, name, dir, remaining)
                        }
                    }
                    change(attachments = chat.attachments + file)
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    val reason = (e as? ImportError)?.message ?: "Не удалось прочитать. Проверьте формат файла и доступ к нему"
                    errors.add("$name — $reason")
                }
            }
            if (editing == null) flush()
            if (errors.isNotEmpty()) importError = errors.joinToString("\n\n")
        } finally { importing = false }
    }

    fun detach(file: Attachment) = task {
        change(attachments = chat.attachments - file)
        flush()
        clean()
    }
    fun editPrompt(forChat: Boolean) {
        val common = prefs.value?.get(promptKey) ?: DEFAULT_PROMPT
        promptDraft = if (forChat) PromptDraft(chat.id, common, chat.prompt) else PromptDraft(null, common, common)
    }
    fun savePrompt(draft: PromptDraft) {
        if (draft.saving || draft !== promptDraft) return
        val value = draft.value
        draft.saving = true
        launchSafely {
            try {
                if (draft.chatId == null) app.prefs.edit { it[promptKey] = requireNotNull(value) }
                else {
                    check(chat.id == draft.chatId)
                    pending?.cancelAndJoin()
                    // During question editing, only the original draft belongs in storage.
                    persistDraft((original ?: chat).copy(prompt = value))
                    original = original?.copy(prompt = value)
                    chat = chat.copy(prompt = value)
                }
                promptDraft = null
            } finally { draft.saving = false }
        }
    }
    fun readPrompt(uri: Uri) = launchSafely {
        val draft = promptDraft ?: return@launchSafely
        val text = try { withContext(Dispatchers.IO) { app.importPrompt(uri) } }
        catch (e: ImportError) { notice(e.message.orEmpty()); return@launchSafely }
        if (draft !== promptDraft || draft.saving) return@launchSafely
        draft.text = text
        draft.inherit = false
    }
    fun export(uri: Uri) = task {
        withContext(Dispatchers.IO) {
            app.contentResolver.openOutputStream(uri, "wt")!!.sink().buffer().use { out ->
                out.writeUtf8("# ${chat.title}\n\n")
                for (part in path.asSequence().chunked(32)) for (m in history.content(part)) out.markdown(m, dir)
            }
        }
        notice("Диалог сохранён")
    }

    fun stop() { activeReply?.stop() }
    fun send(retry: Msg? = null) {
        if (busy || (retry == null && chat.draft.isBlank() && chat.attachments.isEmpty())) return
        val p = provider
        val config = prefs.value ?: return
        val useWeb = config[searchKey] == true
        val secret = config[tokenKey(p)] ?: run { settings = true; notice("Добавьте ключ ${p.label}"); return }
        val submit: suspend () -> Unit = submit@{
            val token = try { withContext(Dispatchers.IO) { Vault.open(secret) } }
            catch (_: java.security.GeneralSecurityException) {
                settings = true
                notice("Сохраните ключ ${p.label} заново")
                return@submit
            }
            pending?.cancelAndJoin()
            val draft = chat
            val next = (original ?: draft).copy(
                title = draft.title.ifBlank {
                    draft.draft.trim().lineSequence().first().ifBlank {
                        draft.attachments.firstOrNull { !it.photo }?.name ?: "Изображение"
                    }.take(55).trimEnd()
                },
                draft = if (retry != null || editing != null) (original ?: draft).draft else "",
                attachments = if (retry != null || editing != null) (original ?: draft).attachments else emptyList(),
                updated = System.currentTimeMillis())
            val (questionRow, msg) = db.withTransaction {
                if (draft.leaf == 0L) history.save(next)
                val question = if (retry != null) null else Msg(chat = next.id, parent = editing?.parent ?: draft.leaf,
                    user = true, text = draft.draft.trim(), attachments = draft.attachments).let { it.copy(id = history.insert(it)) }
                val parent = question?.id ?: checkNotNull(retry).let { if (it.user) it.id else it.parent }
                val answer = Msg(chat = next.id, parent = parent, user = false, text = "", status = "Ответ прерван")
                val id = history.insert(answer)
                history.save(next.copy(leaf = id))
                question to answer.copy(id = id)
            }
            val committed = next.copy(leaf = msg.id)
            pending = null
            if (questionRow != null && editing == null) {
                // A normal send changes only two edges. Keep the paged window bounded.
                voice.clearPause()
                tree.append(questionRow)
                tree.append(msg)
                path.add(questionRow.id)
                path.add(msg.id)
                messages.addAll(0, listOf(msg, questionRow))
                if (messages.size > 30) messages.removeRange(30, messages.size)
                chat = committed
            } else select(committed)
            val question = if (!useWeb) null else if (retry == null) draft.draft else
                history.content(listOf(msg.parent)).single().text
            val reply = Reply(msg)
            activeReply = reply
            try {
                val result = reply.generate(p, token, config[effortKey] ?: "high", next.prompt ?: config[promptKey] ?: DEFAULT_PROMPT,
                    question, dir, path.toList().subList(0, path.lastIndex), history, ::notice)
                messages[0] = result
                history.update(result)
            } finally { activeReply = null }
        }
        if (retry == null) task(submit) else leavingEdit(submit)
    }
    override fun onCleared() { updates.cancel(); voice.close(); stop() }
}
