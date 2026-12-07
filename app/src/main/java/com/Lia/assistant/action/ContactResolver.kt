package com.Lia.assistant.action

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

sealed class ContactLookupResult {
    data class Found(val displayName: String, val phoneNumber: String) : ContactLookupResult()
    object NoPermission : ContactLookupResult()
    object NotFound : ContactLookupResult()
}

object ContactResolver {
    private val PHONE_CHAR_REGEX = Regex("^[0-9+\\-().\\s]+$")

    fun looksLikePhoneNumber(query: String): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return false
        if (!PHONE_CHAR_REGEX.matches(trimmed)) return false
        val digitCount = trimmed.count { it.isDigit() }
        return digitCount >= 5
    }

    fun rankCandidates(
        query: String,
        candidates: List<Pair<String, String>>
    ): Pair<String, String>? {
        val q = query.trim().lowercase()
        if (q.isEmpty() || candidates.isEmpty()) return null

        return candidates.minWithOrNull(
            compareBy<Pair<String, String>> { (name, _) ->
                val lower = name.trim().lowercase()
                when {
                    lower == q -> 0
                    lower.startsWith(q) -> 1
                    lower.contains(q) -> 2
                    else -> 3
                }
            }.thenBy { it.first.length }
                .thenBy { it.first.lowercase() }
        )
    }

    fun lookupAll(ctx: Context, query: String): List<Pair<String, String>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (looksLikePhoneNumber(trimmed)) {
            return listOf(trimmed to trimmed)
        }
        val granted = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return emptyList()

        val results = mutableListOf<Pair<String, String>>()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$trimmed%")

        try {
            ctx.contentResolver.query(
                uri,
                projection,
                selection,
                selectionArgs,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && results.size < 5) {
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                    val num = if (numIdx >= 0) cursor.getString(numIdx)?.trim().orEmpty() else ""
                    if (name.isNotEmpty() && num.isNotEmpty()) {
                        results += (name to num)
                    }
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        }
        return results
    }

    fun lookup(ctx: Context, query: String): ContactLookupResult {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return ContactLookupResult.NotFound
        if (looksLikePhoneNumber(trimmed)) {
            return ContactLookupResult.Found(trimmed, trimmed)
        }

        val granted = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return ContactLookupResult.NoPermission

        val candidates = lookupAll(ctx, trimmed)
        val best = rankCandidates(trimmed, candidates) ?: return ContactLookupResult.NotFound
        return ContactLookupResult.Found(best.first, best.second)
    }
}
