package com.Lia.assistant.action

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object InstalledAppLabelCache {
    private const val TTL_MS = 15 * 60 * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    @Volatile
    private var cachedMap: Map<String, String> = emptyMap()
    @Volatile
    private var lastBuiltAtMs: Long = 0L

    fun prewarm(ctx: Context) {
        val appCtx = ctx.applicationContext
        scope.launch {
            get(appCtx)
        }
    }

    suspend fun get(ctx: Context): Map<String, String> {
        val now = System.currentTimeMillis()
        val existing = cachedMap
        if (existing.isNotEmpty() && (now - lastBuiltAtMs) < TTL_MS) {
            return existing
        }
        return mutex.withLock {
            val recheckNow = System.currentTimeMillis()
            if (cachedMap.isNotEmpty() && (recheckNow - lastBuiltAtMs) < TTL_MS) {
                return@withLock cachedMap
            }
            val built = withContext(Dispatchers.IO) {
                buildAppMap(ctx.applicationContext)
            }
            cachedMap = built
            lastBuiltAtMs = System.currentTimeMillis()
            built
        }
    }

    fun invalidate() {
        lastBuiltAtMs = 0L
    }

    private fun buildAppMap(ctx: Context): Map<String, String> {
        val pm = ctx.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = try {
            pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        } catch (_: Exception) {
            emptyList()
        }

        val map = LinkedHashMap<String, String>()
        for (info in resolveInfos) {
            val pkg = info.activityInfo?.packageName ?: continue
            val label = info.loadLabel(pm).toString().trim().lowercase()
            if (label.isNotEmpty() && !map.containsKey(label)) {
                map[label] = pkg
            }
        }
        return map
    }
}
