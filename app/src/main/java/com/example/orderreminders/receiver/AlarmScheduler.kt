package com.example.orderreminders.receiver

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.orderreminders.reminder.ReminderEntry
import com.example.orderreminders.utils.NotificationHelper

object AlarmScheduler {

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms(context).canScheduleExactAlarms()

    /** One alarm per order: scheduling the same order again replaces its alarm. */
    fun schedule(context: Context, entry: ReminderEntry) {
        val operation = pendingIntent(context, entry.orderId)
        if (canScheduleExact(context)) {
            // The alarm-clock kind is the only one battery saving never delays.
            val open = NotificationHelper.openOrderIntent(context, entry.orderId)
            alarms(context).setAlarmClock(AlarmManager.AlarmClockInfo(entry.triggerAt, open), operation)
        } else {
            alarms(context).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, entry.triggerAt, operation)
        }
    }

    fun cancel(context: Context, orderId: String) = alarms(context).cancel(pendingIntent(context, orderId))

    private fun alarms(context: Context) = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun pendingIntent(context: Context, orderId: String): PendingIntent =
        PendingIntent.getBroadcast(
            context, 0, ReminderReceiver.intent(context, ReminderReceiver.ACTION_FIRE, orderId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
