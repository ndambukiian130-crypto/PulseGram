package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ImageUtils
import com.example.data.MessageDeliveryStatus
import com.example.data.PublicProfile
import com.example.data.StatusStory
import com.example.ui.theme.LocalPulseColors
import com.example.ui.theme.PulseAmber
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.PulseViolet
import com.example.ui.theme.StatusGradients
import com.example.ui.theme.StoryRingColors
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class StoryRingState {
    NONE, UNSEEN, VIEWED
}

fun avatarGradientForId(id: String): List<Color> {
    val palettes = listOf(
        listOf(Color(0xFF00A884), Color(0xFF005C4B)),
        listOf(Color(0xFFFF9F43), Color(0xFFEE5A24)),
        listOf(Color(0xFFFF3067), Color(0xFF833AB4)),
        listOf(Color(0xFF833AB4), Color(0xFF405DE6)),
        listOf(Color(0xFF11998E), Color(0xFF00A884))
    )
    if (id.isBlank()) return listOf(PulseEmerald, PulseViolet)
    val idx = abs(id.hashCode()) % palettes.size
    return palettes[idx]
}

@Composable
fun GhostIcon(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    Canvas(
        modifier = modifier.then(
            if (contentDescription != null) {
                Modifier.semantics { this.contentDescription = contentDescription }
            } else Modifier
        )
    ) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.18f, h * 0.88f)
            lineTo(w * 0.18f, h * 0.44f)
            cubicTo(w * 0.18f, h * 0.16f, w * 0.34f, h * 0.08f, w * 0.50f, h * 0.08f)
            cubicTo(w * 0.66f, h * 0.08f, w * 0.82f, h * 0.16f, w * 0.82f, h * 0.44f)
            lineTo(w * 0.82f, h * 0.88f)
            lineTo(w * 0.68f, h * 0.76f)
            lineTo(w * 0.50f, h * 0.88f)
            lineTo(w * 0.32f, h * 0.76f)
            close()
        }
        drawPath(path = path, color = tint)
        val eyeColor = if (tint.red + tint.green + tint.blue > 1.5f) Color(0xFF0E171D) else Color.White
        drawCircle(
            color = eyeColor,
            radius = w * 0.075f,
            center = Offset(w * 0.38f, h * 0.43f)
        )
        drawCircle(
            color = eyeColor,
            radius = w * 0.075f,
            center = Offset(w * 0.62f, h * 0.43f)
        )
        drawRoundRect(
            color = eyeColor,
            topLeft = Offset(w * 0.43f, h * 0.56f),
            size = Size(w * 0.14f, h * 0.06f),
            cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
        )
    }
}

@Composable
fun GhostToggleChip(
    ghostModeEnabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeBg = PulseViolet.copy(alpha = 0.22f)
    val inactiveBg = MaterialTheme.colorScheme.surfaceContainer
    val activeContent = PulseViolet
    val inactiveContent = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        onClick = { onToggle(!ghostModeEnabled) },
        shape = CircleShape,
        color = if (ghostModeEnabled) activeBg else inactiveBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (ghostModeEnabled) PulseViolet.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("ghost_mode_header_toggle")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GhostIcon(
                tint = if (ghostModeEnabled) activeContent else inactiveContent,
                modifier = Modifier.size(18.dp),
                contentDescription = if (ghostModeEnabled) "Ghost Mode On" else "Ghost Mode Off"
            )
            Text(
                text = if (ghostModeEnabled) "Ghost ON" else "Ghost",
                style = MaterialTheme.typography.labelLarge,
                color = if (ghostModeEnabled) activeContent else inactiveContent,
                fontWeight = if (ghostModeEnabled) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
fun PulseAvatar(
    name: String,
    colorSeed: String = name,
    avatarBase64: String = "",
    size: Dp = 48.dp,
    online: Boolean = false,
    isGroup: Boolean = false,
    ringState: StoryRingState = StoryRingState.NONE,
    modifier: Modifier = Modifier
) {
    val pulseColors = LocalPulseColors.current
    val initials = remember(name) {
        name.trim().split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifEmpty { "P" }
    }
    val decodedBitmap = remember(avatarBase64) {
        ImageUtils.decodeBase64Image(avatarBase64)
    }

    val ringModifier = when (ringState) {
        StoryRingState.UNSEEN -> Modifier
            .border(2.5.dp, Brush.sweepGradient(StoryRingColors), CircleShape)
            .padding(3.5.dp)
        StoryRingState.VIEWED -> Modifier
            .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
            .padding(3.dp)
        StoryRingState.NONE -> Modifier
    }

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(ringModifier)
                .clip(CircleShape)
                .background(Brush.linearGradient(avatarGradientForId(colorSeed))),
            contentAlignment = Alignment.Center
        ) {
            when {
                decodedBitmap != null -> {
                    Image(
                        bitmap = decodedBitmap,
                        contentDescription = "$name avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                isGroup -> {
                    Icon(
                        imageVector = Icons.Filled.Group,
                        contentDescription = "$name group",
                        tint = Color.White,
                        modifier = Modifier.size((size.value * 0.5f).dp)
                    )
                }
                else -> {
                    Text(
                        text = initials,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = (size.value * 0.36f).sp
                    )
                }
            }
        }

        if (online && !isGroup) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size((size.value * 0.28f).dp.coerceIn(10.dp, 16.dp))
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(pulseColors.onlineGreen)
            )
        }
    }
}

