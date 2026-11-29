package com.dragonball.scouter.camera.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.dragonball.scouter.camera.MainActivity
import com.dragonball.scouter.camera.R
import com.dragonball.scouter.camera.core.Game

/** Home-screen widget: BP, streak and stamina. Updated whenever the app saves progress. */
class BpWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        Game.init(context)
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, build(context))
    }

    companion object {
        fun build(context: Context): RemoteViews {
            val s = Game.current
            val views = RemoteViews(context.packageName, R.layout.widget_bp)
            views.setTextViewText(R.id.widget_bp, "%,d BP".format(s.warrior.bp.toLong()))
            views.setTextViewText(R.id.widget_rank, Game.config.rankFor(s.warrior.bp).name)
            views.setTextViewText(R.id.widget_streak, "Streak ${s.records.streakDays}d")
            views.setTextViewText(R.id.widget_stamina, "Stamina ${s.warrior.stamina}/${Game.config.fight.staminaMax}")
            val pi = PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            return views
        }

        fun updateAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, BpWidget::class.java))
            if (ids.isNotEmpty()) mgr.updateAppWidget(ids, build(context))
        }
    }
}
