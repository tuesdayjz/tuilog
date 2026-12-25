package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.ComposerDraft
import com.example.data.model.MAX_POST_CHARS
import com.example.data.model.MAX_POST_IMAGES
import com.example.data.model.MAX_POST_LINKS
import com.example.data.model.PostLink
import com.example.data.model.PostSource
import com.example.data.model.extractHashtags
import com.example.data.model.isValidHttpUrl
import com.example.data.model.isValidHttpsUrl
import com.example.ui.components.TuiAsciiProgressBar
import com.example.ui.components.TuiFrameBox
import com.example.ui.components.TuiImageThumbnail
import com.example.ui.theme.LocalTuiColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComposerDialog(
    draft: ComposerDraft,
    isBusy: Boolean,
    mediaBytesMap: Map<String, ByteArray>,
    onRequestMedia: (String) -> Unit,
    onDismiss: () -> Unit,
    onPublish: (
        text: String,
        links: List<PostLink>,
        existingImageRefs: List<String>,
        newImageUris: List<Uri>,
        newImageUrls: List<String>,
        source: PostSource,
    ) -> Unit,
) {
    val colors = LocalTuiColors.current
    val context = LocalContext.current

    val editing = draft.editingPost
    var text by remember(draft) { mutableStateOf(editing?.text ?: draft.text) }
    var source by remember(draft) { mutableStateOf(editing?.parsedSource ?: draft.source) }
    val links = remember(draft) {
        mutableStateListOf<PostLink>().apply {
            addAll(editing?.links ?: draft.links)
        }
    }
    val existingImageRefs = remember(draft) {
        mutableStateListOf<String>().apply {
            if (editing != null) addAll(editing.imageRefs)
        }
    }
    val newImageUrls = remember(draft) {
        mutableStateListOf<String>().apply {
            if (editing == null) addAll(draft.imageUrls)
        }
    }
    val newImageUris = remember(draft) { mutableStateListOf<Uri>() }

    var linkUrlInput by remember { mutableStateOf("") }
    var linkLabelInput by remember { mutableStateOf("") }
    var imageUrlInput by remember { mutableStateOf("") }
    var showLinkForm by remember { mutableStateOf(false) }
    var showImageUrlForm by remember { mutableStateOf(false) }
    var inlineError by remember { mutableStateOf<String?>(null) }

    val totalImages = existingImageRefs.size + newImageUris.size + newImageUrls.size
    val detectedTags = remember(text) { extractHashtags(text) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null && totalImages < MAX_POST_IMAGES) {
            newImageUris.add(uri)
            inlineError = null
        }
    }

    val canSubmit = !isBusy &&
        text.length <= MAX_POST_CHARS &&
        (text.isNotBlank() || links.isNotEmpty() || totalImages > 0)

    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.bg)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding(),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .border(1.dp, colors.border)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("composer_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = colors.muted,
                        )
                    }
                    Text(
                        text = when {
                            editing != null -> ":edit #${editing.id.take(5)}"
                            draft.parentPost != null -> ":reply #${draft.parentPost.id.take(5)}"
                            source == PostSource.MUSE -> ":compose [MUSE]"
                            source == PostSource.SHARE -> ":compose [SHARE]"
                            else -> ":compose"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.primary,
                    )
                }

                Button(
                    onClick = {
                        inlineError = null
                        onPublish(
                            text,
                            links.toList(),
                            existingImageRefs.toList(),
                            newImageUris.toList(),
                            newImageUrls.toList(),
                            source,
                        )
                    },
                    enabled = canSubmit,
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                        disabledContainerColor = colors.surfaceAlt,
                        disabledContentColor = colors.muted,
                    ),
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .height(48.dp)
                        .testTag("composer_submit_button"),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = colors.primary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(
                            text = if (editing != null) stringResource(R.string.action_save) else stringResource(R.string.action_post),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            // Editor content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Reply context preview
                if (draft.parentPost != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceAlt)
                            .border(1.dp, colors.accent.copy(alpha = 0.6f))
                            .padding(10.dp),
                    ) {
                        Text(
                            text = "↳ #${draft.parentPost.id.take(5)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.accent,
                            maxLines = 1,
                        )
                    }
                }

                // Main text pane
                TuiFrameBox(
                    title = "buffer",
                    meta = source.badge,
                    accentColor = if (text.length > MAX_POST_CHARS) colors.error else colors.primary,
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BasicTextField(
                            value = text,
                            onValueChange = { text = it },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.text),
                            cursorBrush = SolidColor(colors.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                                .testTag("composer_text_input"),
                            decorationBox = { inner ->
                                Box(modifier = Modifier.fillMaxSize()) {
                                    if (text.isEmpty()) {
                                        Text(
                                            text = "> write (140 max)...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.muted,
                                        )
                                    }
                                    inner()
                                }
                            },
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TuiAsciiProgressBar(current = text.length, max = MAX_POST_CHARS)
                            if (text.length > MAX_POST_CHARS) {
                                Text(
                                    text = "-${text.length - MAX_POST_CHARS}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.error,
                                )
                            }
                        }
                    }
                }

                // Detected hashtags
                if (detectedTags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        detectedTags.forEach { tag ->
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primary,
                                modifier = Modifier
                                    .background(colors.primary.copy(alpha = 0.12f))
                                    .border(1.dp, colors.primary.copy(alpha = 0.4f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                // Inline error
                if (!inlineError.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surface)
                            .border(1.dp, colors.error)
                            .padding(10.dp),
                    ) {
                        Text(
                            text = "[ERR] $inlineError",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error,
                        )
                    }
                }

                // Attached links preview
                if (links.isNotEmpty()) {
                    TuiFrameBox(title = "links", meta = "${links.size}/$MAX_POST_LINKS") {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            links.forEachIndexed { idx, link ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(colors.bg)
                                        .border(1.dp, colors.border)
                                        .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        if (link.label.isNotBlank()) {
                                            Text(
                                                text = link.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.accent,
                                            )
                                        }
                                        Text(
                                            text = link.url,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.muted,
                                            maxLines = 1,
                                        )
                                    }
                                    IconButton(onClick = { links.removeAt(idx) }) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.action_delete),
                                            tint = colors.muted,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Attached images preview
                if (totalImages > 0) {
                    TuiFrameBox(title = "images", meta = "$totalImages/$MAX_POST_IMAGES") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            existingImageRefs.forEachIndexed { idx, ref ->
                                Box(modifier = Modifier.weight(1f)) {
                                    TuiImageThumbnail(
                                        imageRef = ref,
                                        mediaBytesMap = mediaBytesMap,
                                        onRequestMedia = onRequestMedia,
                                        onClick = {},
                                        height = 120.dp,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    IconButton(
                                        onClick = { existingImageRefs.removeAt(idx) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .background(colors.bg.copy(alpha = 0.8f)),
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_delete), tint = colors.error, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            newImageUris.forEachIndexed { idx, uri ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(120.dp)
                                        .border(1.dp, colors.border),
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(uri).build(),
                                        contentDescription = stringResource(R.string.cd_attached_image),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    IconButton(
                                        onClick = { newImageUris.removeAt(idx) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .background(colors.bg.copy(alpha = 0.8f)),
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_delete), tint = colors.error, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            newImageUrls.forEachIndexed { idx, url ->
                                Box(modifier = Modifier.weight(1f)) {
                                    TuiImageThumbnail(
                                        imageRef = url,
                                        mediaBytesMap = mediaBytesMap,
                                        onRequestMedia = {},
                                        onClick = {},
                                        height = 120.dp,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    IconButton(
                                        onClick = { newImageUrls.removeAt(idx) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .background(colors.bg.copy(alpha = 0.8f)),
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_delete), tint = colors.error, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Expandable Link form
                if (showLinkForm) {
                    TuiFrameBox(title = "attach link", accentColor = colors.accent) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = linkUrlInput,
                                onValueChange = { linkUrlInput = it },
                                label = { Text("URL (https://...)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("composer_link_url_input"),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.accent,
                                    unfocusedBorderColor = colors.border,
                                    focusedTextColor = colors.text,
                                    unfocusedTextColor = colors.text,
                                ),
                            )
                            OutlinedTextField(
                                value = linkLabelInput,
                                onValueChange = { linkLabelInput = it },
                                label = { Text("LABEL") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.accent,
                                    unfocusedBorderColor = colors.border,
                                    focusedTextColor = colors.text,
                                    unfocusedTextColor = colors.text,
                                ),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = {
                                        val url = linkUrlInput.trim()
                                        when {
                                            links.size >= MAX_POST_LINKS -> inlineError = "MAX $MAX_POST_LINKS LINKS"
                                            !isValidHttpUrl(url) -> inlineError = "INVALID URL"
                                            else -> {
                                                links.add(PostLink(url = url, label = linkLabelInput.trim()))
                                                linkUrlInput = ""
                                                linkLabelInput = ""
                                                showLinkForm = false
                                                inlineError = null
                                            }
                                        }
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onPrimary),
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("ADD", style = MaterialTheme.typography.labelLarge)
                                }
                                Button(
                                    onClick = { showLinkForm = false },
                                    shape = MaterialTheme.shapes.small,
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceAlt, contentColor = colors.text),
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("CLOSE", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                // Expandable Image URL form
                if (showImageUrlForm) {
                    TuiFrameBox(title = "image url", accentColor = colors.secondary) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = imageUrlInput,
                                onValueChange = { imageUrlInput = it },
                                label = { Text("HTTPS URL") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.secondary,
                                    unfocusedBorderColor = colors.border,
                                    focusedTextColor = colors.text,
                                    unfocusedTextColor = colors.text,
                                ),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val u = imageUrlInput.trim()
                                        when {
                                            totalImages >= MAX_POST_IMAGES -> inlineError = "MAX $MAX_POST_IMAGES IMAGES"
                                            !isValidHttpsUrl(u) -> inlineError = "HTTPS REQUIRED"
                                            else -> {
                                                newImageUrls.add(u)
                                                imageUrlInput = ""
                                                showImageUrlForm = false
                                                inlineError = null
                                            }
                                        }
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.secondary, contentColor = colors.onPrimary),
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("ADD", style = MaterialTheme.typography.labelLarge)
                                }
                                Button(
                                    onClick = { showImageUrlForm = false },
                                    shape = MaterialTheme.shapes.small,
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceAlt, contentColor = colors.text),
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("CLOSE", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            // Bottom attachment toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .border(1.dp, colors.border)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = { showLinkForm = !showLinkForm; showImageUrlForm = false },
                    enabled = links.size < MAX_POST_LINKS,
                    modifier = Modifier.testTag("composer_add_link_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Link,
                        contentDescription = "Attach link",
                        tint = if (showLinkForm) colors.accent else colors.text,
                    )
                }
                IconButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = totalImages < MAX_POST_IMAGES,
                    modifier = Modifier.testTag("composer_pick_image_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = "Attach image",
                        tint = colors.text,
                    )
                }
                Button(
                    onClick = { showImageUrlForm = !showImageUrlForm; showLinkForm = false },
                    enabled = totalImages < MAX_POST_IMAGES,
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (showImageUrlForm) colors.secondary else colors.surfaceAlt,
                        contentColor = if (showImageUrlForm) colors.onPrimary else colors.text,
                    ),
                    modifier = Modifier.height(48.dp),
                ) {
                    Text("IMG URL", style = MaterialTheme.typography.labelSmall)
                }
                Spacer(modifier = Modifier.weight(1f))
                Button(
                    onClick = {
                        text = if (text.endsWith(" ") || text.isEmpty()) "$text#" else "$text #"
                    },
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.surfaceAlt,
                        contentColor = colors.primary,
                    ),
                    modifier = Modifier.height(48.dp),
                ) {
                    Text("#tag", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
