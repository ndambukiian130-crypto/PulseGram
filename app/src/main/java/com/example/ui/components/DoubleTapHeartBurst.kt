package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.PulseAmber
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseViolet
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Immutable
data class HeartBurstEvent(
    val id: Long,
    val offset: Offset,
    val tiltDeg: Float
)

@Composable
fun DoubleTapHeartBurstOverlay(
    bursts: List<HeartBurstEvent>,
    containerSize: IntSize,
    onBurstFinished: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        bursts.forEach { event ->
            SingleHeartBurst(
                event = event,
                containerSize = containerSize,
                onFinished = { onBurstFinished(event.id) }
            )
        }
    }
}

@Composable
private fun SingleHeartBurst(
    event: HeartBurstEvent,
    containerSize: IntSize,
    onFinished: () -> Unit
) {
    val scale = remember(event.id) { Animatable(0.18f) }
    val alpha = remember(event.id) { Animatable(0f) }
    val rotation = remember(event.id) { Animatable(event.tiltDeg) }
    val floatY = remember(event.id) { Animatable(0f) }
    val particleProgress = remember(event.id) { Animatable(0f) }

    LaunchedEffect(event.id) {
        coroutineScope {
            launch {
                alpha.animateTo(1f, tween(durationMillis = 80, easing = FastOutSlowInEasing))
            }
            launch {
                scale.animateTo(
                    targetValue = 1.18f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
                scale.animateTo(
                    targetValue = 0.96f,
                    animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)
                )
            }
            launch {
                rotation.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
            launch {
                particleProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
                )
            }
        }
        delay(140L)
        coroutineScope {
            launch {
                floatY.animateTo(
                    targetValue = -30f,
                    animationSpec = tween(durationMillis = 240, easing = FastOutLinearInEasing)
                )
            }
            launch {
                scale.animateTo(
                    targetValue = 1.12f,
                    animationSpec = tween(durationMillis = 240, easing = FastOutLinearInEasing)
                )
            }
            launch {
                alpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutLinearInEasing)
                )
            }
        }
        onFinished()
    }

    val density = LocalDensity.current
    val overlayDp = 152.dp
    val overlayPx = with(density) { overlayDp.toPx() }
    val halfPx = overlayPx / 2f

    val safeX = if (containerSize.width > overlayPx.toInt()) {
        (event.offset.x - halfPx).coerceIn(0f, containerSize.width - overlayPx)
    } else {
        ((containerSize.width - overlayPx) / 2f)
    }
    val safeY = if (containerSize.height > overlayPx.toInt()) {
        (event.offset.y - halfPx).coerceIn(0f, containerSize.height - overlayPx)
    } else {
        ((containerSize.height - overlayPx) / 2f)
    }

    val liftPx = with(density) { floatY.value.dp.toPx() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .offset { IntOffset(safeX.roundToInt(), safeY.roundToInt()) }
            .size(overlayDp)
            .graphicsLayer {
                translationY = liftPx
                this.alpha = alpha.value
            }
            .testTag("double_tap_heart_burst")
    ) {
        val burstFraction = particleProgress.value
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension * 0.46f

            // Soft radial pulse glow
            if (burstFraction > 0.02f && burstFraction < 0.98f) {
                val haloRadius = maxR * (0.4f + 0.6f * burstFraction)
                val haloAlpha = (1f - burstFraction) * 0.36f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            PulseCoral.copy(alpha = haloAlpha),
                            PulseViolet.copy(alpha = haloAlpha * 0.45f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = haloRadius
                    ),
                    radius = haloRadius,
                    center = center
                )
                drawCircle(
                    color = Color.White.copy(alpha = (1f - burstFraction) * 0.45f),
                    radius = maxR * (0.28f + 0.56f * burstFraction),
                    center = center,
                    style = Stroke(width = (3f * (1f - burstFraction)).coerceAtLeast(0.5f))
                )
            }

            // Radial celebratory spark dots
            val particleColors = listOf(PulseCoral, PulseAmber, Color.White, PulseViolet, PulseCoral, PulseAmber)
            val count = particleColors.size
            for (i in 0 until count) {
                val angle = (2.0 * PI * i / count) - (PI / 6.0)
                val travel = maxR * (0.28f + 0.68f * burstFraction)
                val dotCenter = Offset(
                    x = center.x + (cos(angle) * travel).toFloat(),
                    y = center.y + (sin(angle) * travel).toFloat()
                )
                val dotAlpha = ((1f - burstFraction) * 1.15f).coerceIn(0f, 1f)
                val dotRadius = (5.dp.toPx() * (1f - burstFraction * 0.65f)).coerceAtLeast(1f)
                drawCircle(
                    color = particleColors[i].copy(alpha = dotAlpha),
                    radius = dotRadius,
                    center = dotCenter
                )
            }
        }

        // Subtle luminous backdrop shadow heart so foreground heart pops on any photo
        Icon(
            imageVector = Icons.Filled.Favorite,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.45f),
            modifier = Modifier
                .size(102.dp)
                .graphicsLayer {
                    scaleX = scale.value * 1.05f
                    scaleY = scale.value * 1.05f
                    rotationZ = rotation.value
                }
        )

        Icon(
            imageVector = Icons.Filled.Favorite,
            contentDescription = null,
            tint = PulseCoral,
            modifier = Modifier
                .size(96.dp)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    rotationZ = rotation.value
                }
        )
    }
}
