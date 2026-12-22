package com.example.orderreminders.utils

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.firestore.DocumentSnapshot

/** The pharmacy's details, cached on the phone. File and key names are those of version 1.0. */
data class Pharmacy(val name: String, val phone: String = "", val address: String = "", val mapLink: String = "") {

    fun toMap() = mapOf("pharmacyName" to name, "phone" to phone, "address" to address, "mapLink" to mapLink)

    fun saveLocally(context: Context) = prefs(context).edit()
        .putString("PHARMACY_NAME", name)
        .putString("PHARMACY_PHONE", phone)
        .putString("PHARMACY_ADDRESS", address)
        .putString("PHARMACY_MAP_LINK", mapLink)
        .apply()

    companion object {
        private fun prefs(context: Context) = context.getSharedPreferences("PharmacyPrefs", Context.MODE_PRIVATE)

        fun load(context: Context) = prefs(context).run {
            Pharmacy(
                name = getString("PHARMACY_NAME", "").orEmpty().ifBlank { "صيدليتي" },
                phone = getString("PHARMACY_PHONE", "").orEmpty(),
                address = getString("PHARMACY_ADDRESS", "").orEmpty(),
                mapLink = getString("PHARMACY_MAP_LINK", "").orEmpty().ifBlank { getString("MAP_LINK", "").orEmpty() }
            )
        }

        fun from(snapshot: DocumentSnapshot, fallbackName: String) = Pharmacy(
            name = snapshot.getString("pharmacyName").orEmpty().ifBlank { fallbackName },
            phone = snapshot.getString("phone").orEmpty(),
            address = snapshot.getString("address").orEmpty(),
            mapLink = snapshot.getString("mapLink").orEmpty()
        )

        fun clear(context: Context) {
            prefs(context).edit().clear().apply()
            context.getSharedPreferences("AuthPrefs", Context.MODE_PRIVATE).edit().clear().apply()
        }
    }
}

object Account {
    const val MIN_PASSWORD = 6

    /** Pharmacies sign in by name; Firebase needs an email. Existing accounts depend on this exact form. */
    fun emailFor(pharmacyName: String) = pharmacyName.trim().replace("\\s+".toRegex(), "") + "@pharmacyapp.com"

    fun explain(error: Throwable): String = when (error) {
        is FirebaseNetworkException -> "مفيش نت. اتأكد من الاتصال وجرب تاني."
        is FirebaseTooManyRequestsException -> "محاولات كتير ورا بعض. استنى شوية وجرب تاني."
        is FirebaseAuthUserCollisionException -> "الاسم ده متسجل قبل كده. ادخل بيه أو اختار اسم تاني."
        is FirebaseAuthInvalidUserException, is FirebaseAuthInvalidCredentialsException ->
            "اسم الصيدلية أو كلمة السر مش مظبوطين."
        else -> "حصلت مشكلة ومكملناش. جرب تاني كمان شوية."
    }
}

object AppTheme {
    private fun prefs(context: Context) = context.getSharedPreferences("ThemePrefs", Context.MODE_PRIVATE)

    fun isDark(context: Context) = prefs(context).getBoolean("isDarkMode", false)

    fun apply(context: Context) = AppCompatDelegate.setDefaultNightMode(
        if (isDark(context)) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
    )

    fun setDark(context: Context, dark: Boolean) {
        prefs(context).edit().putBoolean("isDarkMode", dark).apply()
        apply(context)
    }
}
