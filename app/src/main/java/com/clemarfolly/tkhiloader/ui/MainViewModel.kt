package com.clemarfolly.tkhiloader.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.clemarfolly.tkhiloader.TkApp
import com.clemarfolly.tkhiloader.audio.ProgramFormats
import com.clemarfolly.tkhiloader.audio.TapeEncoder
import com.clemarfolly.tkhiloader.audio.TapePlayer
import com.clemarfolly.tkhiloader.data.LoaderMode
import com.clemarfolly.tkhiloader.data.PlayerSettings
import com.clemarfolly.tkhiloader.data.ServerConfig
import com.clemarfolly.tkhiloader.server.UploadServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class LoadedProgram(val name: String, val data: ByteArray, val source: String)

data class PlaybackUi(
    val status: TapePlayer.Status = TapePlayer.Status.STOPPED,
    val position: Int = 0,
    val total: Int = 0,
)

data class UploadServerUi(
    val running: Boolean = false,
    val port: Int = 8080,
    val addresses: List<String> = emptyList(),
    val error: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val tk = app as TkApp
    val settings: StateFlow<PlayerSettings> = tk.settings.settings
    val servers: StateFlow<List<ServerConfig>> = tk.servers.servers
    val library = tk.library

    private val player = TapePlayer()

    private val _program = MutableStateFlow<LoadedProgram?>(null)
    val program: StateFlow<LoadedProgram?> = _program.asStateFlow()

    /** Amostras do áudio do programa atual (null até ser gerado). */
    private val _samples = MutableStateFlow<ShortArray?>(null)
    val samples: StateFlow<ShortArray?> = _samples.asStateFlow()

    private val _playback = MutableStateFlow(PlaybackUi())
    val playback: StateFlow<PlaybackUi> = _playback.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _uploadServer = MutableStateFlow(UploadServerUi(port = settings.value.uploadPort))
    val uploadServer: StateFlow<UploadServerUi> = _uploadServer.asStateFlow()
    private var httpServer: UploadServer? = null

    private val encodeMutex = Mutex()
    private var loaderPcm: ShortArray? = null

    init {
        viewModelScope.launch {
            while (isActive) {
                val st = player.status.value
                _playback.value = PlaybackUi(st, player.position, player.total)
                delay(if (st == TapePlayer.Status.PLAYING) 50 else 200)
            }
        }
    }

    fun toast(msg: String) {
        _messages.tryEmit(msg)
    }

    // ------------------------------------------------------------------ Programa / player

    fun loadProgram(name: String, bytes: ByteArray, source: String): Boolean {
        val data = ProgramFormats.toPData(name, bytes)
        TapeEncoder.validate(data)?.let { toast(it); return false }
        player.unload()
        _samples.value = null
        _program.value = LoadedProgram(name, data, source)
        prepareAudio()
        return true
    }

    fun loadLocal(name: String): Boolean {
        val f = library.file(name) ?: run { toast("Arquivo não encontrado"); return false }
        return loadProgram(f.name, f.readBytes(), "Biblioteca local")
    }

    private fun prepareAudio() {
        viewModelScope.launch { ensureSamples() }
    }

    private suspend fun ensureSamples(): ShortArray? = encodeMutex.withLock {
        _samples.value?.let { return it }
        val prog = _program.value ?: return null
        val s = settings.value
        _busy.value = true
        try {
            val pcm = withContext(Dispatchers.Default) {
                val loader = if (s.mode == LoaderMode.HILOAD_48K) hiloadPcm() else null
                TapeEncoder.encode(prog.data, loader, s.silenceMs, s.invertPolarity)
            }
            if (_program.value === prog) {
                _samples.value = pcm
                player.load(pcm)
            }
            pcm
        } catch (e: Exception) {
            toast("Erro ao gerar áudio: ${e.message}")
            null
        } finally {
            _busy.value = false
        }
    }

    private fun hiloadPcm(): ShortArray {
        loaderPcm?.let { return it }
        val bytes = getApplication<Application>().assets.open("hiload.wav").use { it.readBytes() }
        return TapeEncoder.readWavPcm(bytes).also { loaderPcm = it }
    }

    fun togglePlay() {
        when (player.status.value) {
            TapePlayer.Status.PLAYING -> player.pause()
            TapePlayer.Status.PAUSED -> player.play()
            TapePlayer.Status.STOPPED -> viewModelScope.launch {
                if (ensureSamples() != null) player.play()
            }
        }
    }

    fun stop() = player.stop()
    fun seekBy(ms: Int) = player.seekBy(ms)
    fun seekTo(fraction: Float) = player.seekTo((fraction * player.total).toInt())

    fun updateSettings(transform: (PlayerSettings) -> PlayerSettings) {
        val old = settings.value
        tk.settings.update(transform)
        val new = settings.value
        if (old.mode != new.mode || old.invertPolarity != new.invertPolarity || old.silenceMs != new.silenceMs) {
            player.unload()
            _samples.value = null
            prepareAudio()
        }
    }

    fun exportWav(uri: Uri) {
        viewModelScope.launch {
            val pcm = ensureSamples() ?: return@launch
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(uri)!!.buffered().use {
                        TapeEncoder.writeWav(pcm, it)
                    }
                }.isSuccess
            }
            toast(if (ok) "WAV exportado" else "Falha ao exportar WAV")
        }
    }

    // ------------------------------------------------------------------ Biblioteca

    fun deleteLocal(name: String) {
        // Se o programa estiver carregado no player, ele continua na memória.
        toast(if (library.delete(name)) "Apagado: $name" else "Não foi possível apagar")
    }

    fun renameLocal(old: String, new: String) {
        toast(if (library.rename(old, new)) "Renomeado" else "Não foi possível renomear")
    }

    fun saveToLibrary(name: String, bytes: ByteArray) {
        val saved = library.save(name, bytes)
        toast("Salvo na biblioteca: $saved")
    }

    fun importUris(uris: List<Uri>) {
        viewModelScope.launch {
            val cr = getApplication<Application>().contentResolver
            var count = 0
            withContext(Dispatchers.IO) {
                for (uri in uris) {
                    runCatching {
                        val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                            if (c.moveToFirst()) c.getString(0) else null
                        } ?: uri.lastPathSegment ?: "programa.p"
                        val bytes = cr.openInputStream(uri)!!.use { it.readBytes() }
                        library.save(name, bytes)
                        count++
                    }
                }
            }
            toast("$count arquivo(s) importado(s)")
        }
    }

    // ------------------------------------------------------------------ Servidores

    fun saveServer(server: ServerConfig) = tk.servers.save(server)
    fun deleteServer(id: String) = tk.servers.delete(id)

    // ------------------------------------------------------------------ Servidor HTTP de upload

    fun startUploadServer(port: Int) {
        stopUploadServer()
        tk.settings.update { it.copy(uploadPort = port) }
        try {
            val srv = UploadServer(port, library)
            srv.start(5000, false)
            httpServer = srv
            _uploadServer.value = UploadServerUi(true, port, UploadServer.localIpv4Addresses())
        } catch (e: Exception) {
            _uploadServer.value = UploadServerUi(false, port, emptyList(), "Não foi possível iniciar: ${e.message}")
        }
    }

    fun stopUploadServer() {
        httpServer?.stop()
        httpServer = null
        _uploadServer.value = _uploadServer.value.copy(running = false, error = null)
    }

    fun refreshAddresses() {
        _uploadServer.value = _uploadServer.value.copy(addresses = UploadServer.localIpv4Addresses())
    }

    override fun onCleared() {
        player.release()
        httpServer?.stop()
        super.onCleared()
    }
}
