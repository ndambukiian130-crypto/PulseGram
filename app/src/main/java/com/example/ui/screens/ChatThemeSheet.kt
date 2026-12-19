package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ChatThemeConfig
import com.example.data.ImagePreset
import com.example.data.ImageUtils
import com.example.ui.theme.ChatTagColors
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkOutgoingBubble
import com.example.ui.theme.LightBackground
import com.example.ui.theme.LightOutgoingBubble
import com.example.ui.theme.LocalPulseColors
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.PulseAmber
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.PulseEmeraldDeep
import com.example.ui.theme.PulseViolet
import com.example.ui.theme.SeenBlue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ChatAccentPreset(
    val name: String,
    val color: Color
)

data class ChatWallpaperPreset(
    val name: String,
    val pattern: WallpaperPattern
)

enum class WallpaperPattern {
    NONE,
    AURORA,
    WAVES,
    DOTS,
    GRID,
    RINGS,
    DIAGONAL,
    STARLIGHT
}

val CHAT_ACCENT_PRESETS: List<ChatAccentPreset> = listOf(
    ChatAccentPreset("Emerald", PulseEmerald),
    ChatAccentPreset("Ocean", SeenBlue),
    ChatAccentPreset("Violet", PulseViolet),
    ChatAccentPreset("Amber", PulseAmber),
    ChatAccentPreset("Coral", PulseCoral),
    ChatAccentPreset("Mint", OnlineGreen)
)

val CHAT_WALLPAPER_PRESETS: List<ChatWallpaperPreset> = listOf(
    ChatWallpaperPreset("Default", WallpaperPattern.NONE),
    ChatWallpaperPreset("Aurora", WallpaperPattern.AURORA),
    ChatWallpaperPreset("Ocean", WallpaperPattern.WAVES),
    ChatWallpaperPreset("Dots", WallpaperPattern.DOTS),
    ChatWallpaperPreset("Grid", WallpaperPattern.GRID),
    ChatWallpaperPreset("Rings", WallpaperPattern.RINGS),
    ChatWallpaperPreset("Diagonal", WallpaperPattern.DIAGONAL),
    ChatWallpaperPreset("Stars", WallpaperPattern.STARLIGHT)
)

fun chatAccentColor(accentIndex: Int): Color =
    ChatTagColors[accentIndex.coerceIn(0, ChatTagColors.lastIndex)]

fun chatOutgoingBubbleColor(accentIndex: Int, isDark: Boolean): Color {
    val safeIndex = accentIndex.coerceIn(0, CHAT_ACCENT_PRESETS.lastIndex)
    if (safeIndex == 0) {
        return if (isDark) DarkOutgoingBubble else LightOutgoingBubble
    }
    val accent = chatAccentColor(safeIndex)
    return if (isDark) {
        lerp(DarkBackground, accent, 0.42f)
    } else {
        lerp(LightOutgoingBubble, accent, 0.28f)
    }
}

