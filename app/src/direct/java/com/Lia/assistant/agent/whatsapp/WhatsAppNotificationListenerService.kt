package com.Lia.assistant.agent.whatsapp

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArrayList

data class UnreadWhatsAppMessage(
    val sender: String,
    val message: String,
    val timestampMs: Long,
    val notificationKey: String
)

object UnreadWhatsAppStore {
    private val messages = CopyOnWriteArrayList<UnreadWhatsAppMessage>()

    fun add(entry: UnreadWhatsAppMessage) {
        messages.add(entry)
        while (messages.size > 50) {
            messages.removeAt(0)
        }
    }

    fun getAll(): List<UnreadWhatsAppMessage> = messages.toList()

    fun markRead(senderQuery: String?) {
        if (senderQuery.isNullOrBlank()) {
            messages.clear()
        } else {
            val q = senderQuery.trim().lowercase()
            messages.removeAll { it.sender.lowercase().contains(q) }
        }
    }

    fun removeByKey(key: String) {
        messages.removeAll { it.notificationKey == key }
    }
}

class WhatsAppNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        val pkg = notification.packageName
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return
        val extras = notification.notification?.extras ?: return
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (sender.isNotEmpty() && text.isNotEmpty()) {
            UnreadWhatsAppStore.add(
                UnreadWhatsAppMessage(
                    sender = sender,
                    message = text,
                    timestampMs = notification.postTime,
                    notificationKey = notification.key
                )
            )
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn?.key?.let { UnreadWhatsAppStore.removeByKey(it) }
    }
}
