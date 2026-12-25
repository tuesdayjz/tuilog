package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Post
import com.example.data.model.PostSource
import com.example.ui.theme.LocalTuiColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatTuiTimestamp(date: Date?): String {
    if (date == null) return "sync..."
    val diffSec = ((System.currentTimeMillis() - date.time) / 1000L).coerceAtLeast(0L)
    val rel = when {
        diffSec < 60 -> "now"
        diffSec < 3600 -> "${diffSec / 60}m"
        diffSec < 86400 -> "${diffSec / 3600}h"
        else -> "${diffSec / 86400}d"
    }
    val clock = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(date)
    return "$clock // $rel"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TuiPostCard(
    post: Post,
    mediaBytesMap: Map<String, ByteArray>,
    onRequestMedia: (String) -> Unit,
    onImageClick: (String) -> Unit,
    onOpenThread: () -> Unit,
    onReply: () -> Unit,
    onToggleStar: () -> Unit,
    onTogglePin: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onTagClick: (String) -> Unit,
    onCopyText: (String) -> Unit,
    modifier: Modifier = Modifier,
    showThreadHint: Boolean = true,
) {
    val colors = LocalTuiColors.current
    val uriHandler = LocalUriHandler.current
    var menuExpanded by remember { mutableStateOf(false) }

    val sourceBadgeColor = when {
        post.isPama || post.parsedSource == PostSource.MUSE -> colors.secondary
        post.parsedSource == PostSource.SHARE -> colors.accent
        else -> colors.primary
    }

    val frameAccent = when {
        post.pinned -> colors.warn
        post.isPama || post.parsedSource == PostSource.MUSE -> colors.secondary.copy(alpha = 0.75f)
        else -> null
    }

    TuiFrameBox(
        title = if (post.pinned) "PIN" else null,
        meta = if (post.pinned) formatTuiTimestamp(post.createdAt?.toDate()) else null,
        accentColor = frameAccent,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenThread)
            .testTag("post_card_${post.id}"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Header line: source badge + short ID + timestamp
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .background(sourceBadgeColor.copy(alpha = 0.16f))
                            .border(1.dp, sourceBadgeColor)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (post.isPama) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "pama",
                                    tint = sourceBadgeColor,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                            Text(
                                text = if (post.isPama) "pama" else post.parsedSource.badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = sourceBadgeColor,
                            )
                        }
                    }
                    Text(
                        text = "#${(post.externalId ?: post.id).take(6)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                }
                if (!post.pinned) {
                    Text(
                        text = formatTuiTimestamp(post.createdAt?.toDate()),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                }
            }

            // Body text
            if (post.text.isNotBlank()) {
                Text(
                    text = post.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.text,
                )
            }

            // Links
            if (post.links.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    post.links.forEach { link ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .background(colors.bg)
                                .border(1.dp, colors.border)
                                .clickable {
                                    try {
                                        uriHandler.openUri(link.url)
                                    } catch (_: Exception) {
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = stringResource(R.string.cd_open_link),
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                if (link.label.isNotBlank()) {
                                    Text(
                                        text = link.label,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = colors.accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = link.url,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = colors.muted,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }

            // Images
            if (post.imageRefs.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    post.imageRefs.forEach { ref ->
                        TuiImageThumbnail(
                            imageRef = ref,
                            mediaBytesMap = mediaBytesMap,
                            onRequestMedia = onRequestMedia,
                            onClick = { onImageClick(ref) },
                            height = if (post.imageRefs.size == 1) 180.dp else 132.dp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Hashtag chips
            if (post.hashtags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    post.hashtags.forEach { tag ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onTagClick(tag) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.primary,
                                modifier = Modifier
                                    .background(colors.primary.copy(alpha = 0.1f))
                                    .border(1.dp, colors.primary.copy(alpha = 0.4f))
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }

            // Divider
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.border.copy(alpha = 0.5f)),
            )

            // Action bar (48dp touch targets)
            if (post.isRemoteMuse) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "LIVE // READ-ONLY",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondary.copy(alpha = 0.8f),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    IconButton(
                        onClick = { onCopyText(post.text) },
                        modifier = Modifier.testTag("post_copy_${post.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = stringResource(R.string.action_copy),
                            tint = colors.muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onReply,
                            modifier = Modifier.testTag("post_reply_${post.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Reply,
                                contentDescription = stringResource(R.string.action_reply),
                                tint = colors.muted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (showThreadHint && post.replyCount > 0L) {
                            Text(
                                text = "└── ${post.replyCount}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.accent,
                                modifier = Modifier.padding(end = 6.dp),
                            )
                        }

                        IconButton(
                            onClick = onToggleStar,
                            modifier = Modifier.testTag("post_star_${post.id}"),
                        ) {
                            Icon(
                                imageVector = if (post.starred) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = stringResource(R.string.action_star),
                                tint = if (post.starred) colors.warn else colors.muted,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        IconButton(
                            onClick = onTogglePin,
                            modifier = Modifier.testTag("post_pin_${post.id}"),
                        ) {
                            Icon(
                                imageVector = if (post.pinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                contentDescription = stringResource(R.string.action_pin),
                                tint = if (post.pinned) colors.primary else colors.muted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("post_menu_${post.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.action_more),
                                tint = colors.muted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = colors.surfaceAlt,
                        ) {
                            DropdownMenuItem(
                                text = { Text("> ${stringResource(R.string.action_edit)}", color = colors.text) },
                                onClick = {
                                    menuExpanded = false
                                    onEdit()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("> ${stringResource(R.string.action_copy)}", color = colors.text) },
                                onClick = {
                                    menuExpanded = false
                                    onCopyText(post.text)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("> ${stringResource(R.string.action_delete)}", color = colors.error) },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