private fun wallpaperColorsFor(index: Int, isDark: Boolean): List<Color> {
    val base = if (isDark) DarkBackground else LightBackground
    return when (index.coerceIn(0, CHAT_WALLPAPER_PRESETS.lastIndex)) {
        1 -> if (isDark) {
            listOf(lerp(base, PulseEmeraldDeep, 0.36f), lerp(base, PulseViolet, 0.28f), base)
        } else {
            listOf(lerp(base, PulseEmerald, 0.14f), lerp(base, PulseViolet, 0.10f), base)
        }
        2 -> if (isDark) {
            listOf(lerp(base, SeenBlue, 0.28f), lerp(base, PulseEmeraldDeep, 0.22f), base)
        } else {
            listOf(lerp(base, SeenBlue, 0.16f), lerp(base, PulseEmerald, 0.08f), base)
        }
        3 -> if (isDark) {
            listOf(lerp(base, PulseEmeraldDeep, 0.18f), base)
        } else {
            listOf(lerp(base, PulseEmerald, 0.08f), base)
        }
        4 -> if (isDark) {
            listOf(lerp(base, SeenBlue, 0.16f), base)
        } else {
            listOf(lerp(base, SeenBlue, 0.09f), base)
        }
        5 -> if (isDark) {
            listOf(lerp(base, PulseViolet, 0.24f), lerp(base, PulseCoral, 0.16f), base)
        } else {
            listOf(lerp(base, PulseViolet, 0.10f), lerp(base, PulseCoral, 0.08f), base)
        }
        6 -> if (isDark) {
            listOf(lerp(base, PulseAmber, 0.20f), lerp(base, PulseCoral, 0.14f), base)
        } else {
            listOf(lerp(base, PulseAmber, 0.14f), lerp(base, PulseCoral, 0.06f), base)
        }
        7 -> if (isDark) {
            listOf(lerp(base, PulseViolet, 0.30f), base, lerp(base, SeenBlue, 0.20f))
        } else {
            listOf(lerp(base, SeenBlue, 0.14f), lerp(base, PulseViolet, 0.08f), base)
        }
        else -> listOf(base, base)
    }
}

private fun wallpaperFileFor(context: Context, chatId: String): File {
    val safeName = chatId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80)
    val dir = File(context.filesDir, "chat_wallpapers")
    if (!dir.exists()) dir.mkdirs()
    return File(dir, "$safeName.jpg")
}

private suspend fun saveCustomWallpaperFile(context: Context, chatId: String, uri: Uri): Boolean =
    withContext(Dispatchers.IO) {
        try {
            val base64 = ImageUtils.compressUriToBase64(context, uri, ImagePreset.BANNER)
                ?: return@withContext false
            val bytes = Base64.decode(base64, Base64.NO_WRAP)
            wallpaperFileFor(context, chatId).writeBytes(bytes)
            true
        } catch (_: Exception) {
            false
        }
    }

