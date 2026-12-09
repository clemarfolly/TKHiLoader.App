package com.clemarfolly.tkhiloader.remote

import com.clemarfolly.tkhiloader.data.ServerConfig
import com.clemarfolly.tkhiloader.data.ServerType

data class RemoteEntry(
    val name: String,
    /** Caminho/URL completo, usado para navegar ou baixar. */
    val path: String,
    val isDir: Boolean,
    val size: Long? = null,
)

/** Operações bloqueantes: chame sempre em Dispatchers.IO. */
interface RemoteBrowser {
    val rootPath: String
    fun list(path: String): List<RemoteEntry>
    fun download(path: String): ByteArray

    companion object {
        /** Tamanho máximo aceito para download (programas ZX81 têm no máximo dezenas de KB). */
        const val MAX_DOWNLOAD = 4 * 1024 * 1024

        fun create(server: ServerConfig): RemoteBrowser = when (server.type) {
            ServerType.HTTP -> HttpBrowser(server)
            ServerType.FTP -> FtpBrowser(server)
            ServerType.TNFS -> TnfsBrowser(server)
        }

        fun joinPath(dir: String, name: String): String =
            if (dir.endsWith("/")) dir + name else "$dir/$name"

        fun normalizeDir(path: String): String {
            val p = path.trim().ifBlank { "/" }
            return if (p.startsWith("/")) p else "/$p"
        }
    }
}

fun sortEntries(list: List<RemoteEntry>): List<RemoteEntry> =
    list.sortedWith(compareBy<RemoteEntry>({ !it.isDir }, { it.name.lowercase() }))
