package com.example.orderreminders.data

import com.example.orderreminders.utils.ArabicSearch
import com.example.orderreminders.utils.DueText

enum class Section(val label: String) {
    OVERDUE("متأخر"), TODAY("النهارده"), TOMORROW("بكرة"), LATER("بعدين"), NO_TIME("من غير ميعاد"), ARCHIVE("خلصت")
}

data class OrderFilter(val query: String = "", val priority: Priority? = null)

/** Search, filter and grouping of the list. Pure logic, unit tested. */
object OrderList {

    fun sectionOf(order: OrderEntity, now: Long): Section {
        val due = order.reminderTime?.takeIf { it > 0 }
        return when {
            order.isCompleted -> Section.ARCHIVE
            due == null -> Section.NO_TIME
            due <= now -> Section.OVERDUE
            else -> when (DueText.daysBetween(now, due)) {
                0 -> Section.TODAY
                1 -> Section.TOMORROW
                else -> Section.LATER
            }
        }
    }

    fun matches(order: OrderEntity, filter: OrderFilter): Boolean {
        if (filter.priority != null && Priority.of(order.priority) != filter.priority) return false
        val words = ArabicSearch.normalize(filter.query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return true
        val text = ArabicSearch.normalize(
            (listOf(order.customerCode, order.phone, order.orderNumber.toString(), order.notes) +
                order.items.flatMap { listOf(it.name, it.warehouseName) }).joinToString(" ")
        )
        return words.all { it in text }
    }

    fun group(orders: List<OrderEntity>, filter: OrderFilter, now: Long): List<Pair<Section, List<OrderEntity>>> =
        orders.filter { matches(it, filter) }
            .groupBy { sectionOf(it, now) }
            .toSortedMap()
            .map { (section, list) ->
                section to when (section) {
                    Section.ARCHIVE -> list.sortedByDescending { it.orderNumber }
                    Section.NO_TIME -> list.sortedWith(compareBy({ rank(it) }, { it.createdAt }))
                    else -> list.sortedWith(compareBy({ it.reminderTime }, { rank(it) }))
                }
            }

    private fun rank(order: OrderEntity) = when (Priority.of(order.priority)) {
        Priority.URGENT -> 0
        Priority.SHORTAGE -> 1
        Priority.NORMAL -> 2
    }
}
