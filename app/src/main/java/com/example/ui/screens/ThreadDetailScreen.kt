package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Post
import com.example.ui.components.TuiPostCard
import com.example.ui.components.TuiThreadRail
import com.example.ui.theme.LocalTuiColors

@Composable
fun ThreadDetailScreen(
    focusPost: Post,
    allPosts: List<Post>,
    mediaBytesMap: Map<String, ByteArray>,
    onRequestMedia: (String) -> Unit,
    onImageClick: (String) -> Unit,
    onBack: () -> Unit,
    onOpenThread: (Post) -> Unit,
    onReply: (Post) -> Unit,
    onToggleStar: (Post) -> Unit,
    onTogglePin: (Post) -> Unit,
    onEdit: (Post) -> Unit,
    onDelete: (Post) -> Unit,
    onTagClick: (String) -> Unit,
    onCopyText: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val colors = LocalTuiColors.current

    val rootId = remember(focusPost) {
        focusPost.rootId?.takeIf { it.isNotBlank() } ?: focusPost.id
    }
    val currentFocus = remember(focusPost, allPosts) {
        allPosts.firstOrNull { it.id == focusPost.id } ?: focusPost
    }
    val rootPost = remember(rootId, allPosts, currentFocus) {
        allPosts.firstOrNull { it.id == rootId } ?: currentFocus
    }
    val replies = remember(rootId, allPosts) {
        allPosts.filter { it.rootId == rootId && it.id != rootId }
            .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .border(1.dp, colors.border)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("thread_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = colors.primary,
                )
            }
            Text(
                text = "THREAD // #${rootPost.id.take(5)} (${replies.size} replies)",
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary,
                modifier = Modifier.weight(1f),
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "root_${rootPost.id}") {
                TuiPostCard(
                    post = rootPost,
                    mediaBytesMap = mediaBytesMap,
                    onRequestMedia = onRequestMedia,
                    onImageClick = onImageClick,
                    onOpenThread = {},
                    onReply = { onReply(rootPost) },
                    onToggleStar = { onToggleStar(rootPost) },
                    onTogglePin = { onTogglePin(rootPost) },
                    onEdit = { onEdit(rootPost) },
                    onDelete = {
                        onDelete(rootPost)
                        onBack()
                    },
                    onTagClick = onTagClick,
                    onCopyText = onCopyText,
                    showThreadHint = false,
                )
            }

            if (replies.isNotEmpty()) {
                item(key = "tree_header") {
                    Text(
                        text = "│  replies (${replies.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent,
                        modifier = Modifier.padding(start = 6.dp, top = 2.dp),
                    )
                }

                itemsIndexed(replies, key = { _, p -> "reply_${p.id}" }) { index, reply ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                    ) {
                        TuiThreadRail(
                            isLast = index == replies.lastIndex,
                            modifier = Modifier.fillMaxHeight(),
                        )
                        TuiPostCard(
                            post = reply,
                            mediaBytesMap = mediaBytesMap,
                            onRequestMedia = onRequestMedia,
                            onImageClick = onImageClick,
                            onOpenThread = { onOpenThread(reply) },
                            onReply = { onReply(reply) },
                            onToggleStar = { onToggleStar(reply) },
                            onTogglePin = { onTogglePin(reply) },
                            onEdit = { onEdit(reply) },
                            onDelete = { onDelete(reply) },
                            onTagClick = onTagClick,
                            onCopyText = onCopyText,
                            showThreadHint = false,
                            modifier = Modifier
                                .weight(1f)
                                .padding(bottom = 4.dp),
                        )
                    }
                }
            } else {
                item(key = "no_replies") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .background(colors.surface)
                            .border(1.dp, colors.border)
                            .padding(16.dp),
                    ) {
                        Text(
                            text = "└── 0 replies",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                        )
                    }
                }
            }
        }

        // Bottom reply bar (only for user-owned writable posts)
        if (!rootPost.isRemoteMuse) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .border(1.dp, colors.border)
                    .padding(12.dp),
            ) {
                Button(
                    onClick = { onReply(rootPost) },
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("thread_reply_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Reply,
                        contentDescription = null,
                        modifier = Modifier
                            .size(18.dp)
                            .padding(end = 6.dp),
                    )
                    Text(
                        text = "[ REPLY ]",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
