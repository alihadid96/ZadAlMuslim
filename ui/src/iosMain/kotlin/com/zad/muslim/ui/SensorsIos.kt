@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.zad.muslim.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import kotlinx.cinterop.useContents
import platform.CoreLocation.CLHeading
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusDenied
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLAuthorizationStatusRestricted
import platform.CoreLocation.kCLLocationAccuracyKilometer
import platform.Foundation.NSError
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterDecimalStyle
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

@Composable
actual fun rememberNotificationPermission(onDone: () -> Unit): () -> Unit = {
    UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { _, _ ->
        dispatch_async(dispatch_get_main_queue()) { onDone() }
    }
}

/** طلب موقع واحد: يطلب الإذن إن لم يُحدَّد، ثم موقعاً تقريبياً (دقة كيلومتر تكفي للمواقيت والقبلة). */
private class OneShotLocation(
    val onSearching: () -> Unit,
    val onDenied: () -> Unit,
    val onResult: (Pair<Double, Double>?) -> Unit,
) : NSObject(), CLLocationManagerDelegateProtocol {
    val manager = CLLocationManager().also { it.desiredAccuracy = kCLLocationAccuracyKilometer }
    private var active = false

    fun start() {
        manager.delegate = this
        active = true
        when (manager.authorizationStatus) {
            kCLAuthorizationStatusNotDetermined -> manager.requestWhenInUseAuthorization()
            kCLAuthorizationStatusDenied, kCLAuthorizationStatusRestricted -> { active = false; onDenied() }
            else -> { onSearching(); manager.requestLocation() }
        }
    }

    override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
        if (!active) return
        when (manager.authorizationStatus) {
            kCLAuthorizationStatusAuthorizedWhenInUse, kCLAuthorizationStatusAuthorizedAlways -> { onSearching(); manager.requestLocation() }
            kCLAuthorizationStatusDenied, kCLAuthorizationStatusRestricted -> { active = false; onDenied() }
            else -> {}
        }
    }

    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
        if (!active) return
        active = false
        val loc = didUpdateLocations.lastOrNull() as? CLLocation
        onResult(loc?.coordinate?.useContents { latitude to longitude })
    }

    override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
        if (!active) return
        active = false
        onResult(null)
    }
}

@Composable
actual fun rememberLocationRequester(onSearching: () -> Unit, onDenied: () -> Unit, onResult: (Pair<Double, Double>?) -> Unit): () -> Unit {
    val req = remember { OneShotLocation(onSearching, onDenied, onResult) }
    return { req.start() }
}

/** البوصلة عبر CoreLocation: trueHeading محسوب من الشمال الجغرافي (يحتاج إذن الموقع؛ لا يتوفر في المحاكي). */
private class HeadingListener(val state: CompassState) : NSObject(), CLLocationManagerDelegateProtocol {
    val manager = CLLocationManager()

    override fun locationManager(manager: CLLocationManager, didUpdateHeading: CLHeading) {
        val deg = (if (didUpdateHeading.trueHeading >= 0) didUpdateHeading.trueHeading else didUpdateHeading.magneticHeading).toFloat()
        state.azimuth = state.azimuth + (((deg - state.azimuth + 540) % 360) - 180) * 0.25f
        state.lowAccuracy = didUpdateHeading.headingAccuracy < 0 || didUpdateHeading.headingAccuracy > 25
    }

    override fun locationManagerShouldDisplayHeadingCalibration(manager: CLLocationManager): Boolean = true
}

@Composable
actual fun rememberCompass(lat: Double, lng: Double): CompassState {
    val state = remember { CompassState(CLLocationManager.headingAvailable()) }
    val listener = remember { HeadingListener(state) }
    DisposableEffect(listener) {
        if (state.available) {
            listener.manager.delegate = listener
            if (listener.manager.authorizationStatus == kCLAuthorizationStatusNotDetermined) listener.manager.requestWhenInUseAuthorization()
            listener.manager.startUpdatingHeading()
        }
        onDispose { listener.manager.stopUpdatingHeading(); listener.manager.delegate = null }
    }
    return state
}

actual fun formatFixed(x: Double, decimals: Int): String {
    var f = 1.0
    repeat(decimals) { f *= 10 }
    val r = kotlin.math.round(kotlin.math.abs(x) * f).toLong()
    val sign = if (x < 0 && r != 0L) "-" else ""
    if (decimals == 0) return "$sign$r"
    val ip = r / f.toLong(); val fp = (r % f.toLong()).toString().padStart(decimals, '0')
    return "$sign$ip.$fp"
}

actual fun formatGrouped(n: Int): String {
    val f = NSNumberFormatter().also { it.numberStyle = NSNumberFormatterDecimalStyle; it.usesGroupingSeparator = true }
    return f.stringFromNumber(NSNumber(int = n)) ?: n.toString()
}
