package com.dragonball.scouter.camera.core

import android.content.Context
import org.json.JSONObject
import java.io.File

/** Local-only persistence: one JSON save file in app storage, written atomically. Nothing leaves the phone. */
class Store(context: Context) {
    private val file = File(context.filesDir, "save.json")
    private val tmp = File(context.filesDir, "save.json.tmp")

    fun load(): GameState {
        if (!file.exists()) return GameState()
        return runCatching { GameState.fromJson(JSONObject(file.readText())) }.getOrElse { GameState() }
    }

    @Synchronized
    fun save(state: GameState) {
        tmp.writeText(state.toJson().toString())
        if (file.exists()) file.delete()
        tmp.renameTo(file)
    }

    fun export(): String = if (file.exists()) file.readText() else GameState().toJson().toString()

    fun import(text: String): GameState? = runCatching { GameState.fromJson(JSONObject(text)) }.getOrNull()

    fun wipe() {
        file.delete(); tmp.delete()
    }
}
