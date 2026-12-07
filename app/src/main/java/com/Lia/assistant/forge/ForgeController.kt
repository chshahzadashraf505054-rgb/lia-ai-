package com.Lia.assistant.forge

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.Lia.assistant.MainActivity
import com.Lia.assistant.R
import com.Lia.assistant.data.ApiKeyStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicLong

class ForgeFileProvider : FileProvider()

object ForgeController {
    const val EXTRA_OPEN_FORGE = "extra_open_forge"
    private const val CHANNEL_ID = "lia_website_forge"
    private const val NOTIFICATION_ID = 4201
    private const val EMIT_THROTTLE_MS = 120L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val buildIdCounter = AtomicLong(0L)

    private val _state = MutableStateFlow(ForgeUiState())
    val state: StateFlow<ForgeUiState> = _state.asStateFlow()

    private val _pendingOpen = MutableStateFlow(false)
    val pendingOpen: StateFlow<Boolean> = _pendingOpen.asStateFlow()

    @Volatile
    var isForgeScreenVisible: Boolean = false

    @Volatile
    private var currentHtmlBuffer = StringBuilder()
    private var activeJob: Job? = null

    fun requestOpen() {
        _pendingOpen.value = true
    }

    fun consumePendingOpen() {
        _pendingOpen.value = false
    }

    fun partialHtml(): String = ForgeHtml.stripFences(currentHtmlBuffer.toString())

    fun start(ctx: Context, prompt: String, openScreen: Boolean = true): ForgeStartResult {
        val appCtx = ctx.applicationContext
        if (_state.value.phase == ForgePhase.BUILDING) {
            if (openScreen) requestOpen()
            return ForgeStartResult.Busy
        }
        if (!ApiKeyStore.hasKey(appCtx)) {
            return ForgeStartResult.MissingKey
        }
        if (!isOnline(appCtx)) {
            return ForgeStartResult.Offline
        }

        val cleanPrompt = prompt.trim().ifEmpty { "Interactive modern landing page" }
        val buildId = buildIdCounter.incrementAndGet()
        launchBuild(appCtx, cleanPrompt, isEdit = false, baseHtml = null, buildId = buildId)
        if (openScreen) requestOpen()
        return ForgeStartResult.Started
    }

    fun edit(ctx: Context, change: String): ForgeStartResult {
        val appCtx = ctx.applicationContext
        if (_state.value.phase == ForgePhase.BUILDING) {
            return ForgeStartResult.Busy
        }
        val existingFile = _state.value.file
        val existingHtml = if (existingFile != null && existingFile.exists()) {
            existingFile.readText()
        } else {
            partialHtml()
        }
        if (existingHtml.isBlank()) {
            return ForgeStartResult.NothingToEdit
        }
        if (!ApiKeyStore.hasKey(appCtx)) {
            return ForgeStartResult.MissingKey
        }
        if (!isOnline(appCtx)) {
            return ForgeStartResult.Offline
        }
        val buildId = buildIdCounter.incrementAndGet()
        launchBuild(appCtx, change.trim(), isEdit = true, baseHtml = existingHtml, buildId = buildId)
        requestOpen()
        return ForgeStartResult.Started
    }

    fun retry(ctx: Context): ForgeStartResult {
        val current = _state.value
        val prompt = current.prompt.ifBlank { return ForgeStartResult.NothingToEdit }
        return if (current.isEdit && current.file != null && current.file.exists()) {
            edit(ctx, prompt)
        } else {
            start(ctx, prompt, openScreen = true)
        }
    }

    fun cancel() {
        activeJob?.cancel()
        activeJob = null
        val cur = _state.value
        if (cur.phase == ForgePhase.BUILDING) {
            _state.value = cur.copy(
                phase = ForgePhase.CANCELLED,
                log = (cur.log + "Build cancelled").takeLast(20),
                logSeq = cur.logSeq + 1
            )
        }
    }

    fun reset() {
        activeJob?.cancel()
        activeJob = null
        currentHtmlBuffer = StringBuilder()
        _state.value = ForgeUiState()
    }

