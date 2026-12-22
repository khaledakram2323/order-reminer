package com.example.orderreminders.reminder

import com.example.orderreminders.data.OrderEntity

/** What this phone knows about one order's reminder. Kept on disk so it survives reboot and no internet. */
data class ReminderEntry(
    val orderId: String,
    val orderNumber: Int,
    val customerCode: String,
    val phone: String,
    val items: String,
    val dueAt: Long,
    val snoozedUntil: Long? = null,
    /** True once the reminder for the current [dueAt] was shown (or was too old to show). */
    val fired: Boolean = false
) {
    val triggerAt: Long get() = snoozedUntil ?: dueAt
}

/** Decides which reminders to arm, cancel or show now. No Android code here, so it is unit tested. */
object ReminderPlanner {

    /** A reminder missed while the phone was off is still shown if it is at most this late. */
    const val MISSED_WINDOW_MS = 12 * 60 * 60 * 1000L

    data class Plan(
        val entries: List<ReminderEntry>,
        val arm: List<ReminderEntry>,
        val cancel: Set<String>,
        val showNow: List<ReminderEntry>
    )

    /**
     * @param firstRun nothing was stored before (fresh install, new login, or update from the old
     * version): reminders already in the past stay silent instead of all ringing at once.
     */
    fun plan(
        orders: List<OrderEntity>,
        previous: Map<String, ReminderEntry>,
        now: Long,
        firstRun: Boolean
    ): Plan {
        val silent = mutableSetOf<String>()
        val entries = orders.mapNotNull { order ->
            val due = order.reminderTime?.takeIf { it > 0 && !order.isCompleted } ?: return@mapNotNull null
            val old = previous[order.id]?.takeIf { it.dueAt == due }
            if (firstRun || (old == null && order.notificationSent)) silent += order.id
            ReminderEntry(
                orderId = order.id,
                orderNumber = order.orderNumber,
                customerCode = order.customerCode,
                phone = order.phone,
                items = order.items.joinToString("، ") { it.name },
                dueAt = due,
                snoozedUntil = old?.snoozedUntil,
                fired = old?.fired ?: false
            )
        }
        val plan = resolve(entries, now, silent)
        return plan.copy(cancel = previous.keys - entries.map { it.orderId }.toSet())
    }

    /** Same decision using only what is stored, e.g. after a reboot with no internet. */
    fun rearm(stored: Collection<ReminderEntry>, now: Long): Plan = resolve(stored, now, emptySet())

    private fun resolve(entries: Collection<ReminderEntry>, now: Long, silent: Set<String>): Plan {
        val arm = mutableListOf<ReminderEntry>()
        val showNow = mutableListOf<ReminderEntry>()
        val result = entries.map { entry ->
            when {
                entry.fired -> entry
                entry.triggerAt > now -> entry.also { arm += it }
                else -> entry.copy(fired = true, snoozedUntil = null).also {
                    if (entry.orderId !in silent && now - entry.triggerAt <= MISSED_WINDOW_MS) showNow += it
                }
            }
        }
        return Plan(result, arm.sortedBy { it.triggerAt }, emptySet(), showNow)
    }
}
