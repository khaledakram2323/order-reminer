package com.example.orderreminders

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.orderreminders.data.OrderEntity
import com.example.orderreminders.databinding.ActivityMainBinding
import com.example.orderreminders.repository.OrderRepository
import com.example.orderreminders.repository.OrdersState
import com.example.orderreminders.ui.BaseActivity
import com.example.orderreminders.ui.dp
import com.example.orderreminders.utils.NotificationHelper
import com.example.orderreminders.viewmodel.OrderViewModel
import com.example.orderreminders.worker.ReminderWorker
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : BaseActivity() {

    private lateinit var views: ActivityMainBinding
    private val viewModel: OrderViewModel by viewModels()
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Backend.uid == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }
        enableEdgeToEdge()
        views = ActivityMainBinding.inflate(layoutInflater)
        setContentView(views.root)
        views.navGlass.backdrop = views.backdrop
        placeAroundSystemBars()

        val back = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() { showTab(R.id.nav_orders) }
        }
        onBackPressedDispatcher.addCallback(this, back)
        views.bottomNavigation.setOnItemSelectedListener { item ->
            openTab(item.itemId)
            back.isEnabled = item.itemId != R.id.nav_orders
            true
        }
        // Without this the bar adds its own space for system buttons on top of ours.
        ViewCompat.setOnApplyWindowInsetsListener(views.bottomNavigation) { _, insets -> insets }
        if (savedInstanceState == null) {
            openTab(R.id.nav_orders)
            openOrderFrom(intent)
            if (Build.VERSION.SDK_INT >= 33 && !NotificationHelper.remindersAllowed(this)) {
                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            back.isEnabled = views.bottomNavigation.selectedItemId != R.id.nav_orders
        }
        ReminderWorker.schedule(this)
        lifecycleScope.launch {
            OrderRepository.writeErrors.collect { message("السيرفر رفض آخر تعديل، فمتحفظش. جرب تخرج وتدخل تاني.") }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openOrderFrom(intent)
    }

    fun showTab(id: Int) { views.bottomNavigation.selectedItemId = id }

    fun showDetails(orderId: String) {
        if (supportFragmentManager.findFragmentByTag(DETAILS) == null) {
            OrderDetailsSheet.forOrder(orderId).show(supportFragmentManager, DETAILS)
        }
    }

    fun edit(order: OrderEntity) {
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out, android.R.anim.fade_in, android.R.anim.fade_out)
            .hide(currentTab())
            .add(R.id.fragment_container, OrderFormFragment.editing(order.id), "edit")
            .addToBackStack("edit")
            .commit()
    }

    fun setDone(order: OrderEntity, done: Boolean) {
        viewModel.setDone(order, done)
        message(if (done) "أوردر ${order.orderNumber} راح الأرشيف" else "أوردر ${order.orderNumber} رجع للأوردرات") {
            viewModel.setDone(order, !done)
        }
    }

    fun delete(order: OrderEntity) {
        viewModel.delete(order)
        message("أوردر ${order.orderNumber} اتحذف") { viewModel.save(order) }
    }

    fun message(text: String, undo: (() -> Unit)? = null) {
        val bar = Snackbar.make(views.root, text, Snackbar.LENGTH_LONG)
        if (undo != null) bar.setAction("رجوع") { undo() }.setDuration(6000)
        if (views.navGlass.isVisible) bar.setAnchorView(views.navGlass)
        bar.show()
    }

    private fun currentTab() = supportFragmentManager.fragments.first { it.tag?.startsWith(TAB) == true && !it.isHidden }

    /** Tabs stay alive while hidden, so a half-written order is not lost by looking at another tab. */
    private fun openTab(id: Int) {
        val manager = supportFragmentManager
        if (manager.isStateSaved) return
        manager.popBackStackImmediate("edit", androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE)
        val tag = TAB + id
        val change = manager.beginTransaction().setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
        manager.fragments.filter { it.tag?.startsWith(TAB) == true && it.tag != tag }.forEach { change.hide(it) }
        val existing = manager.findFragmentByTag(tag)
        if (existing != null) change.show(existing) else change.add(R.id.fragment_container, newTab(id), tag)
        change.commitNow()
    }

    private fun newTab(id: Int): Fragment = when (id) {
        R.id.nav_add_order -> OrderFormFragment()
        R.id.nav_archive -> OrdersFragment.archive()
        R.id.nav_pharmacy_details -> PharmacyFragment()
        else -> OrdersFragment()
    }

    private fun openOrderFrom(intent: Intent) {
        val orderId = intent.getStringExtra(EXTRA_ORDER_ID)?.takeIf { it.isNotEmpty() } ?: return
        intent.removeExtra(EXTRA_ORDER_ID)
        lifecycleScope.launch {
            viewModel.state.first { it is OrdersState.Ready }
            if (viewModel.find(orderId) != null) showDetails(orderId) else message("الأوردر ده مبقاش موجود")
        }
    }

    private fun placeAroundSystemBars() {
        ViewCompat.setOnApplyWindowInsetsListener(views.main) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            views.fragmentContainer.updatePadding(left = bars.left, top = bars.top, right = bars.right)
            views.navGlass.updateLayoutParams<ViewGroup.MarginLayoutParams> { bottomMargin = bars.bottom + dp(12) }
            views.navGlass.isVisible = !insets.isVisible(WindowInsetsCompat.Type.ime())
            insets
        }
    }

    companion object {
        const val EXTRA_ORDER_ID = "ORDER_ID"
        /** Room the floating bar takes at the bottom of every screen. */
        const val NAV_SPACE_DP = 88
        private const val TAB = "tab-"
        private const val DETAILS = "details"
    }
}
