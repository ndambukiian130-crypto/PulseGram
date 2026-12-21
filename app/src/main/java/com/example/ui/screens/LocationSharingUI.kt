package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShareLocation
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.data.ChatMessage
import com.example.data.LiveCoords
import kotlinx.coroutines.delay
import java.util.Locale

private val LIVE_GREEN = Color(0xFF10B981)
private val LIVE_DURATION_OPTIONS = listOf(15 to "15m", 60 to "1h", 480 to "8h")

fun formatRemainingLocationDuration(expiresAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val diffMs = expiresAtMs - nowMs
    if (diffMs <= 0L) return "Ended"
    val totalMin = (diffMs / 60_000L).toInt()
    return when {
        totalMin < 1 -> "<1m left"
        totalMin < 60 -> "${totalMin}m left"
        else -> {
            val h = totalMin / 60
            val m = totalMin % 60
            if (m == 0) "${h}h left" else "${h}h ${m}m left"
        }
    }
}

private fun formatCoords(lat: Double, lng: Double): String {
    return String.format(Locale.US, "%.4f, %.4f", lat, lng)
}

fun openLocationInExternalMaps(context: Context, lat: Double, lng: Double, label: String) {
    val cleanLabel = label.ifBlank { "Shared Location" }
    val geoUri = Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(cleanLabel)})")
    val geoIntent = Intent(Intent.ACTION_VIEW, geoUri)
    try {
        context.startActivity(geoIntent)
    } catch (_: Exception) {
        val webUri = Uri.parse("https://maps.google.com/?q=$lat,$lng")
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
        } catch (_: Exception) {
        }
    }
}

