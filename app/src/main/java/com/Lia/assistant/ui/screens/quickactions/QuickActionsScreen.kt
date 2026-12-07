package com.Lia.assistant.ui.screens.quickactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.Lia.assistant.action.ActionExecutor
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.forge.ForgeController
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import kotlinx.coroutines.launch
import org.json.JSONObject

private data class QuickActionTile(
    val id: String,
    val title: String,
    val examplePhrase: String,
    val icon: ImageVector
)

@Composable
fun QuickActionsScreen(
    appState: NovaAppState,
    onBack: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenForge: () -> Unit
) {
    val ctx = LocalContext.current
    val colors = LocalNovaColors.current
    val scope = rememberCoroutineScope()

    var forgeDialogOpen by remember { mutableStateOf(false) }
    var forgePrompt by remember { mutableStateOf("Warm artisan cafe website with animated menu") }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val tiles = remember {
        listOf(
            QuickActionTile("voice", "Talk Live", "Start real-time voice", Icons.Rounded.Mic),
            QuickActionTile("forge", "Build a Website", "Ek cafe ki website banao", Icons.Rounded.AutoAwesome),
            QuickActionTile("youtube", "Open YouTube", "YouTube kholo", Icons.AutoMirrored.Rounded.OpenInNew),
            QuickActionTile("dialer", "Call Contact", "Call a saved contact", Icons.Rounded.Call),
            QuickActionTile("whatsapp", "WhatsApp Draft", "Prepare a WhatsApp message", Icons.Rounded.Sms),
            QuickActionTile("chat", "Typed Chat", "Message ${appState.assistantName}", Icons.Rounded.ChatBubble)
        )
    }

    var contactInputDialog by remember { mutableStateOf<String?>(null) }
    var contactInputValue by remember { mutableStateOf("") }
    var messageInputValue by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        NovaTopBar(title = "Quick Actions", onBack = onBack)

        statusBanner?.let { banner ->
            Text(
                text = banner,
                style = MaterialTheme.typography.bodySmall,
                color = colors.accent,
                modifier = Modifier.padding(horizontal = NovaSpacing.lg, vertical = NovaSpacing.xs)
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(NovaSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.md),
            verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
        ) {
            items(tiles, key = { it.id }) { tile ->
                NovaGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_action_${tile.id}"),
                    onClick = {
                        when (tile.id) {
                            "voice" -> onOpenVoice()
                            "chat" -> onOpenChat()
                            "forge" -> forgeDialogOpen = true
                            "youtube" -> scope.launch {
                                val res = ActionExecutor.execute(
                                    ctx,
                                    "open_app",
                                    JSONObject().put("app_name", "YouTube")
                                )
                                statusBanner = res.optString("status").ifBlank { res.optString("error") }
                            }
                            "dialer" -> {
                                contactInputValue = ""
                                contactInputDialog = "call"
                            }
                            "whatsapp" -> {
                                contactInputValue = ""
                                messageInputValue = "Hello!"
                                contactInputDialog = "whatsapp"
                            }
                        }
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colors.accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tile.icon,
                            contentDescription = tile.title,
                            tint = colors.accent
                        )
                    }
                    Spacer(modifier = Modifier.height(NovaSpacing.md))
                    Text(
                        text = tile.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tile.examplePhrase,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }

    if (forgeDialogOpen) {
        AlertDialog(
            onDismissRequest = { forgeDialogOpen = false },
            containerColor = colors.surface,
            title = {
                Text("Website Forge", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Describe the website you want ${appState.assistantName} to build in 3D:",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    NovaTextField(
                        value = forgePrompt,
                        onValueChange = { forgePrompt = it },
                        placeholder = "e.g., Minimalist architecture studio",
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                NovaButton(
                    text = "Forge Site",
                    onClick = {
                        forgeDialogOpen = false
                        val res = ForgeController.start(ctx, forgePrompt, openScreen = true)
                        statusBanner = res.spokenMessage
                        if (res is com.Lia.assistant.forge.ForgeStartResult.Started) {
                            onOpenForge()
                        }
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { forgeDialogOpen = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    contactInputDialog?.let { mode ->
        AlertDialog(
            onDismissRequest = { contactInputDialog = null },
            containerColor = colors.surface,
            title = {
                Text(
                    if (mode == "call") "Call Contact" else "Prepare WhatsApp Message",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NovaTextField(
                        value = contactInputValue,
                        onValueChange = { contactInputValue = it },
                        placeholder = "Contact name or phone number",
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (mode == "whatsapp") {
                        NovaTextField(
                            value = messageInputValue,
                            onValueChange = { messageInputValue = it },
                            placeholder = "Message",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                NovaButton(
                    text = if (mode == "call") "Call" else "Open Composer",
                    enabled = contactInputValue.isNotBlank(),
                    onClick = {
                        val target = contactInputValue
                        val msg = messageInputValue
                        contactInputDialog = null
                        scope.launch {
                            val res = if (mode == "call") {
                                ActionExecutor.execute(ctx, "call_contact", JSONObject().put("contact", target))
                            } else {
                                ActionExecutor.execute(
                                    ctx,
                                    "message_contact",
                                    JSONObject()
                                        .put("contact", target)
                                        .put("message", msg)
                                        .put("channel", "whatsapp")
                                )
                            }
                            statusBanner = res.optString("status").ifBlank { res.optString("error") }
                        }
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { contactInputDialog = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}
