package app.cerebro

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

object Wav {
    const val TAXA = 16000
    const val CANAIS = 1
    const val BITS = 16
    const val TAMANHO_CABECALHO = 44
    const val BYTES_POR_SEGUNDO = TAXA * CANAIS * BITS / 8

    fun cabecalho(bytesDados: Long): ByteArray {
        val dados = bytesDados.coerceIn(0L, 0xFFFFFFFFL - 36L)
        val b = ByteBuffer.allocate(TAMANHO_CABECALHO).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray(Charsets.US_ASCII))
        b.putInt((dados + 36L).toInt())
        b.put("WAVE".toByteArray(Charsets.US_ASCII))
        b.put("fmt ".toByteArray(Charsets.US_ASCII))
        b.putInt(16)
        b.putShort(1.toShort())
        b.putShort(CANAIS.toShort())
        b.putInt(TAXA)
        b.putInt(BYTES_POR_SEGUNDO)
        b.putShort((CANAIS * BITS / 8).toShort())
        b.putShort(BITS.toShort())
        b.put("data".toByteArray(Charsets.US_ASCII))
        b.putInt(dados.toInt())
        return b.array()
    }

    fun corrigirCabecalho(arquivo: File, bytesDados: Long) {
        RandomAccessFile(arquivo, "rw").use { raf ->
            raf.seek(0)
            raf.write(cabecalho(bytesDados))
        }
    }

    fun duracaoMs(bytesDados: Long): Long = bytesDados * 1000L / BYTES_POR_SEGUNDO
}
