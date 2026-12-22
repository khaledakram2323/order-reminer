package com.example.orderreminders

import android.os.Bundle
import android.view.View
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.orderreminders.data.Availability
import com.example.orderreminders.data.OrderEntity
import com.example.orderreminders.data.Priority
import com.example.orderreminders.data.typeLabel
import com.example.orderreminders.databinding.ItemOrderLineBinding
import com.example.orderreminders.databinding.SheetOrderDetailsBinding
import com.example.orderreminders.repository.OrdersState
import com.example.orderreminders.ui.GlassSheetFragment
import com.example.orderreminders.ui.color
import com.example.orderreminders.ui.dial
import com.example.orderreminders.ui.tint
import com.example.orderreminders.utils.DueText
import com.example.orderreminders.viewmodel.OrderViewModel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

class OrderDetailsSheet : GlassSheetFragment(R.layout.sheet_order_details) {

    private val viewModel: OrderViewModel by activityViewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val views = SheetOrderDetailsBinding.bind(view)
        val orderId = requireArguments().getString(ID).orEmpty()
        // Follows live changes, and closes if the order is deleted from another phone.
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.state.filterIsInstance<OrdersState.Ready>().collect { state ->
                val order = state.orders.find { it.id == orderId }
                if (order == null) dismissAllowingStateLoss() else show(views, order)
            }
        }
    }

    private fun show(views: SheetOrderDetailsBinding, order: OrderEntity) {
        val context = requireContext()
        val main = requireActivity() as MainActivity
        val now = System.currentTimeMillis()
        val priority = Priority.of(order.priority)
        views.customer.text = "عميل ${order.customerCode}"
        views.number.text = "أوردر ${order.orderNumber} · ${order.typeLabel}"
        views.priority.text = priority.label
        views.priority.tint(context.color(priority.color))

        val due = order.reminderTime?.takeIf { it > 0 }
        val late = due != null && due <= now && !order.isCompleted
        views.due.text = if (due == null) "من غير ميعاد" else DueText.full(due, now)
        views.due.tint(context.color(if (late) R.color.urgent else R.color.text_soft))

        views.items.removeAllViews()
        order.items.forEach { item ->
            val line = ItemOrderLineBinding.inflate(layoutInflater, views.items, true)
            val status = Availability.of(item.availability)
            line.lineName.text = item.name
            line.lineWarehouse.isVisible = item.warehouseName.isNotBlank()
            line.lineWarehouse.text = "مخزن ${item.warehouseName}"
            line.lineStatus.text = status.label
            line.lineStatus.tint(context.color(status.color))
        }
        views.notes.isVisible = order.notes.isNotBlank()
        views.notes.text = order.notes

        views.call.isVisible = order.phone.isNotBlank()
        views.call.text = "اتصل بـ \u2066${order.phone}\u2069"
        views.call.setOnClickListener { context.dial(order.phone) }

        views.contacted.setOnCheckedChangeListener(null)
        views.contacted.isChecked = order.isContacted
        views.contacted.setOnCheckedChangeListener { _, checked -> viewModel.setContacted(order, checked) }

        views.done.text = if (order.isCompleted) "رجعه للأوردرات" else "الأوردر خلص"
        views.done.setIconResource(if (order.isCompleted) R.drawable.unarchive else R.drawable.task_alt)
        views.done.setOnClickListener { dismiss(); main.setDone(order, !order.isCompleted) }
        views.edit.isVisible = !order.isCompleted
        views.edit.setOnClickListener { dismiss(); main.edit(order) }
        // Deleting shows an undo button, which is quicker and safer than an "are you sure?" box.
        views.delete.setOnClickListener { dismiss(); main.delete(order) }
    }

    companion object {
        private const val ID = "id"
        fun forOrder(orderId: String) = OrderDetailsSheet().apply { arguments = bundleOf(ID to orderId) }
    }
}
