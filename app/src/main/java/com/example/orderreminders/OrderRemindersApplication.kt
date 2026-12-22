package com.example.orderreminders

import android.app.Application
import com.example.orderreminders.utils.AppTheme
import com.example.orderreminders.utils.NotificationHelper

class OrderRemindersApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Backend.init(this)
        AppTheme.apply(this)
        NotificationHelper.createChannels(this)
    }
}
