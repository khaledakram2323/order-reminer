package com.example.orderreminders

import com.example.orderreminders.data.OrderEntity
import com.example.orderreminders.reminder.ReminderPlanner
import com.example.orderreminders.reminder.ReminderPlanner.MISSED_WINDOW_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderPlannerTest {
    private val now = 1_800_000_000_000L
    private val min = 60_000L

    private fun order(id: String, at: Long?, done: Boolean = false, sent: Boolean = false) =
        OrderEntity(id = id, customerCode = id, reminderTime = at, isCompleted = done, notificationSent = sent)

    private fun plan(orders: List<OrderEntity>, before: ReminderPlanner.Plan? = null, at: Long = now, first: Boolean = false) =
        ReminderPlanner.plan(orders, before?.entries.orEmpty().associateBy { it.orderId }, at, first)

    @Test fun `two orders at the same minute both ring`() {
        assertEquals(listOf("a", "b"), plan(listOf(order("a", now + min), order("b", now + min))).arm.map { it.orderId })
    }

    @Test fun `finished, deleted and untimed orders lose their alarm`() {
        val before = plan(listOf(order("a", now + min), order("b", now + min), order("c", now + min)))
        val after = plan(listOf(order("a", now + min, done = true), order("c", null)), before)
        assertEquals(setOf("a", "b", "c"), after.cancel)
        assertTrue(after.arm.isEmpty())
    }

    @Test fun `moving the time re-arms even after it rang`() {
        val before = plan(listOf(order("a", now + min)))
        val rang = plan(listOf(order("a", now + min)), before, at = now + min)
        assertTrue(rang.entries.single().fired)
        assertEquals(now + 9 * min, plan(listOf(order("a", now + 9 * min)), rang, at = now + 2 * min).arm.single().triggerAt)
    }

    @Test fun `a shown reminder is not shown again`() {
        val orders = listOf(order("a", now - min))
        val first = plan(orders)
        assertEquals(1, first.showNow.size)
        assertTrue(plan(orders, first).showNow.isEmpty())
    }

    @Test fun `updating from the old version does not ring for old orders`() {
        val result = plan(listOf(order("old", now - 5 * min), order("next", now + min)), first = true)
        assertTrue(result.showNow.isEmpty())
        assertEquals("next", result.arm.single().orderId)
    }

    @Test fun `already notified elsewhere stays silent`() {
        assertTrue(plan(listOf(order("a", now - min, sent = true))).showNow.isEmpty())
    }

    @Test fun `after reboot future alarms return and recent missed ones show`() {
        val before = plan(listOf(order("missed", now + min), order("future", now + 60 * min), order("ancient", now + 1)))
        val result = ReminderPlanner.rearm(before.entries.map {
            if (it.orderId == "ancient") it.copy(dueAt = now + 5 * min - MISSED_WINDOW_MS - 1) else it
        }, now + 5 * min)
        assertEquals("future", result.arm.single().orderId)
        assertEquals("missed", result.showNow.single().orderId)
    }

    @Test fun `snooze survives a sync, and a new time cancels it`() {
        val orders = listOf(order("a", now - min))
        val snoozed = plan(orders).let { p -> p.copy(entries = p.entries.map { it.copy(fired = false, snoozedUntil = now + 10 * min) }) }
        assertEquals(now + 10 * min, plan(orders, snoozed).arm.single().triggerAt)
        assertEquals(now + 30 * min, plan(listOf(order("a", now + 30 * min)), snoozed).arm.single().triggerAt)
    }
}