@Composable
fun PulseMapSurface(
    lat: Double,
    lng: Double,
    accuracyM: Double,
    markerTitle: String,
    isLive: Boolean,
    interactive: Boolean,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "radar_pulse")
    val pulseRadiusFraction by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radar_ring"
    )
    Box(
        modifier = modifier
            .background(Color(0xFF0F172A)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension * 0.45f
            val step = 28.dp.toPx()
            var x = step
            while (x < size.width) {
                drawLine(
                    color = Color.White.copy(alpha = 0.06f),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1f
                )
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(
                    color = Color.White.copy(alpha = 0.06f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f
                )
                y += step
            }
            drawCircle(
                color = Color.White.copy(alpha = 0.12f),
                radius = maxR * 0.65f,
                center = center,
                style = Stroke(width = 1.5f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = maxR,
                center = center,
                style = Stroke(width = 1.5f)
            )
            if (isLive) {
                val alpha = (1f - pulseRadiusFraction).coerceIn(0f, 0.55f)
                drawCircle(
                    color = LIVE_GREEN.copy(alpha = alpha),
                    radius = maxR * pulseRadiusFraction,
                    center = center
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (isLive) LIVE_GREEN else MaterialTheme.colorScheme.primary,
                shadowElevation = 6.dp
            ) {
                Icon(
                    imageVector = if (isLive) Icons.Filled.ShareLocation else Icons.Filled.LocationOn,
                    contentDescription = markerTitle.ifBlank { if (isLive) "Live location" else "Shared location" },
                    tint = Color.White,
                    modifier = Modifier
                        .padding(if (interactive) 12.dp else 8.dp)
                        .size(if (interactive) 26.dp else 20.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.55f)
            ) {
                Text(
                    text = formatCoords(lat, lng),
                    style = if (interactive) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            if (interactive && accuracyM > 0.0) {
                Text(
                    text = "GPS accuracy ~${accuracyM.toInt().coerceAtLeast(1)} m",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareLocationSheet(
    onFetchCurrentLocation: ((LiveCoords?) -> Unit) -> Unit,
    onSendLocation: (coords: LiveCoords, label: String, liveDurationMinutes: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }
    var isFetching by remember { mutableStateOf(false) }
    var currentCoords by remember { mutableStateOf<LiveCoords?>(null) }
    var label by remember { mutableStateOf("") }
    var selectedDurationMin by remember { mutableIntStateOf(15) }

    fun refreshFix() {
        isFetching = true
        onFetchCurrentLocation { coords ->
            currentCoords = coords
            isFetching = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasPermission = granted
        permissionDenied = !granted
        if (granted) {
            refreshFix()
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission && currentCoords == null) {
            refreshFix()
        } else if (!hasPermission && !permissionDenied) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Share Location",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Send a pin or stream live GPS updates in this chat",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (hasPermission) {
                    IconButton(
                        onClick = { refreshFix() },
                        modifier = Modifier.testTag("refresh_location_fix_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh GPS location",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (!hasPermission) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = if (permissionDenied) {
                                "Location permission was denied. Grant access to share your real-time GPS location."
                            } else {
                                "Allow foreground location access to pin or share your live location."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            modifier = Modifier.testTag("grant_location_permission_button")
                        ) {
                            Text("Allow Location Access")
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(18.dp))
                ) {
                    val coords = currentCoords
                    when {
                        coords != null -> {
                            PulseMapSurface(
                                lat = coords.lat,
                                lng = coords.lng,
                                accuracyM = coords.accuracyM,
                                markerTitle = label.ifBlank { "Your location" },
                                isLive = true,
                                interactive = true,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        isFetching -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                    Text(
                                        text = "Getting your GPS location...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        else -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Could not get a GPS fix yet",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    OutlinedButton(onClick = { refreshFix() }) {
                                        Text("Try again")
                                    }
                                }
                            }
                        }
                    }
                }

                currentCoords?.let { c ->
                    Text(
                        text = "Coordinates: ${formatCoords(c.lat, c.lng)} • Accuracy ~${c.accuracyM.toInt().coerceAtLeast(1)}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { if (it.length <= 120) label = it },
                    label = { Text("Note or place name (optional)") },
                    placeholder = { Text("e.g., Outside main entrance") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("location_label_input")
                )

                Text(
                    text = "Live sharing duration",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LIVE_DURATION_OPTIONS.forEach { (minutes, text) ->
                        FilterChip(
                            selected = selectedDurationMin == minutes,
                            onClick = { selectedDurationMin = minutes },
                            label = { Text(text) },
                            modifier = Modifier.testTag("live_duration_${minutes}m")
                        )
                    }
                }

                Button(
                    onClick = {
                        currentCoords?.let { coords ->
                            onSendLocation(coords, label, selectedDurationMin)
                            onDismiss()
                        }
                    },
                    enabled = currentCoords != null,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LIVE_GREEN),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("share_live_location_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ShareLocation,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val durationLabel = if (selectedDurationMin >= 60) "${selectedDurationMin / 60}h" else "${selectedDurationMin}m"
                    Text("Share Live Location ($durationLabel)", color = Color.White, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        currentCoords?.let { coords ->
                            onSendLocation(coords, label, 0)
                            onDismiss()
                        }
                    },
                    enabled = currentCoords != null,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("send_static_location_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Send Current Pin Only")
                }
            }
        }
    }
}

@Composable
fun LocationMessageCard(
    message: ChatMessage,
    isMe: Boolean,
    accentColor: Color,
    onOpenMap: () -> Unit,
    onStopSharing: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val isLive = message.isLiveLocationActive(nowMs)
    LaunchedEffect(message.locationActive, message.locationLiveUntilMs) {
        while (message.locationActive && message.locationLiveUntilMs > System.currentTimeMillis()) {
            delay(15_000L)
            nowMs = System.currentTimeMillis()
        }
        nowMs = System.currentTimeMillis()
    }
    val statusBadgeText = when {
        isLive -> "LIVE • ${formatRemainingLocationDuration(message.locationLiveUntilMs, nowMs)}"
        message.locationLiveUntilMs > 0L || message.locationActive -> "Live ended"
        else -> "Pinned location"
    }

    Column(
        modifier = modifier
            .widthIn(min = 224.dp, max = 276.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
            .clickable { onOpenMap() }
            .testTag("location_message_card_${message.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
        ) {
            PulseMapSurface(
                lat = message.locationLat,
                lng = message.locationLng,
                accuracyM = message.locationAccuracyM,
                markerTitle = message.locationLabel.ifBlank { message.senderName },
                isLive = isLive,
                interactive = false,
                modifier = Modifier.fillMaxSize()
            )
            Surface(
                shape = CircleShape,
                color = if (isLive) LIVE_GREEN else Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    if (isLive) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                    Text(
                        text = statusBadgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = message.locationLabel.ifBlank {
                    if (isLive) "${message.senderName}'s Live Location" else "Shared Location"
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatCoords(message.locationLat, message.locationLng) +
                    if (message.locationAccuracyM > 0.0) " • ~${message.locationAccuracyM.toInt().coerceAtLeast(1)}m" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            if (isMe && isLive) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable { onStopSharing() }
                        .testTag("stop_live_location_card_${message.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.StopCircle,
                            contentDescription = "Stop sharing live location",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Stop sharing",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            } else {
                Text(
                    text = "Tap to view details",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor
                )
            }
        }
    }
}

@Composable
fun LiveLocationViewerDialog(
    message: ChatMessage,
    isMe: Boolean,
    onStopSharing: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    val context = LocalContext.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val isLive = message.isLiveLocationActive(nowMs)
    LaunchedEffect(message.locationActive, message.locationLiveUntilMs) {
        while (message.locationActive && message.locationLiveUntilMs > System.currentTimeMillis()) {
            delay(5000L)
            nowMs = System.currentTimeMillis()
        }
        nowMs = System.currentTimeMillis()
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            PulseMapSurface(
                lat = message.locationLat,
                lng = message.locationLng,
                accuracyM = message.locationAccuracyM,
                markerTitle = message.locationLabel.ifBlank { message.senderName },
                isLive = isLive,
                interactive = true,
                modifier = Modifier
                    .fillMaxSize()
                    .semantics { contentDescription = "Live location tracker" }
            )

            // Top Header
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_live_location_viewer")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close location view")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = message.locationLabel.ifBlank {
                                if (isMe) "Your Location" else "${message.senderName}'s Location"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                isLive -> "Live • ${formatRemainingLocationDuration(message.locationLiveUntilMs, nowMs)}"
                                message.locationLiveUntilMs > 0L -> "Live sharing ended"
                                else -> "Pinned location"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLive) LIVE_GREEN else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isLive) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                    IconButton(
                        onClick = {
                            val coordsText = formatCoords(message.locationLat, message.locationLng)
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Coordinates", coordsText))
                            Toast.makeText(context, "Coordinates copied", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("copy_location_coords_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy coordinates")
                    }
                }
            }

            // Bottom Action Card
            Surface(
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = formatCoords(message.locationLat, message.locationLng),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (message.locationAccuracyM > 0.0) {
                                    "Accuracy ~${message.locationAccuracyM.toInt().coerceAtLeast(1)} m"
                                } else {
                                    "Tap Directions to open in your maps app"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                openLocationInExternalMaps(
                                    context,
                                    message.locationLat,
                                    message.locationLng,
                                    message.locationLabel.ifBlank { message.senderName }
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_in_external_maps_button")
                        ) {
                            Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Directions")
                        }
                        if (isMe && isLive) {
                            OutlinedButton(
                                onClick = {
                                    onStopSharing()
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("viewer_stop_live_location_button")
                            ) {
                                Icon(Icons.Filled.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop Sharing")
                            }
                        }
                    }
                }
            }
        }
    }
}
