package com.example.orderreminders.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.orderreminders.reminder.Reminders
import com.example.orderreminders.repository.OrderRepository
import java.util.concurrent.TimeUnit

/** Safety net: picks up orders added from another phone and re-arms anything Android dropped. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val orders = OrderRepository(applicationContext).fetchOrders()
        if (orders != null) Reminders.sync(applicationContext, orders) else Reminders.rearm(applicationContext)
        return Result.success()
    }

    companion object {
        private const val NAME = "OrderReminderWork"

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                NAME, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ReminderWorker>(15, TimeUnit.MINUTES).build()
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