    fun openSaved(file: File) {
        activeJob?.cancel()
        activeJob = null
        val html = if (file.exists()) file.readText() else ""
        currentHtmlBuffer = StringBuilder(html)
        val detection = ForgeStageDetector.detect(html)
        _state.value = ForgeUiState(
            phase = ForgePhase.DONE,
            prompt = file.nameWithoutExtension,
            isEdit = false,
            stage = ForgeStage.POLISH,
            progress = 1f,
            metrics = ForgeMetrics(
                chars = html.length,
                sections = detection.sections.size
            ),
            sections = detection.sections,
            log = listOf("Loaded ${file.name}"),
            logSeq = 1L,
            buildId = buildIdCounter.incrementAndGet(),
            file = file
        )
        requestOpen()
    }

    fun savedWebsites(ctx: Context): List<File> {
        val dir = websitesDir(ctx)
        return dir.listFiles { f -> f.isFile && f.extension.equals("html", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    fun deleteWebsite(file: File) {
        if (file.exists()) {
            file.delete()
        }
        if (_state.value.file?.absolutePath == file.absolutePath) {
            _state.value = ForgeUiState()
        }
    }

    private fun websitesDir(ctx: Context): File {
        return File(ctx.applicationContext.filesDir, "Websites").apply { mkdirs() }
    }

    private fun launchBuild(
        appCtx: Context,
        prompt: String,
        isEdit: Boolean,
        baseHtml: String?,
        buildId: Long
    ) {
        activeJob?.cancel()
        currentHtmlBuffer = StringBuilder()
        val initialLogs = listOf("Conceiving architecture")
        _state.value = ForgeUiState(
            phase = ForgePhase.BUILDING,
            prompt = prompt,
            isEdit = isEdit,
            stage = ForgeStage.CONCEIVING,
            progress = 0.05f,
            log = initialLogs,
            logSeq = 1L,
            buildId = buildId
        )

        activeJob = scope.launch {
            val apiKey = ApiKeyStore.getKey(appCtx)
            var attemptPrompt = if (isEdit && baseHtml != null) {
                ForgeSystemPrompt.forEdit(baseHtml, prompt)
            } else {
                ForgeSystemPrompt.forNewSite(prompt)
            }

            var overloadedRetried = false
            var originalityRetried = false

            while (true) {
                currentHtmlBuffer = StringBuilder()
                val startMs = System.currentTimeMillis()
                var lastEmitMs = 0L
                var lastStage = ForgeStage.CONCEIVING
                var lastLoggedKbBucket = 0
                val loggedSections = HashSet<String>()
                val logs = mutableListOf(lastStage.label)
                var logSeq = _state.value.logSeq

                var streamError: String? = null
                var streamOverloaded = false
                var finishReason: String? = null

                WebsiteForgeClient.streamHtml(apiKey, attemptPrompt).collect { event ->
                    when (event) {
                        is ForgeStreamEvent.Chunk -> {
                            currentHtmlBuffer.append(event.text)
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= EMIT_THROTTLE_MS) {
                                lastEmitMs = now
                                val partial = partialHtml()
                                val detection = ForgeStageDetector.detect(partial)
                                if (detection.stage != lastStage) {
                                    lastStage = detection.stage
                                    logs += detection.stage.label
                                    logSeq++
                                }
                                for (sec in detection.sections) {
                                    if (loggedSections.add(sec)) {
                                        logs += "Laying out $sec"
                                        logSeq++
                                    }
                                }
                                val kbBucket = partial.length / 10240
                                if (kbBucket > lastLoggedKbBucket) {
                                    lastLoggedKbBucket = kbBucket
                                    logs += "${kbBucket * 10} KB streamed"
                                    logSeq++
                                }

                                val elapsedSec = ((now - startMs) / 1000L).toInt().coerceAtLeast(1)
                                val estTokens = partial.length / 4f
                                val tps = estTokens / elapsedSec.toFloat()

                                _state.value = _state.value.copy(
                                    stage = detection.stage,
                                    progress = detection.progress,
                                    metrics = ForgeMetrics(
                                        chars = partial.length,
                                        sections = detection.sections.size,
                                        elapsedSec = elapsedSec,
                                        tokensPerSec = tps
                                    ),
                                    sections = detection.sections,
                                    log = logs.takeLast(16),
                                    logSeq = logSeq
                                )
                            }
                        }
                        is ForgeStreamEvent.Finished -> {
                            finishReason = event.finishReason
                        }
                        is ForgeStreamEvent.Failed -> {
                            streamError = event.message
                            streamOverloaded = event.isOverloaded
                        }
                    }
                }

                if (streamOverloaded && !overloadedRetried) {
                    overloadedRetried = true
                    logs += "Gemini busy — retrying..."
                    logSeq++
                    _state.value = _state.value.copy(log = logs.takeLast(16), logSeq = logSeq)
                    delay(4000L)
                    continue
                }

                if (streamError != null) {
                    _state.value = _state.value.copy(
                        phase = ForgePhase.FAILED,
                        error = streamError
                    )
                    return@launch
                }

                val stripped = partialHtml()
                val needsRetryForShortOrIncomplete =
                    stripped.length < 1500 || !ForgeHtml.hasClosingHtml(stripped)

                if (needsRetryForShortOrIncomplete && !originalityRetried && stripped.length < 14000) {
                    originalityRetried = true
                    attemptPrompt = ForgeSystemPrompt.forNewSite(
                        prompt,
                        extraRetryHint = "write completely original markup, copy and code; finish the whole page"
                    )
                    logs += "Refining original markup..."
                    logSeq++
                    _state.value = _state.value.copy(log = logs.takeLast(16), logSeq = logSeq)
                    continue
                }

                val finalHtml = when {
                    ForgeHtml.hasClosingHtml(stripped) && ForgeHtml.looksLikeHtml(stripped) -> stripped
                    stripped.length >= 14000 && ForgeHtml.looksLikeHtml(stripped) -> ForgeHtml.repairTruncated(stripped)
                    else -> {
                        val reasonSuffix = finishReason?.takeIf { it != "STOP" }?.let { " ($it)" } ?: ""
                        _state.value = _state.value.copy(
                            phase = ForgePhase.FAILED,
                            error = "Gemini stopped before finishing$reasonSuffix"
                        )
                        return@launch
                    }
                }

                val safeHtml = ForgeHtml.withSafetyNet(finalHtml)
                val outFile = File(websitesDir(appCtx), "website_${System.currentTimeMillis()}.html")
                outFile.writeText(safeHtml)

                val detection = ForgeStageDetector.detect(safeHtml)
                val elapsedSec = ((System.currentTimeMillis() - startMs) / 1000L).toInt().coerceAtLeast(1)
                _state.value = _state.value.copy(
                    phase = ForgePhase.DONE,
                    stage = ForgeStage.POLISH,
                    progress = 1f,
                    metrics = ForgeMetrics(
                        chars = safeHtml.length,
                        sections = detection.sections.size,
                        elapsedSec = elapsedSec,
                        tokensPerSec = (safeHtml.length / 4f) / elapsedSec.toFloat()
                    ),
                    sections = detection.sections,
                    log = (logs + "Website ready").takeLast(16),
                    logSeq = logSeq + 1,
                    file = outFile,
                    error = null
                )

                if (!isForgeScreenVisible) {
                    postReadyNotification(appCtx)
                }
                return@launch
            }
        }
    }

    private fun postReadyNotification(ctx: Context) {
        try {
            val manager = ctx.getSystemService(NotificationManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    ctx.getString(R.string.forge_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                manager.createNotificationChannel(channel)
            }
            val openIntent = Intent(ctx, MainActivity::class.java).apply {
                putExtra(EXTRA_OPEN_FORGE, true)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pending = PendingIntent.getActivity(
                ctx,
                4202,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Your website is ready")
                .setContentText("Tap to reveal your finished 3D website.")
                .setAutoCancel(true)
                .setContentIntent(pending)
                .build()
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun isOnline(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
