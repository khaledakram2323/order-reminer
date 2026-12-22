package com.example.orderreminders.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.orderreminders.reminder.Reminders
import com.example.orderreminders.worker.ReminderWorker

/** Android drops alarms on reboot, so they are set again here (also after update or clock change). */
class RearmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminders.rearm(context)
        ReminderWorker.schedule(context)
    }
}
