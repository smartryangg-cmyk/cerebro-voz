package app.cerebro

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class UploadWorker(contexto: Context, parametros: WorkerParameters) :
    CoroutineWorker(contexto, parametros) {

    override suspend fun doWork(): Result {
        if (!Chave.garantirPareado()) return Result.retry()
        var falhou = false
        val arquivos = Fila.pendentes(applicationContext)
        for (wav in arquivos) {
            if (wav.nameWithoutExtension == RecorderService.idAtual) continue
            val meta = Fila.lerOuReparar(wav) ?: continue
            val ok = try {
                enviar(wav, meta)
            } catch (e: Exception) {
                Log.w(TAG, "falha ao enviar ${meta.id}", e)
                false
            }
            if (ok) {
                wav.delete()
                File(wav.parentFile, meta.id + ".json").delete()
            } else {
                falhou = true
                break
            }
        }
        return if (falhou) Result.retry() else Result.success()
    }

    private fun enviar(wav: File, meta: Fila.Meta): Boolean {
        val url = URL(Api.base() + "/api/ideias")
        val conexao = url.openConnection() as HttpURLConnection
        try {
            conexao.requestMethod = "POST"
            conexao.doOutput = true
            conexao.useCaches = false
            conexao.connectTimeout = 30_000
            conexao.readTimeout = 120_000
            conexao.setFixedLengthStreamingMode(wav.length())
            conexao.setRequestProperty("Authorization", "Bearer " + Chave.token())
            conexao.setRequestProperty("Content-Type", "audio/wav")
            conexao.setRequestProperty("X-Ideia-Id", meta.id)
            conexao.setRequestProperty("X-Gravada-Em", meta.gravadaEm.toString())
            conexao.setRequestProperty("X-Duracao-Ms", meta.duracaoMs.toString())

            conexao.outputStream.use { saida ->
                wav.inputStream().use { entrada ->
                    entrada.copyTo(saida, 64 * 1024)
                }
            }

            val codigo = conexao.responseCode
            try {
                val corpo = if (codigo in 200..299) conexao.inputStream else conexao.errorStream
                corpo?.use { it.readBytes() }
            } catch (e: Exception) { }
            Log.i(TAG, "envio ${meta.id}: HTTP $codigo")
            return codigo in 200..299 || codigo == 409
        } finally {
            conexao.disconnect()
        }
    }

    companion object {
        private const val TAG = "CerebroUpload"
    }
}
