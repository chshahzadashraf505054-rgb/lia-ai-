package com.Lia.assistant.license

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.theme.LocalNovaColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class LicenseInfo(
    val active: Boolean = false,
    val plan: String = "",
    val expiresAt: Long = 0L,
    val statusText: String = "Checking license...",
    val blocked: Boolean = false,
    val hasRememberedKey: Boolean = false
)

object AccessKeyManager {
    private const val PREFS_NAME = "lia_access_key"
    private const val KEY_ACCESS = "key"
    private const val KEY_PLAN = "plan"
    private const val KEY_EXPIRES_AT = "expires_at"
    private const val KEY_ACTIVE = "active"
    private const val KEY_BLOCKED = "blocked"
    private const val KEY_LAST_REMOTE_CHECK = "last_remote_check"
    private const val LIVE_CHECK_INTERVAL_MS = 3L * 60L * 60L * 1000L
    private const val CONFIG_ASSET_NAME = "licensing-config.json"

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val _info = MutableStateFlow(LicenseInfo())
    val info: StateFlow<LicenseInfo> = _info.asStateFlow()

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun readEndpointFromConfig(ctx: Context): String? {
        return try {
            val raw = ctx.assets.open(CONFIG_ASSET_NAME).bufferedReader().use { it.readText() }
            val json = JSONObject(raw)
            json.optString("endpoint").trim().ifEmpty { null }
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("HardwareIds")
    private fun deviceId(ctx: Context): String {
        return Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
    }

    fun refreshInfo(ctx: Context): LicenseInfo {
        val appCtx = ctx.applicationContext
        val p = prefs(appCtx)
        val key = p.getString(KEY_ACCESS, "").orEmpty()
        val plan = p.getString(KEY_PLAN, "").orEmpty()
        val expiresAt = p.getLong(KEY_EXPIRES_AT, 0L)
        val blocked = p.getBoolean(KEY_BLOCKED, false)
        val configured = readEndpointFromConfig(appCtx) != null
        val eval = AccessKeyRules.evaluate(
            hasKey = key.isNotBlank(),
            plan = plan,
            expiresAtMs = expiresAt,
            blocked = blocked,
            configured = configured,
            nowMs = System.currentTimeMillis()
        )
        val next = LicenseInfo(
            active = eval.isActive && p.getBoolean(KEY_ACTIVE, eval.isActive),
            plan = plan,
            expiresAt = expiresAt,
            statusText = eval.statusText,
            blocked = blocked,
            hasRememberedKey = key.isNotBlank()
        )
        _info.value = next
        return next
    }

    suspend fun activate(ctx: Context, rawKey: String): LicenseInfo = withContext(Dispatchers.IO) {
        val appCtx = ctx.applicationContext
        val key = rawKey.trim()
        val endpoint = readEndpointFromConfig(appCtx)
        if (endpoint == null) {
            val notConfigured = LicenseInfo(
                active = false,
                statusText = "Licensing not configured",
                hasRememberedKey = key.isNotBlank()
            )
            _info.value = notConfigured
            return@withContext notConfigured
        }
        if (key.isBlank()) {
            val empty = LicenseInfo(active = false, statusText = "Enter an access key")
            _info.value = empty
            return@withContext empty
        }

        return@withContext try {
            val bodyJson = JSONObject()
                .put("action", "activate")
                .put("key", key)
                .put("device_id", deviceId(appCtx))
            val req = Request.Builder()
                .url(endpoint)
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                val blocked = json.optBoolean("blocked", false)
                val active = resp.isSuccessful && json.optBoolean("active", false) && !blocked
                val plan = json.optString("plan", "Direct")
                val expiresAt = json.optLong("expires_at", 0L)
                prefs(appCtx).edit()
                    .putString(KEY_ACCESS, key)
                    .putString(KEY_PLAN, plan)
                    .putLong(KEY_EXPIRES_AT, expiresAt)
                    .putBoolean(KEY_ACTIVE, active)
                    .putBoolean(KEY_BLOCKED, blocked)
                    .putLong(KEY_LAST_REMOTE_CHECK, System.currentTimeMillis())
                    .apply()
                refreshInfo(appCtx)
            }
        } catch (_: IOException) {
            val offline = _info.value.copy(statusText = "Network error while activating key")
            _info.value = offline
            offline
        } catch (_: Exception) {
            val err = _info.value.copy(statusText = "Could not verify access key")
            _info.value = err
            err
        }
    }

    suspend fun liveCheck(ctx: Context, onBlockedDuringSession: (() -> Unit)? = null) =
        withContext(Dispatchers.IO) {
            val appCtx = ctx.applicationContext
            val current = refreshInfo(appCtx)
            val endpoint = readEndpointFromConfig(appCtx) ?: return@withContext
            val p = prefs(appCtx)
            val key = p.getString(KEY_ACCESS, "").orEmpty()
            if (key.isBlank()) return@withContext

            val lastCheck = p.getLong(KEY_LAST_REMOTE_CHECK, 0L)
            val now = System.currentTimeMillis()
            if ((now - lastCheck) < LIVE_CHECK_INTERVAL_MS) {
                if (current.blocked) onBlockedDuringSession?.invoke()
                return@withContext
            }

            try {
                val bodyJson = JSONObject()
                    .put("action", "check")
                    .put("key", key)
                    .put("device_id", deviceId(appCtx))
                val req = Request.Builder()
                    .url(endpoint)
                    .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use // Fail open on transient server/network issues
                    val raw = resp.body?.string().orEmpty()
                    if (raw.isBlank()) return@use
                    val json = JSONObject(raw)
                    val blocked = json.optBoolean("blocked", false)
                    val active = json.optBoolean("active", true) && !blocked
                    val plan = json.optString("plan", p.getString(KEY_PLAN, "").orEmpty())
                    val expiresAt = json.optLong("expires_at", p.getLong(KEY_EXPIRES_AT, 0L))
                    p.edit()
                        .putBoolean(KEY_ACTIVE, active)
                        .putBoolean(KEY_BLOCKED, blocked)
                        .putString(KEY_PLAN, plan)
                        .putLong(KEY_EXPIRES_AT, expiresAt)
                        .putLong(KEY_LAST_REMOTE_CHECK, now)
                        .apply()
                    refreshInfo(appCtx)
                    if (blocked || !active) {
                        onBlockedDuringSession?.invoke()
                    }
                }
            } catch (_: IOException) {
                // Fail open on network errors so cached offline state continues working
            } catch (_: Exception) {
                // Fail open on transient parsing/network errors
            }
        }

