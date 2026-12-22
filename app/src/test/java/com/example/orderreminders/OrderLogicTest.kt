package com.example.orderreminders

import com.example.orderreminders.data.OrderDraft
import com.example.orderreminders.data.OrderDraft.Problem
import com.example.orderreminders.data.OrderEntity
import com.example.orderreminders.data.OrderFilter
import com.example.orderreminders.data.OrderItemEntity
import com.example.orderreminders.data.OrderList
import com.example.orderreminders.data.Priority
import com.example.orderreminders.data.Section
import com.example.orderreminders.utils.ArabicSearch
import com.example.orderreminders.utils.DueText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class OrderLogicTest {
    private val zone = TimeZone.getDefault()
    private val min = 60_000L

    @Before fun cairo() = TimeZone.setDefault(TimeZone.getTimeZone("Africa/Cairo"))
    @After fun restore() = TimeZone.setDefault(zone)

    private fun at(day: Int, hour: Int, minute: Int = 0) =
        Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, day, hour, minute) }.timeInMillis

    private val now get() = at(22, 23)

    @Test fun `times read naturally`() {
        assertEquals("بعد دقيقتين", DueText.relative(now + 2 * min, now))
        assertEquals("بعد 20 دقيقة", DueText.relative(now + 20 * min, now))
        assertEquals("متأخر 3 ساعات", DueText.relative(now - 185 * min, now))
        assertEquals("بكرة 1:05 ص", DueText.relative(at(23, 1, 5), now))
        assertEquals("متأخر من امبارح", DueText.relative(at(21, 9), now))
        assertEquals("12:00 م", DueText.time(at(22, 12)))
        assertEquals("12:30 ص", DueText.time(at(22, 0, 30)))
    }

    @Test fun `orders fall in the right section`() {
        fun section(time: Long?) = OrderList.sectionOf(OrderEntity(reminderTime = time), now)
        assertEquals(Section.OVERDUE, section(now - 1))
        assertEquals(Section.TODAY, section(at(22, 23, 30)))
        assertEquals(Section.TOMORROW, section(at(23, 0, 10)))
        assertEquals(Section.LATER, section(at(25, 9)))
        assertEquals(Section.NO_TIME, section(null))
        assertEquals(Section.NO_TIME, section(0))
    }

    @Test fun `search ignores hamza and digit style, and filter narrows`() {
        val order = OrderEntity(customerCode = "1204", priority = "URGENT", items = listOf(OrderItemEntity(name = "أوجمنتين")))
        assertEquals(true, OrderList.matches(order, OrderFilter("اوجمن ١٢٠٤")))
        assertEquals(false, OrderList.matches(order, OrderFilter("بانادول")))
        assertEquals(false, OrderList.matches(order, OrderFilter("", Priority.SHORTAGE)))
    }

    @Test fun `suggestions starting with the text come first`() {
        val names = listOf("Extra Panadol", "PANADOL", "بنادول")
        assertEquals(listOf("PANADOL", "Extra Panadol"), ArabicSearch.search(names, names.map(ArabicSearch::normalize), "pana", 5))
    }

    @Test fun `form checks`() {
        val item = OrderItemEntity(name = "x", availability = "AVAILABLE")
        assertEquals(Problem.NO_CUSTOMER, OrderDraft.check(" ", listOf(item), null, null, now))
        assertEquals(Problem.NO_ITEMS, OrderDraft.check("1", emptyList(), null, null, now))
        assertEquals(Problem.NO_WAREHOUSE, OrderDraft.check("1", listOf(item.copy(availability = "ORDERED")), null, null, now))
        assertEquals(Problem.PAST_TIME, OrderDraft.check("1", listOf(item), now - 1, null, now))
        assertNull("a late order can be edited without moving it", OrderDraft.check("1", listOf(item), now - 1, now - 1, now))
        assertNull(OrderDraft.check("1", listOf(item), null, null, now))
    }

    @Test fun `picked day keeps the local day and time`() {
        val base = at(22, 0, 30) // still the 21st in UTC
        assertEquals(base, OrderDraft.withUtcDay(base, OrderDraft.toUtcDay(base)))
        assertEquals(at(23, 10), OrderDraft.tomorrowAt(10, now))
    }
}
