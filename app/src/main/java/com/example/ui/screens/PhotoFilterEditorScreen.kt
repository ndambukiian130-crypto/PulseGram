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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ImagePreset
import com.example.data.ImageUtils
import com.example.data.PhotoFilter
import com.example.ui.components.PulseMediaImage
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Full-screen studio-style photo filter selection screen shown before posting a new
 * picture to the photo feed. Provides real-time ColorMatrix previews, an intensity
 * slider, hold-to-compare original, and bakes the selected effect into the image.
 */
@Composable
fun PhotoFilterEditorScreen(
    sourceBase64: String,
    initialFilter: PhotoFilter = PhotoFilter.ORIGINAL,
    initialIntensity: Float = 1f,
    onCancel: () -> Unit,
    onApplyFilter: (filteredBase64: String, filter: PhotoFilter, intensity: Float) -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    var selectedFilter by remember(sourceBase64) { mutableStateOf(initialFilter) }
    var intensity by remember(sourceBase64) { mutableFloatStateOf(initialIntensity.coerceIn(0f, 1f)) }
    var isComparingOriginal by remember { mutableStateOf(false) }
    var isBaking by remember { mutableStateOf(false) }

    val activeColorFilter = remember(selectedFilter, intensity, isComparingOriginal) {
        if (isComparingOriginal) null else selectedFilter.toComposeColorFilter(intensity)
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
                        .padding(horizontal = 12.dp, vertical = 10.dp),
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
                            contentDescription = "Back to post editor",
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
                            text = "Photo Filters",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }

                    Button(
                        onClick = {
                            if (isBaking) return@Button
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (selectedFilter == PhotoFilter.ORIGINAL || intensity <= 0.01f) {
                                onApplyFilter(sourceBase64, PhotoFilter.ORIGINAL, 1f)
                            } else {
                                isBaking = true
                                scope.launch {
                                    val baked = ImageUtils.applyColorMatrixToBase64(
                                        sourceBase64 = sourceBase64,
                                        matrixValues = selectedFilter.matrixValues(intensity),
                                        preset = ImagePreset.POST_PHOTO
                                    ) ?: sourceBase64
                                    isBaking = false
                                    onApplyFilter(baked, selectedFilter, intensity)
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
                            Text("Apply", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Live filtered photo canvas
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 5f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xFF1A1F28))
                            .pointerInput(selectedFilter) {
                                detectTapGestures(
                                    onPress = {
                                        if (selectedFilter != PhotoFilter.ORIGINAL) {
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

                        // Active effect pill overlay
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.56f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (isComparingOriginal) {
                                        "Original"
                                    } else if (selectedFilter == PhotoFilter.ORIGINAL) {
                                        "Original"
                                    } else {
                                        "${selectedFilter.label} • ${(intensity * 100).roundToInt()}%"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                            }
                        }

                        // Hold-to-compare hint when a filter is active
                        androidx.compose.animation.AnimatedVisibility(
                            visible = selectedFilter != PhotoFilter.ORIGINAL,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.54f),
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
                                        text = if (isComparingOriginal) "Showing Original" else "Hold to compare",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.92f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom controls: intensity slider + preset thumbnail strip
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF141821))
                        .padding(top = 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "${(intensity * 100).roundToInt()}%",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    TextButton(
                                        onClick = {
                                            selectedFilter = PhotoFilter.ORIGINAL
                                            intensity = 1f
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("filter_reset_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = "Reset filter",
                                            tint = Color.White.copy(alpha = 0.72f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "Reset",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.72f)
                                        )
                                    }
                                }
                            }
                            Slider(
                                value = intensity,
                                onValueChange = { intensity = it },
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
                        text = selectedFilter.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.62f),
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("photo_filter_strip")
                    ) {
                        items(PhotoFilter.entries, key = { it.name }) { filter ->
                            val isSelected = selectedFilter == filter
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .width(74.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(enabled = !isBaking) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedFilter = filter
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
                }
            }
        }
    }
}
