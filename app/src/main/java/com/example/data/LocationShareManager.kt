package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LiveCoords(
    val lat: Double,
    val lng: Double,
    val accuracyM: Double = 0.0,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ActiveLocationShare(
    val chatId: String = "",
    val messageId: String = "",
    val expiresAtMs: Long = 0L,
    val lastCoords: LiveCoords? = null
) {
    val isActive: Boolean
        get() = chatId.isNotBlank() && messageId.isNotBlank() && expiresAtMs > System.currentTimeMillis()
}

class LocationShareManager(
    context: Context,
    private val scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)

    private val _activeShare = MutableStateFlow<ActiveLocationShare?>(null)
    val activeShare: StateFlow<ActiveLocationShare?> = _activeShare.asStateFlow()

    private var activeCallback: LocationCallback? = null
    private var expiryJob: Job? = null
    private var lastUploadMs: Long = 0L

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun hasFinePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun fetchCurrentLocation(onResult: (LiveCoords?) -> Unit) {
        if (!hasLocationPermission()) {
            onResult(null)
            return
        }
        val priority = if (hasFinePermission()) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }
        val tokenSource = CancellationTokenSource()
        try {
            fusedClient.getCurrentLocation(priority, tokenSource.token)
                .addOnSuccessListener { loc ->
                    if (loc != null) {
                        onResult(
                            LiveCoords(
                                lat = loc.latitude,
                                lng = loc.longitude,
                                accuracyM = loc.accuracy.toDouble().coerceAtLeast(0.0),
                                timestampMs = System.currentTimeMillis()
                            )
                        )
                    } else {
                        fetchLastLocationFallback(onResult)
                    }
                }
                .addOnFailureListener {
                    fetchLastLocationFallback(onResult)
                }
        } catch (_: SecurityException) {
            onResult(null)
        } catch (_: Exception) {
            fetchLastLocationFallback(onResult)
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchLastLocationFallback(onResult: (LiveCoords?) -> Unit) {
        if (!hasLocationPermission()) {
            onResult(null)
            return
        }
        try {
            fusedClient.lastLocation
                .addOnSuccessListener { loc ->
                    onResult(
                        loc?.let {
                            LiveCoords(
                                lat = it.latitude,
                                lng = it.longitude,
                                accuracyM = it.accuracy.toDouble().coerceAtLeast(0.0),
                                timestampMs = System.currentTimeMillis()
                            )
                        }
                    )
                }
                .addOnFailureListener { onResult(null) }
        } catch (_: Exception) {
            onResult(null)
        }
    }

    @SuppressLint("MissingPermission")
    fun startLiveUpdates(
        chatId: String,
        messageId: String,
        expiresAtMs: Long,
        initialCoords: LiveCoords,
        onLocationUpdate: (LiveCoords) -> Unit,
        onExpired: (String, String) -> Unit
    ) {
        stopLiveUpdates(notifyCallback = false)
        if (!hasLocationPermission()) return

        lastUploadMs = System.currentTimeMillis()
        _activeShare.value = ActiveLocationShare(
            chatId = chatId,
            messageId = messageId,
            expiresAtMs = expiresAtMs,
            lastCoords = initialCoords
        )

        val priority = if (hasFinePermission()) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }
        val request = LocationRequest.Builder(priority, LIVE_UPDATE_INTERVAL_MS)
            .setMinUpdateIntervalMillis(LIVE_MIN_INTERVAL_MS)
            .setMinUpdateDistanceMeters(LIVE_MIN_DISTANCE_METERS)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val share = _activeShare.value ?: return
                if (System.currentTimeMillis() >= share.expiresAtMs) {
                    val cId = share.chatId
                    val mId = share.messageId
                    stopLiveUpdates(notifyCallback = false)
                    onExpired(cId, mId)
                    return
                }
                val loc = result.lastLocation ?: return
                val now = System.currentTimeMillis()
                val coords = LiveCoords(
                    lat = loc.latitude,
                    lng = loc.longitude,
                    accuracyM = loc.accuracy.toDouble().coerceAtLeast(0.0),
                    timestampMs = now
                )
                _activeShare.value = share.copy(lastCoords = coords)
                if (now - lastUploadMs >= LIVE_MIN_UPLOAD_THROTTLE_MS) {
                    lastUploadMs = now
                    onLocationUpdate(coords)
                }
            }
        }

        activeCallback = callback
        try {
            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            stopLiveUpdates(notifyCallback = false)
            return
        } catch (_: Exception) {
            stopLiveUpdates(notifyCallback = false)
            return
        }

        val remainingMs = (expiresAtMs - System.currentTimeMillis()).coerceAtLeast(1000L)
        expiryJob = scope.launch(Dispatchers.Main) {
            delay(remainingMs)
            val share = _activeShare.value
            if (share != null && share.messageId == messageId) {
                stopLiveUpdates(notifyCallback = false)
                onExpired(chatId, messageId)
            }
        }
    }

    fun stopLiveUpdates(notifyCallback: Boolean = false, onStopped: ((String, String) -> Unit)? = null) {
        val prev = _activeShare.value
        expiryJob?.cancel()
        expiryJob = null
        activeCallback?.let { cb ->
            try {
                fusedClient.removeLocationUpdates(cb)
            } catch (_: Exception) {
            }
        }
        activeCallback = null
        _activeShare.value = null
        if (notifyCallback && prev != null && onStopped != null) {
            onStopped(prev.chatId, prev.messageId)
        }
    }

    fun release() {
        stopLiveUpdates(notifyCallback = false)
    }

    companion object {
        private const val LIVE_UPDATE_INTERVAL_MS = 6000L
        private const val LIVE_MIN_INTERVAL_MS = 3500L
        private const val LIVE_MIN_DISTANCE_METERS = 5f
        private const val LIVE_MIN_UPLOAD_THROTTLE_MS = 4000L
    }
}
