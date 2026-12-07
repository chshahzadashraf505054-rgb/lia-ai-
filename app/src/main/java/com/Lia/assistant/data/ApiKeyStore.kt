package com.Lia.assistant.data

import android.content.Context
import android.content.SharedPreferences

object ApiKeyStore {
    private const val PREFS_NAME = "nova_prefs"
    private const val KEY_GEMINI_API = "gemini_api_key"

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getKey(ctx: Context): String {
        return prefs(ctx).getString(KEY_GEMINI_API, "")?.trim().orEmpty()
    }

    fun saveKey(ctx: Context, key: String) {
        prefs(ctx).edit().putString(KEY_GEMINI_API, key.trim()).apply()
    }

    fun hasKey(ctx: Context): Boolean {
        return getKey(ctx).isNotBlank()
    }
}
