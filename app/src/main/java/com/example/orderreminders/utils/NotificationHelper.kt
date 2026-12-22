package com.example.orderreminders.utils

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.orderreminders.MainActivity
import com.example.orderreminders.R
import com.example.orderreminders.data.OrderEntity
import com.example.orderreminders.receiver.ReminderReceiver
import com.example.orderreminders.reminder.ReminderEntry
import com.example.orderreminders.reminder.Reminders

object NotificationHelper {

    // Same ids as version 1.0, so sound settings people already chose are kept.
    const val REMINDERS_CHANNEL = "order_reminders_channel"
    private const val NEW_ORDERS_CHANNEL = "new_orders_channel"
    private const val ID = 1

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(REMINDERS_CHANNEL, "تذكيرات الأوردرات", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "بيرن لما ميعاد الأوردر ييجي"
                enableVibration(true)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(NEW_ORDERS_CHANNEL, "أوردرات جديدة", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "لما أوردر يتضاف من موبايل تاني"
            }
        )
    }

    /** False when the app, or just the reminders channel, is muted. */
    fun remindersAllowed(context: Context): Boolean {
        val manager = NotificationManagerCompat.from(context)
        val channel = manager.getNotificationChannelCompat(REMINDERS_CHANNEL)
        return hasPermission(context) && manager.areNotificationsEnabled() &&
            channel?.importance != NotificationManagerCompat.IMPORTANCE_NONE
    }

    fun showReminder(context: Context, entry: ReminderEntry) {
        val title = if (entry.orderNumber > 0) "ميعاد أوردر ${entry.orderNumber}" else "ميعاد أوردر"
        val builder = builder(context, REMINDERS_CHANNEL, entry.orderId)
            .setContentTitle("$title · عميل ${entry.customerCode}")
            .setContentText(entry.items)
            .setStyle(NotificationCompat.BigTextStyle().bigText(entry.items))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setWhen(entry.dueAt)
            .setShowWhen(true)
        if (entry.orderId.isNotEmpty()) {
            builder.addAction(0, "تم", action(context, ReminderReceiver.ACTION_DONE, entry.orderId))
            builder.addAction(
                0, "بعد ${DueText.minutes(Reminders.SNOOZE_MINUTES.toLong())}",
                action(context, ReminderReceiver.ACTION_SNOOZE, entry.orderId)
            )
        }
        if (entry.phone.isNotBlank()) {
            val dial = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", entry.phone, null))
            builder.addAction(0, "اتصال", PendingIntent.getActivity(context, 0, dial, FLAGS))
        }
        post(context, entry.orderId, builder.build())
    }

    fun cancelReminder(context: Context, orderId: String) = NotificationManagerCompat.from(context).cancel(orderId, ID)

    fun showNewOrder(context: Context, order: OrderEntity) {
        val notification = builder(context, NEW_ORDERS_CHANNEL, order.id)
            .setContentTitle("أوردر جديد · عميل ${order.customerCode}")
            .setContentText(order.items.joinToString("، ") { it.name })
            .build()
        post(context, "new-${order.id}", notification)
    }

    fun openOrderIntent(context: Context, orderId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setData(Uri.Builder().scheme("orderreminder").authority("open").appendPath(orderId).build())
            .putExtra(MainActivity.EXTRA_ORDER_ID, orderId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(context, 0, intent, FLAGS)
    }

    private fun builder(context: Context, channel: String, orderId: String) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification_icon)
            .setColor(ContextCompat.getColor(context, R.color.accent))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            // Customer details stay hidden on a locked screen.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(openOrderIntent(context, orderId))
            .setAutoCancel(true)

    private fun action(context: Context, action: String, orderId: String) =
        PendingIntent.getBroadcast(context, 0, ReminderReceiver.intent(context, action, orderId), FLAGS)

    @SuppressLint("MissingPermission")
    private fun post(context: Context, tag: String, notification: Notification) {
        if (!hasPermission(context)) return
        createChannels(context)
        NotificationManagerCompat.from(context).notify(tag, ID, notification)
    }

    private fun hasPermission(context: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
}
