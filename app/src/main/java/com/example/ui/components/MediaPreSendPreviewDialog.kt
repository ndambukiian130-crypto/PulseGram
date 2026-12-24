package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.FileAttachmentUtils
import com.example.data.MediaBudget
import com.example.data.PhotoAdjustments
import com.example.data.PhotoFilter
import com.example.data.PreparedFileAttachment
import com.example.data.SavedCustomFilter
import com.example.data.buildCombinedComposeColorFilter
import com.example.data.formatFilterBadgeLabel
import com.example.data.hasActivePhotoEdits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

private const val MAX_TEXT_PREVIEW_BYTES = 24 * 1024
private const val MIN_ZOOM = 1f
private const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f

sealed interface PreSendPreviewTarget {
    data class ImagePreview(
        val imageBase64: String,
        val title: String,
        val subtitle: String = "",
        val sendLabel: String,
        val showFilters: Boolean = true,
        val initialCaption: String = "",
        val captionPlaceholder: String = "",
        val replyPreview: String? = null,
        val selectedFilter: PhotoFilter = PhotoFilter.ORIGINAL,
        val selectedIntensity: Float = 1f,
        val selectedAdjustments: PhotoAdjustments = PhotoAdjustments.NEUTRAL,
        val selectedCustomFilterId: String? = null,
        val selectedCustomFilterName: String? = null,
        val customFilters: List<SavedCustomFilter> = emptyList(),
        val onSelectFilter: (PhotoFilter) -> Unit = {},
        val onSelectCustomFilter: (SavedCustomFilter) -> Unit = {},
        val onOpenStudio: (() -> Unit)? = null,
        val isSending: Boolean = false
    ) : PreSendPreviewTarget

    data class DocumentPreview(
        val attachment: PreparedFileAttachment,
        val sendLabel: String,
        val initialCaption: String = "",
        val captionPlaceholder: String = "",
        val replyPreview: String? = null,
        val isSending: Boolean = false
    ) : PreSendPreviewTarget
}

/**
 * Reusable pinch-to-zoom, pan (clamped to viewport bounds), and double-tap zoom container.
 * Uses [rememberTransformableState] with pan disabled at 1x scale so inner vertical scrolling
 * works normally until the user zooms in.
 */
@Composable
fun ZoomableMediaSurface(
    modifier: Modifier = Modifier,
    resetKey: Any? = Unit,
    showResetChip: Boolean = true,
    content: @Composable () -> Unit
) {
    var targetScale by remember(resetKey) { mutableFloatStateOf(MIN_ZOOM) }
    var offset by remember(resetKey) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var animateScale by remember(resetKey) { mutableStateOf(false) }

    val renderedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = if (animateScale) 180 else 0),
        label = "zoomable_scale"
    )

    fun clampOffset(raw: Offset, scale: Float): Offset {
        if (scale <= 1.01f || containerSize.width <= 0 || containerSize.height <= 0) {
            return Offset.Zero
        }
        val maxX = ((containerSize.width * (scale - 1f)) * 0.5f).coerceAtLeast(0f)
        val maxY = ((containerSize.height * (scale - 1f)) * 0.5f).coerceAtLeast(0f)
        return Offset(
            x = raw.x.coerceIn(-maxX, maxX),
            y = raw.y.coerceIn(-maxY, maxY)
        )
    }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        animateScale = false
        val nextScale = (targetScale * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val nextOffset = if (nextScale <= 1.01f) {
            Offset.Zero
        } else {
            clampOffset(offset + panChange, nextScale)
        }
        targetScale = nextScale
        offset = nextOffset
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { containerSize = it }
            .pointerInput(resetKey) {
                detectTapGestures(
                    onDoubleTap = {
                        animateScale = true
                        if (targetScale > 1.2f) {
                            targetScale = MIN_ZOOM
                            offset = Offset.Zero
                        } else {
                            targetScale = DOUBLE_TAP_ZOOM
                            offset = Offset.Zero
                        }
                    }
                )
            }
            .transformable(
                state = transformState,
                canPan = { targetScale > 1.01f }
            )
            .testTag("zoomable_media_surface")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = renderedScale
                    scaleY = renderedScale
                    translationX = offset.x
                    translationY = offset.y
                }
        ) {
            content()
        }

        AnimatedVisibility(
            visible = showResetChip && targetScale > 1.05f,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
        ) {
            Surface(
                onClick = {
                    animateScale = true
                    targetScale = MIN_ZOOM
                    offset = Offset.Zero
                },
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("preview_reset_zoom_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(
                            R.string.preview_zoom_reset,
                            (targetScale * 100f).roundToInt()
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White
                    )
                }
            }
        }
    }
}

