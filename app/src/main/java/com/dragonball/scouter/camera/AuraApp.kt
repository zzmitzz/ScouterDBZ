package com.dragonball.scouter.camera

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.dragonball.scouter.camera.audio.Haptics
import com.dragonball.scouter.camera.audio.Synth
import com.dragonball.scouter.camera.core.Game
import com.dragonball.scouter.camera.notify.Reminders
import com.dragonball.scouter.camera.radar.OrbEngine

class AuraApp : Application() {
    lateinit var haptics: Haptics
    lateinit var orbs: OrbEngine

    override fun onCreate() {
        super.onCreate()
        Game.init(this)
        haptics = Haptics(this).also { it.enabled = Game.current.settings.hapticsOn }
        Synth.enabled = Game.current.settings.soundOn
        orbs = OrbEngine(this, Game.config)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(Reminders.CHANNEL, "Training reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Stamina full, streak at risk, orb nearby. At most one a day."
            }
        )
        Reminders.schedule(this)
    }
}
