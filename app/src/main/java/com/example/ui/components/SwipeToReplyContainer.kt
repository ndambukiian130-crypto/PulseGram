package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Wraps a chat message bubble so swiping right with elastic resistance
 * reveals a reply icon, triggers a subtle haptic tick at threshold, and
 * invokes [onReply] upon release past the threshold before springing back.
 */
@Composable
fun SwipeToReplyContainer(
    enabled: Boolean,
    onReply: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (!enabled) {
        Box(modifier = modifier.fillMaxWidth()) {
            content()
        }
        return
    }

    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentOnReply by rememberUpdatedState(onReply)

    val thresholdPx = remember(density) { with(density) { 60.dp.toPx() } }
    val maxOffsetPx = remember(density) { with(density) { 88.dp.toPx() } }
    val offsetX = remember { Animatable(0f) }
    var triggeredHaptic by remember { mutableStateOf(false) }

    val progress = (offsetX.value / thresholdPx).coerceIn(0f, 1f)
    val isArmed = offsetX.value >= thresholdPx

    val badgeContainerColor by animateColorAsState(
        targetValue = if (isArmed) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        label = "swipe_reply_bg"
    )
    val badgeIconTint by animateColorAsState(
        targetValue = if (isArmed) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "swipe_reply_tint"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(thresholdPx, maxOffsetPx) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        triggeredHaptic = false
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        val current = offsetX.value
                        if (dragAmount > 0f || current > 0f) {
                            // Elastic resistance past threshold feels crisp like Telegram/Instagram DMs
                            val factor = if (current >= thresholdPx) 0.35f else 0.78f
                            val next = (current + dragAmount * factor).coerceIn(0f, maxOffsetPx)
                            if (next != current) {
                                change.consume()
                                scope.launch {
                                    offsetX.snapTo(next)
                                }
                                if (next >= thresholdPx && !triggeredHaptic) {
                                    triggeredHaptic = true
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                } else if (next < thresholdPx * 0.85f && triggeredHaptic) {
                                    triggeredHaptic = false
                                }
                            }
                        }
                    },
                    onDragEnd = {
                        val shouldReply = offsetX.value >= thresholdPx
                        triggeredHaptic = false
                        scope.launch {
                            offsetX.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = 0.72f,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        }
                        if (shouldReply) {
                            currentOnReply()
                        }
                    },
                    onDragCancel = {
                        triggeredHaptic = false
                        scope.launch {
                            offsetX.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = 0.75f,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        }
                    }
                )
            }
    ) {
        if (offsetX.value > 2f) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp)
                    .size(34.dp)
                    .scale(0.65f + 0.35f * progress)
                    .alpha(progress)
                    .background(badgeContainerColor, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Reply,
                    contentDescription = stringResource(R.string.swipe_to_reply_desc),
                    tint = badgeIconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
        ) {
            content()
        }
    }
}
