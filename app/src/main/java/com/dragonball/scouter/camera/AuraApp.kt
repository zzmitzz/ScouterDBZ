package com.dragonball.scouter.camera

import android.app.Application
import com.dragonball.scouter.camera.audio.Haptics
import com.dragonball.scouter.camera.audio.Synth
import com.dragonball.scouter.camera.core.Game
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
    }
}
