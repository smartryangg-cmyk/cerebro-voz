package app.cerebro

import android.content.Context
import android.os.Build
import android.util.Base64
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

/**
 * Token do aparelho: criado aqui no celular, nunca sai daqui a não ser para o servidor do Cérebro.
 * Na primeira vez o app registra o token (pareamento), e o servidor fecha o pareamento depois.
 */
object Chave {
    private const val PREFS = "chave"
    private lateinit var app: Context

    fun iniciar(ctx: Context) {
        app = ctx.applicationContext
    }

    private fun prefs() = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun token(): String {
        val atual = prefs().getString("token", null)
        if (!atual.isNullOrEmpty()) return atual
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val novo = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        prefs().edit().putString("token", novo).apply()
        return novo
    }

    fun pareado(): Boolean = prefs().getBoolean("pareado", false)

    /** Endereço do seu servidor do Cérebro (Cloudflare Worker). Vazio até configurar. */
    fun servidor(): String = (prefs().getString("servidor", null) ?: BuildConfig.CEREBRO_URL).trim().trimEnd('/')

    /** Guarda o endereço (só https). Trocar de servidor exige parear de novo. */
    fun definirServidor(url: String): Boolean {
        val limpo = url.trim().trimEnd('/')
        val uri = try { java.net.URI(limpo) } catch (e: Exception) { return false }
        if (uri.scheme != "https" || uri.host.isNullOrEmpty()) return false
        val base = "https://" + uri.host + (if (uri.port > 0) ":" + uri.port else "")
        if (base != servidor()) prefs().edit().putString("servidor", base).putBoolean("pareado", false).apply()
        return true
    }

    /** Chamar fora da thread principal. Devolve true quando o aparelho já pode enviar. */
    @Synchronized
    fun garantirPareado(): Boolean {
        if (pareado()) return true
        if (servidor().isEmpty()) return false
        val conexao = URL(Api.base() + "/api/parear").openConnection() as HttpURLConnection
        return try {
            conexao.connectTimeout = 15_000
            conexao.readTimeout = 20_000
            conexao.requestMethod = "POST"
            conexao.doOutput = true
            conexao.setRequestProperty("Content-Type", "application/json")
            val corpo = JSONObject()
                .put("token", token())
                .put("aparelho", (Build.MANUFACTURER + " " + Build.MODEL).trim())
                .toString()
                .toByteArray(Charsets.UTF_8)
            conexao.outputStream.use { it.write(corpo) }
            val codigo = conexao.responseCode
            if (codigo in 200..299) {
                prefs().edit().putBoolean("pareado", true).apply()
                true
            } else {
                // 403 = pareamento já usado. Se o token já vale (reinstalação não), testa a lista.
                val ok = try { Api.listar(1); true } catch (e: Exception) { false }
                if (ok) prefs().edit().putBoolean("pareado", true).apply()
                ok
            }
        } catch (e: Exception) {
            false
        } finally {
            conexao.disconnect()
        }
    }
}
