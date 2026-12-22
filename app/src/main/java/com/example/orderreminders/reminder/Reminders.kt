package com.example.orderreminders.reminder

import android.content.Context
import com.example.orderreminders.data.OrderEntity
import com.example.orderreminders.receiver.AlarmScheduler
import com.example.orderreminders.utils.NotificationHelper

/** The single entry point for everything about reminders on this phone. */
object Reminders {

    const val SNOOZE_MINUTES = 10
    private const val TEST_ID = "test"

    /** Call whenever the order list changes: alarms are made to match it exactly. */
    @Synchronized
    fun sync(context: Context, orders: List<OrderEntity>) {
        val store = ReminderStore(context)
        val previous = store.load()
        val plan = ReminderPlanner.plan(orders, previous, System.currentTimeMillis(), !store.isInitialized)
        apply(context, store, plan)
        // A new time makes the notification of the old time out of date.
        plan.entries.filter { !it.fired && previous[it.orderId]?.fired == true }
            .forEach { NotificationHelper.cancelReminder(context, it.orderId) }
    }

    /** After reboot, app update or a clock change. Works without internet. */
    @Synchronized
    fun rearm(context: Context) {
        val store = ReminderStore(context)
        if (store.isInitialized) apply(context, store, ReminderPlanner.rearm(store.load().values, System.currentTimeMillis()))
    }

    @Synchronized
    fun onAlarm(context: Context, orderId: String) {
        val store = ReminderStore(context)
        val entries = store.load().toMutableMap()
        val entry = entries[orderId] ?: return
        if (entry.fired) return
        // The clock was moved back, or the time changed: wait for the right moment.
        if (entry.triggerAt > System.currentTimeMillis() + 1000) return AlarmScheduler.schedule(context, entry)
        val shown = entry.copy(fired = true, snoozedUntil = null)
        entries[orderId] = shown
        store.save(entries.values)
        NotificationHelper.showReminder(context, shown)
    }

    @Synchronized
    fun snooze(context: Context, orderId: String, minutes: Int = SNOOZE_MINUTES) {
        val store = ReminderStore(context)
        val entries = store.load().toMutableMap()
        val entry = entries[orderId] ?: return
        val snoozed = entry.copy(snoozedUntil = System.currentTimeMillis() + minutes * 60_000L, fired = false)
        entries[orderId] = snoozed
        store.save(entries.values)
        AlarmScheduler.schedule(context, snoozed)
        NotificationHelper.cancelReminder(context, orderId)
    }

    @Synchronized
    fun remove(context: Context, orderId: String) {
        val store = ReminderStore(context)
        store.save(store.load().values.filter { it.orderId != orderId })
        AlarmScheduler.cancel(context, orderId)
        NotificationHelper.cancelReminder(context, orderId)
    }

    /** A trial reminder in ten seconds. It has no order behind it, so the next sync forgets it. */
    @Synchronized
    fun test(context: Context) {
        val store = ReminderStore(context)
        val entry = ReminderEntry(
            TEST_ID, 0, "تجربة", "", "لو شايف ده، يبقى التذكيرات شغالة تمام", System.currentTimeMillis() + 10_000
        )
        store.save(store.load().values.filter { it.orderId != TEST_ID } + entry)
        AlarmScheduler.schedule(context, entry)
    }

    /** On logout: the next account must not get this account's reminders. */
    @Synchronized
    fun clear(context: Context) {
        val store = ReminderStore(context)
        store.load().keys.forEach {
            AlarmScheduler.cancel(context, it)
            NotificationHelper.cancelReminder(context, it)
        }
        store.clear()
    }

    private fun apply(context: Context, store: ReminderStore, plan: ReminderPlanner.Plan) {
        store.save(plan.entries)
        plan.cancel.forEach {
            AlarmScheduler.cancel(context, it)
            NotificationHelper.cancelReminder(context, it)
        }
        // Android allows 500 alarms per app; the periodic worker arms the rest as these pass.
        plan.arm.take(300).forEach { AlarmScheduler.schedule(context, it) }
        plan.showNow.forEach { NotificationHelper.showReminder(context, it) }
    }
}
