package app.cerebro

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class IdeiasAdapter(private val aoClicar: (Ideia) -> Unit) :
    RecyclerView.Adapter<IdeiasAdapter.Vh>() {

    private enum class Situacao(val rotulo: String, val cor: Int) {
        FILA("Na fila", 0xFF9A9AA8.toInt()),
        TRANSCREVENDO("Transcrevendo", 0xFFFBBF24.toInt()),
        PRONTA("Pronta", 0xFF34D399.toInt()),
        ERRO("Erro", 0xFFFF3B5C.toInt())
    }

    class Vh(v: View) : RecyclerView.ViewHolder(v) {
        val titulo: TextView = v.findViewById(R.id.item_titulo)
        val status: TextView = v.findViewById(R.id.item_status)
        val resumo: TextView = v.findViewById(R.id.item_resumo)
        val quando: TextView = v.findViewById(R.id.item_quando)
    }

    private var itens: List<Ideia> = emptyList()

    @SuppressLint("NotifyDataSetChanged")
    fun mostrar(novos: List<Ideia>) {
        itens = novos
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Vh =
        Vh(LayoutInflater.from(parent.context).inflate(R.layout.item_ideia, parent, false))

    override fun getItemCount(): Int = itens.size

    override fun onBindViewHolder(holder: Vh, position: Int) {
        val item = itens[position]
        val ctx = holder.itemView.context
        val situacao = situacaoDe(item)

        holder.titulo.text = when {
            item.local -> ctx.getString(R.string.na_fila_sem_internet)
            situacao == Situacao.PRONTA && item.titulo.isNotEmpty() -> item.titulo
            situacao == Situacao.ERRO ->
                if (item.titulo.isNotEmpty()) item.titulo else ctx.getString(R.string.erro_transcrever)
            situacao == Situacao.FILA && item.titulo.isNotEmpty() -> item.titulo
            situacao == Situacao.PRONTA -> ctx.getString(R.string.transcrevendo)
            else -> ctx.getString(R.string.transcrevendo)
        }

        holder.status.text = situacao.rotulo
        holder.status.setTextColor(situacao.cor)
        holder.status.backgroundTintList = ColorStateList.valueOf((situacao.cor and 0x00FFFFFF) or 0x33000000)

        if (item.resumo.isNotEmpty()) {
            holder.resumo.visibility = View.VISIBLE
            holder.resumo.text = item.resumo
        } else {
            holder.resumo.visibility = View.GONE
        }
        holder.quando.text = Api.tempoRelativo(item.quando)
        holder.itemView.setOnClickListener { aoClicar(item) }
    }

    private fun situacaoDe(item: Ideia): Situacao {
        if (item.local) return Situacao.FILA
        val s = item.status
        return when {
            s == "pronta" || s == "pronto" || s == "ready" || s == "done" -> Situacao.PRONTA
            s.startsWith("erro") || s == "error" || s == "falhou" -> Situacao.ERRO
            s == "fila" || s == "na_fila" || s == "pendente" || s == "queued" -> Situacao.FILA
            else -> Situacao.TRANSCREVENDO
        }
    }
}
