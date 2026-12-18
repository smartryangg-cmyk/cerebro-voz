package app.cerebro

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var botao: FrameLayout
    private lateinit var icone: ImageView
    private lateinit var tempo: TextView
    private lateinit var filaTexto: TextView
    private lateinit var aviso: TextView
    private lateinit var lista: RecyclerView
    private lateinit var prefs: SharedPreferences

    private val adapter = IdeiasAdapter { abrirCerebro() }
    private val handler = Handler(Looper.getMainLooper())
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()

    private var pulso: ObjectAnimator? = null
    private var servidor: List<Ideia> = emptyList()
    private var erroServidor = false
    private var jaCarregou = false
    private var carregando = false

    private val ouvinte: () -> Unit = { atualizarEstado() }

    private val tique = object : Runnable {
        override fun run() {
            if (RecorderService.gravando) {
                tempo.text = RecorderService.formatarTempo(RecorderService.tempoDecorrido())
                handler.postDelayed(this, 500L)
            }
        }
    }

    private val refresco = object : Runnable {
        override fun run() {
            carregar()
            handler.postDelayed(this, 10_000L)
        }
    }

    private val pedirPermissoes =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
            if (temMic()) {
                if (autoGravar() && !RecorderService.gravando) iniciarGravacao()
            } else if (!ActivityCompat.shouldShowRequestPermissionRationale(
                    this, Manifest.permission.RECORD_AUDIO
                )
            ) {
                mostrarPermissaoNegada()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = getSharedPreferences("cerebro", Context.MODE_PRIVATE)

        botao = findViewById(R.id.botao_gravar)
        icone = findViewById(R.id.icone_gravar)
        tempo = findViewById(R.id.tempo)
        filaTexto = findViewById(R.id.fila)
        aviso = findViewById(R.id.aviso_lista)
        lista = findViewById(R.id.lista)

        lista.layoutManager = LinearLayoutManager(this)
        lista.adapter = adapter

        botao.setOnClickListener { alternar() }
        findViewById<MaterialButton>(R.id.abrir_cerebro).setOnClickListener { abrirCerebro() }
        findViewById<MaterialButton>(R.id.como_gravar).setOnClickListener { mostrarComoGravar() }

        val check = findViewById<CheckBox>(R.id.auto_gravar)
        check.isChecked = autoGravar()
        check.setOnCheckedChangeListener { _, marcado ->
            prefs.edit().putBoolean(PREF_AUTO, marcado).apply()
        }

        tratarLink(intent)
        if (savedInstanceState == null && Chave.servidor().isEmpty()) pedirServidor()

        if (savedInstanceState == null) {
            if (!temMic()) {
                explicarPermissoes()
            } else {
                if (precisaNotificacao() && !prefs.getBoolean(PREF_PEDIU_NOTIF, false)) {
                    prefs.edit().putBoolean(PREF_PEDIU_NOTIF, true).apply()
                    pedirPermissoes.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                }
                if (autoGravar() && !RecorderService.gravando) iniciarGravacao()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        RecorderService.adicionarOuvinte(ouvinte)
        atualizarEstado()
        handler.removeCallbacks(refresco)
        handler.post(refresco)
        if (Fila.pendentes(this).isNotEmpty()) {
            try { Fila.agendarUpload(this) } catch (e: Exception) { }
        }
    }

    override fun onPause() {
        RecorderService.removerOuvinte(ouvinte)
        handler.removeCallbacks(refresco)
        handler.removeCallbacks(tique)
        super.onPause()
    }

    override fun onDestroy() {
        pararPulso()
        handler.removeCallbacksAndMessages(null)
        executor.shutdownNow()
        super.onDestroy()
    }

    // ---------- gravação ----------

    private fun alternar() {
        if (!temMic()) {
            explicarPermissoes()
            return
        }
        if (RecorderService.gravando) pararGravacao() else iniciarGravacao()
    }

    private fun iniciarGravacao() {
        if (!temMic()) return
        try {
            ContextCompat.startForegroundService(
                this, RecorderService.criarIntent(this, RecorderService.ACTION_START)
            )
        } catch (e: Exception) {
            Toast.makeText(this, R.string.mic_ocupado, Toast.LENGTH_LONG).show()
        }
    }

    private fun pararGravacao() {
        try {
            startService(RecorderService.criarIntent(this, RecorderService.ACTION_STOP))
        } catch (e: Exception) { }
    }

    private fun atualizarEstado() {
        handler.removeCallbacks(tique)
        if (RecorderService.gravando) {
            botao.setBackgroundResource(R.drawable.bg_botao_parar)
            icone.setImageResource(R.drawable.ic_stop)
            iniciarPulso()
            tempo.text = RecorderService.formatarTempo(RecorderService.tempoDecorrido())
            handler.postDelayed(tique, 500L)
        } else {
            botao.setBackgroundResource(R.drawable.bg_botao_gravar)
            icone.setImageResource(R.drawable.ic_mic)
            pararPulso()
            tempo.text = getString(R.string.toque_para_gravar)
        }
        montarLista()
    }

    private fun iniciarPulso() {
        if (pulso != null) return
        val anim = ObjectAnimator.ofPropertyValuesHolder(
            botao,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.07f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.07f)
        )
        anim.duration = 700L
        anim.repeatCount = ValueAnimator.INFINITE
        anim.repeatMode = ValueAnimator.REVERSE
        anim.start()
        pulso = anim
    }

    private fun pararPulso() {
        pulso?.cancel()
        pulso = null
        if (::botao.isInitialized) {
            botao.scaleX = 1f
            botao.scaleY = 1f
        }
    }

    // ---------- lista ----------

    private fun carregar() {
        if (carregando) return
        carregando = true
        try {
            executor.execute {
                val resultado: List<Ideia>? = try {
                    Chave.garantirPareado()
                    Api.listar(30)
                } catch (e: Exception) {
                    null
                }
                runOnUiThread {
                    carregando = false
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    if (resultado != null) {
                        servidor = resultado
                        erroServidor = false
                    } else {
                        erroServidor = true
                    }
                    jaCarregou = true
                    montarLista()
                }
            }
        } catch (e: Exception) {
            carregando = false
        }
    }

    private fun montarLista() {
        val pendentes = Fila.pendentes(this)
        filaTexto.text = getString(R.string.na_fila, pendentes.size)

        val idsLocais = HashSet<String>()
        val locais = ArrayList<Ideia>()
        for (wav in pendentes.reversed()) {
            val meta = Fila.metaRapida(wav)
            idsLocais.add(meta.id)
            locais.add(
                Ideia(
                    id = meta.id,
                    titulo = "",
                    resumo = "Gravada às " + Api.hora(meta.gravadaEm) + " · " +
                        RecorderService.formatarTempo(meta.duracaoMs),
                    status = "fila",
                    quando = meta.gravadaEm,
                    local = true
                )
            )
        }
        val todos = ArrayList<Ideia>(locais.size + servidor.size)
        todos.addAll(locais)
        for (i in servidor) if (i.id.isEmpty() || i.id !in idsLocais) todos.add(i)
        adapter.mostrar(todos)

        when {
            erroServidor -> {
                aviso.text = getString(R.string.sem_conexao)
                aviso.visibility = View.VISIBLE
            }
            jaCarregou && todos.isEmpty() -> {
                aviso.text = getString(R.string.lista_vazia)
                aviso.visibility = View.VISIBLE
            }
            else -> aviso.visibility = View.GONE
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        tratarLink(intent)
    }

    /** cerebro://config?url=https://seu-worker... (botão "Conectar o app" na página do servidor). */
    private fun tratarLink(intent: Intent?) {
        val dados = intent?.data ?: return
        if (dados.scheme != "cerebro") return
        val url = dados.getQueryParameter("url") ?: return
        if (Chave.definirServidor(url)) {
            Toast.makeText(this, R.string.servidor_ok, Toast.LENGTH_LONG).show()
            try { Fila.agendarUpload(this) } catch (e: Exception) { }
            carregar()
        } else {
            Toast.makeText(this, R.string.servidor_invalido, Toast.LENGTH_LONG).show()
        }
    }

    private fun pedirServidor() {
        val campo = EditText(this).apply {
            hint = "https://cerebro.seu-usuario.workers.dev"
            setText(Chave.servidor())
            setSingleLine()
        }
        val margem = (20 * resources.displayMetrics.density).toInt()
        val caixa = FrameLayout(this).apply { setPadding(margem, margem / 2, margem, 0); addView(campo) }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.servidor_titulo)
            .setMessage(R.string.servidor_texto)
            .setView(caixa)
            .setPositiveButton(R.string.salvar) { _, _ ->
                if (Chave.definirServidor(campo.text.toString())) {
                    Toast.makeText(this, R.string.servidor_ok, Toast.LENGTH_LONG).show()
                    try { Fila.agendarUpload(this) } catch (e: Exception) { }
                    carregar()
                } else {
                    Toast.makeText(this, R.string.servidor_invalido, Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton(R.string.depois, null)
            .show()
    }

    private fun abrirCerebro() {
        if (Chave.servidor().isEmpty()) { pedirServidor(); return }
        val endereco = Api.base() + "/#t=" + Uri.encode(Chave.token())
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(endereco)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.sem_navegador, Toast.LENGTH_LONG).show()
        }
    }

    // ---------- atalhos ----------

    private fun mostrarComoGravar() {
        val v = LayoutInflater.from(this).inflate(R.layout.dialog_como_gravar, null, false)
        val botaoWidget = v.findViewById<MaterialButton>(R.id.add_widget)
        val botaoBloco = v.findViewById<MaterialButton>(R.id.add_bloco)
        val manual = v.findViewById<TextView>(R.id.como_2_manual)

        botaoWidget.setOnClickListener { adicionarWidget() }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            botaoBloco.setOnClickListener { adicionarBloco() }
        } else {
            botaoBloco.visibility = View.GONE
            manual.visibility = View.VISIBLE
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.como_gravar)
            .setView(v)
            .setPositiveButton(R.string.entendi, null)
            .show()
    }

    private fun adicionarWidget() {
        val gerente = AppWidgetManager.getInstance(this)
        val ok = try {
            if (gerente != null && gerente.isRequestPinAppWidgetSupported) {
                gerente.requestPinAppWidget(ComponentName(this, GravarWidget::class.java), null, null)
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
        if (!ok) Toast.makeText(this, R.string.widget_sem_suporte, Toast.LENGTH_LONG).show()
    }

    private fun adicionarBloco() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        try {
            val sbm = getSystemService(StatusBarManager::class.java) ?: return
            sbm.requestAddTileService(
                ComponentName(this, GravarTileService::class.java),
                getString(R.string.gravar_ideia),
                Icon.createWithResource(this, R.drawable.ic_mic),
                ContextCompat.getMainExecutor(this)
            ) { resultado ->
                if (resultado == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                    resultado == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
                ) {
                    Toast.makeText(this, R.string.bloco_adicionado, Toast.LENGTH_SHORT).show()
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, R.string.como_2_manual, Toast.LENGTH_LONG).show()
        }
    }

    // ---------- permissões ----------

    private fun temMic(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun precisaNotificacao(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

    private fun autoGravar(): Boolean = prefs.getBoolean(PREF_AUTO, true)

    private fun explicarPermissoes() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.perm_titulo)
            .setMessage(R.string.perm_texto)
            .setPositiveButton(R.string.perm_permitir) { _, _ ->
                val pedidas = ArrayList<String>()
                pedidas.add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pedidas.add(Manifest.permission.POST_NOTIFICATIONS)
                }
                prefs.edit().putBoolean(PREF_PEDIU_NOTIF, true).apply()
                pedirPermissoes.launch(pedidas.toTypedArray())
            }
            .setNegativeButton(R.string.perm_agora_nao, null)
            .show()
    }

    private fun mostrarPermissaoNegada() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.perm_negada_titulo)
            .setMessage(R.string.perm_negada_texto)
            .setPositiveButton(R.string.abrir_config) { _, _ ->
                try {
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", packageName, null)
                        )
                    )
                } catch (e: Exception) { }
            }
            .setNegativeButton(R.string.perm_agora_nao, null)
            .show()
    }

    companion object {
        private const val PREF_AUTO = "auto_gravar"
        private const val PREF_PEDIU_NOTIF = "pediu_notificacao"
    }
}
