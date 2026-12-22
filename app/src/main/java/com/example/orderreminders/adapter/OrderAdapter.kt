package com.example.orderreminders.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.orderreminders.R
import com.example.orderreminders.data.OrderEntity
import com.example.orderreminders.data.Priority
import com.example.orderreminders.data.Section
import com.example.orderreminders.data.isDelivery
import com.example.orderreminders.data.typeLabel
import com.example.orderreminders.databinding.ItemOrderBinding
import com.example.orderreminders.ui.color
import com.example.orderreminders.ui.tint
import com.example.orderreminders.utils.DueText

class OrderAdapter(
    private val onOpen: (OrderEntity) -> Unit,
    private val onCall: (OrderEntity) -> Unit,
    private val onDone: (OrderEntity) -> Unit
) : ListAdapter<OrderAdapter.Row, RecyclerView.ViewHolder>(Diff) {

    sealed interface Row
    data class Header(val section: Section, val count: Int) : Row
    /** [due] is part of the row so a card is redrawn exactly when its text changes. */
    data class Order(val order: OrderEntity, val due: String, val late: Boolean) : Row

    fun submit(groups: List<Pair<Section, List<OrderEntity>>>, now: Long) = submitList(
        groups.flatMap { (section, orders) ->
            listOf(Header(section, orders.size)) + orders.map { order ->
                val time = order.reminderTime?.takeIf { it > 0 }
                val text = when {
                    time == null -> "من غير ميعاد"
                    order.isCompleted -> DueText.full(time, now)
                    else -> DueText.relative(time, now)
                }
                Order(order, text, section == Section.OVERDUE)
            }
        }
    )

    override fun getItemViewType(position: Int) = if (getItem(position) is Header) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == 0) HeaderHolder(inflater.inflate(R.layout.item_section, parent, false) as TextView)
        else OrderHolder(ItemOrderBinding.inflate(inflater, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = when (val row = getItem(position)) {
        is Header -> (holder as HeaderHolder).label.text = "${row.section.label} · ${row.count}"
        is Order -> (holder as OrderHolder).bind(row)
    }

    class HeaderHolder(val label: TextView) : RecyclerView.ViewHolder(label)

    inner class OrderHolder(private val views: ItemOrderBinding) : RecyclerView.ViewHolder(views.root) {
        fun bind(row: Order) {
            val order = row.order
            val context = views.root.context
            val priority = Priority.of(order.priority)
            views.typeIcon.setImageResource(if (order.isDelivery) R.drawable.shipping else R.drawable.hand_package)
            views.typeIcon.tint(context.color(if (order.isCompleted) R.color.done else priority.color))
            views.customer.text = "عميل ${order.customerCode}"
            views.number.text = "أوردر ${order.orderNumber} · ${order.typeLabel}"
            views.priority.isVisible = priority != Priority.NORMAL
            views.priority.text = priority.label
            views.priority.tint(context.color(priority.color))
            views.items.text = order.items.joinToString("، ") { it.name }
            views.due.text = row.due
            views.due.tint(context.color(if (row.late) R.color.urgent else R.color.text_soft))
            views.contacted.isInvisible = !order.isContacted
            views.call.isVisible = order.phone.isNotBlank() && !order.isCompleted
            views.done.setIconResource(if (order.isCompleted) R.drawable.unarchive else R.drawable.task_alt)
            views.done.contentDescription = if (order.isCompleted) "رجعه للأوردرات" else "الأوردر خلص"
            views.root.setOnClickListener { onOpen(order) }
            views.call.setOnClickListener { onCall(order) }
            views.done.setOnClickListener { onDone(order) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<Row>() {
        override fun areItemsTheSame(a: Row, b: Row) = when {
            a is Header && b is Header -> a.section == b.section
            a is Order && b is Order -> a.order.id == b.order.id
            else -> false
        }
        override fun areContentsTheSame(a: Row, b: Row) = a == b
    }
}
