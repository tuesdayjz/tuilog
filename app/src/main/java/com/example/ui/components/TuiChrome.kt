package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.ToastLevel
import com.example.data.model.TuiToast
import com.example.data.repository.MEDIA_REF_PREFIX
import com.example.ui.theme.LocalTuiColors
import com.example.ui.theme.LocalTuiFrameStyle
import com.example.ui.theme.TuiFrameStyle

@Composable
fun TuiFrameBox(
    modifier: Modifier = Modifier,
    title: String? = null,
    meta: String? = null,
    accentColor: Color? = null,
    backgroundColor: Color? = null,
    frameStyleOverride: TuiFrameStyle? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalTuiColors.current
    val style = frameStyleOverride ?: LocalTuiFrameStyle.current
    val borderColor = accentColor ?: colors.border
    val bgColor = backgroundColor ?: colors.surface
    val radius = if (style == TuiFrameStyle.ROUNDED) 6.dp else 0.dp

    Column(
        modifier = modifier
            .then(
                if (style == TuiFrameStyle.ROUNDED) Modifier.clip(RoundedCornerShape(radius))
                else Modifier
            )
            .background(bgColor)
            .drawBehind {
                val stroke = 1.dp.toPx()
                when (style) {
                    TuiFrameStyle.SINGLE -> {
                        drawRect(
                            color = borderColor,
                            topLeft = Offset(stroke / 2f, stroke / 2f),
                            size = Size(size.width - stroke, size.height - stroke),
                            style = Stroke(width = stroke),
                        )
                    }
                    TuiFrameStyle.DOUBLE -> {
                        drawRect(
                            color = borderColor,
                            topLeft = Offset(stroke / 2f, stroke / 2f),
                            size = Size(size.width - stroke, size.height - stroke),
                            style = Stroke(width = stroke),
                        )
                        val gap = 3.5.dp.toPx()
                        if (size.width > gap * 3 && size.height > gap * 3) {
                            drawRect(
                                color = borderColor.copy(alpha = 0.75f),
                                topLeft = Offset(gap, gap),
                                size = Size(size.width - gap * 2f, size.height - gap * 2f),
                                style = Stroke(width = stroke),
                            )
                        }
                    }
                    TuiFrameStyle.ROUNDED -> {
                        val cr = radius.toPx()
                        drawRoundRect(
                            color = borderColor,
                            topLeft = Offset(stroke / 2f, stroke / 2f),
                            size = Size(size.width - stroke, size.height - stroke),
                            cornerRadius = CornerRadius(cr, cr),
                            style = Stroke(width = stroke),
                        )
                    }
                    TuiFrameStyle.ASCII -> {
                        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                        drawRect(
                            color = borderColor,
                            topLeft = Offset(stroke / 2f, stroke / 2f),
                            size = Size(size.width - stroke, size.height - stroke),
                            style = Stroke(width = stroke, pathEffect = dash),
                        )
                        val tick = 5.dp.toPx()
                        // Corner '+' marks
                        val corners = listOf(
                            Offset(0f, 0f),
                            Offset(size.width, 0f),
                            Offset(0f, size.height),
                            Offset(size.width, size.height),
                        )
                        corners.forEach { c ->
                            drawRect(
                                color = borderColor,
                                topLeft = Offset(
                                    (c.x - tick / 2f).coerceIn(0f, (size.width - tick).coerceAtLeast(0f)),
                                    (c.y - tick / 2f).coerceIn(0f, (size.height - tick).coerceAtLeast(0f)),
                                ),
                                size = Size(tick, tick),
                            )
                        }
                    }
                }
            },
    ) {
        if (!title.isNullOrBlank() || !meta.isNullOrBlank()) {
            val headerBg = if (style == TuiFrameStyle.DOUBLE) Color.Transparent else colors.surfaceAlt.copy(alpha = 0.7f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (style == TuiFrameStyle.DOUBLE) 6.dp else 0.dp)
                    .padding(top = if (style == TuiFrameStyle.DOUBLE) 5.dp else 0.dp)
                    .background(headerBg)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (!title.isNullOrBlank()) {
                        val glyph = when (style) {
                            TuiFrameStyle.SINGLE -> "┌─"
                            TuiFrameStyle.DOUBLE -> "╔═"
                            TuiFrameStyle.ROUNDED -> "╭─"
                            TuiFrameStyle.ASCII -> "+-"
                        }
                        Text(
                            text = glyph,
                            style = MaterialTheme.typography.labelSmall,
                            color = borderColor,
                        )
                        Text(
                            text = "[$title]",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = accentColor ?: colors.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (!meta.isNullOrBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                        maxLines = 1,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (style == TuiFrameStyle.DOUBLE) 5.dp else 0.dp)
                    .height(1.dp)
                    .background(borderColor.copy(alpha = 0.55f)),
            )
        }
        content()
    }
}

@Composable
fun TuiStatusBar(
    handle: String,
    activeScreenTag: String,
    themeShortTag: String,
    isOnline: Boolean,
    isSyncing: Boolean,
    onCycleTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTuiColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .border(width = 1.dp, color = colors.border)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = "tuilog",
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary,
            )
            Text(
                text = "//",
                style = MaterialTheme.typography.labelSmall,
                color = colors.borderBright,
            )
            Text(
                text = activeScreenTag,
                style = MaterialTheme.typography.labelMedium,
                color = colors.accent,
                maxLines = 1,
            )
            Text(
                text = "@$handle",
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onCycleTheme)
                    .background(colors.surfaceAlt)
                    .border(1.dp, colors.border)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("topbar_theme_chip"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = themeShortTag,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.primary,
                )
            }
            Text(
                text = if (isSyncing) "↻" else if (isOnline) "●" else "○",
                style = MaterialTheme.typography.labelMedium,
                color = if (isSyncing) colors.warn else if (isOnline) colors.ok else colors.error,
            )
        }
    }
}

