package app.cerebro

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Atividade invisível aberta pelo widget, pelo bloco e pelo atalho.
 * Como ela fica visível por um instante, o Android 14 deixa iniciar o
 * serviço de microfone em primeiro plano.
 */
class GravarActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val temMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!temMic) {
            startActivity(
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            finish()
            return
        }

        try {
            if (RecorderService.gravando) {
                startService(RecorderService.criarIntent(this, RecorderService.ACTION_STOP))
            } else {
                ContextCompat.startForegroundService(
                    this,
                    RecorderService.criarIntent(this, RecorderService.ACTION_START)
                )
            }
        } catch (e: Exception) {
            Log.e("CerebroGravar", "não consegui alternar a gravação", e)
        }
        finish()
    }
}
