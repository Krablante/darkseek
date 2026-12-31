package com.krablante.darkseek

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.IOException
import java.io.Writer
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.util.zip.ZipFile

const val MAX_DOCUMENT_CHARS = 500_000
private const val MAX_BYTES = 16 * 1024 * 1024
private const val TOO_LONG = "В одном сообщении можно отправить до 500 000 знаков из файлов"
private const val NOT_TEXT = "Нужен текстовый файл, PDF, DOCX или ODT"

class ImportError(message: String) : IOException(message)

fun Context.importPrompt(uri: Uri): String {
    val invalid = "Выберите непустой текстовый файл в UTF-8"
    val decoder = Charsets.UTF_8.newDecoder()
    val text = try {
        val input = contentResolver.openInputStream(uri) ?: throw ImportError("Нет доступа к файлу")
        java.io.InputStreamReader(input, decoder).buffered().use { reader ->
            val result = StringBuilder()
            val buffer = CharArray(8192)
            while (true) {
                val n = reader.read(buffer)
                if (n < 0) break
                if (result.length + n > 262144) throw ImportError("В файле промпта больше 262 144 знаков")
                result.append(buffer, 0, n)
            }
            result.toString().removePrefix("\uFEFF")
        }
    } catch (_: CharacterCodingException) { throw ImportError(invalid) }
    if (text.isBlank() || text.any { it.isISOControl() && !it.isWhitespace() }) throw ImportError(invalid)
    return text
}

fun Context.displayName(uri: Uri): String {
    val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }
    return name.orEmpty().replace(Regex("[\\p{Cc}\\p{Cf}/\\\\]"), " ").trim().take(255).ifBlank { "Документ" }
}

// Only the extracted UTF-8 snapshot survives import. The picker grant can expire immediately.
fun Context.importDocument(uri: Uri, name: String, directory: File, remaining: Int): Attachment {
    val temp = File.createTempFile("import-", null, cacheDir)
    val text = try {
        val input = contentResolver.openInputStream(uri) ?: throw ImportError("Нет доступа к файлу")
        input.use { source ->
            temp.outputStream().use { out ->
                val buffer = ByteArray(32768)
                var total = 0
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_BYTES) throw ImportError("Файл больше 16 МБ")
                    out.write(buffer, 0, count)
                }
            }
        }
        val ext = name.substringAfterLast('.', "").lowercase()
        val magic = temp.inputStream().use { inputStream -> ByteArray(5).also { inputStream.read(it) } }.toString(Charsets.ISO_8859_1)
        when {
            magic == "%PDF-" || ext == "pdf" -> pdfText(temp, remaining)
            magic.startsWith("PK\u0003\u0004") || ext == "docx" || ext == "odt" -> officeText(temp, remaining)
            else -> plainText(temp, ext, remaining)
        }
    } finally { temp.delete() }
    if (text.isBlank()) throw ImportError("В документе нет текста")
    val file = File(directory, uuid() + ".txt")
    directory.mkdirs()
    try { file.writeText(text) } catch (e: IOException) { file.delete(); throw e }
    return Attachment(file.name, name, text.length)
}

private fun plainText(file: File, ext: String, remaining: Int): String {
    if (file.length() > remaining * 3L + 3) throw ImportError(TOO_LONG)
    val bytes = file.readBytes()
    val bom = bytes.size >= 2 && ((bytes[0] == (-1).toByte() && bytes[1] == (-2).toByte()) ||
        (bytes[0] == (-2).toByte() && bytes[1] == (-1).toByte()))
    val text = try {
        (if (bom) Charsets.UTF_16 else Charsets.UTF_8).newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: CharacterCodingException) {
        if (bom || ext !in setOf("txt", "md", "мд", "csv", "tsv", "log", "ini", "srt")) throw ImportError(NOT_TEXT)
        bytes.toString(charset("windows-1251"))
    }.removePrefix("\uFEFF")
    if (text.any { it.isISOControl() && !it.isWhitespace() }) throw ImportError(NOT_TEXT)
    if (text.length > remaining) throw ImportError(TOO_LONG)
    return text
}

private fun Context.pdfText(file: File, remaining: Int): String {
    PDFBoxResourceLoader.init(this)
    val memory = MemoryUsageSetting.setupMixed(8L shl 20, 96L shl 20).setTempDir(cacheDir)
    val document = try { PDDocument.load(file, memory) }
    catch (_: InvalidPasswordException) { throw ImportError("PDF защищён паролем") }
    return document.use {
        if (!it.currentAccessPermission.canExtractContent()) throw ImportError("В PDF запрещено копирование текста")
        val result = StringBuilder()
        PDFTextStripper().writeText(it, object : Writer() {
            override fun write(data: CharArray, offset: Int, count: Int) {
                if (result.length + count > remaining) throw ImportError(TOO_LONG)
                result.append(data, offset, count)
            }
            override fun flush() = Unit
            override fun close() = Unit
        })
        if (result.isBlank()) throw ImportError("Нет текстового слоя. Прикрепите скан как фото")
        result.toString().trimEnd()
    }
}

private fun officeText(file: File, remaining: Int): String = ZipFile(file).use { zip ->
    val entry = zip.getEntry("word/document.xml") ?: zip.getEntry("content.xml") ?: throw ImportError(NOT_TEXT)
    if (entry.size !in 1L..MAX_BYTES.toLong()) throw ImportError("Слишком большой документ")
    val word = entry.name == "word/document.xml"
    val xml = Xml.newPullParser()
    val result = StringBuilder()
    zip.getInputStream(entry).use { stream ->
        xml.setInput(stream, null)
        var textDepth = 0
        while (true) {
            when (xml.nextToken()) {
                XmlPullParser.END_DOCUMENT -> break
                XmlPullParser.DOCDECL -> throw ImportError(NOT_TEXT)
                XmlPullParser.START_TAG -> when (xml.name) {
                    "t" -> if (word) textDepth = xml.depth
                    "p", "h" -> if (!word) textDepth = xml.depth
                    "tab" -> result.append('\t')
                    "br", "line-break" -> result.append('\n')
                    "s" -> if (!word) result.append(' ')
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT, XmlPullParser.ENTITY_REF -> if (textDepth > 0) result.append(xml.text)
                XmlPullParser.END_TAG -> {
                    if (textDepth == xml.depth) textDepth = 0
                    if (xml.name == "p" || xml.name == "h") result.append('\n')
                }
            }
            if (result.length > remaining) throw ImportError(TOO_LONG)
        }
    }
    result.toString().trimEnd()
}
