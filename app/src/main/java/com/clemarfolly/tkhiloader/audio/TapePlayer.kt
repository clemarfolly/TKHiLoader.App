package com.clemarfolly.tkhiloader.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Toca um buffer PCM 16 bits mono via AudioTrack em modo streaming.
 * Cada início/seek cria uma AudioTrack nova (posição de reprodução confiável em todos os aparelhos).
 */
class TapePlayer {
    enum class Status { STOPPED, PLAYING, PAUSED }

    private val _status = MutableStateFlow(Status.STOPPED)
    val status: StateFlow<Status> = _status.asStateFlow()

    private var samples: ShortArray = ShortArray(0)
    private val lock = Any()

    private var track: AudioTrack? = null
    private var worker: Thread? = null
    @Volatile private var session = 0
    @Volatile private var basePos = 0
    @Volatile private var pendingPos = 0

    val total: Int get() = samples.size

    /** Posição atual em amostras. */
    val position: Int
        get() {
            val t = track
            return if (t != null && _status.value != Status.STOPPED) {
                val head = try { t.playbackHeadPosition } catch (_: Exception) { 0 }
                (basePos + head).coerceIn(0, samples.size)
            } else pendingPos.coerceIn(0, samples.size)
        }

    fun load(data: ShortArray) {
        stop()
        samples = data
        pendingPos = 0
    }

    fun unload() = load(ShortArray(0))

    fun play() = synchronized(lock) {
        when (_status.value) {
            Status.PLAYING -> Unit
            Status.PAUSED -> {
                track?.play()
                _status.value = Status.PLAYING
            }
            Status.STOPPED -> {
                if (samples.isEmpty()) return
                val start = if (pendingPos >= samples.size) 0 else pendingPos
                startAt(start)
                _status.value = Status.PLAYING
            }
        }
    }

    fun pause() = synchronized(lock) {
        if (_status.value == Status.PLAYING) {
            track?.pause()
            _status.value = Status.PAUSED
        }
    }

    fun stop() = synchronized(lock) {
        releaseTrack()
        pendingPos = 0
        _status.value = Status.STOPPED
    }

    /** Posiciona em [pos] amostras, preservando o estado tocando/pausado. */
    fun seekTo(pos: Int) = synchronized(lock) {
        val target = pos.coerceIn(0, samples.size)
        when (_status.value) {
            Status.STOPPED -> pendingPos = target
            Status.PLAYING, Status.PAUSED -> {
                val wasPaused = _status.value == Status.PAUSED
                if (target >= samples.size) {
                    stop()
                    return
                }
                startAt(target)
                if (wasPaused) track?.pause()
            }
        }
    }

    fun seekBy(deltaMs: Int) {
        seekTo(position + (deltaMs.toLong() * TapeEncoder.SAMPLE_RATE / 1000).toInt())
    }

    fun release() = stop()

    // ---------------------------------------------------------------------------------------

    private fun releaseTrack() {
        session++
        val t = track
        track = null
        if (t != null) {
            try { t.pause(); t.flush(); t.stop() } catch (_: Exception) { }
        }
        worker?.let { th ->
            th.interrupt()
            try { th.join(1000) } catch (_: InterruptedException) { }
        }
        worker = null
        try { t?.release() } catch (_: Exception) { }
    }

    private fun startAt(start: Int) {
        releaseTrack()
        val rate = TapeEncoder.SAMPLE_RATE
        val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val bufBytes = maxOf(minBuf, rate / 5 * 2) // ~200 ms
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(rate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        t.setVolume(AudioTrack.getMaxVolume())

        basePos = start
        track = t
        val mySession = session
        val data = samples
        t.play()

        worker = Thread({
            var p = start
            val chunk = 2048
            try {
                while (session == mySession && p < data.size) {
                    val n = minOf(chunk, data.size - p)
                    val w = t.write(data, p, n)
                    if (w < 0) return@Thread
                    p += w
                }
                if (session != mySession) return@Thread
                // Empurra silêncio para garantir que o final do buffer seja reproduzido.
                val pad = ShortArray(bufBytes / 2)
                t.write(pad, 0, pad.size)

                val end = data.size - start
                var lastHead = -1
                var stallSince = System.currentTimeMillis()
                while (session == mySession) {
                    val head = t.playbackHeadPosition
                    if (head >= end) break
                    if (head != lastHead || _status.value != Status.PLAYING) {
                        lastHead = head
                        stallSince = System.currentTimeMillis()
                    } else if (System.currentTimeMillis() - stallSince > 3000) break
                    Thread.sleep(20)
                }
                if (session == mySession) {
                    synchronized(lock) {
                        if (session == mySession) {
                            session++
                            track = null
                            try { t.stop(); t.release() } catch (_: Exception) { }
                            worker = null
                            pendingPos = 0
                            _status.value = Status.STOPPED
                        }
                    }
                }
            } catch (_: InterruptedException) {
            } catch (_: IllegalStateException) {
            }
        }, "TapePlayer").apply { isDaemon = true; start() }
    }
}
