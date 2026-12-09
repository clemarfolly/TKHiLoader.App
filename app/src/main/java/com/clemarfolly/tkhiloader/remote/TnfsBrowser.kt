package com.clemarfolly.tkhiloader.remote

import com.clemarfolly.tkhiloader.data.ServerConfig
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

/**
 * Cliente TNFS (Trivial Network File System), o protocolo usado pelos servidores FujiNet.
 * Especificação: https://github.com/FujiNetWIFI/spectranet/blob/master/tnfs/tnfs-protocol.md
 *
 * Pacote: [connId LE 16][seq 8][cmd 8][dados...]
 * Resposta: [connId LE 16][seq 8][cmd 8][status 8][dados...]
 */
class TnfsClient(host: String, private val port: Int) : Closeable {
    private val address: InetAddress = InetAddress.getByName(host)
    private val socket = DatagramSocket().apply { soTimeout = 1500 }
    private var connId = 0
    private var seq = 0
    private var mounted = false

    class Reply(val status: Int, val data: ByteArray)

    class TnfsException(val code: Int, op: String) :
        IOException("TNFS: erro ${errorName(code)} em $op")

    private fun request(cmd: Int, payload: ByteArray): Reply {
        seq = (seq + 1) and 0xFF
        val pkt = ByteArray(4 + payload.size)
        pkt[0] = (connId and 0xFF).toByte()
        pkt[1] = ((connId shr 8) and 0xFF).toByte()
        pkt[2] = seq.toByte()
        pkt[3] = cmd.toByte()
        System.arraycopy(payload, 0, pkt, 4, payload.size)

        val buf = ByteArray(1024)
        repeat(6) { attempt ->
            socket.send(DatagramPacket(pkt, pkt.size, address, port))
            val deadline = System.currentTimeMillis() + 1500L + attempt * 500L
            while (true) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) break
                socket.soTimeout = remaining.toInt().coerceAtLeast(1)
                val resp = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(resp)
                } catch (_: SocketTimeoutException) {
                    break
                }
                if (resp.length < 5) continue
                val rSeq = buf[2].toInt() and 0xFF
                val rCmd = buf[3].toInt() and 0xFF
                if (rSeq != seq || rCmd != cmd) continue // resposta atrasada de um pedido anterior
                if (cmd == CMD_MOUNT) connId = (buf[0].toInt() and 0xFF) or ((buf[1].toInt() and 0xFF) shl 8)
                return Reply(buf[4].toInt() and 0xFF, buf.copyOfRange(5, resp.length))
            }
        }
        throw IOException("Servidor TNFS não respondeu")
    }

    private fun cstr(s: String): ByteArray = s.toByteArray(Charsets.ISO_8859_1) + 0.toByte()

    fun mount(mountPath: String = "/", user: String = "", password: String = "") {
        connId = 0
        val payload = byteArrayOf(0x02, 0x01) + cstr(mountPath) + cstr(user) + cstr(password)
        val r = request(CMD_MOUNT, payload)
        if (r.status != 0) throw TnfsException(r.status, "MOUNT")
        mounted = true
    }

    fun umount() {
        if (!mounted) return
        mounted = false
        runCatching { request(CMD_UMOUNT, ByteArray(0)) }
    }

    fun listDir(path: String): List<String> {
        val r = request(CMD_OPENDIR, cstr(path))
        if (r.status != 0) throw TnfsException(r.status, "OPENDIR $path")
        val handle = r.data[0]
        val names = ArrayList<String>()
        try {
            while (true) {
                val e = request(CMD_READDIR, byteArrayOf(handle))
                if (e.status == ERR_EOF) break
                if (e.status != 0) throw TnfsException(e.status, "READDIR")
                val end = e.data.indexOf(0.toByte()).let { if (it < 0) e.data.size else it }
                names += String(e.data, 0, end, Charsets.ISO_8859_1)
                if (names.size > 5000) break
            }
        } finally {
            runCatching { request(CMD_CLOSEDIR, byteArrayOf(handle)) }
        }
        return names
    }

    data class Stat(val isDir: Boolean, val size: Long)

    fun stat(path: String): Stat? {
        val r = request(CMD_STAT, cstr(path))
        if (r.status != 0 || r.data.size < 10) return null
        val d = r.data
        val mode = (d[0].toInt() and 0xFF) or ((d[1].toInt() and 0xFF) shl 8)
        val size = (d[6].toLong() and 0xFF) or ((d[7].toLong() and 0xFF) shl 8) or
            ((d[8].toLong() and 0xFF) shl 16) or ((d[9].toLong() and 0xFF) shl 24)
        return Stat((mode and 0xF000) == 0x4000, size)
    }

    fun readFile(path: String, limit: Int): ByteArray {
        // flags O_RDONLY (0x0001), mode 0
        val r = request(CMD_OPEN, byteArrayOf(0x01, 0x00, 0x00, 0x00) + cstr(path))
        if (r.status != 0) throw TnfsException(r.status, "OPEN $path")
        val fd = r.data[0]
        val out = ByteArrayOutputStream()
        try {
            while (true) {
                val rr = request(CMD_READ, byteArrayOf(fd, (CHUNK and 0xFF).toByte(), (CHUNK shr 8).toByte()))
                if (rr.status == ERR_EOF) break
                if (rr.status != 0) throw TnfsException(rr.status, "READ")
                val n = (rr.data[0].toInt() and 0xFF) or ((rr.data[1].toInt() and 0xFF) shl 8)
                if (n == 0) break
                out.write(rr.data, 2, minOf(n, rr.data.size - 2))
                if (out.size() > limit) throw IOException("Arquivo grande demais")
            }
        } finally {
            runCatching { request(CMD_CLOSE, byteArrayOf(fd)) }
        }
        return out.toByteArray()
    }

    override fun close() {
        try { umount() } finally { socket.close() }
    }

    companion object {
        const val CMD_MOUNT = 0x00
        const val CMD_UMOUNT = 0x01
        const val CMD_OPENDIR = 0x10
        const val CMD_READDIR = 0x11
        const val CMD_CLOSEDIR = 0x12
        const val CMD_READ = 0x21
        const val CMD_CLOSE = 0x23
        const val CMD_STAT = 0x24
        const val CMD_OPEN = 0x29
        const val ERR_EOF = 0x21
        const val CHUNK = 512

        fun errorName(code: Int): String = when (code) {
            0x01 -> "EPERM (sem permissão)"
            0x02 -> "ENOENT (não encontrado)"
            0x05 -> "EIO (erro de E/S)"
            0x0D -> "EACCES (acesso negado)"
            0x14 -> "ENOTDIR (não é pasta)"
            0x15 -> "EISDIR (é uma pasta)"
            0x16 -> "EINVAL (argumento inválido)"
            0x18 -> "EMFILE (arquivos abertos demais)"
            0x1C -> "ENOSPC"
            0x21 -> "EOF"
            0xFF -> "sessão inválida"
            else -> "0x%02X".format(code)
        }
    }
}

class TnfsBrowser(private val server: ServerConfig) : RemoteBrowser {
    override val rootPath: String = RemoteBrowser.normalizeDir(server.path)

    private fun <T> session(block: (TnfsClient) -> T): T =
        TnfsClient(server.address.trim(), server.port).use { c ->
            c.mount("/", server.user, server.password)
            block(c)
        }

    override fun list(path: String): List<RemoteEntry> = session { c ->
        val names = c.listDir(path).filter { it != "." && it != ".." && it.isNotEmpty() }
        sortEntries(names.map { name ->
            val full = RemoteBrowser.joinPath(path, name)
            val st = c.stat(full)
            RemoteEntry(name, full, st?.isDir ?: !name.contains('.'), st?.size?.takeIf { st.isDir.not() })
        })
    }

    override fun download(path: String): ByteArray = session { c -> c.readFile(path, RemoteBrowser.MAX_DOWNLOAD) }
}