private suspend fun loadCustomWallpaperBitmap(context: Context, chatId: String): Bitmap? =
    withContext(Dispatchers.IO) {
        try {
            val file = wallpaperFileFor(context, chatId)
            if (!file.exists()) return@withContext null
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (_: Exception) {
            null
        }
    }

private fun deleteCustomWallpaperFile(context: Context, chatId: String) {
    try {
        val file = wallpaperFileFor(context, chatId)
        if (file.exists()) file.delete()
    } catch (_: Exception) {
    }
}

@Composable
fun ChatWallpaperBackground(
    chatId: String,
    config: ChatThemeConfig,
    isDark: Boolean,
    photoRevision: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var customBitmap by remember(chatId, config.useCustomPhoto, photoRevision) {
        mutableStateOf<Bitmap?>(null)
    }
    LaunchedEffect(chatId, config.useCustomPhoto, photoRevision) {
        customBitmap = if (config.useCustomPhoto && chatId.isNotBlank()) {
            loadCustomWallpaperBitmap(context, chatId)
        } else {
            null
        }
    }

    val preset = CHAT_WALLPAPER_PRESETS[config.wallpaperIndex.coerceIn(0, CHAT_WALLPAPER_PRESETS.lastIndex)]
    val colors = wallpaperColorsFor(config.wallpaperIndex, isDark)
    val patternTint = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.055f)

    Box(modifier = modifier) {
        val bmp = customBitmap
        if (config.useCustomPhoto && bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (isDark) Color.Black.copy(alpha = 0.45f)
                        else Color.White.copy(alpha = 0.42f)
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(colors))
            )
            if (preset.pattern != WallpaperPattern.NONE) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    when (preset.pattern) {
                        WallpaperPattern.DOTS -> {
                            val step = 30.dp.toPx()
                            var y = step * 0.5f
                            while (y < h) {
                                var x = step * 0.5f
                                while (x < w) {
                                    drawCircle(
                                        color = patternTint,
                                        radius = 2.dp.toPx(),
                                        center = Offset(x, y)
                                    )
                                    x += step
                                }
                                y += step
                            }
                        }
                        WallpaperPattern.GRID -> {
                            val step = 32.dp.toPx()
                            var x = step
                            while (x < w) {
                                drawLine(patternTint, Offset(x, 0f), Offset(x, h), strokeWidth = 1.dp.toPx())
                                x += step
                            }
                            var y = step
                            while (y < h) {
                                drawLine(patternTint, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                                y += step
                            }
                        }
                        WallpaperPattern.RINGS -> {
                            val maxR = maxOf(w, h) * 0.8f
                            var r = 48.dp.toPx()
                            while (r < maxR) {
                                drawCircle(
                                    color = patternTint,
                                    radius = r,
                                    center = Offset(w * 0.82f, h * 0.18f),
                                    style = Stroke(width = 1.5.dp.toPx())
                                )
                                r += 56.dp.toPx()
                            }
                        }
                        WallpaperPattern.DIAGONAL -> {
                            val step = 28.dp.toPx()
                            var startX = -h
                            while (startX < w + h) {
                                drawLine(
                                    color = patternTint,
                                    start = Offset(startX, 0f),
                                    end = Offset(startX + h, h),
                                    strokeWidth = 1.5.dp.toPx()
                                )
                                startX += step
                            }
                        }
                        WallpaperPattern.WAVES -> {
                            val spacing = 52.dp.toPx()
                            var cy = spacing
                            while (cy < h + spacing) {
                                drawCircle(
                                    color = patternTint,
                                    radius = w * 0.65f,
                                    center = Offset(w * 0.5f, cy + w * 0.52f),
                                    style = Stroke(width = 2.dp.toPx())
                                )
                                cy += spacing
                            }
                        }
                        WallpaperPattern.AURORA -> {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(PulseEmerald.copy(alpha = if (isDark) 0.16f else 0.11f), Color.Transparent),
                                    center = Offset(w * 0.18f, h * 0.25f),
                                    radius = w * 0.65f
                                ),
                                radius = w * 0.65f,
                                center = Offset(w * 0.18f, h * 0.25f)
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(PulseViolet.copy(alpha = if (isDark) 0.18f else 0.09f), Color.Transparent),
                                    center = Offset(w * 0.85f, h * 0.72f),
                                    radius = w * 0.7f
                                ),
                                radius = w * 0.7f,
                                center = Offset(w * 0.85f, h * 0.72f)
                            )
                        }
                        WallpaperPattern.STARLIGHT -> {
                            val starPositions = listOf(
                                0.12f to 0.08f, 0.34f to 0.14f, 0.68f to 0.10f, 0.88f to 0.19f,
                                0.22f to 0.31f, 0.54f to 0.28f, 0.79f to 0.39f, 0.08f to 0.48f,
                                0.42f to 0.52f, 0.66f to 0.58f, 0.91f to 0.66f, 0.18f to 0.74f,
                                0.49f to 0.79f, 0.76f to 0.86f, 0.29f to 0.91f, 0.85f to 0.94f
                            )
                            val starTint = if (isDark) Color.White.copy(alpha = 0.22f) else PulseViolet.copy(alpha = 0.18f)
                            starPositions.forEachIndexed { i, (fx, fy) ->
                                drawCircle(
                                    color = starTint,
                                    radius = if (i % 3 == 0) 3.dp.toPx() else 1.8.dp.toPx(),
                                    center = Offset(w * fx, h * fy)
                                )
                            }
                        }
                        WallpaperPattern.NONE -> Unit
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatThemeSheet(
    chatId: String,
    chatTitle: String,
    currentConfig: ChatThemeConfig,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onApplyTheme: (ChatThemeConfig?, photoRevisionBump: Boolean) -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pulseColors = LocalPulseColors.current

    var selectedAccent by remember(currentConfig) { mutableIntStateOf(currentConfig.accentIndex.coerceIn(0, 5)) }
    var selectedWallpaper by remember(currentConfig) { mutableIntStateOf(currentConfig.wallpaperIndex.coerceIn(0, 7)) }
    var useCustomPhoto by remember(currentConfig) { mutableStateOf(currentConfig.useCustomPhoto) }
    var localPhotoRev by remember { mutableIntStateOf(0) }
    var photoUpdated by remember { mutableStateOf(false) }

    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = saveCustomWallpaperFile(context, chatId, uri)
                if (saved) {
                    useCustomPhoto = true
                    photoUpdated = true
                    localPhotoRev++
                } else {
                    onToast("Could not load selected wallpaper photo")
                }
            }
        }
    }

    val previewConfig = ChatThemeConfig(
        accentIndex = selectedAccent,
        wallpaperIndex = selectedWallpaper,
        useCustomPhoto = useCustomPhoto
    )
    val previewAccent = chatAccentColor(selectedAccent)
    val previewOutgoing = chatOutgoingBubbleColor(selectedAccent, isDark)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Theme & wallpaper",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Customize $chatTitle privately for your device",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Live mini conversation preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                ChatWallpaperBackground(
                    chatId = chatId,
                    config = previewConfig,
                    isDark = isDark,
                    photoRevision = localPhotoRev,
                    modifier = Modifier.fillMaxSize()
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomEnd = 14.dp, bottomStart = 4.dp),
                        color = pulseColors.incomingBubble,
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = "How does this wallpaper look?",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 4.dp),
                        color = previewOutgoing,
                        border = BorderStroke(0.6.dp, previewAccent.copy(alpha = 0.35f)),
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(
                            text = "Clean and super readable ✨",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "Theme color",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                CHAT_ACCENT_PRESETS.forEachIndexed { idx, preset ->
                    val isSelected = selectedAccent == idx
                    Surface(
                        shape = CircleShape,
                        color = preset.color,
                        border = BorderStroke(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface
                            else Color.Transparent
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .semantics { contentDescription = "${preset.name} theme color" }
                            .clickable { selectedAccent = idx }
                            .testTag("chat_accent_swatch_$idx")
                    ) {
                        if (isSelected) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Wallpaper",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedButton(
                    onClick = {
                        wallpaperPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("pick_custom_wallpaper_button")
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Custom photo", style = MaterialTheme.typography.labelMedium)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(CHAT_WALLPAPER_PRESETS) { idx, preset ->
                    val isSelected = !useCustomPhoto && selectedWallpaper == idx
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                useCustomPhoto = false
                                selectedWallpaper = idx
                            }
                            .testTag("chat_wallpaper_preset_$idx")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 68.dp, height = 84.dp)
                                .clip(RoundedCornerShape(14.dp))
                        ) {
                            ChatWallpaperBackground(
                                chatId = "",
                                config = ChatThemeConfig(accentIndex = selectedAccent, wallpaperIndex = idx, useCustomPhoto = false),
                                isDark = isDark,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                color = Color.Transparent,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) previewAccent
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                if (isSelected) {
                                    Box(
                                        contentAlignment = Alignment.TopEnd,
                                        modifier = Modifier.padding(6.dp)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = previewAccent,
                                            modifier = Modifier.size(20.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = preset.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) previewAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        deleteCustomWallpaperFile(context, chatId)
                        onApplyTheme(null, true)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reset_chat_theme_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reset")
                }
                Button(
                    onClick = {
                        if (!useCustomPhoto) {
                            deleteCustomWallpaperFile(context, chatId)
                        }
                        onApplyTheme(
                            ChatThemeConfig(
                                accentIndex = selectedAccent,
                                wallpaperIndex = selectedWallpaper,
                                useCustomPhoto = useCustomPhoto
                            ),
                            photoUpdated
                        )
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("apply_chat_theme_button")
                ) {
                    Text("Apply theme")
                }
            }
        }
    }
}
