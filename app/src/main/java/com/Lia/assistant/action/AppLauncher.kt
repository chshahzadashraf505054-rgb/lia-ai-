package com.Lia.assistant.action

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import org.json.JSONObject
import kotlin.math.abs

data class AppMatch(val label: String, val packageName: String)

object AppLauncher {
    private val WORD_SPLIT = Regex("\\s+")

    fun findApp(query: String, labelToPackage: Map<String, String>): AppMatch? {
        val q = query.trim().lowercase()
        if (q.isEmpty() || labelToPackage.isEmpty()) return null

        labelToPackage[q]?.let { pkg ->
            return AppMatch(label = q, packageName = pkg)
        }

        val queryWords = q.split(WORD_SPLIT).filter { it.isNotBlank() }

        val candidates = labelToPackage.entries.filter { (key, _) ->
            if (key.length < 3) return@filter false
            val keyStartsWithQuery = key.startsWith(q)
            val queryStartsWithKey = q.startsWith(key)
            val wordPrefixMatch = queryWords.isNotEmpty() && run {
                val keyWords = key.split(WORD_SPLIT).filter { it.isNotBlank() }
                queryWords.all { qw -> keyWords.any { kw -> kw.startsWith(qw) } }
            }
            keyStartsWithQuery || queryStartsWithKey || wordPrefixMatch
        }

        val best = candidates.minWithOrNull(
            compareBy<Map.Entry<String, String>> { abs(it.key.length - q.length) }
                .thenBy { it.key.length }
                .thenBy { it.key }
        ) ?: return null

        return AppMatch(label = best.key, packageName = best.value)
    }

    suspend fun openApp(ctx: Context, appName: String): JSONObject {
        val clean = appName.trim()
        if (clean.isEmpty()) {
            return JSONObject().put("error", "app_name_required")
        }
        val map = InstalledAppLabelCache.get(ctx)
        val match = findApp(clean, map)
            ?: return JSONObject().put("error", "app_not_found").put("query", clean)

        return try {
            val launchIntent = ctx.packageManager.getLaunchIntentForPackage(match.packageName)
                ?: return JSONObject().put("error", "app_not_launchable").put("app", match.label)
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(launchIntent)
            JSONObject()
                .put("status", "opened")
                .put("app", match.label)
                .put("package", match.packageName)
        } catch (_: ActivityNotFoundException) {
            JSONObject().put("error", "activity_not_found").put("app", match.label)
        } catch (_: SecurityException) {
            JSONObject().put("error", "permission_denied").put("app", match.label)
        }
    }
}
