package com.Lia.assistant.ui.screens.forge

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.Lia.assistant.forge.ForgeController
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaShapes
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.depthSurface
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun ResultToolbar(
    file: File?,
    onBack: () -> Unit,
    onRebuild: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenSaved: (File) -> Unit,
    onDelete: (File) -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val colors = LocalNovaColors.current

    var visible by remember { mutableStateOf(true) }
    var showEditDialog by remember { mutableStateOf(false) }
    var editInput by remember { mutableStateOf("") }
    var showSavedDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null && file != null && file.exists()) {
            try {
                ctx.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(file.readBytes())
                }
                Toast.makeText(ctx, "Saved HTML file", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(ctx, "Could not save file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(visible) {
        if (visible) {
            delay(4000L)
            visible = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(NovaSpacing.md)
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .depthSurface(shape = NovaShapes.Pill, elevation = 12.dp)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                }
                IconButton(
                    onClick = {
                        if (file != null && file.exists()) {
                            val authority = "${ctx.packageName}.forge.fileprovider"
                            val uri = FileProvider.getUriForFile(ctx, authority, file)
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/html"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            ctx.startActivity(Intent.createChooser(share, "Share Website"))
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share website", tint = colors.textPrimary)
                }
                IconButton(
                    onClick = {
                        val defaultName = file?.name ?: "lia_website.html"
                        saveLauncher.launch(defaultName)
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = "Save HTML", tint = colors.textPrimary)
                }
                IconButton(
                    onClick = {
                        if (file != null && file.exists()) {
                            val authority = "${ctx.packageName}.forge.fileprovider"
                            val uri = FileProvider.getUriForFile(ctx, authority, file)
                            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, "text/html")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            try {
                                ctx.startActivity(viewIntent)
                            } catch (_: Exception) {
                                Toast.makeText(ctx, "No browser handler for HTML", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = "Open in browser", tint = colors.textPrimary)
                }
                IconButton(onClick = { showEditDialog = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit website", tint = colors.accent)
                }
                IconButton(onClick = onRebuild, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Rebuild website", tint = colors.textPrimary)
                }
                IconButton(onClick = { showSavedDialog = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = "My websites", tint = colors.textPrimary)
                }
                IconButton(
                    onClick = { if (file != null) showDeleteConfirm = true },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete website", tint = colors.error)
                }
            }
        }

        // Always-visible handle at bottom right
        IconButton(
            onClick = { visible = !visible },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(48.dp)
                .depthSurface(shape = CircleShape, elevation = 10.dp)
                .testTag("forge_result_menu_handle")
        ) {
            Icon(
                imageVector = Icons.Rounded.Menu,
                contentDescription = "Toggle website toolbar",
                tint = colors.accent
            )
        }
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = colors.surface,
            title = { Text("Edit Website", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary) },
            text = {
                NovaTextField(
                    value = editInput,
                    onValueChange = { editInput = it },
                    placeholder = "Describe what to change...",
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                NovaButton(
                    text = "Apply Edit",
                    enabled = editInput.isNotBlank(),
                    onClick = {
                        val change = editInput
                        editInput = ""
                        showEditDialog = false
                        onEdit(change)
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    if (showSavedDialog) {
        val saved = remember(showSavedDialog) { ForgeController.savedWebsites(ctx) }
        AlertDialog(
            onDismissRequest = { showSavedDialog = false },
            containerColor = colors.surface,
            title = { Text("My Websites", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary) },
            text = {
                if (saved.isEmpty()) {
                    Text("No saved websites yet.", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(saved, key = { it.absolutePath }) { f ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showSavedDialog = false
                                        onOpenSaved(f)
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(f.name, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${f.length() / 1024} KB", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSavedDialog = false }) {
                    Text("Close", color = colors.accent)
                }
            }
        )
    }

    if (showDeleteConfirm && file != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.surface,
            title = { Text("Delete Website?", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary) },
            text = { Text("Remove ${file.name} from this device?", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary) },
            confirmButton = {
                NovaButton(
                    text = "Delete",
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(file)
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}
