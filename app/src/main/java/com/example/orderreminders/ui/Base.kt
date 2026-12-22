package com.example.orderreminders.ui

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.ColorInt
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.example.orderreminders.R
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import java.util.Locale

/** The app is in Arabic, so system pieces (date and time pickers) follow, whatever the phone language. */
fun Context.arabic(): Context {
    val config = Configuration()
    config.setLocale(Locale.forLanguageTag("ar-EG-u-nu-latn"))
    config.fontScale = 0f // 0 means "keep the user's text size"
    return createConfigurationContext(config)
}

abstract class BaseActivity : AppCompatActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.arabic())
}

/** Bottom sheet made of glass; the screen behind it is blurred where Android supports that. */
abstract class GlassSheetFragment(private val layout: Int) : BottomSheetDialogFragment() {

    override fun onCreateView(
        inflater: android.view.LayoutInflater, container: android.view.ViewGroup?, savedInstanceState: Bundle?
    ): View = inflater.inflate(layout, container, false)

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        return dialog
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val window = dialog?.window ?: return
        val blurred = Build.VERSION.SDK_INT >= 31 && BackdropBlurLayout.canBlur(view.context) &&
            requireActivity().windowManager.isCrossWindowBlurEnabled
        if (blurred && Build.VERSION.SDK_INT >= 31) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = (24 * resources.displayMetrics.density).toInt() }
            window.setDimAmount(0.25f)
        }
        val color = if (blurred) R.color.glass_over_blur else R.color.glass_solid
        view.background = GlassDrawable(view.context, 30 * resources.displayMetrics.density, color, color)
        view.padForKeyboardAndBars(extra = 0)
    }
}

/** Keeps the end of a scrolling screen above the keyboard, or above the navigation bar. */
fun View.padForKeyboardAndBars(extra: Int) {
    val base = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
        val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
        v.updatePadding(bottom = base + if (keyboard > bars) keyboard else bars + extra)
        insets
    }
}

fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()

/** Coloured text on a light tint of the same colour. */
fun TextView.tint(@ColorInt color: Int) {
    setTextColor(color)
    compoundDrawablesRelative.forEach { it?.mutate()?.setTint(color) }
    background = GradientDrawable().apply {
        cornerRadius = 100f * resources.displayMetrics.density
        setColor(ColorUtils.setAlphaComponent(color, 34))
    }
}

fun ImageView.tint(@ColorInt color: Int) {
    imageTintList = ColorStateList.valueOf(color)
    background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(ColorUtils.setAlphaComponent(color, 34))
    }
}

fun Context.color(id: Int) = ContextCompat.getColor(this, id)

fun Context.dial(phone: String) = open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone, null)))

fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(this, "مفيش برنامج على الموبايل يفتح ده", Toast.LENGTH_SHORT).show()
    }
}

/** Al-Yosr pharmacy has its own logo; everyone else sees the app's. */
fun ImageView.showPharmacyLogo(pharmacyName: String) = setImageResource(
    if (pharmacyName.trim() in setOf("اليسر", "يسر", "صيدلية اليسر")) R.drawable.yosr_watermark else R.drawable.logolight
)
