package com.example.orderreminders

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Debug build only. In demo mode the app uses a made-up Firebase project with the network switched
 * off, so the whole app can be tested without an account and without touching real orders.
 * Turn it on with: adb shell am start -n com.example.orderreminders/.DemoActivity
 */
object Backend {
    private const val DEMO = "demo"
    private var demoDb: FirebaseFirestore? = null

    fun init(context: Context) {
        FirebaseApp.initializeApp(context)
        if (prefs(context).getBoolean(DEMO, false)) startDemo(context)
    }

    fun enableDemo(context: Context) {
        prefs(context).edit().putBoolean(DEMO, true).commit()
        startDemo(context)
    }

    val db: FirebaseFirestore get() = demoDb ?: FirebaseFirestore.getInstance()
    val uid: String? get() = if (demoDb != null) DEMO else FirebaseAuth.getInstance().currentUser?.uid

    private fun startDemo(context: Context) {
        if (demoDb != null) return
        val options = FirebaseOptions.Builder()
            .setApplicationId("1:1:android:1").setProjectId("demo-local").setApiKey("demo").build()
        demoDb = FirebaseFirestore.getInstance(FirebaseApp.initializeApp(context, options, DEMO)).also { it.disableNetwork() }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("Demo", Context.MODE_PRIVATE)
}
