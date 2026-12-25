package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ToastLevel
import com.example.ui.components.TuiFrameBox
import com.example.ui.theme.LocalTuiColors
import com.example.ui.theme.LocalTuiFontPreset
import com.example.ui.theme.LocalTuiFrameStyle
import com.example.ui.theme.LocalTuiThemeId
import com.example.ui.theme.TuiFontSizePreset
import com.example.ui.theme.TuiFrameStyle
import com.example.ui.theme.TuiThemeId
import com.example.ui.theme.tuiColorsFor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsExportScreen(
    userEmail: String,
    postCount: Int,
    onSelectTheme: (TuiThemeId) -> Unit,
    onSelectFrameStyle: (TuiFrameStyle) -> Unit,
    onSelectFontSize: (TuiFontSizePreset) -> Unit,
    onBuildExportJson: () -> String,
    onBuildExportMarkdown: () -> String,
    onNotify: (ToastLevel, String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTuiColors.current
    val activeTheme = LocalTuiThemeId.current
    val activeFrame = LocalTuiFrameStyle.current
    val activeFont = LocalTuiFontPreset.current
    val context = LocalContext.current

    val dateStamp = remember { SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date()) }

    val saveJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            try {
                val json = onBuildExportJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                onNotify(ToastLevel.OK, "EXPORTED JSON ($postCount)")
            } catch (e: Exception) {
                onNotify(ToastLevel.ERR, e.message ?: "EXPORT FAILED")
            }
        }
    }

    val saveMarkdownLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        if (uri != null) {
            try {
                val md = onBuildExportMarkdown()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(md.toByteArray(Charsets.UTF_8))
                }
                onNotify(ToastLevel.OK, "EXPORTED MD ($postCount)")
            } catch (e: Exception) {
                onNotify(ToastLevel.ERR, e.message ?: "EXPORT FAILED")
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Theme
        item(key = "theme_picker") {
            TuiFrameBox(title = "theme", meta = activeTheme.shortTag) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TuiThemeId.entries.forEach { themeId ->
                        val palette = tuiColorsFor(themeId)
                        val selected = themeId == activeTheme
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .background(palette.bg)
                                .border(if (selected) 2.dp else 1.dp, if (selected) palette.primary else colors.border)
                                .clickable { onSelectTheme(themeId) }
                                .padding(horizontal = 12.dp)
                                .testTag("theme_option_${themeId.storageKey}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = if (selected) "[*]" else "[ ]",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.primary,
                                )
                                Text(
                                    text = themeId.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.text,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.size(14.dp).background(palette.primary))
                                Box(Modifier.size(14.dp).background(palette.secondary))
                                Box(Modifier.size(14.dp).background(palette.accent))
                                Box(Modifier.size(14.dp).background(palette.ok))
                            }
                        }
                    }
                }
            }
        }

        // Frame
        item(key = "frame_picker") {
            TuiFrameBox(title = "frame", meta = activeFrame.label.uppercase()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TuiFrameStyle.entries.forEach { style ->
                        val selected = style == activeFrame
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .background(if (selected) colors.surfaceAlt else colors.bg)
                                .border(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.border)
                                .clickable { onSelectFrameStyle(style) }
                                .testTag("frame_option_${style.storageKey}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = style.preview,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) colors.primary else colors.text,
                                )
                                Text(
                                    text = style.label.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) colors.primary else colors.muted,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Font
        item(key = "font_picker") {
            TuiFrameBox(title = "font", meta = activeFont.label.substringBefore(" ")) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TuiFontSizePreset.entries.forEach { preset ->
                            val selected = preset == activeFont
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .background(if (selected) colors.primary else colors.bg)
                                    .border(1.dp, if (selected) colors.primary else colors.border)
                                    .clickable { onSelectFontSize(preset) }
                                    .testTag("font_option_${preset.storageKey}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = preset.label.substringBefore(" "),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) colors.onPrimary else colors.text,
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.bg)
                            .border(1.dp, colors.border)
                            .padding(10.dp),
                    ) {
                        Text(
                            text = "> 140ch mono sample",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.text,
                        )
                    }
                }
            }
        }

        // Export
        item(key = "export_section") {
            TuiFrameBox(title = "export", meta = "$postCount") {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { saveJsonLauncher.launch("tuilog_$dateStamp.json") },
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_json_button"),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp).padding(end = 4.dp))
                            Text("JSON", style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = { saveMarkdownLauncher.launch("tuilog_$dateStamp.md") },
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_md_button"),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp).padding(end = 4.dp))
                            Text("MD", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Button(
                        onClick = {
                            val md = onBuildExportMarkdown()
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "TuiLog ($dateStamp)")
                                putExtra(Intent.EXTRA_TEXT, md)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "SHARE"))
                        },
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceAlt, contentColor = colors.text),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("export_share_button"),
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp).padding(end = 6.dp))
                        Text("[ SHARE ]", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Session
        item(key = "account_section") {
            TuiFrameBox(title = "session", accentColor = colors.error.copy(alpha = 0.7f)) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = userEmail.ifBlank { "Google Account" },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                    Button(
                        onClick = onSignOut,
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.surfaceAlt,
                            contentColor = colors.error,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp).padding(end = 6.dp))
                        Text("[ SIGN OUT ]", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        item(key = "settings_bottom_space") {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
