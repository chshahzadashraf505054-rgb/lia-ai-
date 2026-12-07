package com.Lia.assistant.action

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import org.json.JSONObject

object CommIntents {
    fun callContact(ctx: Context, target: String): JSONObject {
        when (val lookup = ContactResolver.lookup(ctx, target)) {
            ContactLookupResult.NoPermission -> {
                return JSONObject().put("error", "contacts_permission_missing")
            }
            ContactLookupResult.NotFound -> {
                return JSONObject().put("error", "contact_not_found").put("query", target)
            }
            is ContactLookupResult.Found -> {
                val hasCallPerm = ContextCompat.checkSelfPermission(
                    ctx,
                    Manifest.permission.CALL_PHONE
                ) == PackageManager.PERMISSION_GRANTED

                val action = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
                val intent = Intent(action, Uri.parse("tel:${Uri.encode(lookup.phoneNumber)}")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                return try {
                    ctx.startActivity(intent)
                    JSONObject()
                        .put("status", if (hasCallPerm) "calling" else "dialer_opened_no_permission")
                        .put("contact", lookup.displayName)
                } catch (_: ActivityNotFoundException) {
                    JSONObject().put("error", "dialer_unavailable")
                } catch (_: SecurityException) {
                    val dialIntent = Intent(
                        Intent.ACTION_DIAL,
                        Uri.parse("tel:${Uri.encode(lookup.phoneNumber)}")
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    try {
                        ctx.startActivity(dialIntent)
                        JSONObject()
                            .put("status", "dialer_opened_no_permission")
                            .put("contact", lookup.displayName)
                    } catch (_: Exception) {
                        JSONObject().put("error", "dialer_unavailable")
                    }
                }
            }
        }
    }

    fun resolveWhatsAppPackage(ctx: Context): String? {
        val pm = ctx.packageManager
        val candidates = listOf("com.whatsapp", "com.whatsapp.w4b")
        for (pkg in candidates) {
            try {
                pm.getPackageInfo(pkg, 0)
                return pkg
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun normalizeWhatsAppDigits(rawPhone: String): String {
        return rawPhone.filter { it.isDigit() }
    }

    fun launchMessageComposer(
        ctx: Context,
        target: String,
        message: String,
        channel: String
    ): Pair<Boolean, JSONObject> {
        when (val lookup = ContactResolver.lookup(ctx, target)) {
            ContactLookupResult.NoPermission -> {
                return false to JSONObject().put("error", "contacts_permission_missing")
            }
            ContactLookupResult.NotFound -> {
                return false to JSONObject().put("error", "contact_not_found").put("query", target)
            }
            is ContactLookupResult.Found -> {
                val isWhatsApp = channel.equals("whatsapp", ignoreCase = true)
                val intent = if (isWhatsApp) {
                    val digits = normalizeWhatsAppDigits(lookup.phoneNumber)
                    val url = "https://wa.me/$digits?text=${Uri.encode(message)}"
                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        resolveWhatsAppPackage(ctx)?.let { setPackage(it) }
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                } else {
                    Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${lookup.phoneNumber}")).apply {
                        putExtra("sms_body", message)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }

                return try {
                    ctx.startActivity(intent)
                    true to JSONObject()
                        .put("status", "composer_opened")
                        .put("channel", if (isWhatsApp) "whatsapp" else "sms")
                        .put("contact", lookup.displayName)
                } catch (_: ActivityNotFoundException) {
                    false to JSONObject().put("error", "messaging_app_unavailable")
                } catch (_: SecurityException) {
                    false to JSONObject().put("error", "permission_denied")
                }
            }
        }
    }
}
