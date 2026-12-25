package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.graphics.SolidColor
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
import com.example.ui.components.TuiKeycapChip
import com.example.ui.components.TuiPostCard
import com.example.ui.theme.LocalTuiColors

enum class FeedFilter(val label: String) {
    ALL("ALL"),
    PIN("PIN"),
    STAR("STAR"),
    LINK("LINK"),
    IMG("IMG"),
    MUSE("MUSE"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchTagsScreen(
    postsState: UiState<List<Post>>,
    initialTag: String?,
    onClearInitialTag: () -> Unit,
    mediaBytesMap: Map<String, ByteArray>,
    onRequestMedia: (String) -> Unit,
    onImageClick: (String) -> Unit,
    onOpenThread: (Post) -> Unit,
    onReply: (Post) -> Unit,
    onToggleStar: (Post) -> Unit,
    onTogglePin: (Post) -> Unit,
    onEdit: (Post) -> Unit,
    onDelete: (Post) -> Unit,
    onCopyText: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTuiColors.current
    var query by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(FeedFilter.ALL) }
    var selectedTag by remember(initialTag) { mutableStateOf(initialTag) }

    val allPosts = (postsState as? UiState.Success)?.data.orEmpty()

    val tagCounts = remember(allPosts) {
        allPosts.flatMap { it.hashtags }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
    }

    val filtered = remember(allPosts, query, selectedFilter, selectedTag) {
        val q = query.trim().lowercase()
        allPosts.filter { post ->
            val matchFilter = when (selectedFilter) {
                FeedFilter.ALL -> true
                FeedFilter.PIN -> post.pinned
                FeedFilter.STAR -> post.starred
                FeedFilter.LINK -> post.links.isNotEmpty()
                FeedFilter.IMG -> post.imageRefs.isNotEmpty()
                FeedFilter.MUSE -> post.parsedSource == PostSource.MUSE
            }
            val matchTag = selectedTag == null || post.hashtags.contains(selectedTag)
            val matchQuery = q.isEmpty() ||
                post.text.lowercase().contains(q) ||
                post.hashtags.any { it.contains(q.trimStart('#')) } ||
                post.links.any { it.url.lowercase().contains(q) || it.label.lowercase().contains(q) }
            matchFilter && matchTag && matchQuery
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("search_screen"),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Command-line grep input
        item(key = "grep_input") {
            TuiFrameBox(
                title = "grep",
                meta = "${filtered.size} hits",
                accentColor = colors.primary,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "$",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.primary,
                    )
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.text),
                        cursorBrush = SolidColor(colors.primary),
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 8.dp)
                            .testTag("search_query_input"),
                        decorationBox = { inner ->
                            if (query.isEmpty()) {
                                Text(
                                    text = "grep...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.muted,
                                )
                            }
                            inner()
                        },
                    )
                    if (query.isNotEmpty() || selectedTag != null) {
                        IconButton(
                            onClick = {
                                query = ""
                                selectedTag = null
                                onClearInitialTag()
                            },
                            modifier = Modifier.testTag("search_clear_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.action_close),
                                tint = colors.muted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        // Filter chips row
        item(key = "filter_chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FeedFilter.entries.forEach { f ->
                    TuiKeycapChip(
                        label = f.label,
                        selected = selectedFilter == f,
                        onClick = { selectedFilter = f },
                        testTag = "filter_${f.label.lowercase()}",
                        accentColor = if (f == FeedFilter.MUSE) colors.secondary else colors.primary,
                    )
                }
            }
        }

        // Active tag pill if selected
        if (selectedTag != null) {
            item(key = "active_tag_banner") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surfaceAlt)
                        .border(1.dp, colors.primary)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "TAG #$selectedTag",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.primary,
                    )
                    IconButton(onClick = {
                        selectedTag = null
                        onClearInitialTag()
                    }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = colors.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        // Hashtag index
        if (tagCounts.isNotEmpty()) {
            item(key = "tag_index") {
                TuiFrameBox(title = "tags", meta = "${tagCounts.size} unique") {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        tagCounts.forEach { (tag, count) ->
                            val isSelected = selectedTag == tag
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        selectedTag = if (isSelected) null else tag
                                        if (isSelected) onClearInitialTag()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "#$tag ($count)",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                    color = if (isSelected) colors.onPrimary else colors.accent,
                                    modifier = Modifier
                                        .background(if (isSelected) colors.accent else colors.bg)
                                        .border(1.dp, if (isSelected) colors.accent else colors.border)
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Results
        if (filtered.isEmpty()) {
            item(key = "search_empty") {
                TuiEmptyState(
                    asciiArt = "[ 0 ]",
                    title = "NO MATCH",
                    hint = "",
                )
            }
        } else {
            items(filtered, key = { "find_${it.id}" }) { post ->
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
                    onTagClick = { tag -> selectedTag = tag },
                    onCopyText = onCopyText,
                )
            }
        }
    }
}
