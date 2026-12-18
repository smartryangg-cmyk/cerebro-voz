package app.cerebro

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Date
import java.util.Locale

data class Ideia(
    val id: String,
    val titulo: String,
    val resumo: String,
    val status: String,
    val quando: Long,
    val local: Boolean = false
)

object Api {

    fun base(): String = Chave.servidor()

    fun listar(limite: Int): List<Ideia> {
        if (base().isEmpty()) throw IOException("servidor não configurado")
        val conexao = URL(base() + "/api/ideias?limit=" + limite).openConnection() as HttpURLConnection
        try {
            conexao.connectTimeout = 15_000
            conexao.readTimeout = 20_000
            conexao.useCaches = false
            conexao.setRequestProperty("Authorization", "Bearer " + Chave.token())
            conexao.setRequestProperty("Accept", "application/json")
            val codigo = conexao.responseCode
            if (codigo !in 200..299) throw IOException("HTTP $codigo")
            val texto = conexao.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return interpretar(texto)
        } finally {
            conexao.disconnect()
        }
    }

    fun interpretar(corpo: String): List<Ideia> {
        val t = corpo.trim()
        val lista: JSONArray = if (t.startsWith("[")) {
            JSONArray(t)
        } else {
            val o = JSONObject(t)
            o.optJSONArray("ideias") ?: o.optJSONArray("items") ?: o.optJSONArray("data")
                ?: o.optJSONArray("results") ?: JSONArray()
        }
        val saida = ArrayList<Ideia>(lista.length())
        for (i in 0 until lista.length()) {
            val o = lista.optJSONObject(i) ?: continue
            saida.add(
                Ideia(
                    id = campo(o, "id", "uuid") ?: "",
                    titulo = campo(o, "titulo", "title") ?: "",
                    resumo = campo(o, "resumo", "summary", "transcricao", "transcript") ?: "",
                    status = (campo(o, "status", "estado") ?: "").lowercase(Locale.ROOT),
                    quando = momento(o)
                )
            )
        }
        return saida
    }

    private fun campo(o: JSONObject, vararg chaves: String): String? {
        for (k in chaves) {
            if (o.has(k) && !o.isNull(k)) {
                val s = o.optString(k).trim()
                if (s.isNotEmpty()) return s
            }
        }
        return null
    }

    private fun momento(o: JSONObject): Long {
        val chaves = arrayOf(
            "gravadaEm", "gravada_em", "criadaEm", "criada_em", "createdAt", "created_at", "data"
        )
        for (k in chaves) {
            if (!o.has(k) || o.isNull(k)) continue
            val v = o.opt(k)
            if (v is Number) return emMs(v.toLong())
            val s = v?.toString()?.trim() ?: continue
            val n = s.toLongOrNull()
            if (n != null) return emMs(n)
            val iso = lerData(s)
            if (iso > 0L) return iso
        }
        return 0L
    }

    private fun emMs(n: Long): Long = if (n in 1 until 100_000_000_000L) n * 1000L else n

    private fun lerData(s: String): Long {
        try { return Instant.parse(s).toEpochMilli() } catch (e: Exception) { }
        try { return OffsetDateTime.parse(s).toInstant().toEpochMilli() } catch (e: Exception) { }
        try { return Instant.parse(s.replace(' ', 'T') + "Z").toEpochMilli() } catch (e: Exception) { }
        return 0L
    }

    private val ptBR: Locale = Locale("pt", "BR")

    fun tempoRelativo(ms: Long): String {
        if (ms <= 0L) return ""
        val seg = ((System.currentTimeMillis() - ms) / 1000L).coerceAtLeast(0L)
        return when {
            seg < 60L -> "agora"
            seg < 3600L -> "há ${seg / 60L} min"
            seg < 86_400L -> "há ${seg / 3600L} h"
            seg < 7L * 86_400L -> "há ${seg / 86_400L} d"
            else -> SimpleDateFormat("dd/MM", ptBR).format(Date(ms))
        }
    }

    fun hora(ms: Long): String = SimpleDateFormat("HH:mm", ptBR).format(Date(ms))
}
