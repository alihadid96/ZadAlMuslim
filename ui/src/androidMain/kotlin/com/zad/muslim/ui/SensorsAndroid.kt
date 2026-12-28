package com.zad.muslim.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

@Composable
actual fun rememberNotificationPermission(onDone: () -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onDone() }
    return {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else onDone()
    }
}

@SuppressLint("MissingPermission")
private fun requestLocation(ctx: Context, onResult: (Location?) -> Unit) {
    val lm = ctx.getSystemService(LocationManager::class.java)
    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
    val last = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    if (last != null && System.currentTimeMillis() - last.time < 6 * 3600_000L) { onResult(last); return }
    val provider = providers.firstOrNull() ?: run { onResult(last); return }
    if (Build.VERSION.SDK_INT >= 30) {
        lm.getCurrentLocation(provider, null, ContextCompat.getMainExecutor(ctx)) { onResult(it ?: last) }
    } else {
        @Suppress("DEPRECATION")
        lm.requestSingleUpdate(provider, { onResult(it) }, android.os.Looper.getMainLooper())
    }
}

@Composable
actual fun rememberLocationRequester(onSearching: () -> Unit, onDenied: () -> Unit, onResult: (Pair<Double, Double>?) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.any { it }) {
            onSearching()
            requestLocation(ctx) { loc -> onResult(loc?.let { it.latitude to it.longitude }) }
        } else onDenied()
    }
    return { perm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
}

@Composable
actual fun rememberCompass(lat: Double, lng: Double): CompassState {
    val ctx = LocalContext.current
    val sm = remember { ctx.getSystemService(SensorManager::class.java) }
    val sensor = remember { sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: sm.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR) }
    val decl = remember { GeomagneticField(lat.toFloat(), lng.toFloat(), 0f, System.currentTimeMillis()).declination }
    val state = remember { CompassState(sensor != null) }
    DisposableEffect(sensor) {
        val rot = FloatArray(9); val orient = FloatArray(3)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rot, e.values)
                SensorManager.getOrientation(rot, orient)
                val deg = ((Math.toDegrees(orient[0].toDouble()) + decl + 360) % 360).toFloat()
                state.azimuth = state.azimuth + (((deg - state.azimuth + 540) % 360) - 180) * 0.25f
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) { state.lowAccuracy = a < SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM }
        }
        sensor?.let { sm.registerListener(l, it, SensorManager.SENSOR_DELAY_UI) }
        onDispose { sm.unregisterListener(l) }
    }
    return state
}

actual fun formatFixed(x: Double, decimals: Int): String = "%.${decimals}f".format(x)
actual fun formatGrouped(n: Int): String = "%,d".format(n)
