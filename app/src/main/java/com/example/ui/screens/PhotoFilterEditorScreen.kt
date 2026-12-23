package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.CustomPhotoFilterStore
import com.example.data.ImagePreset
import com.example.data.ImageUtils
import com.example.data.PhotoAdjustmentTool
import com.example.data.PhotoAdjustments
import com.example.data.PhotoFilter
import com.example.data.SavedCustomFilter
import com.example.data.buildCombinedColorMatrix
import com.example.data.buildCombinedComposeColorFilter
import com.example.data.formatFilterBadgeLabel
import com.example.data.hasActivePhotoEdits
import com.example.ui.components.ActiveFilterBadgePill
import com.example.ui.components.PhotoVignetteOverlay
import com.example.ui.components.PulseMediaImage
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class StudioEditorTab {
    FILTERS, ADJUST
}

/**
 * Full-screen Instagram-style photo studio editor shared by the image feed composer
 * and story creation screen. Supports curated presets, user-saved custom filter recipes,
 * intensity control, manual adjustments (brightness, contrast, saturation, warmth, fade,
 * vignette), hold-to-compare, and baking into the target [ImagePreset].
 */
@Composable
fun PhotoFilterEditorScreen(
    sourceBase64: String,
    initialFilter: PhotoFilter = PhotoFilter.ORIGINAL,
    initialIntensity: Float = 1f,
    initialAdjustments: PhotoAdjustments = PhotoAdjustments.NEUTRAL,
    initialCustomFilterName: String? = null,
    preset: ImagePreset = ImagePreset.POST_PHOTO,
    previewAspectRatio: Float = 4f / 5f,
    title: String = stringResource(R.string.photo_studio_title),
    onCancel: () -> Unit,
    onCustomFiltersChanged: (List<SavedCustomFilter>) -> Unit = {},
    onApplyFilter: (
        filteredBase64: String,
        filter: PhotoFilter,
        intensity: Float,
        adjustments: PhotoAdjustments,
        customFilterName: String?
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    var activeTab by remember { mutableStateOf(StudioEditorTab.FILTERS) }
    var selectedFilter by remember(sourceBase64) { mutableStateOf(initialFilter) }
    var intensity by remember(sourceBase64) { mutableFloatStateOf(initialIntensity.coerceIn(0f, 1f)) }
    var adjustments by remember(sourceBase64) { mutableStateOf(initialAdjustments.clamped()) }
    var selectedTool by remember { mutableStateOf(PhotoAdjustmentTool.BRIGHTNESS) }
    var customFilters by remember { mutableStateOf(CustomPhotoFilterStore.loadAll(context)) }
    var activeCustomFilterId by remember(sourceBase64) { mutableStateOf<String?>(null) }
    var activeCustomFilterName by remember(sourceBase64) { mutableStateOf(initialCustomFilterName) }

    var isComparingOriginal by remember { mutableStateOf(false) }
    var isBaking by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var savePresetName by remember { mutableStateOf("") }

    val hasEdits = hasActivePhotoEdits(selectedFilter, intensity, adjustments)
    val activeColorFilter = remember(selectedFilter, intensity, adjustments, isComparingOriginal) {
        if (isComparingOriginal) null
        else buildCombinedComposeColorFilter(selectedFilter, intensity, adjustments)
    }
    val badgeText = remember(selectedFilter, intensity, adjustments, activeCustomFilterName, isComparingOriginal) {
        if (isComparingOriginal) {
            "Original"
        } else {
            val base = formatFilterBadgeLabel(selectedFilter, intensity, adjustments, activeCustomFilterName)
            if (selectedFilter != PhotoFilter.ORIGINAL && activeCustomFilterName == null && intensity < 0.995f) {
                "$base • ${(intensity * 100).roundToInt()}%"
            } else if (selectedFilter != PhotoFilter.ORIGINAL && activeCustomFilterName == null && adjustments.isNeutral) {
                "$base • ${(intensity * 100).roundToInt()}%"
            } else {
                base
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isBaking) onCancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(enabled = !isBaking) { onCancel() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0A0C10), Color(0xFF11151C), Color(0xFF0A0C10))
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("photo_filter_editor_screen")
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top studio toolbar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { if (!isBaking) onCancel() },
                        enabled = !isBaking,
                        modifier = Modifier.testTag("filter_cancel_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = {
                            if (isBaking) return@Button
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (!hasEdits) {
                                onApplyFilter(sourceBase64, PhotoFilter.ORIGINAL, 1f, PhotoAdjustments.NEUTRAL, null)
                            } else {
                                isBaking = true
                                scope.launch {
                                    val baked = ImageUtils.applyColorMatrixAndVignetteToBase64(
                                        sourceBase64 = sourceBase64,
                                        matrixValues = buildCombinedColorMatrix(selectedFilter, intensity, adjustments),
                                        vignetteStrength = adjustments.vignette,
                                        preset = preset
                                    ) ?: sourceBase64
                                    isBaking = false
                                    onApplyFilter(baked, selectedFilter, intensity, adjustments, activeCustomFilterName)
                                }
                            }
                        },
                        enabled = !isBaking,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("apply_photo_filter_button")
                    ) {
                        if (isBaking) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.filter_action_apply), fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Live filtered photo canvas
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .aspectRatio(previewAspectRatio, matchHeightConstraintsFirst = previewAspectRatio < 0.7f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFF1A1F28))
                            .pointerInput(hasEdits) {
                                detectTapGestures(
                                    onPress = {
                                        if (hasEdits) {
                                            isComparingOriginal = true
                                            tryAwaitRelease()
                                            isComparingOriginal = false
                                        }
                                    }
                                )
                            }
                            .testTag("filter_preview_image")
                    ) {
                        PulseMediaImage(
                            imageBase64 = sourceBase64,
                            contentDescription = "Filtered photo preview",
                            contentScale = ContentScale.Crop,
                            colorFilter = activeColorFilter,
                            modifier = Modifier.fillMaxSize()
                        )

                        if (!isComparingOriginal) {
                            PhotoVignetteOverlay(
                                strength = adjustments.vignette,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        ActiveFilterBadgePill(
                            label = badgeText,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(12.dp)
                        )

                        if (hasEdits && !isBaking) {
                            Surface(
                                onClick = {
                                    savePresetName = activeCustomFilterName
                                        ?: if (selectedFilter != PhotoFilter.ORIGINAL) "${selectedFilter.label} Mix" else ""
                                    showSaveDialog = true
                                },
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.62f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("save_custom_filter_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.BookmarkAdd,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.filter_save_custom),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = hasEdits,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.56f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Compare,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.9f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (isComparingOriginal) {
                                            stringResource(R.string.filter_showing_original)
                                        } else {
                                            stringResource(R.string.filter_hold_to_compare)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.92f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom studio deck
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF141821))
                        .padding(top = 10.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Studio mode switcher (Filters / Adjust)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StudioTabPill(
                                label = stringResource(R.string.filter_tab_filters),
                                icon = Icons.Filled.AutoAwesome,
                                selected = activeTab == StudioEditorTab.FILTERS,
                                onClick = { activeTab = StudioEditorTab.FILTERS },
                                testTag = "studio_tab_filters"
                            )
                            StudioTabPill(
                                label = stringResource(R.string.filter_tab_adjust),
                                icon = Icons.Filled.Tune,
                                selected = activeTab == StudioEditorTab.ADJUST,
                                hasDot = !adjustments.isNeutral,
                                onClick = { activeTab = StudioEditorTab.ADJUST },
                                testTag = "studio_tab_adjust"
                            )
                        }

                        if (hasEdits) {
                            TextButton(
                                onClick = {
                                    selectedFilter = PhotoFilter.ORIGINAL
                                    intensity = 1f
                                    adjustments = PhotoAdjustments.NEUTRAL
                                    activeCustomFilterId = null
                                    activeCustomFilterName = null
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("filter_reset_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.filter_action_reset_all),
                                    tint = Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.filter_action_reset_all),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }

                    if (activeTab == StudioEditorTab.FILTERS) {
                        AnimatedVisibility(visible = selectedFilter != PhotoFilter.ORIGINAL) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Intensity",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                    Text(
                                        text = "${(intensity * 100).roundToInt()}%",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = intensity,
                                    onValueChange = {
                                        intensity = it
                                        activeCustomFilterId = null
                                        activeCustomFilterName = null
                                    },
                                    valueRange = 0.1f..1f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("filter_intensity_slider")
                                )
                            }
                        }

                        Text(
                            text = if (!activeCustomFilterName.isNullOrBlank()) {
                                "${stringResource(R.string.filter_saved_badge)} preset • ${selectedFilter.label}"
                            } else {
                                selectedFilter.subtitle
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.64f),
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("photo_filter_strip")
                        ) {
                            items(customFilters, key = { "saved_${it.id}" }) { saved ->
                                val isSelected = activeCustomFilterId == saved.id
                                Box(modifier = Modifier.width(74.dp)) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable(enabled = !isBaking) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedFilter = saved.baseFilter
                                                intensity = saved.intensity
                                                adjustments = saved.adjustments
                                                activeCustomFilterId = saved.id
                                                activeCustomFilterName = saved.name
                                            }
                                            .padding(vertical = 4.dp)
                                            .testTag("custom_filter_preset_${saved.id}")
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(
                                                width = if (isSelected) 2.5.dp else 1.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                            ),
                                            color = Color(0xFF1F2530),
                                            modifier = Modifier.size(66.dp)
                                        ) {
                                            Box(modifier = Modifier.fillMaxSize()) {
                                                PulseMediaImage(
                                                    imageBase64 = sourceBase64,
                                                    contentDescription = "${saved.name} saved filter",
                                                    contentScale = ContentScale.Crop,
                                                    colorFilter = buildCombinedComposeColorFilter(
                                                        saved.baseFilter,
                                                        saved.intensity,
                                                        saved.adjustments
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(if (isSelected) 2.dp else 0.dp)
                                                        .clip(RoundedCornerShape(if (isSelected) 10.dp else 12.dp))
                                                )
                                                PhotoVignetteOverlay(
                                                    strength = saved.adjustments.vignette,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier
                                                        .align(Alignment.BottomStart)
                                                        .padding(4.dp)
                                                        .size(16.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Bookmark,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.padding(2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = saved.name,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (isSelected) MaterialTheme.colorScheme.primary
                                            else Color.White.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    // Compact delete action for user-saved presets
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.78f),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .minimumInteractiveComponentSize()
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .clickable(enabled = !isBaking) {
                                                val updated = CustomPhotoFilterStore.delete(context, saved.id)
                                                customFilters = updated
                                                onCustomFiltersChanged(updated)
                                                if (activeCustomFilterId == saved.id) {
                                                    activeCustomFilterId = null
                                                    activeCustomFilterName = null
                                                }
                                            }
                                            .testTag("delete_custom_filter_${saved.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.filter_delete_custom_desc, saved.name),
                                            tint = Color.White,
                                            modifier = Modifier.padding(3.dp)
                                        )
                                    }
                                }
                            }

                            items(PhotoFilter.entries, key = { it.name }) { filter ->
                                val isSelected = activeCustomFilterId == null && selectedFilter == filter
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .width(74.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(enabled = !isBaking) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedFilter = filter
                                            activeCustomFilterId = null
                                            activeCustomFilterName = null
                                            if (filter == PhotoFilter.ORIGINAL) {
                                                intensity = 1f
                                            }
                                        }
                                        .padding(vertical = 4.dp)
                                        .testTag("filter_preset_${filter.name.lowercase()}")
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary
                                            else Color.White.copy(alpha = 0.2f)
                                        ),
                                        color = Color(0xFF1F2530),
                                        modifier = Modifier.size(66.dp)
                                    ) {
                                        PulseMediaImage(
                                            imageBase64 = sourceBase64,
                                            contentDescription = "${filter.label} filter preview",
                                            contentScale = ContentScale.Crop,
                                            colorFilter = filter.toComposeColorFilter(1f),
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(if (isSelected) 2.dp else 0.dp)
                                                .clip(RoundedCornerShape(if (isSelected) 10.dp else 12.dp))
                                        )
                                    }
                                    Text(
                                        text = filter.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else Color.White.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    } else {
                        // Adjust tab: tool selector pills + live slider
                        val toolValue = adjustments.valueFor(selectedTool)
                        val percentValue = (toolValue * 100f).roundToInt()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = selectedTool.label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (percentValue > 0 && selectedTool.min < 0f) "+$percentValue" else "$percentValue",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (abs(toolValue) >= 0.005f) MaterialTheme.colorScheme.primary
                                        else Color.White.copy(alpha = 0.65f)
                                    )
                                    if (abs(toolValue) >= 0.005f) {
                                        TextButton(
                                            onClick = {
                                                adjustments = adjustments.withValue(selectedTool, 0f)
                                                activeCustomFilterId = null
                                                activeCustomFilterName = null
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.testTag("adjust_tool_reset_button")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.filter_action_reset),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.78f)
                                            )
                                        }
                                    }
                                }
                            }

                            Slider(
                                value = toolValue,
                                onValueChange = {
                                    adjustments = adjustments.withValue(selectedTool, it)
                                    activeCustomFilterId = null
                                    activeCustomFilterName = null
                                },
                                valueRange = selectedTool.min..selectedTool.max,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("adjust_value_slider")
                            )
                        }

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("photo_adjust_tool_strip")
                        ) {
                            items(PhotoAdjustmentTool.entries, key = { it.name }) { tool ->
                                val isSelected = selectedTool == tool
                                val isModified = abs(adjustments.valueFor(tool)) >= 0.005f
                                Surface(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedTool = tool
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                    else Color(0xFF1F2530),
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else Color.White.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("adjust_tool_${tool.name.lowercase()}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                    ) {
                                        Text(
                                            text = tool.label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.86f)
                                        )
                                        if (isModified) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showSaveDialog) {
                BackHandler { showSaveDialog = false }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.68f))
                        .clickable { showSaveDialog = false }
                        .padding(horizontal = 24.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF1A1F2B),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = false) {}
                            .testTag("save_custom_filter_dialog")
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.filter_save_dialog_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            OutlinedTextField(
                                value = savePresetName,
                                onValueChange = { if (it.length <= 24) savePresetName = it },
                                placeholder = { Text(stringResource(R.string.filter_save_dialog_hint)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("save_custom_filter_name_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { showSaveDialog = false }) {
                                    Text("Cancel", color = Color.White.copy(alpha = 0.78f))
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        val clean = savePresetName.trim()
                                        if (clean.isNotEmpty()) {
                                            val saved = SavedCustomFilter(
                                                name = clean,
                                                baseFilterName = selectedFilter.name,
                                                intensity = intensity,
                                                adjustments = adjustments
                                            )
                                            val updated = CustomPhotoFilterStore.save(context, saved)
                                            customFilters = updated
                                            activeCustomFilterId = updated.firstOrNull {
                                                it.name.equals(clean, ignoreCase = true)
                                            }?.id
                                            activeCustomFilterName = clean
                                            onCustomFiltersChanged(updated)
                                            showSaveDialog = false
                                            activeTab = StudioEditorTab.FILTERS
                                        }
                                    },
                                    enabled = savePresetName.trim().isNotEmpty(),
                                    modifier = Modifier.testTag("confirm_save_custom_filter_button")
                                ) {
                                    Text("Save")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioTabPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    hasDot: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
        else Color.White.copy(alpha = 0.08f),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.16f)
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f)
            )
            if (hasDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}