/**
 * Full-screen zoomable pre-send preview viewer shared by Chat (photos & documents/PDF/text/files)
 * and Status creation (zoomable photo preview with live Instagram-style filters).
 */
@Composable
fun MediaPreSendPreviewDialog(
    target: PreSendPreviewTarget,
    onDismiss: () -> Unit,
    onSend: (caption: String) -> Unit,
    onCaptionChange: ((String) -> Unit)? = null
) {
    val initialCaption = when (target) {
        is PreSendPreviewTarget.ImagePreview -> target.initialCaption
        is PreSendPreviewTarget.DocumentPreview -> target.initialCaption
    }
    var caption by remember(target is PreSendPreviewTarget.ImagePreview) {
        mutableStateOf(initialCaption)
    }
    var filtersExpanded by remember {
        mutableStateOf(target is PreSendPreviewTarget.ImagePreview && target.showFilters)
    }

    // Keep caption synced if caller updates it before opening a different item
    val contentKey = when (target) {
        is PreSendPreviewTarget.ImagePreview -> "img_${target.imageBase64.hashCode()}"
        is PreSendPreviewTarget.DocumentPreview -> "doc_${target.attachment.fileName}_${target.attachment.fileSize}"
    }
    LaunchedEffect(contentKey) {
        caption = initialCaption
    }

    val title = when (target) {
        is PreSendPreviewTarget.ImagePreview -> target.title
        is PreSendPreviewTarget.DocumentPreview -> target.attachment.fileName.ifBlank {
            stringResource(R.string.preview_document_title)
        }
    }
    val subtitle = when (target) {
        is PreSendPreviewTarget.ImagePreview -> target.subtitle.ifBlank {
            stringResource(R.string.preview_pinch_hint)
        }
        is PreSendPreviewTarget.DocumentPreview -> {
            val sizeLabel = FileAttachmentUtils.formatFileSize(target.attachment.fileSize)
            val capLabel = FileAttachmentUtils.formatFileSize(MediaBudget.MAX_FILE_RAW_BYTES.toLong())
            "${target.attachment.messageType.uppercase(Locale.ROOT)} • $sizeLabel / $capLabel"
        }
    }
    val replyPreview = when (target) {
        is PreSendPreviewTarget.ImagePreview -> target.replyPreview
        is PreSendPreviewTarget.DocumentPreview -> target.replyPreview
    }
    val sendLabel = when (target) {
        is PreSendPreviewTarget.ImagePreview -> target.sendLabel
        is PreSendPreviewTarget.DocumentPreview -> target.sendLabel
    }
    val cancelLabel = when (target) {
        is PreSendPreviewTarget.ImagePreview -> stringResource(R.string.preview_cancel_action)
        is PreSendPreviewTarget.DocumentPreview -> stringResource(R.string.preview_discard_action)
    }
    val isSending = when (target) {
        is PreSendPreviewTarget.ImagePreview -> target.isSending
        is PreSendPreviewTarget.DocumentPreview -> target.isSending
    }
    val captionPlaceholder = when (target) {
        is PreSendPreviewTarget.ImagePreview -> target.captionPlaceholder.ifBlank {
            stringResource(R.string.preview_caption_placeholder)
        }
        is PreSendPreviewTarget.DocumentPreview -> target.captionPlaceholder.ifBlank {
            stringResource(R.string.preview_caption_placeholder)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0D10))
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .testTag("media_presend_preview_dialog")
        ) {
            // Top bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("preview_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.preview_close_desc),
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (target is PreSendPreviewTarget.ImagePreview && target.showFilters) {
                    Surface(
                        onClick = { filtersExpanded = !filtersExpanded },
                        shape = CircleShape,
                        color = if (filtersExpanded) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                        } else {
                            Color.White.copy(alpha = 0.14f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (filtersExpanded) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("preview_filter_toggle_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = stringResource(R.string.preview_filters_toggle),
                                tint = if (filtersExpanded) MaterialTheme.colorScheme.primary else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.preview_filters_toggle),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Center zoomable stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                when (target) {
                    is PreSendPreviewTarget.ImagePreview -> {
                        val hasEdits = hasActivePhotoEdits(
                            target.selectedFilter,
                            target.selectedIntensity,
                            target.selectedAdjustments
                        )
                        val colorFilter = remember(
                            target.selectedFilter,
                            target.selectedIntensity,
                            target.selectedAdjustments
                        ) {
                            buildCombinedComposeColorFilter(
                                target.selectedFilter,
                                target.selectedIntensity,
                                target.selectedAdjustments
                            )
                        }
                        ZoomableMediaSurface(
                            resetKey = target.imageBase64.hashCode(),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                PulseMediaImage(
                                    imageBase64 = target.imageBase64,
                                    contentDescription = title,
                                    contentScale = ContentScale.Fit,
                                    colorFilter = colorFilter,
                                    modifier = Modifier.fillMaxSize()
                                )
                                PhotoVignetteOverlay(
                                    strength = target.selectedAdjustments.vignette,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        if (hasEdits) {
                            ActiveFilterBadgePill(
                                label = formatFilterBadgeLabel(
                                    target.selectedFilter,
                                    target.selectedIntensity,
                                    target.selectedAdjustments,
                                    target.selectedCustomFilterName
                                ),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 8.dp)
                                    .testTag("preview_active_filter_badge")
                            )
                        }
                    }

                    is PreSendPreviewTarget.DocumentPreview -> {
                        DocumentPreSendStage(
                            attachment = target.attachment,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Bottom panel: filters (optional), reply pill, caption field, actions
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                if (target is PreSendPreviewTarget.ImagePreview && target.showFilters) {
                    AnimatedVisibility(visible = filtersExpanded) {
                        QuickPhotoFilterStrip(
                            sourceBase64 = target.imageBase64,
                            selectedFilter = target.selectedFilter,
                            selectedCustomFilterId = target.selectedCustomFilterId,
                            customFilters = target.customFilters,
                            darkSurface = true,
                            testTagPrefix = "preview",
                            onSelectFilter = target.onSelectFilter,
                            onSelectCustomFilter = target.onSelectCustomFilter,
                            onOpenStudio = { target.onOpenStudio?.invoke() }
                        )
                    }
                }

                if (!replyPreview.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.1f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Reply,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.preview_replying_to, replyPreview),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = caption,
                    onValueChange = {
                        caption = it
                        onCaptionChange?.invoke(it)
                    },
                    placeholder = {
                        Text(
                            text = captionPlaceholder,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                        cursorColor = MaterialTheme.colorScheme.primary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preview_caption_input")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isSending,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("preview_cancel_button")
                    ) {
                        Text(
                            text = cancelLabel,
                            color = Color.White,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Button(
                        onClick = { onSend(caption) },
                        enabled = !isSending,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 48.dp)
                            .testTag("preview_send_button")
                    ) {
                        if (isSending) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = sendLabel,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

private enum class DocumentPreviewKind {
    PDF, TEXT, IMAGE, GENERIC
}

private fun classifyPreviewKind(attachment: PreparedFileAttachment): DocumentPreviewKind {
    val lowerMime = attachment.mimeType.lowercase(Locale.ROOT)
    val lowerName = attachment.fileName.lowercase(Locale.ROOT)
    return when {
        lowerMime == "application/pdf" || lowerName.endsWith(".pdf") -> DocumentPreviewKind.PDF
        lowerMime.startsWith("image/") -> DocumentPreviewKind.IMAGE
        lowerMime.startsWith("text/") ||
            lowerName.endsWith(".txt") ||
            lowerName.endsWith(".csv") ||
            lowerName.endsWith(".json") ||
            lowerName.endsWith(".xml") ||
            lowerName.endsWith(".md") ||
            lowerName.endsWith(".log") ||
            lowerName.endsWith(".html") ||
            lowerName.endsWith(".kt") ||
            lowerName.endsWith(".js") ||
            lowerName.endsWith(".ts") ||
            lowerName.endsWith(".py") -> DocumentPreviewKind.TEXT
        else -> DocumentPreviewKind.GENERIC
    }
}

@Composable
private fun DocumentPreSendStage(
    attachment: PreparedFileAttachment,
    modifier: Modifier = Modifier
) {
    val kind = remember(attachment.fileName, attachment.mimeType) {
        classifyPreviewKind(attachment)
    }
    when (kind) {
        DocumentPreviewKind.PDF -> PdfDocumentPreviewStage(attachment = attachment, modifier = modifier)
        DocumentPreviewKind.TEXT -> TextDocumentPreviewStage(attachment = attachment, modifier = modifier)
        DocumentPreviewKind.IMAGE -> {
            ZoomableMediaSurface(
                resetKey = attachment.fileBase64.hashCode(),
                modifier = modifier
            ) {
                PulseMediaImage(
                    imageBase64 = attachment.fileBase64,
                    contentDescription = attachment.fileName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        DocumentPreviewKind.GENERIC -> {
            ZoomableMediaSurface(
                resetKey = attachment.fileName,
                modifier = modifier
            ) {
                GenericDocumentCard(
                    attachment = attachment,
                    note = stringResource(R.string.preview_binary_note)
                )
            }
        }
    }
}

@Composable
private fun PdfDocumentPreviewStage(
    attachment: PreparedFileAttachment,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var tempFile by remember(attachment.fileBase64) { mutableStateOf<File?>(null) }
    var pageCount by remember(attachment.fileBase64) { mutableIntStateOf(0) }
    var currentPage by remember(attachment.fileBase64) { mutableIntStateOf(0) }
    var renderedBitmap by remember(attachment.fileBase64) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(attachment.fileBase64) { mutableStateOf(true) }
    var renderFailed by remember(attachment.fileBase64) { mutableStateOf(false) }

    DisposableEffect(attachment.fileBase64) {
        onDispose {
            renderedBitmap?.recycle()
            renderedBitmap = null
            tempFile?.delete()
            tempFile = null
        }
    }

    LaunchedEffect(attachment.fileBase64) {
        isLoading = true
        renderFailed = false
        val prepared = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = Base64.decode(attachment.fileBase64, Base64.DEFAULT)
                val dir = File(context.cacheDir, "preview_pdfs").apply { mkdirs() }
                val file = File(dir, "pdf_${UUID.randomUUID()}.pdf")
                file.writeBytes(bytes)
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        file to renderer.pageCount
                    }
                }
            }.getOrNull()
        }
        if (prepared == null || prepared.second <= 0) {
            renderFailed = true
            isLoading = false
        } else {
            tempFile = prepared.first
            pageCount = prepared.second
            currentPage = 0
        }
    }

    LaunchedEffect(tempFile, currentPage, pageCount) {
        val file = tempFile ?: return@LaunchedEffect
        if (pageCount <= 0) return@LaunchedEffect
        isLoading = true
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val safeIdx = currentPage.coerceIn(0, renderer.pageCount - 1)
                        renderer.openPage(safeIdx).use { page ->
                            val targetW = (page.width * 2).coerceIn(720, 1800)
                            val targetH = (targetW.toFloat() * page.height / page.width.coerceAtLeast(1))
                                .roundToInt()
                                .coerceIn(720, 2600)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(AndroidColor.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bmp
                        }
                    }
                }
            }.getOrNull()
        }
        val old = renderedBitmap
        renderedBitmap = bitmap
        old?.recycle()
        renderFailed = (bitmap == null)
        isLoading = false
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                isLoading -> CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                renderFailed || renderedBitmap == null -> {
                    ZoomableMediaSurface(
                        resetKey = attachment.fileName,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        GenericDocumentCard(
                            attachment = attachment,
                            note = stringResource(R.string.preview_pdf_fallback_note),
                            isPdf = true
                        )
                    }
                }
                else -> {
                    val bmp = renderedBitmap
                    if (bmp != null) {
                        ZoomableMediaSurface(
                            resetKey = "${attachment.fileBase64.hashCode()}_$currentPage",
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "${attachment.fileName} page ${currentPage + 1}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .testTag("preview_pdf_page_image")
                            )
                        }
                    }
                }
            }
        }

        if (!renderFailed && pageCount > 0) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    IconButton(
                        onClick = { if (currentPage > 0) currentPage-- },
                        enabled = currentPage > 0,
                        modifier = Modifier.testTag("preview_pdf_prev_page")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.preview_prev_page_desc),
                            tint = if (currentPage > 0) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                    Text(
                        text = stringResource(R.string.preview_page_indicator, currentPage + 1, pageCount),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .testTag("preview_pdf_page_label")
                    )
                    IconButton(
                        onClick = { if (currentPage < pageCount - 1) currentPage++ },
                        enabled = currentPage < pageCount - 1,
                        modifier = Modifier.testTag("preview_pdf_next_page")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.preview_next_page_desc),
                            tint = if (currentPage < pageCount - 1) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TextDocumentPreviewStage(
    attachment: PreparedFileAttachment,
    modifier: Modifier = Modifier
) {
    val decoded = remember(attachment.fileBase64) {
        runCatching {
            val bytes = Base64.decode(attachment.fileBase64, Base64.DEFAULT)
            val truncated = bytes.size > MAX_TEXT_PREVIEW_BYTES
            val slice = if (truncated) bytes.copyOf(MAX_TEXT_PREVIEW_BYTES) else bytes
            String(slice, Charsets.UTF_8) to truncated
        }.getOrNull()
    }

    ZoomableMediaSurface(
        resetKey = attachment.fileName,
        modifier = modifier
    ) {
        if (decoded == null) {
            GenericDocumentCard(
                attachment = attachment,
                note = stringResource(R.string.preview_binary_note)
            )
        } else {
            val (content, wasTruncated) = decoded
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
                    .widthIn(max = 640.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = attachment.fileName,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = FileAttachmentUtils.formatFileSize(attachment.fileSize),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (wasTruncated) {
                        Text(
                            text = stringResource(R.string.preview_text_truncated_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    ) {
                        Text(
                            text = content.ifEmpty { "(Empty file)" },
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 20.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("preview_text_content")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GenericDocumentCard(
    attachment: PreparedFileAttachment,
    note: String,
    isPdf: Boolean = false
) {
    val icon = when {
        isPdf -> Icons.Filled.PictureAsPdf
        attachment.messageType == "apk" -> Icons.Filled.Android
        attachment.messageType == "video" -> Icons.Filled.Videocam
        attachment.messageType == "document" -> Icons.Filled.Description
        else -> Icons.Filled.InsertDriveFile
    }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .padding(24.dp)
            .widthIn(max = 380.dp)
            .fillMaxWidth()
            .testTag("preview_document_card")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = attachment.messageType,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Text(
                text = attachment.fileName.ifBlank { "Attachment" },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = "${attachment.messageType.uppercase(Locale.ROOT)} • ${FileAttachmentUtils.formatFileSize(attachment.fileSize)} / ${FileAttachmentUtils.formatFileSize(MediaBudget.MAX_FILE_RAW_BYTES.toLong())}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
            Text(
                text = attachment.mimeType.ifBlank { "application/octet-stream" },
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ZoomIn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
