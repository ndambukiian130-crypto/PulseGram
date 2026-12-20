package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CallBackupConfig
import com.example.data.CallBackupPreferences
import com.example.data.CallExportFormat
import com.example.data.CallHistoryExporter
import com.example.data.CloudBackupProvider
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.PulseViolet
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudBackupSettingsScreen(
    initialConfig: CallBackupConfig,
    totalCallsCount: Int,
    onNavigateBack: () -> Unit,
    onConfigSaved: (CallBackupConfig) -> Unit,
    onRunBackupNow: (CallBackupConfig) -> Unit,
    onEmailBackupNow: (CallBackupConfig) -> Unit,
    onToast: (String) -> Unit
) {
    BackHandler { onNavigateBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var provider by remember(initialConfig) { mutableStateOf(initialConfig.provider) }
    var defaultFormat by remember(initialConfig) { mutableStateOf(initialConfig.defaultFormat) }
    var defaultEmail by remember(initialConfig) { mutableStateOf(initialConfig.defaultEmail) }
    var endpointUrl by remember(initialConfig) { mutableStateOf(initialConfig.externalEndpointUrl) }
    var authHeaderName by remember(initialConfig) { mutableStateOf(initialConfig.authHeaderName) }
    var authToken by remember(initialConfig) { mutableStateOf(initialConfig.authToken) }
    var missedOnly by remember(initialConfig) { mutableStateOf(initialConfig.missedOnly) }
    var tokenVisible by remember { mutableStateOf(false) }

    var testingConnection by remember { mutableStateOf(false) }
    var testResultMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val emailError = !CallBackupPreferences.isValidEmail(defaultEmail)
    val endpointError = provider == CloudBackupProvider.EXTERNAL_HTTPS &&
        endpointUrl.isNotBlank() &&
        !CallBackupPreferences.isValidHttpsUrl(endpointUrl)

    fun buildCurrentConfig(): CallBackupConfig = initialConfig.copy(
        provider = provider,
        defaultFormat = defaultFormat,
        defaultEmail = defaultEmail.trim(),
        externalEndpointUrl = endpointUrl.trim(),
        authHeaderName = authHeaderName.trim().ifBlank { "Authorization" },
        authToken = authToken.trim(),
        missedOnly = missedOnly
    )

    fun saveAndValidate(): CallBackupConfig? {
        if (emailError) {
            onToast("Please enter a valid default email address.")
            return null
        }
        if (provider == CloudBackupProvider.EXTERNAL_HTTPS && !CallBackupPreferences.isValidHttpsUrl(endpointUrl)) {
            onToast("Enter a valid HTTPS URL (https://...) for external cloud backup.")
            return null
        }
        val config = buildCurrentConfig()
        CallBackupPreferences.save(context, config)
        onConfigSaved(config)
        return config
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Cloud Backup Settings",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Call history storage & email delivery",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("backup_settings_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Status Banner
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    PulseViolet.copy(alpha = 0.16f),
                                    PulseEmerald.copy(alpha = 0.12f)
                                )
                            )
                        )
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = PulseViolet.copy(alpha = 0.2f),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (initialConfig.lastBackupAtMs > 0L) Icons.Filled.CloudDone
                                else Icons.Filled.CloudQueue,
                                contentDescription = null,
                                tint = PulseViolet,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (initialConfig.lastBackupAtMs > 0L) {
                                "Last backup: ${
                                    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
                                        .format(Date(initialConfig.lastBackupAtMs))
                                }"
                            } else {
                                "No cloud backup recorded yet"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = initialConfig.lastBackupSummary.ifBlank {
                                "$totalCallsCount ${if (totalCallsCount == 1) "call" else "calls"} available to archive over encrypted HTTPS."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Destination Provider Section
            Text(
                text = "BACKUP DESTINATION",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            CloudBackupProvider.entries.forEach { option ->
                val selected = provider == option
                val icon = when (option) {
                    CloudBackupProvider.PRIVATE_CLOUD -> Icons.Filled.Lock
                    CloudBackupProvider.EXTERNAL_HTTPS -> Icons.Filled.Cloud
                    CloudBackupProvider.SYSTEM_CLOUD -> Icons.Filled.FolderOpen
                }
                val accent = when (option) {
                    CloudBackupProvider.PRIVATE_CLOUD -> PulseViolet
                    CloudBackupProvider.EXTERNAL_HTTPS -> Color(0xFF29B6F6)
                    CloudBackupProvider.SYSTEM_CLOUD -> PulseEmerald
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            provider = option
                            testResultMessage = null
                        }
                        .testTag("backup_provider_${option.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = accent.copy(alpha = 0.18f),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(21.dp))
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = option.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Selected",
                                tint = accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // External HTTPS Endpoint Config Card
            AnimatedVisibility(visible = provider == CloudBackupProvider.EXTERNAL_HTTPS) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, Color(0xFF29B6F6).copy(alpha = 0.38f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "External Cloud Integration",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Sends an encrypted HTTPS POST JSON envelope containing your CSV/JSON call history backup. Plain HTTP is blocked.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = endpointUrl,
                            onValueChange = {
                                endpointUrl = it
                                testResultMessage = null
                            },
                            label = { Text("HTTPS Endpoint URL") },
                            placeholder = { Text("https://backup.example.com/upload") },
                            singleLine = true,
                            isError = endpointError,
                            supportingText = {
                                if (endpointError) {
                                    Text("Must be a valid URL starting with https://")
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_endpoint_url_input")
                        )

                        OutlinedTextField(
                            value = authHeaderName,
                            onValueChange = { authHeaderName = it.take(48) },
                            label = { Text("Auth Header Name") },
                            placeholder = { Text("Authorization") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_auth_header_input")
                        )

                        OutlinedTextField(
                            value = authToken,
                            onValueChange = { authToken = it },
                            label = { Text("Access Token / Secret (optional)") },
                            singleLine = true,
                            visualTransformation = if (tokenVisible) VisualTransformation.None
                            else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { tokenVisible = !tokenVisible }) {
                                    Icon(
                                        imageVector = if (tokenVisible) Icons.Filled.VisibilityOff
                                        else Icons.Filled.Visibility,
                                        contentDescription = if (tokenVisible) "Hide token" else "Show token"
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_auth_token_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    if (!CallBackupPreferences.isValidHttpsUrl(endpointUrl)) {
                                        testResultMessage = false to "Enter a valid https:// URL first."
                                        return@FilledTonalButton
                                    }
                                    testingConnection = true
                                    testResultMessage = null
                                    scope.launch {
                                        CallHistoryExporter.testExternalEndpoint(
                                            endpointUrl = endpointUrl,
                                            authHeaderName = authHeaderName,
                                            authToken = authToken
                                        ).onSuccess { code ->
                                            testResultMessage = true to "Connected securely over TLS (HTTP $code)."
                                        }.onFailure { err ->
                                            testResultMessage = false to (err.message ?: "Connection failed.")
                                        }
                                        testingConnection = false
                                    }
                                },
                                enabled = !testingConnection,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("test_backup_endpoint_button")
                            ) {
                                Icon(Icons.Filled.WifiTethering, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (testingConnection) "Testing..." else "Test Connection")
                            }

                            TextButton(
                                onClick = {
                                    CallBackupPreferences.clearExternalCredentials(context)
                                    endpointUrl = ""
                                    authHeaderName = "Authorization"
                                    authToken = ""
                                    testResultMessage = null
                                    onToast("Cleared saved external endpoint credentials.")
                                }
                            ) {
                                Text("Clear", color = PulseCoral)
                            }
                        }

                        testResultMessage?.let { (ok, msg) ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (ok) PulseEmerald else PulseCoral,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Format, Scope & Email Defaults Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Format & Email Backup",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CallExportFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = defaultFormat == fmt,
                                onClick = { defaultFormat = fmt },
                                label = { Text("${fmt.label} (.${fmt.extension})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("backup_default_format_${fmt.extension}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Missed Calls Only",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Exclude answered calls from quick cloud & email backups",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = missedOnly,
                            onCheckedChange = { missedOnly = it },
                            modifier = Modifier.testTag("backup_missed_only_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    OutlinedTextField(
                        value = defaultEmail,
                        onValueChange = { defaultEmail = it.take(120) },
                        label = { Text("Default Email Backup Recipient") },
                        placeholder = { Text("you@example.com") },
                        leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                        singleLine = true,
                        isError = emailError,
                        supportingText = {
                            Text(
                                if (emailError) "Enter a valid email address."
                                else "Pre-filled automatically when you tap Email Backup."
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_default_email_input")
                    )

                    OutlinedButton(
                        onClick = {
                            val saved = saveAndValidate() ?: return@OutlinedButton
                            onEmailBackupNow(saved)
                        },
                        enabled = totalCallsCount > 0 && !emailError,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_email_backup_now_button")
                    ) {
                        Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Email Backup Now (${defaultFormat.label})")
                    }
                }
            }

            // Primary Save + Backup Now Buttons
            Button(
                onClick = {
                    if (saveAndValidate() != null) {
                        onToast("Cloud backup settings saved.")
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_backup_settings_button")
            ) {
                Text("Save Settings", fontWeight = FontWeight.SemiBold)
            }

            Button(
                onClick = {
                    val saved = saveAndValidate() ?: return@Button
                    onRunBackupNow(saved)
                },
                enabled = totalCallsCount > 0,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PulseEmerald,
                    contentColor = Color.Black
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("run_cloud_backup_now_button")
            ) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Run Cloud Backup Now", fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
