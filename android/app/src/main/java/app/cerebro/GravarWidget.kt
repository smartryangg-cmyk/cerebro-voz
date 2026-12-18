package app.cerebro

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class GravarWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        atualizar(context, appWidgetManager, appWidgetIds)
    }

    companion object {
        fun atualizarTodos(ctx: Context) {
            val gerente = AppWidgetManager.getInstance(ctx) ?: return
            val ids = gerente.getAppWidgetIds(ComponentName(ctx, GravarWidget::class.java))
            if (ids != null && ids.isNotEmpty()) atualizar(ctx, gerente, ids)
        }

        fun atualizar(ctx: Context, gerente: AppWidgetManager, ids: IntArray) {
            val gravando = RecorderService.gravando
            val views = RemoteViews(ctx.packageName, R.layout.widget_gravar)
            views.setImageViewResource(
                R.id.widget_icone,
                if (gravando) R.drawable.ic_stop else R.drawable.ic_mic
            )
            views.setInt(
                R.id.widget_botao,
                "setBackgroundResource",
                if (gravando) R.drawable.bg_widget_parar else R.drawable.bg_widget_gravar
            )
            views.setTextViewText(
                R.id.widget_texto,
                ctx.getString(if (gravando) R.string.widget_rotulo_parar else R.string.widget_rotulo)
            )
            val intent = Intent(ctx, GravarActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val pi = PendingIntent.getActivity(
                ctx,
                3,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_raiz, pi)
            views.setOnClickPendingIntent(R.id.widget_botao, pi)
            gerente.updateAppWidget(ids, views)
        }
    }
}
