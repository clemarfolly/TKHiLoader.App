package com.clemarfolly.tkhiloader.remote

import com.clemarfolly.tkhiloader.data.ServerConfig
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPReply
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Duration

class FtpBrowser(private val server: ServerConfig) : RemoteBrowser {

    override val rootPath: String = RemoteBrowser.normalizeDir(server.path)

    private fun <T> session(block: (FTPClient) -> T): T {
        val c = FTPClient()
        c.controlEncoding = "UTF-8"
        c.connectTimeout = 10_000
        c.setDefaultTimeout(20_000)
        c.setDataTimeout(Duration.ofSeconds(20))
        try {
            c.connect(server.address.trim(), server.port)
            if (!FTPReply.isPositiveCompletion(c.replyCode)) {
                throw IOException("Servidor FTP recusou a conexão (${c.replyCode})")
            }
            val user = server.user.ifBlank { "anonymous" }
            val pass = if (server.user.isBlank()) "guest@" else server.password
            if (!c.login(user, pass)) throw IOException("Login FTP recusado (${c.replyString?.trim()})")
            c.enterLocalPassiveMode()
            c.setFileType(FTP.BINARY_FILE_TYPE)
            return block(c)
        } finally {
            if (c.isConnected) {
                runCatching { c.logout() }
                runCatching { c.disconnect() }
            }
        }
    }

    override fun list(path: String): List<RemoteEntry> = session { c ->
        val files = c.listFiles(path) ?: throw IOException("Não foi possível listar $path")
        if (!FTPReply.isPositiveCompletion(c.replyCode) && files.isEmpty() && !FTPReply.isPositivePreliminary(c.replyCode)) {
            throw IOException(c.replyString?.trim() ?: "Erro ao listar")
        }
        sortEntries(files.filterNotNull()
            .filter { it.name != "." && it.name != ".." }
            .map {
                val name = it.name.substringAfterLast('/')
                val isDir = it.isDirectory || (it.isSymbolicLink && !name.contains('.'))
                RemoteEntry(name, RemoteBrowser.joinPath(path, name), isDir, if (it.isFile) it.size else null)
            })
    }

    override fun download(path: String): ByteArray = session { c ->
        val out = ByteArrayOutputStream()
        c.retrieveFileStream(path)?.use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > RemoteBrowser.MAX_DOWNLOAD) throw IOException("Arquivo grande demais")
            }
        } ?: throw IOException(c.replyString?.trim() ?: "Falha ao baixar $path")
        if (!c.completePendingCommand()) throw IOException(c.replyString?.trim() ?: "Falha ao baixar $path")
        out.toByteArray()
    }
}
