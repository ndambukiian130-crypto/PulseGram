package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PhotoFilter
import com.example.data.SavedCustomFilter
import com.example.data.buildCombinedComposeColorFilter
import kotlin.math.max

/**
 * Draws a radial dark vignette overlay matching the exact stops baked by
 * [com.example.data.ImageUtils.applyColorMatrixAndVignetteToBase64].
 */
@Composable
fun PhotoVignetteOverlay(
    strength: Float,
    modifier: Modifier = Modifier
) {
    val clamped = strength.coerceIn(0f, 1f)
    if (clamped < 0.005f) return
    val outerAlpha = (clamped * 0.78f).coerceIn(0f, 0.86f)
    val midAlpha = outerAlpha * 0.35f
    Canvas(modifier = modifier) {
        val radius = max(size.width, size.height) * 0.72f
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        drawRect(
            brush = Brush.radialGradient(
                0.35f to Color.Transparent,
                0.72f to Color.Black.copy(alpha = midAlpha),
                1f to Color.Black.copy(alpha = outerAlpha),
                center = center,
                radius = radius
            )
        )
    }
}

/**
 * Small translucent pill indicating the currently active filter or custom look.
 */
@Composable
fun ActiveFilterBadgePill(
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Compact horizontal filter strip shared by both the Feed post composer and Story creator.
 * Includes a Studio shortcut tile, saved user presets, and all curated Instagram-like filters.
 */
@Composable
fun QuickPhotoFilterStrip(
    sourceBase64: String,
    selectedFilter: PhotoFilter,
    selectedCustomFilterId: String?,
    customFilters: List<SavedCustomFilter>,
    darkSurface: Boolean,
    testTagPrefix: String,
    onSelectFilter: (PhotoFilter) -> Unit,
    onSelectCustomFilter: (SavedCustomFilter) -> Unit,
    onOpenStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val idleTextColor = if (darkSurface) {
        Color.White.copy(alpha = 0.84f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val idleBorderColor = if (darkSurface) {
        Color.White.copy(alpha = 0.24f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    }
    val tileSurfaceColor = if (darkSurface) {
        Color.Black.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_quick_filter_strip")
    ) {
        item(key = "open_studio_tile") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .width(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenStudio()
                    }
                    .padding(vertical = 2.dp)
                    .testTag("${testTagPrefix}_open_studio_tile")
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = tileSurfaceColor,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                    modifier = Modifier.size(50.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = stringResource(R.string.filter_add_or_edit_studio),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.filter_add_or_edit_studio),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        items(customFilters, key = { "custom_${it.id}" }) { saved ->
            val isSelected = selectedCustomFilterId == saved.id
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .width(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectCustomFilter(saved)
                    }
                    .padding(vertical = 2.dp)
                    .testTag("${testTagPrefix}_custom_filter_${saved.id}")
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        width = if (isSelected) 2.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else idleBorderColor
                    ),
                    color = tileSurfaceColor,
                    modifier = Modifier.size(50.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PulseMediaImage(
                            imageBase64 = sourceBase64,
                            contentDescription = "${saved.name} custom filter",
                            contentScale = ContentScale.Crop,
                            colorFilter = buildCombinedComposeColorFilter(
                                filter = saved.baseFilter,
                                intensity = saved.intensity,
                                adjustments = saved.adjustments
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(if (isSelected) 2.dp else 0.dp)
                                .clip(RoundedCornerShape(if (isSelected) 8.dp else 10.dp))
                        )
                        PhotoVignetteOverlay(
                            strength = saved.adjustments.vignette,
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .size(14.dp)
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
                    color = if (isSelected) MaterialTheme.colorScheme.primary else idleTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        items(PhotoFilter.entries, key = { it.name }) { filter ->
            val isSelected = selectedCustomFilterId == null && selectedFilter == filter
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .width(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectFilter(filter)
                    }
                    .padding(vertical = 2.dp)
                    .testTag("${testTagPrefix}_filter_${filter.name.lowercase()}")
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        width = if (isSelected) 2.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else idleBorderColor
                    ),
                    color = tileSurfaceColor,
                    modifier = Modifier.size(50.dp)
                ) {
                    PulseMediaImage(
                        imageBase64 = sourceBase64,
                        contentDescription = "${filter.label} filter preview",
                        contentScale = ContentScale.Crop,
                        colorFilter = filter.toComposeColorFilter(1f),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(if (isSelected) 2.dp else 0.dp)
                            .clip(RoundedCornerShape(if (isSelected) 8.dp else 10.dp))
                    )
                }
                Text(
                    text = filter.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else idleTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