@Composable
fun TuiKeycapChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    accentColor: Color? = null,
) {
    val colors = LocalTuiColors.current
    val active = accentColor ?: colors.primary
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .background(if (selected) active else colors.surfaceAlt)
                .border(1.dp, if (selected) active else colors.border)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected) colors.onPrimary else colors.text,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun TuiAsciiProgressBar(
    current: Int,
    max: Int,
    widthChars: Int = 14,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTuiColors.current
    val ratio = (current.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    val filled = (ratio * widthChars).toInt()
    val bar = "█".repeat(filled) + "░".repeat((widthChars - filled).coerceAtLeast(0))
    val barColor = when {
        current > max -> colors.error
        current >= (max * 0.85f).toInt() -> colors.warn
        else -> colors.primary
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "[$bar]",
            style = MaterialTheme.typography.labelSmall,
            color = barColor,
        )
        Text(
            text = "%03d/%03d".format(current, max),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = barColor,
        )
    }
}

@Composable
fun TuiToastBanner(
    toast: TuiToast?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTuiColors.current
    AnimatedVisibility(
        visible = toast != null,
        enter = slideInVertically { it / 2 } + fadeIn(),
        exit = slideOutVertically { it / 2 } + fadeOut(),
        modifier = modifier,
    ) {
        if (toast != null) {
            val accent = when (toast.level) {
                ToastLevel.OK -> colors.ok
                ToastLevel.INFO -> colors.primary
                ToastLevel.WARN -> colors.warn
                ToastLevel.ERR -> colors.error
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceAlt)
                    .border(1.5.dp, accent)
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "[${toast.level.prefix}]",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                )
                Text(
                    text = toast.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.text,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun TuiImageThumbnail(
    imageRef: String,
    mediaBytesMap: Map<String, ByteArray>,
    onRequestMedia: (String) -> Unit,
    onClick: () -> Unit,
    height: Dp = 148.dp,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTuiColors.current
    val context = LocalContext.current
    val isMediaRef = imageRef.startsWith(MEDIA_REF_PREFIX)
    val mediaId = if (isMediaRef) imageRef.removePrefix(MEDIA_REF_PREFIX) else null

    LaunchedEffect(imageRef) {
        if (isMediaRef) onRequestMedia(imageRef)
    }

    val modelData: Any? = if (mediaId != null) mediaBytesMap[mediaId] else imageRef

    Box(
        modifier = modifier
            .height(height)
            .background(colors.bg)
            .border(1.dp, colors.border)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (modelData != null) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(modelData)
                    .crossfade(true)
                    .build(),
                contentDescription = stringResource(R.string.cd_attached_image),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = "[LOADING IMG]",
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
        }
    }
}

@Composable
fun FullScreenImageDialog(
    imageRef: String,
    mediaBytesMap: Map<String, ByteArray>,
    onDismiss: () -> Unit,
) {
    val colors = LocalTuiColors.current
    val context = LocalContext.current
    val mediaId = if (imageRef.startsWith(MEDIA_REF_PREFIX)) imageRef.removePrefix(MEDIA_REF_PREFIX) else null
    val modelData: Any? = if (mediaId != null) mediaBytesMap[mediaId] else imageRef

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.bg.copy(alpha = 0.96f))
                .clickable(onClick = onDismiss)
                .padding(16.dp),
        ) {
            if (modelData != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(modelData).build(),
                    contentDescription = stringResource(R.string.cd_attached_image),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .align(Alignment.Center),
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .background(colors.surfaceAlt)
                    .border(1.dp, colors.border)
                    .testTag("image_viewer_close_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    tint = colors.primary,
                )
            }
        }
    }
}

@Composable
fun TuiThreadRail(
    isLast: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTuiColors.current
    Canvas(modifier = modifier.width(20.dp)) {
        val x = size.width / 2f
        val stroke = 1.5.dp.toPx()
        val midY = 26.dp.toPx().coerceAtMost(size.height / 2f)
        drawLine(
            color = colors.borderBright,
            start = Offset(x, 0f),
            end = Offset(x, if (isLast) midY else size.height),
            strokeWidth = stroke,
        )
        drawLine(
            color = colors.borderBright,
            start = Offset(x, midY),
            end = Offset(size.width, midY),
            strokeWidth = stroke,
        )
    }
}

@Composable
fun TuiEmptyState(
    asciiArt: String,
    title: String,
    hint: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = LocalTuiColors.current
    TuiFrameBox(
        title = "empty",
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = asciiArt,
                style = MaterialTheme.typography.bodySmall,
                color = colors.primary,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.text,
            )
            if (hint.isNotBlank()) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
            if (action != null) {
                Spacer(modifier = Modifier.height(6.dp))
                action()
            }
        }
    }
}
