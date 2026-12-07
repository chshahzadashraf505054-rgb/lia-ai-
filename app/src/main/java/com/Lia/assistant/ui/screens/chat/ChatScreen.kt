package com.Lia.assistant.ui.screens.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.ApiKeyStore
import com.Lia.assistant.data.ConversationRecord
import com.Lia.assistant.data.ConversationTurnRecord
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.forge.ForgeController
import com.Lia.assistant.forge.ForgeIntent
import com.Lia.assistant.ui.components.ChatMessage
import com.Lia.assistant.ui.components.NovaMessageBubble
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.components.NovaTypingDots
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.theme.LocalBottomBarInset
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaShapes
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.depthSurface
import com.Lia.assistant.voice.ChatPromptBuilder
import com.Lia.assistant.voice.ChatReplyResult
import com.Lia.assistant.voice.ChatTurn
import com.Lia.assistant.voice.GeminiTextClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

@Composable
fun ChatScreen(
    appState: NovaAppState,
    initialConversationId: String? = null,
    onBack: () -> Unit,
    onOpenForge: () -> Unit
) {
    val ctx = LocalContext.current
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val bottomBarInset = LocalBottomBarInset.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val conversationId = remember(initialConversationId) {
        initialConversationId ?: UUID.randomUUID().toString()
    }
    val messages = remember(conversationId) {
        mutableStateListOf<ChatMessage>().apply {
            val existing = appState.conversations.firstOrNull { it.id == conversationId }
            if (existing != null) {
                existing.turns.forEach { t ->
                    add(ChatMessage(id = t.id, text = t.text, isUser = t.isUser))
                }
            }
        }
    }

    var input by remember { mutableStateOf("") }
    var isTyping by remember { mutableStateOf(false) }

    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(ctx.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                instance?.language = Locale.getDefault()
            }
        }
        instance
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                tts.stop()
                tts.shutdown()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.text) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    fun persistConversation() {
        val turns = messages.filter { !it.isStreaming && it.text.isNotBlank() }
        if (turns.isEmpty()) return
        val title = turns.firstOrNull { it.isUser }?.text?.take(42) ?: "Chat with ${appState.assistantName}"
        val preview = turns.last().text.take(80)
        appState.applyConversation(
            ConversationRecord(
                id = conversationId,
                title = title,
                preview = preview,
                updatedAtMs = System.currentTimeMillis(),
                turns = turns.map {
                    ConversationTurnRecord(
                        id = it.id,
                        isUser = it.isUser,
                        text = it.text,
                        timestampMs = System.currentTimeMillis()
                    )
                }
            )
        )
    }

    fun sendUserMessage(rawText: String, appendUserBubble: Boolean = true) {
        val text = rawText.trim()
        if (text.isEmpty() || isTyping) return

        if (appendUserBubble) {
            messages += ChatMessage(
                id = UUID.randomUUID().toString(),
                text = text,
                isUser = true
            )
            input = ""
            persistConversation()
        }

        val forgePrompt = ForgeIntent.extract(text)
        if (forgePrompt != null) {
            val startResult = ForgeController.start(ctx, forgePrompt, openScreen = true)
            messages += ChatMessage(
                id = UUID.randomUUID().toString(),
                text = "Opening the Forge for \"$forgePrompt\"... (${startResult.spokenMessage})",
                isUser = false,
                forgePrompt = forgePrompt
            )
            persistConversation()
            return
        }

        isTyping = true
        val streamingId = UUID.randomUUID().toString()
        messages += ChatMessage(id = streamingId, text = "", isUser = false, isStreaming = true)

        scope.launch {
            val apiKey = ApiKeyStore.getKey(ctx)
            val systemPrompt = ChatPromptBuilder.build(
                personality = appState.personality,
                language = appState.language,
                assistantName = appState.assistantName
            )
            val history = messages
                .filter { it.id != streamingId && !it.isError && it.text.isNotBlank() }
                .map { ChatTurn(isUser = it.isUser, text = it.text) }

            when (val res = GeminiTextClient.reply(apiKey, systemPrompt, history)) {
                is ChatReplyResult.Error -> {
                    val idx = messages.indexOfFirst { it.id == streamingId }
                    if (idx >= 0) {
                        messages[idx] = ChatMessage(
                            id = streamingId,
                            text = res.message,
                            isUser = false,
                            isStreaming = false,
                            isError = true
                        )
                    }
                    isTyping = false
                }
                is ChatReplyResult.Success -> {
                    val full = res.text
                    if (reducedMotion) {
                        val idx = messages.indexOfFirst { it.id == streamingId }
                        if (idx >= 0) {
                            messages[idx] = ChatMessage(id = streamingId, text = full, isUser = false)
                        }
                    } else {
                        val words = full.split(Regex("(?<=\\s)"))
                        val builder = StringBuilder()
                        for (word in words) {
                            builder.append(word)
                            val idx = messages.indexOfFirst { it.id == streamingId }
                            if (idx >= 0) {
                                messages[idx] = ChatMessage(
                                    id = streamingId,
                                    text = builder.toString(),
                                    isUser = false,
                                    isStreaming = true
                                )
                            }
                            delay(20L)
                        }
                        val idx = messages.indexOfFirst { it.id == streamingId }
                        if (idx >= 0) {
                            messages[idx] = ChatMessage(
                                id = streamingId,
                                text = full,
                                isUser = false,
                                isStreaming = false
                            )
                        }
                    }
                    isTyping = false
                    persistConversation()
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Calm 3D Chat Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = NovaSpacing.sm, vertical = NovaSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("chat_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary
                )
            }
            LiaOrb3D(
                state = if (isTyping) NovaOrbState.THINKING else NovaOrbState.IDLE,
                size = 40.dp,
                amplitude = if (isTyping) 0.45f else 0.08f,
                style = appState.orbStyle,
                assistantName = appState.assistantName
            )
            Spacer(modifier = Modifier.width(NovaSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = appState.assistantName,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = if (isTyping) "Typing..." else "Here to help",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isTyping) colors.accent else colors.textSecondary
                )
            }
            if (isTyping) {
                NovaTypingDots(modifier = Modifier.padding(end = 12.dp))
            }
        }

        // Messages
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = NovaSpacing.lg, vertical = NovaSpacing.md),
            verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
        ) {
            if (messages.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = NovaSpacing.xxl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(NovaSpacing.sm)
                    ) {
                        Text(
                            text = "Start a conversation with ${appState.assistantName}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Ask anything in Hindi, Hinglish, or English — or say \"ek cafe ki website banao\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                if (msg.isStreaming && msg.text.isBlank()) {
                    NovaTypingDots(modifier = Modifier.padding(vertical = 8.dp))
                } else {
                    NovaMessageBubble(
                        message = msg,
                        onCopy = { txt ->
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Lia reply", txt))
                            Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
                        },
                        onSpeak = { txt ->
                            tts.setSpeechRate(appState.speechSpeed)
                            tts.speak(txt, TextToSpeech.QUEUE_FLUSH, null, msg.id)
                        },
                        onRetry = {
                            val lastUser = messages.lastOrNull { it.isUser }?.text
                            if (lastUser != null && !isTyping) {
                                messages.remove(msg)
                                sendUserMessage(lastUser, appendUserBubble = false)
                            }
                        },
                        onOpenForge = if (msg.forgePrompt != null) onOpenForge else null
                    )
                }
            }
        }

        // Floating Glass Input Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = NovaSpacing.lg,
                    end = NovaSpacing.lg,
                    top = NovaSpacing.sm,
                    bottom = bottomBarInset + NovaSpacing.md
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .depthSurface(shape = NovaShapes.Pill, elevation = 10.dp)
                    .padding(horizontal = NovaSpacing.sm, vertical = NovaSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
            ) {
                NovaTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = "Message ${appState.assistantName}...",
                    imeAction = ImeAction.Send,
                    onImeAction = { sendUserMessage(input) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field")
                )
                IconButton(
                    onClick = { sendUserMessage(input) },
                    enabled = input.isNotBlank() && !isTyping,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (input.isNotBlank() && !isTyping) colors.accent
                            else colors.surfaceRaised
                        )
                        .testTag("chat_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send message",
                        tint = if (input.isNotBlank() && !isTyping) colors.onAccent else colors.textTertiary
                    )
                }
            }
        }
    }
}
