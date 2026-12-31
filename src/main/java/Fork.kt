package com.krablante.darkseek

import android.system.ErrnoException
import android.system.Os
import androidx.room.withTransaction
import kotlinx.coroutines.*
import java.io.File

// Imported files are immutable. Two directory entries can share the bytes and
// be deleted independently. Some Android filesystems require a physical copy.
private fun linkAttachment(source: File, target: File) {
    if (target.exists()) return
    target.parentFile?.mkdirs()
    try {
        Os.link(source.path, target.path)
    } catch (_: ErrnoException) {
        source.copyTo(target)
    }
}

private suspend fun History.forkTitle(source: Chat): String {
    val taken = forkTitles().toHashSet()
    val base = if (source.forkedFrom == null) source.title else source.title.replaceFirst(Regex("^Ветка( [0-9]+)? · "), "")
    var title = "Ветка · $base"
    var number = 2
    while (title in taken) title = "Ветка ${number++} · $base"
    return title
}

suspend fun Store.fork(source: Chat, path: List<Long>, dir: File): Chat = withContext(Dispatchers.IO) {
    val history = history()
    val next = Chat(title = history.forkTitle(source),
        prompt = source.prompt, forkedFrom = source.id)
    val target = File(dir.parentFile, next.id)
    try {
        withTransaction {
            history.save(next)
            var parent = 0L
            // The visible list only holds the newest pages. Copy the active path
            // in order, replacing IDs so no edge points back into the original.
            for (ids in path.asSequence().chunked(30)) {
                val rows = history.rows(ids)
                check(rows.size == ids.size)
                for (row in rows) {
                    for (file in row.attachments) linkAttachment(File(dir, file.id), File(target, file.id))
                    parent = history.insert(row.copy(id = 0, chat = next.id, parent = parent))
                }
            }
            next.copy(leaf = parent, forkAt = parent).also { history.save(it) }
        }
    } catch (e: Exception) {
        // Cancellation can also arrive just after Room commits.
        withContext(NonCancellable) { if (history.chat(next.id) == null) target.deleteRecursively() }
        throw e
    }
}
