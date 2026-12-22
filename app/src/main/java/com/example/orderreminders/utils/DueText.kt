package com.example.orderreminders.utils

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Times written the way people say them: "بعد 20 دقيقة", "بكرة 10:00 ص". */
object DueText {

    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE

    fun time(at: Long): String {
        val c = calendar(at)
        val hour = c.get(Calendar.HOUR).let { if (it == 0) 12 else it }
        val half = if (c.get(Calendar.AM_PM) == Calendar.AM) "ص" else "م"
        return String.format(Locale.US, "%d:%02d %s", hour, c.get(Calendar.MINUTE), half)
    }

    fun date(at: Long): String = SimpleDateFormat("d/M/yyyy", Locale.US).format(Date(at))

    fun day(at: Long, now: Long): String = when (daysBetween(now, at)) {
        -1 -> "امبارح"
        0 -> "النهارده"
        1 -> "بكرة"
        in 2..6 -> WEEKDAYS[calendar(at).get(Calendar.DAY_OF_WEEK) - 1]
        else -> date(at)
    }

    /** The invisible mark keeps a numeric date and the time after it in right-to-left order. */
    fun full(at: Long, now: Long): String {
        val day = day(at, now)
        return if (day.first().isDigit()) "$day \u200F${time(at)}" else "$day ${time(at)}"
    }

    fun relative(due: Long, now: Long): String {
        val gap = due - now
        return when {
            gap in 0 until MINUTE -> "دلوقتي"
            gap in MINUTE until HOUR -> "بعد ${minutes(gap / MINUTE)}"
            gap >= HOUR -> full(due, now)
            -gap < MINUTE -> "دلوقتي"
            -gap < HOUR -> "متأخر ${minutes(-gap / MINUTE)}"
            -gap < 24 * HOUR -> "متأخر ${hours(-gap / HOUR)}"
            else -> "متأخر من ${day(due, now)}"
        }
    }

    fun minutes(n: Long) = count(n, "دقيقة", "دقيقتين", "دقايق")
    fun hours(n: Long) = count(n, "ساعة", "ساعتين", "ساعات")

    private fun count(n: Long, one: String, two: String, few: String) = when (n) {
        1L -> one
        2L -> two
        in 3..10 -> "$n $few"
        else -> "$n $one"
    }

    /** Calendar days, so 11 PM to 1 AM is one day and daylight saving does not matter. */
    fun daysBetween(from: Long, to: Long): Int {
        fun noon(at: Long) = calendar(at).apply {
            set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return Math.round((noon(to) - noon(from)) / (24.0 * HOUR)).toInt()
    }

    private fun calendar(at: Long) = Calendar.getInstance(Locale.US).apply { timeInMillis = at }

    private val WEEKDAYS = listOf("الأحد", "الاتنين", "التلات", "الأربع", "الخميس", "الجمعة", "السبت")
}
