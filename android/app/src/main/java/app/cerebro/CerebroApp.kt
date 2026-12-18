package app.cerebro

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.appcompat.app.AppCompatDelegate

class CerebroApp : Application() {

    override fun onCreate() {
        super.onCreate()
        Chave.iniciar(this)
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        criarCanal()
        try {
            Fila.agendarPeriodico(this)
            if (Fila.pendentes(this).isNotEmpty()) Fila.agendarUpload(this)
        } catch (e: Exception) {
            // WorkManager indisponível: tenta de novo na próxima abertura.
        }
    }

    private fun criarCanal() {
        val canal = NotificationChannel(
            RecorderService.CANAL,
            getString(R.string.canal_nome),
            NotificationManager.IMPORTANCE_LOW
        )
        canal.description = getString(R.string.canal_desc)
        canal.setShowBadge(false)
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(canal)
    }
}