@Composable
fun PulseMediaImage(
    imageBase64: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    colorFilter: androidx.compose.ui.graphics.ColorFilter? = null
) {
    val decodedBitmap = remember(imageBase64) {
        ImageUtils.decodeBase64Image(imageBase64)
    }

    if (decodedBitmap != null) {
        Image(
            bitmap = decodedBitmap,
            contentDescription = contentDescription,
            contentScale = contentScale,
            colorFilter = colorFilter,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(
                Brush.linearGradient(listOf(PulseEmerald.copy(alpha = 0.2f), PulseCoral.copy(alpha = 0.2f)))
            ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Tap Gallery to select photo",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun StatusStrip(
    myName: String,
    myAvatarBase64: String,
    statuses: List<StatusStory>,
    directoryById: Map<String, PublicProfile>,
    currentUserId: String,
    onAddStatusClick: () -> Unit,
    onOpenAuthorStatuses: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val grouped = remember(statuses, currentUserId) {
        statuses.groupBy { it.authorId }
            .entries
            .sortedByDescending { (authorId, list) ->
                if (authorId == currentUserId) Long.MAX_VALUE
                else if (list.any { currentUserId !in it.viewerIds }) 1_000_000L
                else 0L
            }
    }
    val myStatuses = grouped.firstOrNull { it.key == currentUserId }?.value.orEmpty()
    val peerGroups = grouped.filter { it.key != currentUserId }

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "my_status") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(68.dp)
                    .clickable {
                        if (myStatuses.isNotEmpty()) onOpenAuthorStatuses(currentUserId)
                        else onAddStatusClick()
                    }
                    .testTag("my_status_item")
            ) {
                Box(modifier = Modifier.size(64.dp)) {
                    PulseAvatar(
                        name = myName,
                        colorSeed = currentUserId,
                        avatarBase64 = myAvatarBase64,
                        size = 64.dp,
                        ringState = if (myStatuses.isNotEmpty()) StoryRingState.VIEWED else StoryRingState.NONE
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(22.dp)
                            .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                            .clickable { onAddStatusClick() }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add status",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(3.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (myStatuses.isEmpty()) "Add story" else "Your story",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        items(peerGroups, key = { it.key }) { (authorId, authorStatuses) ->
            val first = authorStatuses.first()
            val liveProfile = directoryById[authorId]
            val authorName = liveProfile?.displayName?.ifBlank { first.authorName } ?: first.authorName
            val authorAvatar = liveProfile?.avatarBase64?.ifBlank { first.authorAvatarBase64 } ?: first.authorAvatarBase64
            val hasUnseen = authorStatuses.any { currentUserId !in it.viewerIds }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(68.dp)
                    .clickable { onOpenAuthorStatuses(authorId) }
            ) {
                PulseAvatar(
                    name = authorName,
                    colorSeed = authorId,
                    avatarBase64 = authorAvatar,
                    size = 64.dp,
                    ringState = if (hasUnseen) StoryRingState.UNSEEN else StoryRingState.VIEWED
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = authorName.substringBefore(" "),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasUnseen) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (hasUnseen) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun MessageStatusCheckmarks(
    status: String,
    forceSentOnly: Boolean = false,
    seenBy: Map<String, Long> = emptyMap(),
    senderId: String = "",
    modifier: Modifier = Modifier
) {
    val pulseColors = LocalPulseColors.current
    val hasOtherReader = seenBy.isNotEmpty() && (
        senderId.isBlank() || seenBy.keys.any { it != senderId }
    )
    val parsed = when {
        forceSentOnly -> MessageDeliveryStatus.SENT
        hasOtherReader -> MessageDeliveryStatus.SEEN
        else -> MessageDeliveryStatus.fromWire(status)
    }
    val isSeen = parsed == MessageDeliveryStatus.SEEN
    val iconTint by androidx.compose.animation.animateColorAsState(
        targetValue = if (isSeen) pulseColors.seenBlue else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 220),
        label = "receipt_tint"
    )
    val iconScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isSeen) 1.08f else 1f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = 0.55f,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
        ),
        label = "receipt_scale"
    )
    Icon(
        imageVector = if (parsed == MessageDeliveryStatus.SENT) Icons.Filled.Check else Icons.Filled.DoneAll,
        contentDescription = when (parsed) {
            MessageDeliveryStatus.SENT -> "Sent"
            MessageDeliveryStatus.DELIVERED -> "Delivered"
            MessageDeliveryStatus.SEEN -> "Read"
        },
        tint = iconTint,
        modifier = modifier
            .size(16.dp)
            .graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
            }
            .testTag("message_status_checkmark")
    )
}

@Composable
fun FullScreenImageLightbox(
    imageBase64: String,
    caption: String,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
        ) {
            ZoomableMediaSurface(
                resetKey = imageBase64.hashCode(),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            ) {
                PulseMediaImage(
                    imageBase64 = imageBase64,
                    contentDescription = caption.ifBlank { "Shared image preview" },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close preview",
                    tint = Color.White
                )
            }
            if (caption.isNotBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(20.dp)
                ) {
                    Text(
                        text = caption,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

fun formatTimeHHMM(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: Date()
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
}

fun formatRelativeTimestamp(timestamp: Timestamp?): String {
    val date = timestamp?.toDate() ?: return "Just now"
    val diffMs = (System.currentTimeMillis() - date.time).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    return when {
        mins < 1 -> "Just now"
        mins < 60 -> "${mins}m"
        mins < 1440 -> "${mins / 60}h"
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(date)
    }
}

fun gradientForIndex(index: Long): List<Color> {
    val idx = index.toInt().coerceIn(0, StatusGradients.lastIndex)
    return StatusGradients[idx]
}
