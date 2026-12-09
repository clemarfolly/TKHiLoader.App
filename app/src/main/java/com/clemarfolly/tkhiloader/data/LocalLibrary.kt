package com.clemarfolly.tkhiloader.data

import android.content.Context
import com.clemarfolly.tkhiloader.audio.ProgramFormats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class LocalFile(val name: String, val size: Long, val modified: Long)

/** Biblioteca local (sandbox do app). */
class LocalLibrary(context: Context) {
    val dir: File = File(context.filesDir, "programs").apply { mkdirs() }

    private val _files = MutableStateFlow<List<LocalFile>>(emptyList())
    val files: StateFlow<List<LocalFile>> = _files.asStateFlow()

    init {
        // Primeira execução: inclui o exemplo do projeto desktop.
        val marker = File(context.filesDir, ".seeded")
        if (!marker.exists()) {
            runCatching {
                context.assets.open("Exemplo.p").use { input -> File(dir, "Exemplo.p").outputStream().use { input.copyTo(it) } }
            }
            marker.createNewFile()
        }
        refresh()
    }

    @Synchronized
    fun refresh() {
        _files.value = (dir.listFiles() ?: emptyArray())
            .filter { it.isFile }
            .map { LocalFile(it.name, it.length(), it.lastModified()) }
            .sortedBy { it.name.lowercase() }
    }

    fun file(name: String): File? {
        val f = File(dir, sanitize(name))
        return if (f.isFile) f else null
    }

    /** Grava (sobrescrevendo) um arquivo. Retorna o nome final. */
    fun save(name: String, bytes: ByteArray): String {
        val clean = sanitize(name)
        File(dir, clean).writeBytes(bytes)
        refresh()
        return clean
    }

    fun saveFrom(name: String, source: File): String {
        val clean = sanitize(name)
        source.copyTo(File(dir, clean), overwrite = true)
        refresh()
        return clean
    }

    fun delete(name: String): Boolean {
        val ok = file(name)?.delete() ?: false
        refresh()
        return ok
    }

    fun rename(old: String, new: String): Boolean {
        val src = file(old) ?: return false
        val dst = File(dir, sanitize(new))
        if (dst.exists()) return false
        val ok = src.renameTo(dst)
        refresh()
        return ok
    }

    companion object {
        fun sanitize(name: String): String {
            val base = name.substringAfterLast('/').substringAfterLast('\\').trim()
            val cleaned = base.map { c ->
                if (c.isLetterOrDigit() || c in " ._-()[]+!&,'") c else '_'
            }.joinToString("").trim('.', ' ')
            return cleaned.ifBlank { "programa.p" }.take(120)
        }

        fun isProgram(name: String) = ProgramFormats.isSupported(name)
    }
}
