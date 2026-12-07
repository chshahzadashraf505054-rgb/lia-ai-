package com.Lia.assistant.ui.screens.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.ui.components.NovaEmptyState
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.theme.LocalBottomBarInset
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaSpacing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    appState: NovaAppState,
    onOpenConversation: (String) -> Unit,
    onStartChat: () -> Unit
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val bottomInset = LocalBottomBarInset.current
    var query by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val filtered = remember(appState.conversations, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) appState.conversations
        else appState.conversations.filter {
            it.title.lowercase().contains(q) || it.preview.lowercase().contains(q)
        }
    }

    val formatter = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = NovaSpacing.lg)
    ) {
        Spacer(modifier = Modifier.height(NovaSpacing.md))
        Text(
            text = "History",
            style = MaterialTheme.typography.headlineLarge,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(NovaSpacing.md))

        NovaTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = "Search conversations...",
            modifier = Modifier
                .fillMaxWidth()
                .testTag("history_search_field")
        )

        Spacer(modifier = Modifier.height(NovaSpacing.md))

        if (filtered.isEmpty()) {
            NovaEmptyState(
                title = "No conversations yet",
                subtitle = "Start a chat or talk to ${appState.assistantName} to see your history here.",
                actionLabel = "Start a Chat",
                onAction = onStartChat,
                orbContent = {
                    LiaOrb3D(
                        state = NovaOrbState.IDLE,
                        size = 120.dp,
                        amplitude = 0.05f,
                        style = appState.orbStyle,
                        assistantName = appState.assistantName
                    )
                },
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = bottomInset + NovaSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
            ) {
                itemsIndexed(filtered, key = { _, item -> item.id }) { index, item ->
                    val isTop = index == listState.firstVisibleItemIndex
                    val topProgress = if (isTop) {
                        (listState.firstVisibleItemScrollOffset / 180f).coerceIn(0f, 1f)
                    } else 0f

                    NovaGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                if (!reducedMotion && topProgress > 0f) {
                                    rotationX = topProgress * -12f
                                    scaleX = 1f - topProgress * 0.04f
                                    scaleY = 1f - topProgress * 0.04f
                                    cameraDistance = 12f * density
                                }
                            },
                        onClick = { onOpenConversation(item.id) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = item.preview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = formatter.format(Date(item.updatedAtMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textTertiary
                                )
                            }
                            IconButton(
                                onClick = { appState.removeConversation(item.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete conversation",
                                    tint = colors.textTertiary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
