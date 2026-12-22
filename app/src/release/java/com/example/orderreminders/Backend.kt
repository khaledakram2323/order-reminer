package com.example.orderreminders

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

/** Where orders live. The debug build has its own version with an offline demo mode. */
object Backend {
    fun init(context: Context) { FirebaseApp.initializeApp(context) }
    val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    val uid: String? get() = FirebaseAuth.getInstance().currentUser?.uid
}