    fun checkVoiceAccessError(ctx: Context): String? {
        val current = refreshInfo(ctx)
        return if (current.active) null else "Access key required: ${current.statusText}"
    }

    fun checkToolAccessError(ctx: Context): String? {
        val current = refreshInfo(ctx)
        return if (current.active) null else "Tool unavailable: ${current.statusText}"
    }
}

@Composable
fun AccessKeyBanner(onOpenProfile: () -> Unit) {
    val ctx = LocalContext.current
    val info by AccessKeyManager.info.collectAsState()
    val colors = LocalNovaColors.current

    if (info.active) return

    NovaGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        onClick = onOpenProfile
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = "Access key required",
                tint = colors.accent
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Direct Edition License",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                Text(
                    text = info.statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            NovaButton(
                text = "Manage",
                style = NovaButtonStyle.SECONDARY,
                onClick = onOpenProfile,
                modifier = Modifier.testTag("manage_access_key_button")
            )
        }
    }
}

@Composable
fun AccessKeySection() {
    val ctx = LocalContext.current
    val info by AccessKeyManager.info.collectAsState()
    val colors = LocalNovaColors.current
    val scope = rememberCoroutineScope()
    var keyInput by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    NovaGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (info.active) Icons.Rounded.VerifiedUser else Icons.Rounded.Key,
                    contentDescription = "License status",
                    tint = if (info.active) colors.success else colors.accent
                )
                Column {
                    Text(
                        text = "Direct Access Key",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = info.statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (info.active) colors.success else colors.textSecondary
                    )
                }
            }

            NovaTextField(
                value = keyInput,
                onValueChange = { keyInput = it },
                placeholder = "Paste direct access key",
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("access_key_input")
            )

            NovaButton(
                text = if (busy) "Activating..." else "Activate Key",
                enabled = !busy && keyInput.isNotBlank(),
                onClick = {
                    busy = true
                    scope.launch {
                        AccessKeyManager.activate(ctx, keyInput)
                        busy = false
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("activate_access_key_button")
            )
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}
