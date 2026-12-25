package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Post
import com.example.data.model.PostSource
import com.example.data.model.UiState
import com.example.ui.components.TuiEmptyState
import com.example.ui.components.TuiFrameBox
import com.example.ui.components.TuiPostCard
import com.example.ui.theme.LocalTuiColors

@Composable
fun TimelineScreen(
    postsState: UiState<List<Post>>,
    mediaBytesMap: Map<String, ByteArray>,
    onRequestMedia: (String) -> Unit,
    onImageClick: (String) -> Unit,
    onOpenThread: (Post) -> Unit,
    onReply: (Post) -> Unit,
    onToggleStar: (Post) -> Unit,
    onTogglePin: (Post) -> Unit,
    onEdit: (Post) -> Unit,
    onDelete: (Post) -> Unit,
    onTagClick: (String) -> Unit,
    onCopyText: (String) -> Unit,
    onNewPost: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTuiColors.current

    when (postsState) {
        is UiState.Loading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = colors.primary, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                    Text(
                        text = "LOADING...",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
            }
        }
        is UiState.Error -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                TuiFrameBox(title = "error", accentColor = colors.error) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "[ERR] SYNC FAILED",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.error,
                        )
                        Text(
                            text = postsState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.text,
                        )
                    }
                }
            }
        }
        is UiState.Success -> {
            val allPosts = postsState.data
            val rootPosts = remember(allPosts) { allPosts.filter { !it.isReply } }
            val pinnedPosts = remember(rootPosts) { rootPosts.filter { it.pinned } }
            val regularPosts = remember(rootPosts) { rootPosts.filter { !it.pinned } }
            val museCount = remember(allPosts) { allPosts.count { it.parsedSource == PostSource.MUSE } }
            val starCount = remember(allPosts) { allPosts.count { it.starred } }

            LazyColumn(
                modifier = modifier
                    .fillMaxSize()
                    .testTag("timeline_list"),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Telemetry status bar header
                item(key = "header_stats") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surface)
                            .border(1.dp, colors.border)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatChip("LOG", allPosts.size.toString(), colors.primary)
                        StatChip("PIN", pinnedPosts.size.toString(), colors.warn)
                        StatChip("STAR", starCount.toString(), colors.accent)
                        StatChip("MUSE", museCount.toString(), colors.secondary)
                    }
                }

                if (rootPosts.isEmpty()) {
                    item(key = "empty_state") {
                        TuiEmptyState(
                            asciiArt = "> _",
                            title = "EMPTY",
                            hint = "",
                            action = {
                                Button(
                                    onClick = onNewPost,
                                    shape = MaterialTheme.shapes.small,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primary,
                                        contentColor = colors.onPrimary,
                                    ),
                                    modifier = Modifier.testTag("empty_new_post_button"),
                                ) {
                                    Text(
                                        text = "[ + ${stringResource(R.string.action_new_post)} ]",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            },
                        )
                    }
                } else {
                    if (pinnedPosts.isNotEmpty()) {
                        item(key = "pinned_section_label") {
                            SectionDivider("PIN ${pinnedPosts.size}", colors.warn)
                        }
                        items(pinnedPosts, key = { "pin_${it.id}" }) { post ->
                            TuiPostCard(
                                post = post,
                                mediaBytesMap = mediaBytesMap,
                                onRequestMedia = onRequestMedia,
                                onImageClick = onImageClick,
                                onOpenThread = { onOpenThread(post) },
                                onReply = { onReply(post) },
                                onToggleStar = { onToggleStar(post) },
                                onTogglePin = { onTogglePin(post) },
                                onEdit = { onEdit(post) },
                                onDelete = { onDelete(post) },
                                onTagClick = onTagClick,
                                onCopyText = onCopyText,
                            )
                        }
                    }

                    if (regularPosts.isNotEmpty()) {
                        item(key = "timeline_section_label") {
                            SectionDivider("STREAM // ${regularPosts.size}", colors.primary)
                        }
                        items(regularPosts, key = { it.id }) { post ->
                            TuiPostCard(
                                post = post,
                                mediaBytesMap = mediaBytesMap,
                                onRequestMedia = onRequestMedia,
                                onImageClick = onImageClick,
                                onOpenThread = { onOpenThread(post) },
                                onReply = { onReply(post) },
                                onToggleStar = { onToggleStar(post) },
                                onTogglePin = { onTogglePin(post) },
                                onEdit = { onEdit(post) },
                                onDelete = { onDelete(post) },
                                onTagClick = onTagClick,
                                onCopyText = onCopyText,
                            )
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, accent: androidx.compose.ui.graphics.Color) {
    val colors = LocalTuiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelSmall,
            color = colors.muted,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = accent,
        )
    }
}

@Composable
private fun SectionDivider(title: String, accent: androidx.compose.ui.graphics.Color) {
    val colors = LocalTuiColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "── [$title]",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = accent,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(colors.border),
        )
    }
}
