package com.example.orderreminders

import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.orderreminders.adapter.OrderAdapter
import com.example.orderreminders.data.OrderFilter
import com.example.orderreminders.data.OrderList
import com.example.orderreminders.data.Priority
import com.example.orderreminders.data.Section
import com.example.orderreminders.databinding.FragmentOrdersBinding
import com.example.orderreminders.repository.OrdersState
import com.example.orderreminders.ui.color
import com.example.orderreminders.ui.dial
import com.example.orderreminders.ui.dp
import com.example.orderreminders.ui.padForKeyboardAndBars
import com.example.orderreminders.ui.showPharmacyLogo
import com.example.orderreminders.ui.tint
import com.example.orderreminders.utils.NotificationHelper
import com.example.orderreminders.utils.Pharmacy
import com.example.orderreminders.viewmodel.OrderViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** The list of open orders, or of finished ones (the archive). */
class OrdersFragment : Fragment(R.layout.fragment_orders) {

    private val viewModel: OrderViewModel by activityViewModels()
    private val filter = MutableStateFlow(OrderFilter())
    private val isArchive get() = arguments?.getBoolean(ARCHIVE) == true
    private val main get() = requireActivity() as MainActivity
    private var offline = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val views = FragmentOrdersBinding.bind(view)
        views.title.text = if (isArchive) "الأرشيف" else "الأوردرات"
        views.stats.isVisible = !isArchive
        val space = requireContext().dp(MainActivity.NAV_SPACE_DP)
        views.list.padForKeyboardAndBars(space)
        views.message.padForKeyboardAndBars(space)

        val adapter = OrderAdapter(
            onOpen = { main.showDetails(it.id) },
            onCall = { requireContext().dial(it.phone) },
            onDone = { main.setDone(it, !it.isCompleted) }
        )
        views.list.adapter = adapter

        views.search.doAfterTextChanged { filter.value = filter.value.copy(query = it.toString()) }
        views.filters.setOnCheckedStateChangeListener { _, checked ->
            filter.value = filter.value.copy(
                priority = when (checked.firstOrNull()) {
                    R.id.filterUrgent -> Priority.URGENT
                    R.id.filterShortage -> Priority.SHORTAGE
                    R.id.filterNormal -> Priority.NORMAL
                    else -> null
                }
            )
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(viewModel.state, filter, viewModel.clock, ::Triple).collect { (state, filter, now) ->
                    render(views, adapter, state, filter, now)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        view?.let { refreshHeader(FragmentOrdersBinding.bind(it)) }
    }

    override fun onHiddenChanged(hidden: Boolean) {
        if (!hidden) view?.let { refreshHeader(FragmentOrdersBinding.bind(it)) }
    }

    private fun refreshHeader(views: FragmentOrdersBinding) {
        val pharmacy = Pharmacy.load(requireContext())
        views.subtitle.text = pharmacy.name
        views.logo.showPharmacyLogo(pharmacy.name)
        val muted = !isArchive && !NotificationHelper.remindersAllowed(requireContext())
        views.banner.isVisible = muted || offline
        if (muted) {
            views.banner.text = "التنبيهات مقفولة، فالتذكيرات مش هتظهرلك. دوس هنا عشان تفتحها."
            views.banner.tint(requireContext().color(R.color.urgent))
            views.banner.setOnClickListener { main.showTab(R.id.nav_pharmacy_details) }
        } else if (offline) {
            views.banner.text = "مفيش نت. كمل عادي، وكله هيترفع لوحده لما النت يرجع."
            views.banner.tint(requireContext().color(R.color.shortage))
            views.banner.setOnClickListener(null)
            views.banner.isClickable = false
        }
    }

    private fun render(views: FragmentOrdersBinding, adapter: OrderAdapter, state: OrdersState, filter: OrderFilter, now: Long) {
        val ready = state as? OrdersState.Ready
        offline = ready?.offline == true
        refreshHeader(views)
        val orders = ready?.orders.orEmpty().filter { it.isCompleted == isArchive }
        val groups = OrderList.group(orders, filter, now)

        adapter.submit(groups, now)
        views.progress.isVisible = state is OrdersState.Loading
        views.list.isVisible = groups.isNotEmpty()

        val counts = orders.groupingBy { OrderList.sectionOf(it, now) }.eachCount()
        views.statOverdue.stat(counts[Section.OVERDUE] ?: 0, "متأخر")
        views.statToday.stat(counts[Section.TODAY] ?: 0, "باقي النهارده")
        views.statOpen.stat(orders.size, "كل المفتوح")

        views.message.isVisible = state !is OrdersState.Loading && groups.isEmpty()
        when {
            state is OrdersState.Error -> views.showMessage(
                R.drawable.close, R.color.urgent, "معرفناش نجيب الأوردرات",
                "اتأكد من النت وجرب تاني. لو فضلت كده، اخرج وادخل من جديد.", "جرب تاني"
            ) { viewModel.retry() }
            orders.isNotEmpty() -> views.showMessage(
                R.drawable.search, R.color.accent, "مفيش حاجة بالبحث ده", "جرب كلمة تانية أو اختار \"الكل\".", "امسح البحث"
            ) {
                views.search.setText("")
                views.filters.check(R.id.filterAll)
            }
            isArchive -> views.showMessage(
                R.drawable.ic_archive, R.color.accent, "الأرشيف فاضي", "كل أوردر تخلصه هتلاقيه هنا.", null
            ) {}
            else -> views.showMessage(
                R.drawable.assignment, R.color.accent, "مفيش أوردرات دلوقتي",
                "ضيف أول أوردر وحدد ميعاده، وإحنا نفكرك بيه.", "أوردر جديد"
            ) { main.showTab(R.id.nav_add_order) }
        }
    }

    private fun FragmentOrdersBinding.showMessage(
        icon: Int, color: Int, title: String, text: String, button: String?, action: () -> Unit
    ) {
        messageIcon.setImageResource(icon)
        messageIcon.tint(requireContext().color(color))
        messageTitle.text = title
        messageText.text = text
        messageButton.isVisible = button != null
        messageButton.text = button
        messageButton.setOnClickListener { action() }
    }

    private fun TextView.stat(count: Int, label: String) {
        val number = count.toString()
        text = SpannableStringBuilder("$number\n$label").apply {
            setSpan(RelativeSizeSpan(1.7f), 0, number.length, 0)
            setSpan(StyleSpan(Typeface.BOLD), 0, number.length, 0)
        }
    }

    companion object {
        private const val ARCHIVE = "archive"
        fun archive() = OrdersFragment().apply { arguments = bundleOf(ARCHIVE to true) }
    }
}
