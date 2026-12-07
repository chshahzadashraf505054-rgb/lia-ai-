package com.Lia.assistant.license

import android.content.Context
import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LicenseInfo(
    val active: Boolean = true,
    val plan: String = "Play",
    val expiresAt: Long = 0L,
    val statusText: String = "",
    val blocked: Boolean = false,
    val hasRememberedKey: Boolean = false
)

object AccessKeyManager {
    private val _info = MutableStateFlow(LicenseInfo())
    val info: StateFlow<LicenseInfo> = _info.asStateFlow()

    fun refreshInfo(ctx: Context) {}

    suspend fun liveCheck(ctx: Context, onBlockedDuringSession: (() -> Unit)? = null) {}

    fun checkVoiceAccessError(ctx: Context): String? = null

    fun checkToolAccessError(ctx: Context): String? = null
}

@Composable
fun AccessKeyBanner(onOpenProfile: () -> Unit) {
    // No licensing banner in Google Play edition
}

@Composable
fun AccessKeySection() {
    // No licensing section in Google Play edition
}
