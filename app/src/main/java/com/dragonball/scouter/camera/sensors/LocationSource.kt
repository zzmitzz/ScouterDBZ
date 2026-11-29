package com.dragonball.scouter.camera.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat

data class Fix(
    val lat: Double, val lon: Double, val accuracy: Float, val speed: Float,
    val time: Long, val elapsedNanos: Long, val mock: Boolean, val provider: String
)

fun Location.toFix(): Fix = Fix(
    latitude, longitude, if (hasAccuracy()) accuracy else 999f, if (hasSpeed()) speed else 0f,
    time, elapsedRealtimeNanos,
    if (Build.VERSION.SDK_INT >= 31) isMock else @Suppress("DEPRECATION") isFromMockProvider,
    provider ?: "?"
)

fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** GPS at 1 Hz, only while the radar screen is open. Uses the platform LocationManager, no Play Services. */
class LocationSource(private val context: Context, private val onFix: (Fix) -> Unit) {
    private val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val listener = LocationListener { loc -> onFix(loc.toFix()) }
    private var running = false

    @SuppressLint("MissingPermission")
    fun start() {
        if (running || !hasLocationPermission(context)) return
        running = true
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= 31 && lm.allProviders.contains(LocationManager.FUSED_PROVIDER)) add(LocationManager.FUSED_PROVIDER)
            if (lm.allProviders.contains(LocationManager.GPS_PROVIDER)) add(LocationManager.GPS_PROVIDER)
            if (lm.allProviders.contains(LocationManager.NETWORK_PROVIDER)) add(LocationManager.NETWORK_PROVIDER)
        }
        for (p in providers) {
            runCatching { lm.requestLocationUpdates(p, 1000L, 0f, listener, Looper.getMainLooper()) }
            runCatching { lm.getLastKnownLocation(p)?.let { onFix(it.toFix()) } }
        }
    }

    fun stop() {
        if (!running) return
        running = false
        runCatching { lm.removeUpdates(listener) }
    }
}
