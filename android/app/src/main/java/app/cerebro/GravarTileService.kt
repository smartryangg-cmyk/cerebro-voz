package app.cerebro

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log

class GravarTileService : TileService() {

    private val ouvinte: () -> Unit = { atualizar() }

    override fun onStartListening() {
        super.onStartListening()
        RecorderService.adicionarOuvinte(ouvinte)
        atualizar()
    }

    override fun onStopListening() {
        RecorderService.removerOuvinte(ouvinte)
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, GravarActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pi = PendingIntent.getActivity(
                    this,
                    7,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                startActivityAndCollapse(pi)
            } else {
                abrirAntigo(intent)
            }
        } catch (e: Exception) {
            Log.e("CerebroTile", "não abriu a gravação", e)
        }
    }

    @Suppress("DEPRECATION")
    private fun abrirAntigo(intent: Intent) {
        startActivityAndCollapse(intent)
    }

    private fun atualizar() {
        val tile = qsTile ?: return
        val gravando = RecorderService.gravando
        tile.state = if (gravando) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.gravar_ideia)
        tile.icon = Icon.createWithResource(this, if (gravando) R.drawable.ic_stop else R.drawable.ic_mic)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (gravando) {
                RecorderService.formatarTempo(RecorderService.tempoDecorrido())
            } else {
                null
            }
        }
        tile.updateTile()
    }
}
