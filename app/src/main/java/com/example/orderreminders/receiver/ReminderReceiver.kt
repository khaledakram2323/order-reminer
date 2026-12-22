package com.example.orderreminders.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.orderreminders.reminder.ReminderEntry
import com.example.orderreminders.reminder.ReminderStore
import com.example.orderreminders.reminder.Reminders
import com.example.orderreminders.repository.OrderRepository
import com.example.orderreminders.utils.NotificationHelper

/** Alarm went off, or a button on the reminder notification was pressed. */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val orderId = intent.data?.lastPathSegment
        if (orderId == null) {
            showLegacyAlarm(context, intent)
            return
        }
        when (intent.action) {
            ACTION_FIRE -> Reminders.onAlarm(context, orderId)
            ACTION_SNOOZE -> Reminders.snooze(context, orderId)
            ACTION_DONE -> {
                Reminders.remove(context, orderId)
                // Saved on the phone first, uploaded when there is internet.
                OrderRepository(context).markAsCompleted(orderId, true)
            }
        }
    }

    /** Alarms set by version 1.0 carry no order id. Honour them until the new store takes over. */
    private fun showLegacyAlarm(context: Context, intent: Intent) {
        val code = intent.getStringExtra("CUSTOMER_CODE") ?: return
        if (ReminderStore(context).isInitialized) return
        NotificationHelper.showReminder(
            context,
            ReminderEntry("", 0, code, "", intent.getStringExtra("ITEM_NAMES").orEmpty(), System.currentTimeMillis())
        )
    }

    companion object {
        const val ACTION_FIRE = "com.example.orderreminders.FIRE"
        const val ACTION_DONE = "com.example.orderreminders.DONE"
        const val ACTION_SNOOZE = "com.example.orderreminders.SNOOZE"

        /** The order id is in the data Uri, which is what makes each order's PendingIntent distinct. */
        fun intent(context: Context, action: String, orderId: String): Intent =
            Intent(context, ReminderReceiver::class.java)
                .setAction(action)
                .setData(Uri.Builder().scheme("orderreminder").authority("order").appendPath(orderId).build())
    }
}
