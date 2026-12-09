package com.clemarfolly.tkhiloader.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
enum class ServerType(val label: String, val defaultPort: Int) {
    HTTP("HTTP", 80),
    FTP("FTP", 21),
    TNFS("FujiNet (TNFS)", 16384),
}

@Serializable
data class ServerConfig(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: ServerType,
    /** HTTP: URL completa (http://host/pasta/). FTP/TNFS: nome ou IP do host. */
    val address: String,
    val port: Int = type.defaultPort,
    /** Pasta inicial (FTP/TNFS). */
    val path: String = "/",
    val user: String = "",
    val password: String = "",
) {
    val displayAddress: String
        get() = when (type) {
            ServerType.HTTP -> address
            ServerType.FTP -> "ftp://$address:$port${path.ifBlank { "/" }}"
            ServerType.TNFS -> "tnfs://$address:$port${path.ifBlank { "/" }}"
        }
}

class ServerRepository(context: Context) {
    private val prefs = context.getSharedPreferences("servers", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _servers = MutableStateFlow(load())
    val servers: StateFlow<List<ServerConfig>> = _servers.asStateFlow()

    private fun load(): List<ServerConfig> {
        val raw = prefs.getString("list", null)
            ?: return listOf(
                ServerConfig(
                    name = "FujiNet Online",
                    type = ServerType.TNFS,
                    address = "tnfs.fujinet.online",
                )
            ).also { persist(it) }
        return runCatching { json.decodeFromString<List<ServerConfig>>(raw) }.getOrDefault(emptyList())
    }

    private fun persist(list: List<ServerConfig>) {
        prefs.edit().putString("list", json.encodeToString(list)).apply()
    }

    fun get(id: String): ServerConfig? = _servers.value.firstOrNull { it.id == id }

    fun save(server: ServerConfig) {
        val list = _servers.value.toMutableList()
        val idx = list.indexOfFirst { it.id == server.id }
        if (idx >= 0) list[idx] = server else list.add(server)
        _servers.value = list
        persist(list)
    }

    fun delete(id: String) {
        val list = _servers.value.filterNot { it.id == id }
        _servers.value = list
        persist(list)
    }
}
