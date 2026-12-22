package com.example.orderreminders.data

import java.util.Calendar

/** Checks and time rules of the order form. Pure logic, unit tested. */
object OrderDraft {

    enum class Problem { NO_CUSTOMER, NO_ITEMS, NO_WAREHOUSE, PAST_TIME }

    /** @param originalTime the saved time when editing: a late order can be edited without moving it. */
    fun check(
        customerCode: String, items: List<OrderItemEntity>, reminderTime: Long?, originalTime: Long?, now: Long
    ): Problem? = when {
        customerCode.isBlank() -> Problem.NO_CUSTOMER
        items.isEmpty() -> Problem.NO_ITEMS
        items.any { it.availability == Availability.ORDERED.name && it.warehouseName.isBlank() } -> Problem.NO_WAREHOUSE
        reminderTime != null && reminderTime <= now && reminderTime != originalTime -> Problem.PAST_TIME
        else -> null
    }

    /** Rounded up to a full minute so the alarm matches the time shown. */
    fun after(minutes: Int, now: Long): Long {
        val minute = 60_000L
        return (now + minutes * minute + minute - 1) / minute * minute
    }

    fun tomorrowAt(hour: Int, now: Long): Long = Calendar.getInstance().apply {
        timeInMillis = now
        add(Calendar.DAY_OF_MONTH, 1)
        clearTo(hour, 0)
    }.timeInMillis

    fun withTime(base: Long, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply { timeInMillis = base; clearTo(hour, minute) }.timeInMillis

    /** The date picker answers in UTC; keep the day the person tapped and the current local time. */
    fun withUtcDay(base: Long, utcDay: Long): Long {
        val day = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcDay }
        return Calendar.getInstance().apply {
            timeInMillis = base
            set(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    fun toUtcDay(local: Long): Long {
        val c = Calendar.getInstance().apply { timeInMillis = local }
        return Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    private fun Calendar.clearTo(hour: Int, minute: Int) {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
}
