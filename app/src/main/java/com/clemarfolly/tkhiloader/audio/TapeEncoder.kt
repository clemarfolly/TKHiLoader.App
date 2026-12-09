package com.clemarfolly.tkhiloader.audio

import java.io.ByteArrayOutputStream

/**
 * Gera o áudio (PCM 16 bits, mono, 44100 Hz) para carregamento rápido no TK85.
 *
 * Porta direta do WavHelper.GerarWav do TKHiLoader desktop:
 *  - opcionalmente o áudio do HILOAD (Kelly Abrantes Murta), em velocidade normal,
 *    que instala a rotina rápida em qualquer ZX81/clone com 48K;
 *  - silêncio inicial;
 *  - piloto, marcador 0x43, tamanho (E_LINE), bytes do .p e checksum,
 *    codificados com as formas de onda de "0" e "1" da rotina rápida do TK85.
 */
object TapeEncoder {
    const val SAMPLE_RATE = 44100

    private val ZERO = floatArrayOf(
        0.2421875f, 0.5703125f, 0.4609375f, 0.2421875f, -0.421875f, -0.640625f, -0.421875f, -0.203125f
    )
    private val ONE = floatArrayOf(
        0.3515625f, 0.5703125f, 0.5703125f, 0.4609375f, 0.2421875f, 0.125f, 0.015625f, 0.015625f,
        -0.09375f, -0.203125f, -0.53125f, -0.7578125f, -0.7578125f, -0.53125f, -0.3125f
    )

    // Conversão idêntica ao NAudio WaveFileWriter.WriteSample (16 bits): (short)(sample * short.MaxValue)
    private fun pcm(src: FloatArray, invert: Boolean): ShortArray =
        ShortArray(src.size) { i -> (src[i] * Short.MAX_VALUE * (if (invert) -1 else 1)).toInt().toShort() }

    /** Endereço 0x4009 corresponde ao offset 0 de um arquivo .p. */
    private const val MIN_P_SIZE = 0x28

    fun validate(program: ByteArray): String? =
        if (program.size < MIN_P_SIZE) "Arquivo muito pequeno para ser um programa ZX81 (.p)." else null

    /** Monta o fluxo de bytes que será enviado pela rotina rápida. */
    fun buildPayload(program: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(program.size + 600)
        // Piloto: 511 bytes 0x00 seguidos de 0x01
        repeat(4096 / 8 - 1) { out.write(0) }
        out.write(1)
        out.write(0x43)

        val buff = program.copyOf()
        buff[0x27] = 0x87.toByte()

        // E_LINE (tamanho) – offsets 11 e 12 do .p
        out.write(buff[11].toInt() and 0xFF)
        out.write(buff[12].toInt() and 0xFF)

        var checksum = 0
        for (b in buff) {
            checksum = (checksum + (b.toInt() and 0xFF)) and 0xFF
            out.write(b.toInt() and 0xFF)
        }
        out.write(checksum)
        out.write(checksum)
        return out.toByteArray()
    }

    /**
     * @param loaderPcm amostras do HILOAD (null para o modo nativo do TK85)
     */
    fun encode(program: ByteArray, loaderPcm: ShortArray?, silenceMs: Int, invert: Boolean): ShortArray {
        val payload = buildPayload(program)
        val zero = pcm(ZERO, invert)
        val one = pcm(ONE, invert)

        var ones = 0
        for (b in payload) ones += Integer.bitCount(b.toInt() and 0xFF)
        val bits = payload.size * 8
        val silence = (SAMPLE_RATE.toLong() * silenceMs.coerceAtLeast(0) / 1000).toInt()
        val loaderSize = loaderPcm?.size ?: 0
        val total = loaderSize + silence + 2 * zero.size + (bits - ones) * zero.size + ones * one.size

        val out = ShortArray(total)
        var p = 0
        if (loaderPcm != null) {
            if (invert) {
                for (s in loaderPcm) out[p++] = (-s.toInt()).coerceIn(-32768, 32767).toShort()
            } else {
                System.arraycopy(loaderPcm, 0, out, 0, loaderPcm.size)
                p += loaderPcm.size
            }
        }
        p += silence // já está zerado
        System.arraycopy(zero, 0, out, p, zero.size); p += zero.size
        System.arraycopy(zero, 0, out, p, zero.size); p += zero.size

        for (b in payload) {
            val v = b.toInt() and 0xFF
            for (bit in 7 downTo 0) {
                val w = if ((v shr bit) and 1 == 1) one else zero
                System.arraycopy(w, 0, out, p, w.size)
                p += w.size
            }
        }
        check(p == total)
        return out
    }

    /** Escreve um WAV PCM 16 bits mono. */
    fun writeWav(samples: ShortArray, out: java.io.OutputStream) {
        val dataLen = samples.size * 2
        val header = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + dataLen); put("WAVE".toByteArray())
            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
            putInt(SAMPLE_RATE); putInt(SAMPLE_RATE * 2); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(dataLen)
        }
        out.write(header.array())
        val buf = java.nio.ByteBuffer.allocate(8192).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (s in samples) {
            if (!buf.hasRemaining()) { out.write(buf.array(), 0, buf.position()); buf.clear() }
            buf.putShort(s)
        }
        out.write(buf.array(), 0, buf.position())
        out.flush()
    }

    /** Lê o bloco "data" de um WAV PCM 16 bits mono. */
    fun readWavPcm(bytes: ByteArray): ShortArray {
        val bb = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val len = bb.getInt(pos + 4)
            if (id == "data") {
                val n = minOf(len, bytes.size - pos - 8) / 2
                val out = ShortArray(n)
                bb.position(pos + 8)
                bb.asShortBuffer().get(out)
                return out
            }
            pos += 8 + len + (len and 1)
        }
        throw IllegalArgumentException("WAV sem bloco de dados")
    }
}
