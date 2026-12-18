package app.cerebro

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** Pasta filesDir/fila com os .wav + .json esperando envio. */
object Fila {

    data class Meta(val id: String, val gravadaEm: Long, val duracaoMs: Long)

    fun dir(ctx: Context): File {
        val d = File(ctx.filesDir, "fila")
        if (!d.exists()) d.mkdirs()
        return d
    }

    /** Arquivos .wav esperando envio (o mais antigo primeiro), sem a gravação em andamento. */
    fun pendentes(ctx: Context): List<File> {
        val atual = RecorderService.idAtual
        val arquivos = dir(ctx).listFiles() ?: return emptyList()
        return arquivos
            .filter { it.isFile && it.name.endsWith(".wav") && it.nameWithoutExtension != atual }
            .sortedBy { it.lastModified() }
    }

    fun escreverMeta(pasta: File, meta: Meta) {
        val o = JSONObject()
        o.put("id", meta.id)
        o.put("gravadaEm", meta.gravadaEm)
        o.put("duracaoMs", meta.duracaoMs)
        File(pasta, meta.id + ".json").writeText(o.toString())
    }

    /** Lê só o que dá para mostrar na tela, sem mexer em arquivo. */
    fun metaRapida(wav: File): Meta {
        val id = wav.nameWithoutExtension
        val js = File(wav.parentFile, "$id.json")
        if (js.exists()) {
            try {
                val o = JSONObject(js.readText())
                return Meta(id, o.optLong("gravadaEm", wav.lastModified()), o.optLong("duracaoMs", 0L))
            } catch (e: Exception) { }
        }
        val dur = Wav.duracaoMs((wav.length() - Wav.TAMANHO_CABECALHO).coerceAtLeast(0L))
        return Meta(id, wav.lastModified() - dur, dur)
    }

    /**
     * Lê o .json da gravação. Se ele não existir (app fechou no meio da gravação),
     * conserta o cabeçalho do WAV e cria o .json. Devolve null se a gravação não presta.
     */
    fun lerOuReparar(wav: File): Meta? {
        val id = wav.nameWithoutExtension
        val pasta = wav.parentFile ?: return null
        val js = File(pasta, "$id.json")
        if (js.exists()) {
            try {
                val o = JSONObject(js.readText())
                return Meta(
                    id,
                    o.optLong("gravadaEm", wav.lastModified()),
                    o.optLong("duracaoMs", 0L)
                )
            } catch (e: Exception) { }
        }
        val modificado = wav.lastModified()
        val dados = wav.length() - Wav.TAMANHO_CABECALHO
        val dur = Wav.duracaoMs(dados.coerceAtLeast(0L))
        if (dados <= 0L || dur < RecorderService.MIN_MS) {
            wav.delete()
            js.delete()
            return null
        }
        return try {
            Wav.corrigirCabecalho(wav, dados)
            val meta = Meta(id, modificado - dur, dur)
            escreverMeta(pasta, meta)
            meta
        } catch (e: Exception) {
            null
        }
    }

    private fun restricoes(): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

    fun agendarUpload(ctx: Context) {
        val pedido = OneTimeWorkRequestBuilder<UploadWorker>()
            .setConstraints(restricoes())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(ctx.applicationContext)
            .enqueueUniqueWork("upload", ExistingWorkPolicy.APPEND_OR_REPLACE, pedido)
    }

    fun agendarPeriodico(ctx: Context) {
        val pedido = PeriodicWorkRequestBuilder<UploadWorker>(6L, TimeUnit.HOURS)
            .setConstraints(restricoes())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(ctx.applicationContext)
            .enqueueUniquePeriodicWork("upload-periodico", ExistingPeriodicWorkPolicy.KEEP, pedido)
    }
}
