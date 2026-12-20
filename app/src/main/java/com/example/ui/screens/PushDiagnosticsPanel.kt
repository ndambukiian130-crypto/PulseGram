package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PulseGramRepository.PushTokenSyncReport
import com.example.notifications.PushRelayConfig
import com.example.notifications.RelayPingResult
import com.example.notifications.maskPushToken
import com.example.ui.theme.PulseEmerald
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DiagStatus {
    OK, WARN, ERROR, NEUTRAL
}

@Composable
fun PushDiagnosticsPanel(
    hasNotificationPermission: Boolean,
    cachedFcmToken: String,
    lastPushRelayStatus: String,
    onRefreshAndVerifyToken: suspend (String) -> PushTokenSyncReport,
    onPingRelay: suspend (String) -> RelayPingResult,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var isPinging by remember { mutableStateOf(false) }
    var syncReport by remember { mutableStateOf<PushTokenSyncReport?>(null) }
    var liveLocalToken by remember { mutableStateOf(cachedFcmToken) }
    var pingResult by remember { mutableStateOf<RelayPingResult?>(null) }
    var tokenFetchError by remember { mutableStateOf("") }

    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("push_diagnostics_panel"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .testTag("push_diagnostics_toggle"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.NetworkCheck,
                        contentDescription = "Push diagnostics",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Push & FCM Diagnostics",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val summary = when {
                        pingResult?.success == true -> "Relay HTTP ${pingResult?.httpCode} (${pingResult?.latencyMs}ms)"
                        syncReport?.hasPermissionIssue == true -> "Firestore rule update needed for /push_tokens"
                        syncReport?.isFullySynced == true -> "FCM token synced to both Firestore paths"
                        liveLocalToken.isNotBlank() || cachedFcmToken.isNotBlank() -> "Tap to verify token sync & ping relay"
                        else -> "Tap to check FCM token & relay health"
                    }
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            syncReport?.hasPermissionIssue == true -> MaterialTheme.colorScheme.error
                            pingResult?.success == true || syncReport?.isFullySynced == true -> PulseEmerald
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse diagnostics" else "Expand diagnostics",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    // Relay endpoint summary
                    DiagnosticRow(
                        label = "Relay Endpoint",
                        value = PushRelayConfig.PUSH_RELAY_URL,
                        status = if (PushRelayConfig.PUSH_RELAY_URL.startsWith("https://", ignoreCase = true)) {
                            DiagStatus.OK
                        } else {
                            DiagStatus.ERROR
                        },
                        mono = true
                    )

                    DiagnosticRow(
                        label = "X-Relay-Secret Header",
                        value = if (PushRelayConfig.RELAY_SECRET.isNotBlank()) {
                            "Configured (masked)"
                        } else {
                            "Missing"
                        },
                        status = if (PushRelayConfig.RELAY_SECRET.isNotBlank()) DiagStatus.OK else DiagStatus.ERROR
                    )

                    DiagnosticRow(
                        label = "Notification Permission",
                        value = if (hasNotificationPermission) "Granted" else "Denied — enable in Settings",
                        status = if (hasNotificationPermission) DiagStatus.OK else DiagStatus.WARN
                    )

                    val activeToken = liveLocalToken.ifBlank { cachedFcmToken }
                    DiagnosticRow(
                        label = "Local FCM Token",
                        value = if (tokenFetchError.isNotBlank()) {
                            "Error: $tokenFetchError"
                        } else {
                            maskPushToken(activeToken)
                        },
                        status = when {
                            tokenFetchError.isNotBlank() -> DiagStatus.ERROR
                            activeToken.isNotBlank() -> DiagStatus.OK
                            else -> DiagStatus.WARN
                        },
                        mono = true
                    )

                    val report = syncReport
                    if (report != null) {
                        DiagnosticRow(
                            label = "Firestore /users/{uid}",
                            value = when {
                                report.usersDocError.isNotBlank() -> report.usersDocError
                                report.usersDocSynced -> "Synced (${maskPushToken(report.usersDocToken)})"
                                report.usersDocToken.isNotBlank() -> "Mismatch (${maskPushToken(report.usersDocToken)})"
                                else -> "Not saved yet"
                            },
                            status = when {
                                report.usersDocError.isNotBlank() -> DiagStatus.ERROR
                                report.usersDocSynced -> DiagStatus.OK
                                else -> DiagStatus.WARN
                            }
                        )

                        DiagnosticRow(
                            label = "Firestore /push_tokens/{uid}",
                            value = when {
                                report.pushTokensDocError.isNotBlank() -> report.pushTokensDocError
                                report.pushTokensDocSynced -> "Synced (${maskPushToken(report.pushTokensDocToken)})"
                                report.pushTokensDocToken.isNotBlank() -> "Mismatch (${maskPushToken(report.pushTokensDocToken)})"
                                else -> "Not saved yet"
                            },
                            status = when {
                                report.pushTokensDocError.isNotBlank() -> DiagStatus.ERROR
                                report.pushTokensDocSynced -> DiagStatus.OK
                                else -> DiagStatus.WARN
                            }
                        )

                        if (report.hasPermissionIssue) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Deploy the updated firestore.rules in Firebase Console so signed-in devices can write and look up /push_tokens/{uid} for background calls and messages.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Text(
                            text = "Last sync check: ${timeFormat.format(Date(report.checkedAtMillis))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (lastPushRelayStatus.isNotBlank()) {
                        DiagnosticRow(
                            label = "Last Outgoing Push",
                            value = lastPushRelayStatus,
                            status = when {
                                lastPushRelayStatus.startsWith("OK", ignoreCase = true) -> DiagStatus.OK
                                lastPushRelayStatus.startsWith("Failed", ignoreCase = true) ||
                                    lastPushRelayStatus.startsWith("Skipped", ignoreCase = true) -> DiagStatus.ERROR
                                else -> DiagStatus.NEUTRAL
                            }
                        )
                    }

                    val ping = pingResult
                    if (ping != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (ping.success) {
                                PulseEmerald.copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (ping.success) PulseEmerald.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("diag_ping_result_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (ping.success) Icons.Filled.CloudDone else Icons.Filled.ErrorOutline,
                                        contentDescription = null,
                                        tint = if (ping.success) PulseEmerald else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (ping.success) {
                                            "Relay Reachable • HTTP ${ping.httpCode} • ${ping.latencyMs}ms"
                                        } else {
                                            "Relay Error • ${ping.errorMessage.ifBlank { "Request failed" }} (${ping.latencyMs}ms)"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (ping.success) PulseEmerald else MaterialTheme.colorScheme.error
                                    )
                                }
                                Text(
                                    text = buildString {
                                        append("Secret header: ${if (ping.sentWithSecret) "sent" else "missing"}")
                                        append(" • Token included: ${if (ping.includedToken) "yes" else "no"}")
                                        append(" • ${timeFormat.format(Date(ping.checkedAtMillis))}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (ping.responsePreview.isNotBlank()) {
                                    Text(
                                        text = ping.responsePreview,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (isVerifying) return@OutlinedButton
                                isVerifying = true
                                tokenFetchError = ""
                                scope.launch {
                                    try {
                                        val fetchedToken = try {
                                            FirebaseMessaging.getInstance().token.await()?.trim().orEmpty()
                                        } catch (e: Exception) {
                                            tokenFetchError = e.localizedMessage ?: "Token fetch failed"
                                            cachedFcmToken.trim()
                                        }
                                        if (fetchedToken.isNotBlank()) {
                                            liveLocalToken = fetchedToken
                                        }
                                        val reportOut = onRefreshAndVerifyToken(fetchedToken)
                                        syncReport = reportOut
                                        val msg = when {
                                            reportOut.isFullySynced -> "FCM token synced and verified"
                                            reportOut.hasPermissionIssue -> "Permission denied on /push_tokens — deploy firestore.rules"
                                            fetchedToken.isBlank() -> "No FCM token available yet"
                                            else -> "Token check complete — see status above"
                                        }
                                        onShowMessage(msg)
                                    } finally {
                                        isVerifying = false
                                    }
                                }
                            },
                            enabled = !isVerifying && !isPinging,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("diag_verify_token_btn")
                        ) {
                            if (isVerifying) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Sync & Check",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = {
                                if (isPinging) return@Button
                                isPinging = true
                                scope.launch {
                                    try {
                                        val tokenToUse = liveLocalToken.ifBlank {
                                            cachedFcmToken.ifBlank {
                                                runCatching {
                                                    FirebaseMessaging.getInstance().token.await()?.trim().orEmpty()
                                                }.getOrDefault("")
                                            }
                                        }
                                        if (tokenToUse.isNotBlank()) {
                                            liveLocalToken = tokenToUse
                                        }
                                        val result = onPingRelay(tokenToUse)
                                        pingResult = result
                                        onShowMessage(
                                            if (result.success) {
                                                "Relay ping HTTP ${result.httpCode} (${result.latencyMs}ms)"
                                            } else {
                                                "Relay ping failed: ${result.errorMessage}"
                                            }
                                        )
                                    } finally {
                                        isPinging = false
                                    }
                                }
                            },
                            enabled = !isPinging && !isVerifying,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("diag_ping_relay_btn")
                        ) {
                            if (isPinging) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Send,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Ping Relay",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(
    label: String,
    value: String,
    status: DiagStatus,
    mono: Boolean = false
) {
    val (icon, tint) = when (status) {
        DiagStatus.OK -> Icons.Filled.CheckCircle to PulseEmerald
        DiagStatus.WARN -> Icons.Filled.WarningAmber to Color(0xFFF59E0B)
        DiagStatus.ERROR -> Icons.Filled.ErrorOutline to MaterialTheme.colorScheme.error
        DiagStatus.NEUTRAL -> Icons.Filled.NetworkCheck to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
