package com.example.orderreminders

import android.content.Intent
import android.os.Bundle
import com.example.orderreminders.ui.BaseActivity

/** Launcher entry: goes straight to the orders, or to login. */
class SplashActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isTaskRoot) {
            val next = if (Backend.uid != null) MainActivity::class.java else LoginActivity::class.java
            startActivity(Intent(this, next))
        }
        finish()
    }
}
