package com.example.orderreminders

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.orderreminders.data.OrderEntity
import com.example.orderreminders.data.OrderItemEntity
import com.example.orderreminders.reminder.ReminderEntry
import com.example.orderreminders.reminder.ReminderStore
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.Source
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/** Orders already in people's accounts must keep opening, so the stored shape may not change. */
@RunWith(AndroidJUnit4::class)
class StoredDataTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val document get() = Backend.db.collection("StoredDataTest").document("o1")

    @Before fun offlineDemoOnly() = Backend.enableDemo(context)

    private fun read() = Tasks.await(document.get(Source.CACHE), 10, TimeUnit.SECONDS)

    @Test fun readsAnOrderWrittenByVersion1() {
        document.set(
            mapOf(
                "id" to "o1", "orderNumber" to 7, "orderType" to "PICKUP", "customerCode" to "55", "phone" to "010",
                "priority" to "SHORTAGE", "reminderTime" to 123456789L, "notes" to "n", "isCompleted" to true,
                "isContacted" to true, "notificationSent" to true, "createdAt" to 5L,
                "items" to listOf(mapOf("id" to "", "orderId" to "", "name" to "x",
                    "availability" to "ORDERED_FROM_WAREHOUSE", "warehouseName" to "w"))
            )
        )
        assertEquals(
            OrderEntity("o1", 7, "PICKUP", "55", "010", "SHORTAGE", 123456789L, "n", true, true, true, 5L,
                listOf(OrderItemEntity("", "", "x", "ORDERED_FROM_WAREHOUSE", "w"))),
            read().toObject(OrderEntity::class.java)
        )
    }

    @Test fun writesTheSameFieldsAsVersion1() {
        document.set(OrderEntity(id = "o1", items = listOf(OrderItemEntity(name = "x"))))
        assertEquals(
            setOf("id", "orderNumber", "orderType", "customerCode", "phone", "priority", "reminderTime", "notes",
                "isCompleted", "isContacted", "notificationSent", "createdAt", "items"), read().data!!.keys
        )
    }

    @Test fun remindersSurviveOnDisk() {
        val prefs = context.getSharedPreferences("ReminderStore", 0)
        val before = prefs.getString("entries", null)
        val entries = listOf(
            ReminderEntry("a", 1, "c", "p", "دواء", 10, 20, false), ReminderEntry("b", 2, "c", "", "", 30, null, true)
        )
        ReminderStore(context).save(entries)
        assertEquals(entries, ReminderStore(context).load().values.toList())
        prefs.edit().putString("entries", before).commit()
    }
}
