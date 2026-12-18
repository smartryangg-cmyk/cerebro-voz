package app.cerebro

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.service.quicksettings.TileService
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

class RecorderService : Service() {

    companion object {
        const val ACTION_START = "app.cerebro.action.START"
        const val ACTION_STOP = "app.cerebro.action.STOP"
        const val ACTION_TOGGLE = "app.cerebro.action.TOGGLE"

        const val CANAL = "gravando"
        const val NOTIF_ID = 1001
        const val MAX_MS = 15L * 60L * 1000L
        const val MIN_MS = 700L
        private const val TAG = "CerebroRecorder"

        /** true enquanto uma ideia está sendo gravada. */
        @Volatile
        var gravando: Boolean = false
            private set

        /** SystemClock.elapsedRealtime() do início da gravação atual. */
        @Volatile
        var inicioMs: Long = 0L
            private set

        /** id (uuid) da gravação em andamento, ou null. */
        @Volatile
        var idAtual: String? = null
            private set

        private val ouvintes = CopyOnWriteArrayList<() -> Unit>()
        private val principal = Handler(Looper.getMainLooper())

        fun adicionarOuvinte(ouvinte: () -> Unit) {
            if (!ouvintes.contains(ouvinte)) ouvintes.add(ouvinte)
        }

        fun removerOuvinte(ouvinte: () -> Unit) {
            ouvintes.remove(ouvinte)
        }

        private fun avisarOuvintes() {
            principal.post {
                for (o in ouvintes) {
                    try { o() } catch (e: Exception) { Log.w(TAG, "ouvinte falhou", e) }
                }
            }
        }

        fun tempoDecorrido(): Long =
            if (gravando) SystemClock.elapsedRealtime() - inicioMs else 0L

        fun criarIntent(ctx: Context, acao: String): Intent =
            Intent(ctx, RecorderService::class.java).setAction(acao)

        fun formatarTempo(ms: Long): String {
            val s = (ms / 1000L).coerceAtLeast(0L)
            return String.format(Locale.US, "%d:%02d", s / 60L, s % 60L)
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var gravador: Gravador? = null
    private var gravadaEm: Long = 0L
    private var wakeLock: PowerManager.WakeLock? = null
    private var emForeground = false

    private val tique = object : Runnable {
        override fun run() {
            val g = gravador ?: return
            if (!g.rodando) {
                parar()
                return
            }
            val decorrido = tempoDecorrido()
            if (decorrido >= MAX_MS) {
                parar()
                return
            }
            atualizarNotificacao(decorrido)
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> if (gravando) entrarEmForeground() else iniciar()
            ACTION_STOP -> if (gravando) parar() else encerrar()
            ACTION_TOGGLE -> if (gravando) parar() else iniciar()
            else -> if (!gravando) encerrar()
        }
        return START_NOT_STICKY
    }

    private fun entrarEmForeground(): Boolean {
        return try {
            ServiceCompat.startForeground(
                this,
                NOTIF_ID,
                notificacao(tempoDecorrido()),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
            emForeground = true
            true
        } catch (e: Exception) {
            Log.e(TAG, "não entrou em foreground", e)
            false
        }
    }

    private fun iniciar() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            encerrar()
            return
        }

        inicioMs = SystemClock.elapsedRealtime()
        if (!entrarEmForeground()) {
            encerrar()
            return
        }

        val id = UUID.randomUUID().toString()
        val arquivo = File(Fila.dir(this), "$id.wav")
        idAtual = id
        val g = Gravador(arquivo)
        if (!g.iniciar()) {
            idAtual = null
            arquivo.delete()
            Toast.makeText(this, R.string.mic_ocupado, Toast.LENGTH_LONG).show()
            encerrar()
            return
        }

        gravador = g
        gravadaEm = System.currentTimeMillis()
        inicioMs = SystemClock.elapsedRealtime()
        gravando = true
        segurarWakeLock()
        vibrar(VibrationEffect.createOneShot(40L, VibrationEffect.DEFAULT_AMPLITUDE))
        avisarMudanca()
        handler.removeCallbacks(tique)
        handler.postDelayed(tique, 1000L)
    }

    private fun parar() {
        handler.removeCallbacks(tique)
        val g = gravador
        val id = idAtual
        gravador = null
        if (g == null || id == null) {
            gravando = false
            idAtual = null
            soltarWakeLock()
            avisarMudanca()
            encerrar()
            return
        }

        val bytes = g.parar()
        gravando = false
        idAtual = null
        soltarWakeLock()

        val pasta = Fila.dir(this)
        val wav = File(pasta, "$id.wav")
        val duracao = Wav.duracaoMs(bytes)
        if (bytes <= 0L || duracao < MIN_MS) {
            wav.delete()
            File(pasta, "$id.json").delete()
        } else {
            try {
                Fila.escreverMeta(pasta, Fila.Meta(id, gravadaEm, duracao))
            } catch (e: Exception) {
                Log.e(TAG, "falha ao salvar json", e)
            }
            try {
                Fila.agendarUpload(this)
            } catch (e: Exception) {
                Log.e(TAG, "falha ao agendar envio", e)
            }
        }

        vibrar(VibrationEffect.createWaveform(longArrayOf(0L, 40L, 90L, 40L), -1))
        avisarMudanca()
        encerrar()
    }

    private fun encerrar() {
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (e: Exception) { }
        emForeground = false
        stopSelf()
    }

    override fun onDestroy() {
        if (gravando) {
            handler.removeCallbacks(tique)
            val g = gravador
            val id = idAtual
            gravador = null
            if (g != null && id != null) {
                val bytes = g.parar()
                val pasta = Fila.dir(this)
                val duracao = Wav.duracaoMs(bytes)
                if (duracao >= MIN_MS) {
                    try {
                        Fila.escreverMeta(pasta, Fila.Meta(id, gravadaEm, duracao))
                        Fila.agendarUpload(this)
                    } catch (e: Exception) { }
                } else {
                    File(pasta, "$id.wav").delete()
                }
            }
            gravando = false
            idAtual = null
            soltarWakeLock()
            avisarMudanca()
        }
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun avisarMudanca() {
        avisarOuvintes()
        try {
            GravarWidget.atualizarTodos(this)
        } catch (e: Exception) {
            Log.w(TAG, "widget", e)
        }
        try {
            TileService.requestListeningState(this, ComponentName(this, GravarTileService::class.java))
        } catch (e: Exception) {
            Log.w(TAG, "bloco", e)
        }
    }

    private fun notificacao(decorrido: Long): Notification {
        val abrir = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pararPi = PendingIntent.getService(
            this,
            1,
            criarIntent(this, ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(getString(R.string.notif_gravando, formatarTempo(decorrido)))
            .setContentText(getString(R.string.notif_texto))
            .setColor(ContextCompat.getColor(this, R.color.roxo))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(abrir)
            .addAction(R.drawable.ic_stop, getString(R.string.parar), pararPi)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun atualizarNotificacao(decorrido: Long) {
        if (!emForeground) return
        try {
            getSystemService(NotificationManager::class.java)?.notify(NOTIF_ID, notificacao(decorrido))
        } catch (e: Exception) { }
    }

    private fun segurarWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cerebro:gravacao")
            wl.setReferenceCounted(false)
            wl.acquire(MAX_MS + 60_000L)
            wakeLock = wl
        } catch (e: Exception) {
            Log.w(TAG, "wakelock", e)
        }
    }

    private fun soltarWakeLock() {
        try {
            val wl = wakeLock
            if (wl != null && wl.isHeld) wl.release()
        } catch (e: Exception) { }
        wakeLock = null
    }

    private fun vibrar(efeito: VibrationEffect) {
        try {
            vibrador()?.vibrate(efeito)
        } catch (e: Exception) { }
    }

    private fun vibrador(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            vibradorAntigo()
        }
    }

    @Suppress("DEPRECATION")
    private fun vibradorAntigo(): Vibrator? =
        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
}
