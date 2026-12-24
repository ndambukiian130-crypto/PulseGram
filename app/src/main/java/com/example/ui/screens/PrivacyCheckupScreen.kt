package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AudiencePrivacy
import com.example.data.OnlinePrivacy
import com.example.data.PrivacyCheckupSettings
import com.example.ui.components.GhostIcon
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.PulseViolet

private enum class PrivacyCheckupField {
    LAST_SEEN,
    ONLINE,
    PROFILE_PHOTO,
    ABOUT
}

/**
 * Interactive Privacy Checkup screen letting users control who can see their
 * last seen, online indicator, profile photo, and about line, plus quick presets
 * and a summary of automatic privacy protections.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyCheckupScreen(
    settings: PrivacyCheckupSettings,
    ghostModeEnabled: Boolean,
    blockedUsersCount: Int,
    onBack: () -> Unit,
    onUpdateSettings: (PrivacyCheckupSettings) -> Unit,
    onToggleGhostMode: (Boolean) -> Unit
) {
    BackHandler { onBack() }
    var activePickerField by remember { mutableStateOf<PrivacyCheckupField?>(null) }

    val badgeColor = when (settings.levelLabel) {
        "Strict" -> PulseViolet
        "Balanced" -> PulseEmerald
        else -> MaterialTheme.colorScheme.primary
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("privacy_checkup_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.privacy_checkup_back_desc)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.privacy_checkup_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.privacy_checkup_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Summary hero card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("privacy_checkup_summary_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = badgeColor.copy(alpha = 0.16f),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = badgeColor,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = settings.levelLabel,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("privacy_checkup_level_label")
                            )
                            Surface(
                                shape = CircleShape,
                                color = badgeColor.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "${settings.restrictedCount}/4",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = badgeColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (settings.restrictedCount == 0) {
                                stringResource(R.string.privacy_checkup_hero_open)
                            } else {
                                stringResource(R.string.privacy_checkup_hero_restricted, settings.restrictedCount)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // One-tap presets
            Text(
                text = stringResource(R.string.privacy_checkup_presets_title),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = settings == PrivacyCheckupSettings.OPEN_PRESET,
                    onClick = { onUpdateSettings(PrivacyCheckupSettings.OPEN_PRESET) },
                    label = { Text(stringResource(R.string.privacy_checkup_preset_open)) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("privacy_preset_open")
                )
                FilterChip(
                    selected = settings == PrivacyCheckupSettings.FOLLOWERS_PRESET,
                    onClick = { onUpdateSettings(PrivacyCheckupSettings.FOLLOWERS_PRESET) },
                    label = { Text(stringResource(R.string.privacy_checkup_preset_followers)) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("privacy_preset_followers")
                )
                FilterChip(
                    selected = settings == PrivacyCheckupSettings.STRICT_PRESET,
                    onClick = { onUpdateSettings(PrivacyCheckupSettings.STRICT_PRESET) },
                    label = { Text(stringResource(R.string.privacy_checkup_preset_strict)) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("privacy_preset_strict")
                )
            }

            // Personal info controls
            Text(
                text = stringResource(R.string.privacy_checkup_personal_info_title),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                    PrivacyCheckupRow(
                        icon = Icons.Filled.Schedule,
                        title = stringResource(R.string.privacy_checkup_last_seen),
                        valueLabel = settings.lastSeenVisibility.label,
                        supportingText = settings.lastSeenVisibility.description,
                        testTag = "privacy_row_last_seen",
                        onClick = { activePickerField = PrivacyCheckupField.LAST_SEEN }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    val effectiveOnlineText = if (settings.onlineVisibility == OnlinePrivacy.SAME_AS_LAST_SEEN) {
                        stringResource(
                            R.string.privacy_checkup_online_effective,
                            settings.effectiveOnlineAudience.label
                        )
                    } else {
                        settings.onlineVisibility.description
                    }
                    PrivacyCheckupRow(
                        icon = Icons.Filled.Wifi,
                        title = stringResource(R.string.privacy_checkup_online),
                        valueLabel = settings.onlineVisibility.label,
                        supportingText = effectiveOnlineText,
                        testTag = "privacy_row_online",
                        onClick = { activePickerField = PrivacyCheckupField.ONLINE }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    PrivacyCheckupRow(
                        icon = Icons.Filled.AccountCircle,
                        title = stringResource(R.string.privacy_checkup_profile_photo),
                        valueLabel = settings.profilePhotoVisibility.label,
                        supportingText = settings.profilePhotoVisibility.description,
                        testTag = "privacy_row_profile_photo",
                        onClick = { activePickerField = PrivacyCheckupField.PROFILE_PHOTO }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    PrivacyCheckupRow(
                        icon = Icons.Filled.Info,
                        title = stringResource(R.string.privacy_checkup_about),
                        valueLabel = settings.aboutVisibility.label,
                        supportingText = settings.aboutVisibility.description,
                        testTag = "privacy_row_about",
                        onClick = { activePickerField = PrivacyCheckupField.ABOUT }
                    )
                }
            }

            // More privacy protections
            Text(
                text = stringResource(R.string.privacy_checkup_more_title),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        GhostIcon(
                            tint = if (ghostModeEnabled) PulseViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                            contentDescription = "Ghost Mode"
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Ghost Mode",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Overrides online/last seen & hides typing and read ticks",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = ghostModeEnabled,
                            onCheckedChange = onToggleGhostMode,
                            modifier = Modifier.testTag("privacy_checkup_ghost_switch")
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    StaticProtectionRow(
                        icon = Icons.Filled.Lock,
                        title = stringResource(R.string.privacy_checkup_status_rule_title),
                        description = stringResource(R.string.privacy_checkup_status_rule_desc)
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    StaticProtectionRow(
                        icon = Icons.Filled.Search,
                        title = stringResource(R.string.privacy_checkup_search_rule_title),
                        description = stringResource(R.string.privacy_checkup_search_rule_desc)
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    StaticProtectionRow(
                        icon = Icons.Filled.Block,
                        title = stringResource(R.string.privacy_checkup_blocked_summary, blockedUsersCount),
                        description = "Manage blocked accounts from Settings"
                    )
                }
            }
        }
    }

    // Audience picker bottom sheet
    activePickerField?.let { field ->
        ModalBottomSheet(
            onDismissRequest = { activePickerField = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                val sheetTitle = when (field) {
                    PrivacyCheckupField.LAST_SEEN -> stringResource(R.string.privacy_checkup_last_seen)
                    PrivacyCheckupField.ONLINE -> stringResource(R.string.privacy_checkup_online)
                    PrivacyCheckupField.PROFILE_PHOTO -> stringResource(R.string.privacy_checkup_profile_photo)
                    PrivacyCheckupField.ABOUT -> stringResource(R.string.privacy_checkup_about)
                }
                Text(
                    text = "Who can see my $sheetTitle?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                Spacer(modifier = Modifier.height(6.dp))

                if (field == PrivacyCheckupField.ONLINE) {
                    OnlinePrivacy.entries.forEach { option ->
                        val selected = settings.onlineVisibility == option
                        RadioOptionRow(
                            title = option.label,
                            description = if (option == OnlinePrivacy.SAME_AS_LAST_SEEN) {
                                "Currently matches: ${settings.lastSeenVisibility.label}"
                            } else {
                                option.description
                            },
                            selected = selected,
                            testTag = "privacy_option_online_${option.wireValue}",
                            onClick = {
                                onUpdateSettings(settings.copy(onlineVisibility = option))
                                activePickerField = null
                            }
                        )
                    }
                } else {
                    val current = when (field) {
                        PrivacyCheckupField.LAST_SEEN -> settings.lastSeenVisibility
                        PrivacyCheckupField.PROFILE_PHOTO -> settings.profilePhotoVisibility
                        PrivacyCheckupField.ABOUT -> settings.aboutVisibility
                        PrivacyCheckupField.ONLINE -> AudiencePrivacy.EVERYONE
                    }
                    AudiencePrivacy.entries.forEach { option ->
                        RadioOptionRow(
                            title = option.label,
                            description = option.description,
                            selected = current == option,
                            testTag = "privacy_option_${field.name.lowercase()}_${option.wireValue}",
                            onClick = {
                                val next = when (field) {
                                    PrivacyCheckupField.LAST_SEEN -> settings.copy(lastSeenVisibility = option)
                                    PrivacyCheckupField.PROFILE_PHOTO -> settings.copy(profilePhotoVisibility = option)
                                    PrivacyCheckupField.ABOUT -> settings.copy(aboutVisibility = option)
                                    PrivacyCheckupField.ONLINE -> settings
                                }
                                onUpdateSettings(next)
                                activePickerField = null
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun PrivacyCheckupRow(
    icon: ImageVector,
    title: String,
    valueLabel: String,
    supportingText: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            )
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun StaticProtectionRow(
    icon: ImageVector,
    title: String,
    description: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RadioOptionRow(
    title: String,
    description: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp)
            .testTag(testTag)
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
