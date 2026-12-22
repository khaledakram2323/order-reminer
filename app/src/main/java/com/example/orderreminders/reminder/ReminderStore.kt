package com.example.orderreminders.reminder

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Saves the reminders on the phone itself. */
class ReminderStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("ReminderStore", Context.MODE_PRIVATE)

    val isInitialized: Boolean get() = prefs.contains(KEY)

    fun load(): Map<String, ReminderEntry> {
        val array = runCatching { JSONArray(prefs.getString(KEY, "[]")) }.getOrElse { JSONArray() }
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            ReminderEntry(
                orderId = o.getString("id"),
                orderNumber = o.optInt("no"),
                customerCode = o.optString("code"),
                phone = o.optString("phone"),
                items = o.optString("items"),
                dueAt = o.getLong("due"),
                snoozedUntil = if (o.has("snooze")) o.getLong("snooze") else null,
                fired = o.optBoolean("fired")
            )
        }.associateBy { it.orderId }
    }

    /** commit(), not apply(): a receiver's process can be killed right after it returns. */
    fun save(entries: Collection<ReminderEntry>) {
        val array = JSONArray()
        entries.forEach { e ->
            array.put(JSONObject().apply {
                put("id", e.orderId)
                put("no", e.orderNumber)
                put("code", e.customerCode)
                put("phone", e.phone)
                put("items", e.items)
                put("due", e.dueAt)
                e.snoozedUntil?.let { put("snooze", it) }
                put("fired", e.fired)
            })
        }
        prefs.edit().putString(KEY, array.toString()).commit()
    }

    fun clear() {
        prefs.edit().clear().commit()
    }

    private companion object { const val KEY = "entries" }
}
