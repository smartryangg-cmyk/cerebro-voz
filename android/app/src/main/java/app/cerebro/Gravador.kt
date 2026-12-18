package app.cerebro

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import android.util.Log
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

/** Grava PCM 16-bit mono 16 kHz direto num arquivo WAV, numa thread própria. */
class Gravador(private val arquivo: File) {

    @Volatile
    var rodando: Boolean = false
        private set

    @Volatile
    private var bytes: Long = 0L

    private var thread: Thread? = null

    fun iniciar(): Boolean {
        val minimo = AudioRecord.getMinBufferSize(
            Wav.TAXA, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (minimo <= 0) return false
        val tamanho = maxOf(minimo * 2, Wav.BYTES_POR_SEGUNDO / 2)

        val rec = criar(MediaRecorder.AudioSource.VOICE_RECOGNITION, tamanho)
            ?: criar(MediaRecorder.AudioSource.MIC, tamanho)
            ?: return false

        val saida: OutputStream = try {
            BufferedOutputStream(FileOutputStream(arquivo), 64 * 1024)
        } catch (e: Exception) {
            rec.release()
            return false
        }

        try {
            saida.write(ByteArray(Wav.TAMANHO_CABECALHO))
            rec.startRecording()
        } catch (e: Exception) {
            Log.w(TAG, "falha ao iniciar", e)
            rec.release()
            fechar(saida)
            arquivo.delete()
            return false
        }

        if (rec.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            try { rec.stop() } catch (e: Exception) { }
            rec.release()
            fechar(saida)
            arquivo.delete()
            return false
        }

        bytes = 0L
        rodando = true
        val t = Thread({ laco(rec, saida, tamanho) }, "cerebro-gravador")
        thread = t
        t.start()
        return true
    }

    /** Para a gravação, fecha o arquivo e devolve quantos bytes de áudio foram gravados. */
    fun parar(): Long {
        rodando = false
        try {
            thread?.join(4000)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        thread = null
        return bytes
    }

    private fun laco(rec: AudioRecord, saida: OutputStream, tamanho: Int) {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        } catch (e: Exception) { }
        val buffer = ByteArray(tamanho)
        try {
            while (rodando) {
                val lidos = rec.read(buffer, 0, buffer.size)
                if (lidos > 0) {
                    saida.write(buffer, 0, lidos)
                    bytes += lidos.toLong()
                } else if (lidos < 0) {
                    Log.w(TAG, "erro de leitura: $lidos")
                    break
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "erro gravando", e)
        } finally {
            rodando = false
            try { rec.stop() } catch (e: Exception) { }
            try { rec.release() } catch (e: Exception) { }
            fechar(saida)
            try {
                Wav.corrigirCabecalho(arquivo, bytes)
            } catch (e: Exception) {
                Log.w(TAG, "erro no cabeçalho", e)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun criar(fonte: Int, tamanho: Int): AudioRecord? {
        return try {
            val r = AudioRecord(
                fonte, Wav.TAXA, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, tamanho
            )
            if (r.state == AudioRecord.STATE_INITIALIZED) {
                r
            } else {
                r.release()
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun fechar(saida: OutputStream) {
        try { saida.flush() } catch (e: Exception) { }
        try { saida.close() } catch (e: Exception) { }
    }

    companion object {
        private const val TAG = "CerebroGravador"
    }
}
