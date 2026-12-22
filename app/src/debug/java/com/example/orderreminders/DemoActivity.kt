package com.example.orderreminders

import android.content.Intent
import android.os.Bundle
import com.example.orderreminders.data.OrderEntity
import com.example.orderreminders.data.OrderItemEntity
import com.example.orderreminders.ui.BaseActivity
import com.example.orderreminders.utils.Pharmacy

/** Fills the offline demo with sample orders. "--ei due 60" makes the first one ring in 60 seconds. */
class DemoActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Backend.enableDemo(this)
        Pharmacy("صيدلية النور", "01000000000", "شارع التحرير، الدقي", "https://maps.google.com").saveLocally(this)
        if (!intent.getBooleanExtra("empty", false)) seed(System.currentTimeMillis(), intent.getIntExtra("due", 1500))
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }

    private fun seed(now: Long, dueSeconds: Int) {
        fun item(name: String, status: String, warehouse: String = "") = OrderItemEntity("", "", name, status, warehouse)
        val hour = 3_600_000L
        listOf(
            OrderEntity("d1", 1, "DELIVERY", "1204", "01000000001", "URGENT", now + dueSeconds * 1000L,
                items = listOf(item("أوجمنتين 1 جم", "AVAILABLE"), item("PANADOL EXTRA 24 TABS", "ORDERED", "المتحدة"))),
            // Same moment as the first: version 1.0 lost one of the two.
            OrderEntity("d2", 2, "PICKUP", "877", "", "NORMAL", now + dueSeconds * 1000L, items = listOf(item("كونجستال", "RECEIVED"))),
            OrderEntity("d3", 3, "DELIVERY", "3310", "01000000003", "SHORTAGE", now - 2 * hour, "العميل عايز بديل لو مش موجود", isContacted = true,
                items = listOf(item("يوثيروكس 100", "TO_BE_ORDERED"))),
            OrderEntity("d4", 4, "DELIVERY", "560", "01000000004", "NORMAL", now + 26 * hour, items = listOf(item("كونكور 5 مجم", "AVAILABLE"))),
            OrderEntity("d5", 5, "PICKUP", "98", "", "URGENT", null, items = listOf(item("أنسولين لانتوس", "TO_BE_ORDERED"))),
            OrderEntity("d6", 6, "PICKUP", "412", "", "NORMAL", now - 50 * hour, isCompleted = true, items = listOf(item("بروفين 400", "AVAILABLE")))
        ).forEach { Backend.db.collection("Users").document("demo").collection("Orders").document(it.id).set(it) }
    }
}
