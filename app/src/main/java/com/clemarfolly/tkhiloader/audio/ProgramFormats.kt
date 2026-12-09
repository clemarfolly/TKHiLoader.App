package com.clemarfolly.tkhiloader.audio

/** Formatos de arquivo de programa suportados. */
object ProgramFormats {
    val EXTENSIONS = listOf("p", "81", "p81")

    fun isSupported(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in EXTENSIONS

    /**
     * Normaliza para o conteúdo de um .p (dados a partir de 0x4009).
     * O formato .p81 tem o nome do programa (caracteres ZX81, o último com bit 7) antes dos dados.
     */
    fun toPData(name: String, bytes: ByteArray): ByteArray {
        if (name.substringAfterLast('.', "").lowercase() == "p81") {
            val end = bytes.indexOfFirst { (it.toInt() and 0x80) != 0 }
            if (end >= 0 && end < 128) return bytes.copyOfRange(end + 1, bytes.size)
        }
        return bytes
    }
}
