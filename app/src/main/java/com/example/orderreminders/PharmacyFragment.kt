package com.example.orderreminders

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.orderreminders.databinding.FragmentPharmacyBinding
import com.example.orderreminders.databinding.SheetEditPharmacyBinding
import com.example.orderreminders.receiver.AlarmScheduler
import com.example.orderreminders.reminder.Reminders
import com.example.orderreminders.ui.GlassSheetFragment
import com.example.orderreminders.ui.color
import com.example.orderreminders.ui.dial
import com.example.orderreminders.ui.dp
import com.example.orderreminders.ui.open
import com.example.orderreminders.ui.padForKeyboardAndBars
import com.example.orderreminders.ui.showPharmacyLogo
import com.example.orderreminders.ui.tint
import com.example.orderreminders.utils.Account
import com.example.orderreminders.utils.AppTheme
import com.example.orderreminders.utils.NotificationHelper
import com.example.orderreminders.utils.Pharmacy
import com.example.orderreminders.worker.ReminderWorker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class PharmacyFragment : Fragment(R.layout.fragment_pharmacy) {

    private val main get() = requireActivity() as MainActivity

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val views = FragmentPharmacyBinding.bind(view)
        views.scroll.padForKeyboardAndBars(requireContext().dp(MainActivity.NAV_SPACE_DP))
        refresh()
        refreshFromCloud()

        views.phoneRow.setOnClickListener {
            val phone = Pharmacy.load(requireContext()).phone
            if (phone.isBlank()) edit() else requireContext().dial(phone)
        }
        views.edit.setOnClickListener { edit() }
        views.map.setOnClickListener {
            val link = Pharmacy.load(requireContext()).mapLink
            if (link.startsWith("http://", true) || link.startsWith("https://", true)) {
                requireContext().open(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
            } else {
                main.message("ضيف رابط المكان الأول من زرار التعديل")
            }
        }
        views.notificationsFix.setOnClickListener {
            requireContext().open(
                if (Build.VERSION.SDK_INT >= 26) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().packageName)
                else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri())
            )
        }
        views.exactFix.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 31) {
                requireContext().open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri()))
            }
        }
        views.batteryFix.setOnClickListener {
            requireContext().open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        views.testReminder.setOnClickListener { testReminder() }
        views.darkMode.isChecked = AppTheme.isDark(requireContext())
        views.darkMode.setOnCheckedChangeListener { button, dark ->
            if (button.isPressed) AppTheme.setDark(requireContext(), dark)
        }
        views.logout.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("تسجيل الخروج؟")
                .setMessage("التذكيرات هتقف على الموبايل ده لحد ما تدخل تاني. الأوردرات محفوظة على حسابك.")
                .setPositiveButton("خروج") { _, _ -> logout(requireActivity() as MainActivity) }
                .setNegativeButton("إلغاء", null)
                .show()
        }
    }

    override fun onResume() {
        super.onResume()
        refresh() // the person may be coming back from the phone's settings
    }

    fun refresh() {
        val views = FragmentPharmacyBinding.bind(view ?: return)
        val context = requireContext()
        val pharmacy = Pharmacy.load(context)
        views.name.text = pharmacy.name
        views.logo.showPharmacyLogo(pharmacy.name)
        views.phoneText.text = pharmacy.phone.ifBlank { "لسه متكتبش" }
        views.addressText.text = pharmacy.address.ifBlank { "لسه متكتبش" }
        views.phoneIcon.tint(context.color(R.color.accent))
        views.addressIcon.tint(context.color(R.color.accent))

        val power = context.getSystemService(PowerManager::class.java)
        check(views.notificationsIcon, views.notificationsText, views.notificationsFix,
            NotificationHelper.remindersAllowed(context), "مسموح بيها", "مقفولة، ومفيش تذكير هيظهر")
        check(views.exactIcon, views.exactText, views.exactFix,
            AlarmScheduler.canScheduleExact(context), "شغال", "ممكن يتأخر شوية")
        check(views.batteryIcon, views.batteryText, views.batteryFix,
            power.isIgnoringBatteryOptimizations(context.packageName), "مسموح",
            "لو التذكير بيتأخر، خلي التطبيق \"غير مقيد\"", problem = R.color.shortage)
    }

    private fun check(icon: ImageView, text: TextView, fix: View, ok: Boolean, good: String, bad: String, problem: Int = R.color.urgent) {
        icon.tint(requireContext().color(if (ok) R.color.done else problem))
        text.text = if (ok) good else bad
        fix.isVisible = !ok
    }

    private fun packageUri() = Uri.fromParts("package", requireContext().packageName, null)

    private fun edit() = EditPharmacySheet().show(childFragmentManager, "edit-pharmacy")

    /** Goes through the real alarm path, so it proves reminders work on this phone. */
    private fun testReminder() {
        if (!NotificationHelper.remindersAllowed(requireContext())) return main.message("افتح التنبيهات الأول من الزرار اللي فوق")
        Reminders.test(requireContext())
        main.message("اقفل الشاشة واستنى 10 ثواني")
    }

    private fun refreshFromCloud() {
        val uid = Backend.uid ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            val current = Pharmacy.load(requireContext())
            runCatching { Backend.db.collection("Users").document(uid).get().await() }.getOrNull()
                ?.takeIf { it.exists() }
                ?.let { Pharmacy.from(it, current.name).saveLocally(requireContext()); refresh() }
        }
    }

    companion object {
        fun logout(activity: MainActivity) {
            Reminders.clear(activity)
            ReminderWorker.cancel(activity)
            Pharmacy.clear(activity)
            FirebaseAuth.getInstance().signOut()
            activity.startActivity(
                Intent(activity, LoginActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
        }
    }
}

class EditPharmacySheet : GlassSheetFragment(R.layout.sheet_edit_pharmacy) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val views = SheetEditPharmacyBinding.bind(view)
        if (savedInstanceState == null) Pharmacy.load(requireContext()).let {
            views.phone.setText(it.phone)
            views.address.setText(it.address)
            views.mapLink.setText(it.mapLink)
        }
        views.save.setOnClickListener { save(views) }
    }

    private fun save(views: SheetEditPharmacyBinding) {
        val newName = views.newName.text.toString().trim()
        val newPassword = views.newPassword.text.toString().trim()
        val current = views.currentPassword.text.toString().trim()
        val link = views.mapLink.text.toString().trim()
        val changesLogin = newName.isNotEmpty() || newPassword.isNotEmpty()
        views.mapLinkBox.error = if (link.isNotEmpty() && !link.startsWith("http", true)) "الرابط لازم يبدأ بـ https" else null
        views.newPasswordBox.error =
            if (newPassword.isNotEmpty() && newPassword.length < Account.MIN_PASSWORD) "6 حروف أو أرقام على الأقل" else null
        views.currentPasswordBox.error = if (changesLogin && current.isEmpty()) "اكتبها عشان نتأكد إنك صاحب الحساب" else null
        if (listOf(views.mapLinkBox, views.newPasswordBox, views.currentPasswordBox).any { it.error != null }) return

        val main = requireActivity() as MainActivity
        val uid = Backend.uid ?: return
        views.save.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                // Login first: the saved name must never differ from the name that really signs in.
                if (changesLogin) changeLogin(current, newName, newPassword)
                val pharmacy = Pharmacy(
                    name = newName.ifEmpty { Pharmacy.load(main).name },
                    phone = views.phone.text.toString().trim(),
                    address = views.address.text.toString().trim(),
                    mapLink = link
                )
                pharmacy.saveLocally(main)
                Backend.db.collection("Users").document(uid).set(pharmacy.toMap(), SetOptions.merge())
                (parentFragment as? PharmacyFragment)?.refresh()
                dismissAllowingStateLoss()
                main.message("البيانات اتحفظت")
            } catch (e: Exception) {
                views.save.isEnabled = true
                views.currentPasswordBox.error =
                    if (e is com.google.firebase.auth.FirebaseAuthInvalidCredentialsException) "كلمة السر الحالية مش مظبوطة"
                    else Account.explain(e)
            }
        }
    }

    @Suppress("DEPRECATION") // Its replacement sends a confirmation email, and these addresses have no inbox.
    private suspend fun changeLogin(currentPassword: String, newName: String, newPassword: String) {
        val user = checkNotNull(FirebaseAuth.getInstance().currentUser)
        user.reauthenticate(EmailAuthProvider.getCredential(user.email.orEmpty(), currentPassword)).await()
        if (newName.isNotEmpty()) user.updateEmail(Account.emailFor(newName)).await()
        if (newPassword.isNotEmpty()) user.updatePassword(newPassword).await()
    }
}
