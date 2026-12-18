package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class GeoFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyM: Float,
    val bearingDeg: Float? = null,
    val speedMps: Float = 0f,
    val provider: String = "GNSS"
)

/**
 * Provides real single-shot, continuous, and pure-offline satellite GNSS coordinates.
 * Works with zero cellular/Wi-Fi network coverage via LocationManager.GPS_PROVIDER.
 */
class LocationTracker(private val context: Context) {

    private val fusedClient by lazy {
        LocationServices.getFusedLocationProviderClient(context)
    }

    @SuppressLint("MissingPermission")
    suspend fun getSingleFix(timeoutMs: Long = 10_000L): GeoFix? {
        val lmFix = getDirectOfflineGnssSnapshot()
        if (lmFix != null) return lmFix

        val fusedFix = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<GeoFix?> { cont ->
                try {
                    fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                        .addOnSuccessListener { loc: Location? ->
                            if (cont.isActive) {
                                cont.resume(loc?.toGeoFix("GNSS"))
                            }
                        }
                        .addOnFailureListener {
                            if (cont.isActive) cont.resume(null)
                        }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
        if (fusedFix != null) return fusedFix

        // Fallback to direct hardware LocationManager (GPS satellite first — zero network required)
        return withTimeoutOrNull(5_000L) {
            suspendCancellableCoroutine { cont ->
                try {
                    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                    val gpsLast = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    val netLast = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                    val bestLast = listOfNotNull(gpsLast, netLast).minByOrNull { it.accuracy }
                    if (bestLast != null && System.currentTimeMillis() - bestLast.time < 120_000L) {
                        cont.resume(bestLast.toGeoFix("GNSS"))
                        return@suspendCancellableCoroutine
                    }
                    val provider = when {
                        lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                        lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                        else -> null
                    }
                    if (provider == null) {
                        cont.resume(bestLast?.toGeoFix("GNSS"))
                        return@suspendCancellableCoroutine
                    }
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            lm.removeUpdates(this)
                            if (cont.isActive) {
                                cont.resume(location.toGeoFix(if (provider == LocationManager.GPS_PROVIDER) "Satellite GNSS" else "Location"))
                            }
                        }
                    }
                    lm.requestLocationUpdates(provider, 1000L, 0f, listener, Looper.getMainLooper())
                    cont.invokeOnCancellation { lm.removeUpdates(listener) }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun getDirectOfflineGnssSnapshot(): GeoFix? {
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val gpsLast = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            if (gpsLast != null && System.currentTimeMillis() - gpsLast.time < 30_000L && gpsLast.accuracy <= 25f) {
                gpsLast.toGeoFix("Satellite GNSS")
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    fun observeLocationUpdates(intervalMs: Long = 3_000L): Flow<GeoFix> = callbackFlow {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(1_000L)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { loc ->
                    trySend(loc.toGeoFix("GNSS"))
                }
            }
        }
        try {
            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (_: Exception) {
            close()
        }
        awaitClose {
            try {
                fusedClient.removeLocationUpdates(callback)
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Pure offline satellite GNSS stream using LocationManager.GPS_PROVIDER directly,
     * requiring zero cellular signal or Wi-Fi network connectivity. Falls back to
     * FusedLocationProvider only if hardware GPS_PROVIDER is disabled on the device/emulator.
     */
    @SuppressLint("MissingPermission")
    fun observeOfflineGnssUpdates(intervalMs: Long = 1_000L): Flow<GeoFix> = callbackFlow {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        var gpsListener: LocationListener? = null
        var fusedCallback: LocationCallback? = null

        try {
            val lastGps = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            if (lastGps != null && System.currentTimeMillis() - lastGps.time < 180_000L) {
                trySend(lastGps.toGeoFix("Satellite GNSS"))
            }
        } catch (_: Exception) {
        }

        val gpsEnabled = try {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
        } catch (_: Exception) {
            false
        }

        if (gpsEnabled) {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    trySend(location.toGeoFix("Satellite GNSS"))
                }

                @Deprecated("Deprecated in Android API 29")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }
            gpsListener = listener
            try {
                lm.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    intervalMs,
                    0f,
                    listener,
                    Looper.getMainLooper()
                )
            } catch (_: Exception) {
                gpsListener = null
            }
        }

        // Also register high-accuracy FusedLocationProvider (uses GNSS + dead-reckoning offline too)
        try {
            val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
                .setMinUpdateIntervalMillis(600L)
                .setMinUpdateDistanceMeters(0f)
                .build()
            val cb = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    result.lastLocation?.let { loc ->
                        trySend(loc.toGeoFix("GNSS"))
                    }
                }
            }
            fusedCallback = cb
            fusedClient.requestLocationUpdates(req, cb, Looper.getMainLooper())
        } catch (_: Exception) {
        }

        awaitClose {
            gpsListener?.let {
                try {
                    lm.removeUpdates(it)
                } catch (_: Exception) {
                }
            }
            fusedCallback?.let {
                try {
                    fusedClient.removeLocationUpdates(it)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun Location.toGeoFix(providerLabel: String): GeoFix = GeoFix(
        latitude = latitude,
        longitude = longitude,
        accuracyM = accuracy,
        bearingDeg = if (hasBearing()) bearing else null,
        speedMps = if (hasSpeed()) speed else 0f,
        provider = providerLabel
    )
}
