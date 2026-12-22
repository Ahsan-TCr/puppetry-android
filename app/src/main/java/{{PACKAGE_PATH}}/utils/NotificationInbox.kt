package {{PACKAGE_NAME}}.utils

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class InboxNotification(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val body: String,
    val type: String = "INFO", // INFO, ANNOUNCEMENT, REMINDER, ALERT
    val timestampMs: Long = System.currentTimeMillis(),
    val isRead: Boolean = false,
    val dedupeKey: String = ""
)

/**
 * In-App Notification Inbox persisted in [LocalStore] (globally scoped).
 * Receives RemoteCloudSync announcements, DailyReminderReceiver alerts, and AutomationEngine warnings.
 */
object NotificationInbox {

    private const val STORAGE_KEY = "global_notification_inbox_v1"
    private const val MAX_ITEMS = 60

    private val _notifications = MutableStateFlow<List<InboxNotification>>(emptyList())
    val notificationsFlow: StateFlow<List<InboxNotification>> = _notifications.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            _notifications.value = loadFromStore(context)
            initialized = true
        }
    }

    fun push(
        context: Context,
        title: String,
        body: String,
        type: String = "INFO",
        dedupeKey: String = ""
    ) {
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        if (cleanTitle.isEmpty() && cleanBody.isEmpty()) return
        init(context)

        val current = _notifications.value
        if (dedupeKey.isNotBlank() && current.any { it.dedupeKey == dedupeKey }) {
            return
        }

        val entry = InboxNotification(
            id = UUID.randomUUID().toString(),
            title = cleanTitle.ifBlank { "Notification" },
            body = cleanBody,
            type = type,
            timestampMs = System.currentTimeMillis(),
            isRead = false,
            dedupeKey = dedupeKey
        )
        val updated = (listOf(entry) + current).take(MAX_ITEMS)
        _notifications.value = updated
        saveToStore(context, updated)
    }

    fun markRead(context: Context, id: String) {
        init(context)
        val updated = _notifications.value.map {
            if (it.id == id) it.copy(isRead = true) else it
        }
        _notifications.value = updated
        saveToStore(context, updated)
    }

    fun markAllRead(context: Context) {
        init(context)
        val updated = _notifications.value.map { it.copy(isRead = true) }
        _notifications.value = updated
        saveToStore(context, updated)
    }

    fun delete(context: Context, id: String) {
        init(context)
        val updated = _notifications.value.filterNot { it.id == id }
        _notifications.value = updated
        saveToStore(context, updated)
    }

    fun clearAll(context: Context) {
        init(context)
        _notifications.value = emptyList()
        saveToStore(context, emptyList())
    }

    private fun loadFromStore(context: Context): List<InboxNotification> {
        val array = LocalStore.getJsonArray(context, STORAGE_KEY)
        val list = mutableListOf<InboxNotification>()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val title = o.optString("title").trim()
            if (title.isEmpty()) continue
            list.add(
                InboxNotification(
                    id = o.optString("id").ifBlank { "notif_$i" },
                    title = title,
                    body = o.optString("body").trim(),
                    type = o.optString("type").ifBlank { "INFO" },
                    timestampMs = o.optLong("timestampMs", System.currentTimeMillis()),
                    isRead = o.optBoolean("isRead", false),
                    dedupeKey = o.optString("dedupeKey").trim()
                )
            )
        }
        return list
    }

    private fun saveToStore(context: Context, list: List<InboxNotification>) {
        val array = JSONArray()
        list.forEach { n ->
            array.put(
                JSONObject().apply {
                    put("id", n.id)
                    put("title", n.title)
                    put("body", n.body)
                    put("type", n.type)
                    put("timestampMs", n.timestampMs)
                    put("isRead", n.isRead)
                    put("dedupeKey", n.dedupeKey)
                }
            )
        }
        LocalStore.putJsonArray(context, STORAGE_KEY, array)
    }
}
