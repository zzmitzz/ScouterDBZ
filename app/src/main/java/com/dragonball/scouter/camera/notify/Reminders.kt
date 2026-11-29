package com.dragonball.scouter.camera.notify

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.dragonball.scouter.camera.MainActivity
import com.dragonball.scouter.camera.R
import com.dragonball.scouter.camera.core.Game
import com.dragonball.scouter.camera.widget.BpWidget

/**
 * Local notifications only, no server pushes. One inexact alarm a day decides whether there is something worth saying:
 * stamina full, streak at risk, or a daily challenge not done. Maximum one notification per day.
 */
object Reminders {
    const val CHANNEL = "training"
    private const val REQUEST = 4201

    fun schedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val intent = Intent(context, ReminderReceiver::class.java)
        val pi = PendingIntent.getBroadcast(context, REQUEST, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // Next check in ~6 hours, repeating inexactly. The receiver reschedules itself.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 6 * 3_600_000L, pi)
    }

    fun maybeNotify(context: Context) {
        Game.init(context)
        Game.refreshStamina()
        BpWidget.updateAll(context)
        if (!Game.canNotifyToday()) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val s = Game.current
        val hour = java.time.LocalTime.now().hour
        val message = when {
            s.warrior.stamina >= Game.config.fight.staminaMax && s.records.lastFightDay != Game.todayKey() -> "Stamina is full. Your warrior is ready to fight."
            hour >= 18 && s.records.lastActiveDay != Game.todayKey() && s.records.streakDays >= 2 -> "Your ${s.records.streakDays}-day streak is at risk. One scan keeps it alive."
            hour >= 12 && !Game.dailyChallengeDone() && s.records.lastActiveDay != Game.todayKey() -> "Daily training: hold a scream for ${Game.config.hooks.dailyChallengeSeconds} seconds."
            else -> null
        } ?: return
        val open = PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_aura)
            .setContentTitle("Aura Scanner")
            .setContentText(message)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(1, n)
        Game.markNotified()
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runCatching { Reminders.maybeNotify(context) }
        Reminders.schedule(context)
    }
}
