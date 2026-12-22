package com.example.orderreminders

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.example.orderreminders.databinding.ActivityAuthBinding
import com.example.orderreminders.repository.OrderRepository
import com.example.orderreminders.ui.BaseActivity
import com.example.orderreminders.utils.Account
import com.example.orderreminders.utils.Pharmacy
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class LoginActivity : AuthActivity(newAccount = false)
class SignUpActivity : AuthActivity(newAccount = true)

/** Login and sign up are the same screen with one field more. */
abstract class AuthActivity(private val newAccount: Boolean) : BaseActivity() {

    private lateinit var views: ActivityAuthBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        views = ActivityAuthBinding.inflate(layoutInflater)
        setContentView(views.root)
        ViewCompat.setOnApplyWindowInsetsListener(views.scroll) { v, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.updatePadding(top = safe.top, bottom = safe.bottom)
            insets
        }

        views.title.text = if (newAccount) "حساب جديد" else "أهلاً بيك"
        views.subtitle.text = if (newAccount) "اعمل حساب لصيدليتك في ثواني" else "ادخل بإسم الصيدلية وكلمة السر"
        views.submit.text = if (newAccount) "اعمل الحساب" else "دخول"
        views.otherScreen.text = if (newAccount) "عندي حساب، عايز أدخل" else "معنديش حساب، عايز أعمل واحد"
        views.confirmPasswordBox.isVisible = newAccount

        views.pharmacyName.doAfterTextChanged { views.pharmacyNameBox.error = null }
        views.password.doAfterTextChanged { views.passwordBox.error = null }
        views.confirmPassword.doAfterTextChanged { views.confirmPasswordBox.error = null }
        views.submit.setOnClickListener { submit() }
        views.otherScreen.setOnClickListener {
            if (newAccount) finish() else startActivity(Intent(this, SignUpActivity::class.java))
        }
    }

    private fun submit() {
        val name = views.pharmacyName.text.toString().trim()
        val password = views.password.text.toString().trim()
        views.pharmacyNameBox.error = if (name.isEmpty()) "اكتب اسم الصيدلية" else null
        views.passwordBox.error =
            if (password.length < Account.MIN_PASSWORD) "كلمة السر لازم تكون 6 حروف أو أرقام على الأقل" else null
        views.confirmPasswordBox.error =
            if (newAccount && password != views.confirmPassword.text.toString().trim()) "الكلمتين مش زي بعض" else null
        if (listOf(views.pharmacyNameBox, views.passwordBox, views.confirmPasswordBox).any { it.error != null }) return

        lifecycleScope.launch {
            busy(true)
            try {
                val auth = FirebaseAuth.getInstance()
                val email = Account.emailFor(name)
                if (newAccount) auth.createUserWithEmailAndPassword(email, password).await()
                else auth.signInWithEmailAndPassword(email, password).await()
                loadProfile(checkNotNull(auth.currentUser).uid, name)
                startActivity(
                    Intent(this@AuthActivity, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                )
            } catch (e: Exception) {
                Log.w("Auth", "Sign in failed", e)
                busy(false)
                views.passwordBox.error = Account.explain(e)
            }
        }
    }

    /** Already signed in here, so a slow connection only delays the profile; it must not block entry. */
    private suspend fun loadProfile(uid: String, typedName: String) {
        val document = FirebaseFirestore.getInstance().collection("Users").document(uid)
        val pharmacy = if (newAccount) {
            Pharmacy(typedName).also { document.set(it.toMap(), SetOptions.merge()) }
        } else {
            runCatching { withTimeoutOrNull(8_000) { Pharmacy.from(document.get().await(), typedName) } }.getOrNull()
                ?: Pharmacy(typedName)
        }
        pharmacy.saveLocally(this)
        withTimeoutOrNull(20_000) { OrderRepository(this@AuthActivity).migrateLegacyDataIfNecessary(pharmacy.name) }
    }

    private fun busy(on: Boolean) {
        views.submit.isEnabled = !on
        views.otherScreen.isEnabled = !on
        views.progress.visibility = if (on) View.VISIBLE else View.INVISIBLE
    }
}
