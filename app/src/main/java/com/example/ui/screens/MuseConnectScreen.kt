package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.GeneratedToken
import com.example.data.model.MuseToken
import com.example.data.model.ToastLevel
import com.example.data.model.UiState
import com.example.ui.components.TuiFrameBox
import com.example.ui.theme.LocalTuiColors
import java.text.SimpleDateFormat
import java.util.Locale

private const val SAMPLE_MUSE_JSON = """{
  "externalId": "muse-001",
  "text": "hello from muse #muse",
  "links": [{"url": "https://example.com", "label": "ref"}],
  "tags": ["muse"]
}"""

@Composable
fun MuseConnectScreen(
    userId: String,
    tokensState: UiState<List<MuseToken>>,
    savedRelayUrl: String,
    savedRelayTokenLocal: String,
    isBusy: Boolean,
    isRelaySyncing: Boolean,
    lastSyncMessage: String?,
    revealedToken: GeneratedToken?,
    onDismissRevealedToken: () -> Unit,
    onCreateToken: (String) -> Unit,
    onToggleTokenActive: (MuseToken) -> Unit,
    onDeleteToken: (MuseToken) -> Unit,
    onSaveRelayConfig: (String, String) -> Unit,
    onSyncRelayNow: (String, String) -> Unit,
    onImportJson: (String, () -> Unit) -> Unit,
    onNotify: (ToastLevel, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTuiColors.current
    val context = LocalContext.current
    val dbId = remember(context) {
        try {
            context.getString(R.string.firestore_database_id)
        } catch (_: Exception) {
            "tuilog-db"
        }
    }

    var tokenLabel by remember { mutableStateOf("muse-main") }
    var relayUrl by remember(savedRelayUrl) { mutableStateOf(savedRelayUrl) }
    var relayBearer by remember(savedRelayTokenLocal) { mutableStateOf(savedRelayTokenLocal) }
    var jsonInput by remember { mutableStateOf(SAMPLE_MUSE_JSON) }

    val copyToClipboard: (String, String) -> Unit = { label, text ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        onNotify(ToastLevel.OK, "COPIED $label")
    }

    val connectorSpec = remember(userId, dbId) {
        """
        UID: $userId
        DB:  $dbId
        URI: tuilog://compose?text=&url=&source=muse

        {"posts":[{"externalId":"","text":"","links":[{"url":"","label":""}],"imageUrls":[""],"tags":[""]}]}
        """.trimIndent()
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.secondary,
        unfocusedBorderColor = colors.border,
        focusedTextColor = colors.text,
        unfocusedTextColor = colors.text,
        focusedLabelColor = colors.secondary,
        unfocusedLabelColor = colors.muted,
        cursorColor = colors.secondary,
    )

    if (revealedToken != null) {
        AlertDialog(
            onDismissRequest = onDismissRevealedToken,
            containerColor = colors.surface,
            title = {
                Text(
                    text = "[KEY] ${revealedToken.label}",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ok,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "SHOWN ONCE // SHA-256 STORED",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.warn,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.bg)
                            .border(1.dp, colors.ok)
                            .padding(10.dp),
                    ) {
                        Text(
                            text = revealedToken.rawToken,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.ok,
                        )
                    }
                    Button(
                        onClick = { copyToClipboard("TOKEN", revealedToken.rawToken) },
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.ok, contentColor = colors.onPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp).padding(end = 4.dp))
                        Text("[ COPY ]", style = MaterialTheme.typography.labelLarge)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissRevealedToken) {
                    Text("CLOSE", color = colors.primary)
                }
            },
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("muse_connect_screen"),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Token creation
        item(key = "token_create") {
            TuiFrameBox(title = "tokens", meta = "sha-256", accentColor = colors.secondary) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = tokenLabel,
                        onValueChange = { tokenLabel = it.take(60) },
                        label = { Text("LABEL") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("muse_token_label_input"),
                    )
                    Button(
                        onClick = { onCreateToken(tokenLabel) },
                        enabled = !isBusy && tokenLabel.isNotBlank(),
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.secondary,
                            contentColor = colors.onPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("muse_create_token_button"),
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp).padding(end = 6.dp))
                        Text("[ + NEW TOKEN ]", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Token list
        when (tokensState) {
            is UiState.Loading -> {
                item(key = "tokens_loading") {
                    Text(
                        text = "LOADING...",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
            }
            is UiState.Error -> {
                item(key = "tokens_err") {
                    Text(
                        text = "[ERR] ${tokensState.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                    )
                }
            }
            is UiState.Success -> {
                if (tokensState.data.isNotEmpty()) {
                    items(tokensState.data, key = { "tok_${it.id}" }) { token ->
                        val dateStr = token.createdAt?.toDate()?.let {
                            SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(it)
                        } ?: "sync"
                        TuiFrameBox(
                            accentColor = if (token.active) colors.ok.copy(alpha = 0.7f) else colors.border,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = token.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (token.active) colors.text else colors.muted,
                                    )
                                    Text(
                                        text = "${token.tokenPrefix}… // $dateStr // ${if (token.active) "ON" else "OFF"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (token.active) colors.ok else colors.error,
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = token.active,
                                        onCheckedChange = { onToggleTokenActive(token) },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = colors.onPrimary,
                                            checkedTrackColor = colors.ok,
                                            uncheckedThumbColor = colors.muted,
                                            uncheckedTrackColor = colors.surfaceAlt,
                                        ),
                                    )
                                    IconButton(
                                        onClick = { onDeleteToken(token) },
                                        modifier = Modifier.testTag("muse_delete_token_${token.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.action_delete),
                                            tint = colors.error,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Relay pull sync (optional fallback; timeline auto-subscribes to muse_posts)
        item(key = "relay_sync") {
            TuiFrameBox(title = "relay", meta = "optional") {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = relayUrl,
                        onValueChange = { relayUrl = it },
                        label = { Text("HTTPS URL") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("muse_relay_url_input"),
                    )
                    OutlinedTextField(
                        value = relayBearer,
                        onValueChange = { relayBearer = it },
                        label = { Text("BEARER") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onSaveRelayConfig(relayUrl, relayBearer) },
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceAlt, contentColor = colors.text),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Text("SAVE", style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = { onSyncRelayNow(relayUrl, relayBearer) },
                            enabled = !isRelaySyncing && relayUrl.isNotBlank(),
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("muse_relay_sync_button"),
                        ) {
                            if (isRelaySyncing) {
                                CircularProgressIndicator(color = colors.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            } else {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp).padding(end = 4.dp))
                                Text("SYNC", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    if (!lastSyncMessage.isNullOrBlank()) {
                        Text(
                            text = lastSyncMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (lastSyncMessage.startsWith("[OK]")) colors.ok else colors.error,
                        )
                    }
                }
            }
        }

        // JSON Payload Importer
        item(key = "json_import") {
            TuiFrameBox(title = "import", meta = "JSON") {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = jsonInput,
                        onValueChange = { jsonInput = it },
                        minLines = 4,
                        maxLines = 8,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("muse_json_input"),
                    )
                    Button(
                        onClick = {
                            onImportJson(jsonInput) {
                                jsonInput = ""
                            }
                        },
                        enabled = !isBusy && jsonInput.isNotBlank(),
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("muse_import_json_button"),
                    ) {
                        Text("[ IMPORT ]", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Copyable spec
        item(key = "connector_spec") {
            TuiFrameBox(title = "spec") {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.bg)
                            .border(1.dp, colors.border)
                            .padding(10.dp),
                    ) {
                        Text(
                            text = connectorSpec,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { copyToClipboard("SPEC", connectorSpec) },
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceAlt, contentColor = colors.primary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("muse_copy_spec_button"),
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp).padding(end = 4.dp))
                            Text("SPEC", style = MaterialTheme.typography.labelMedium)
                        }
                        Button(
                            onClick = { copyToClipboard("URI", "tuilog://compose?text=&url=&source=muse") },
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceAlt, contentColor = colors.secondary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Text("URI", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        item(key = "muse_bottom_space") {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
