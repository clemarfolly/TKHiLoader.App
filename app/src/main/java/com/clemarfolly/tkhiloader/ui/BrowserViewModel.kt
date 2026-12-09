package com.clemarfolly.tkhiloader.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.clemarfolly.tkhiloader.TkApp
import com.clemarfolly.tkhiloader.data.ServerConfig
import com.clemarfolly.tkhiloader.remote.RemoteBrowser
import com.clemarfolly.tkhiloader.remote.RemoteEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BrowserUi(
    val stack: List<String> = emptyList(),
    val entries: List<RemoteEntry> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    /** Nome do arquivo sendo baixado, se houver. */
    val downloading: String? = null,
) {
    val currentPath: String get() = stack.lastOrNull() ?: ""
}

class BrowserViewModel(app: Application, serverId: String) : AndroidViewModel(app) {
    val server: ServerConfig? = (app as TkApp).servers.get(serverId)
    private val browser: RemoteBrowser? = server?.let { RemoteBrowser.create(it) }

    private val _ui = MutableStateFlow(BrowserUi())
    val ui: StateFlow<BrowserUi> = _ui.asStateFlow()
    private var loadJob: Job? = null

    init {
        if (browser != null) open(browser.rootPath, push = true)
        else _ui.value = BrowserUi(error = "Servidor não encontrado")
    }

    private fun open(path: String, push: Boolean) {
        val b = browser ?: return
        loadJob?.cancel()
        val stack = if (push) _ui.value.stack + path else _ui.value.stack
        _ui.value = _ui.value.copy(stack = stack, loading = true, error = null, entries = emptyList())
        loadJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { b.list(path) } }
            _ui.value = result.fold(
                onSuccess = { _ui.value.copy(entries = it, loading = false) },
                onFailure = { _ui.value.copy(loading = false, error = describe(it)) },
            )
        }
    }

    fun enter(entry: RemoteEntry) = open(entry.path, push = true)

    fun refresh() {
        val path = _ui.value.currentPath
        if (path.isNotEmpty()) open(path, push = false)
    }

    /** @return false quando já está na raiz. */
    fun up(): Boolean {
        val stack = _ui.value.stack
        if (stack.size <= 1) return false
        _ui.value = _ui.value.copy(stack = stack.dropLast(1))
        open(stack[stack.size - 2], push = false)
        return true
    }

    fun download(entry: RemoteEntry, onDone: (ByteArray) -> Unit, onError: (String) -> Unit) {
        val b = browser ?: return
        if (_ui.value.downloading != null) return
        _ui.value = _ui.value.copy(downloading = entry.name)
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { b.download(entry.path) } }
            _ui.value = _ui.value.copy(downloading = null)
            r.fold(onSuccess = onDone, onFailure = { onError(describe(it)) })
        }
    }

    private fun describe(t: Throwable): String = when (t) {
        is java.net.UnknownHostException -> "Host não encontrado: ${t.message}"
        is java.net.ConnectException -> "Conexão recusada"
        is java.net.SocketTimeoutException -> "Tempo esgotado"
        else -> t.message ?: t.javaClass.simpleName
    }
}
