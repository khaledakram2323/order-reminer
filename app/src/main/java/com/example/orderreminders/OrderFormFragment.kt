package com.example.orderreminders

import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.core.os.bundleOf
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.orderreminders.data.Availability
import com.example.orderreminders.data.OrderDraft
import com.example.orderreminders.data.OrderEntity
import com.example.orderreminders.data.OrderItemEntity
import com.example.orderreminders.data.Priority
import com.example.orderreminders.data.TYPE_DELIVERY
import com.example.orderreminders.data.TYPE_PICKUP
import com.example.orderreminders.data.isDelivery
import com.example.orderreminders.databinding.FragmentOrderFormBinding
import com.example.orderreminders.databinding.ItemOrderInputBinding
import com.example.orderreminders.repository.OrdersState
import com.example.orderreminders.ui.dp
import com.example.orderreminders.ui.padForKeyboardAndBars
import com.example.orderreminders.utils.DrugNames
import com.example.orderreminders.utils.DueText
import com.example.orderreminders.viewmodel.OrderViewModel
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointForward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar

/** One form for both adding and editing an order. */
class OrderFormFragment : Fragment(R.layout.fragment_order_form) {

    private val viewModel: OrderViewModel by activityViewModels()
    private val main get() = requireActivity() as MainActivity
    private val editingId get() = arguments?.getString(ID)

    private var views: FragmentOrderFormBinding? = null
    private var original: OrderEntity? = null
    private var reminderTime: Long? = null
    private lateinit var drugs: DrugNames.Adapter

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val views = FragmentOrderFormBinding.bind(view).also { this.views = it }
        drugs = DrugNames.Adapter(requireContext())
        views.scroll.padForKeyboardAndBars(requireContext().dp(MainActivity.NAV_SPACE_DP))
        views.customerCode.doAfterTextChanged { views.customerBox.error = null }
        views.addItem.setOnClickListener { addRow(OrderItemEntity()).itemName.requestFocus() }
        views.save.setOnClickListener { save() }

        val now = { System.currentTimeMillis() }
        views.inHalfHour.setOnClickListener { setReminder(OrderDraft.after(30, now())) }
        views.inOneHour.setOnClickListener { setReminder(OrderDraft.after(60, now())) }
        views.inThreeHours.setOnClickListener { setReminder(OrderDraft.after(180, now())) }
        views.tomorrowMorning.setOnClickListener { setReminder(OrderDraft.tomorrowAt(10, now())) }
        views.clearReminder.setOnClickListener { setReminder(null) }
        views.pickDate.setOnClickListener { pickDate() }
        views.pickTime.setOnClickListener { pickTime() }

        if (editingId != null) {
            views.title.text = "تعديل الأوردر"
            views.save.text = "احفظ التعديلات"
            views.closeForm.isVisible = true
            views.closeForm.setOnClickListener { close() }
        }

        if (savedInstanceState != null) {
            restore(savedInstanceState)
        } else if (editingId == null) {
            addRow(OrderItemEntity())
            setReminder(null)
        }
        editingId?.let { id ->
            viewLifecycleOwner.lifecycleScope.launch {
                viewModel.state.first { it is OrdersState.Ready }
                val order = viewModel.find(id) ?: return@launch close()
                original = order
                if (savedInstanceState == null) fill(order)
            }
        }
    }

    override fun onDestroyView() {
        views = null
        super.onDestroyView()
    }

    private fun fill(order: OrderEntity) {
        val views = views ?: return
        views.customerCode.setText(order.customerCode)
        views.phone.setText(order.phone)
        views.notes.setText(order.notes)
        views.type.check(if (order.isDelivery) R.id.delivery else R.id.pickup)
        views.priority.check(
            when (Priority.of(order.priority)) {
                Priority.URGENT -> R.id.urgent
                Priority.SHORTAGE -> R.id.shortage
                Priority.NORMAL -> R.id.normal
            }
        )
        views.itemRows.removeAllViews()
        order.items.ifEmpty { listOf(OrderItemEntity()) }.forEach { addRow(it) }
        setReminder(order.reminderTime?.takeIf { it > 0 })
    }

    // ---- items ----

    private fun addRow(item: OrderItemEntity): ItemOrderInputBinding {
        val form = checkNotNull(views)
        val row = ItemOrderInputBinding.inflate(layoutInflater, form.itemRows, true)
        // Rows share ids, so Android's own restore would copy the last row into all of them.
        row.root.isSaveFromParentEnabled = false
        row.root.tag = item.id
        row.itemName.setText(item.name, false)
        row.itemName.setAdapter(drugs)
        row.itemName.doAfterTextChanged { row.itemNameBox.error = null }
        row.warehouse.setText(item.warehouseName)
        row.warehouse.doAfterTextChanged { row.warehouseBox.error = null }
        row.availability.addOnButtonCheckedListener { _, id, checked ->
            if (id == R.id.ordered) row.warehouseBox.isVisible = checked
        }
        row.availability.check(
            when (Availability.of(item.availability)) {
                Availability.AVAILABLE -> R.id.available
                Availability.TO_BE_ORDERED -> R.id.toBeOrdered
                Availability.ORDERED -> R.id.ordered
                Availability.RECEIVED -> R.id.received
            }
        )
        row.removeItem.setOnClickListener {
            form.itemRows.removeView(row.root)
            if (form.itemRows.childCount == 0) addRow(OrderItemEntity())
        }
        return row
    }

    private fun rows() = views?.itemRows?.children.orEmpty().map { ItemOrderInputBinding.bind(it) }.toList()

    private fun read(row: ItemOrderInputBinding): OrderItemEntity {
        val status = when (row.availability.checkedButtonId) {
            R.id.toBeOrdered -> Availability.TO_BE_ORDERED
            R.id.ordered -> Availability.ORDERED
            R.id.received -> Availability.RECEIVED
            else -> Availability.AVAILABLE
        }
        return OrderItemEntity(
            id = row.root.tag as? String ?: "",
            orderId = editingId.orEmpty(),
            name = row.itemName.text.toString().trim(),
            availability = status.name,
            // A received item keeps the name of the warehouse it came from.
            warehouseName = if (status == Availability.ORDERED || status == Availability.RECEIVED)
                row.warehouse.text.toString().trim() else ""
        )
    }

    // ---- reminder ----

    private fun setReminder(at: Long?) {
        val views = views ?: return
        val now = System.currentTimeMillis()
        reminderTime = at
        views.reminderText.text = if (at == null) "من غير تذكير" else "هنفكرك ${DueText.full(at, now)}"
        views.clearReminder.isVisible = at != null
        views.pickDate.text = if (at == null) "اليوم" else DueText.day(at, now)
        views.pickTime.text = if (at == null) "الساعة" else DueText.time(at)
    }

    private fun pickDate() {
        val base = reminderTime ?: OrderDraft.after(60, System.currentTimeMillis())
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText("يوم التذكير")
            .setSelection(OrderDraft.toUtcDay(base))
            .setCalendarConstraints(
                CalendarConstraints.Builder()
                    .setValidator(DateValidatorPointForward.from(OrderDraft.toUtcDay(System.currentTimeMillis()))).build()
            ).build()
        picker.addOnPositiveButtonClickListener { setReminder(OrderDraft.withUtcDay(base, it)) }
        picker.show(childFragmentManager, "date")
    }

    private fun pickTime() {
        val base = reminderTime ?: OrderDraft.after(60, System.currentTimeMillis())
        val c = Calendar.getInstance().apply { timeInMillis = base }
        val picker = MaterialTimePicker.Builder()
            .setTitleText("ساعة التذكير")
            .setTimeFormat(TimeFormat.CLOCK_12H)
            .setHour(c.get(Calendar.HOUR_OF_DAY))
            .setMinute(c.get(Calendar.MINUTE))
            .build()
        picker.addOnPositiveButtonClickListener { setReminder(OrderDraft.withTime(base, picker.hour, picker.minute)) }
        picker.show(childFragmentManager, "time")
    }

    // ---- saving ----

    private fun save() {
        val views = views ?: return
        val named = rows().map { it to read(it) }.filter { it.second.name.isNotEmpty() }
        val base = original ?: OrderEntity(createdAt = System.currentTimeMillis())
        val order = base.copy(
            customerCode = views.customerCode.text.toString().trim(),
            phone = views.phone.text.toString().trim(),
            notes = views.notes.text.toString().trim(),
            orderType = if (views.type.checkedButtonId == R.id.delivery) TYPE_DELIVERY else TYPE_PICKUP,
            priority = when (views.priority.checkedButtonId) {
                R.id.urgent -> Priority.URGENT
                R.id.shortage -> Priority.SHORTAGE
                else -> Priority.NORMAL
            }.name,
            reminderTime = reminderTime,
            // A new time is a new reminder, so it must be allowed to ring again.
            notificationSent = base.notificationSent && base.reminderTime == reminderTime,
            items = named.map { it.second }
        )
        when (OrderDraft.check(order.customerCode, order.items, reminderTime, original?.reminderTime, System.currentTimeMillis())) {
            OrderDraft.Problem.NO_CUSTOMER -> {
                views.customerBox.error = "اكتب كود العميل"
                views.customerCode.requestFocus()
                views.scroll.smoothScrollTo(0, 0)
            }
            OrderDraft.Problem.NO_ITEMS -> rows().first().let {
                it.itemNameBox.error = "اكتب اسم صنف واحد على الأقل"
                it.itemName.requestFocus()
            }
            OrderDraft.Problem.NO_WAREHOUSE -> named.first {
                it.second.availability == Availability.ORDERED.name && it.second.warehouseName.isBlank()
            }.first.let {
                it.warehouseBox.error = "اكتب اسم المخزن اللي اتطلب منه"
                it.warehouse.requestFocus()
            }
            OrderDraft.Problem.PAST_TIME -> main.message("ميعاد التذكير عدى. اختار وقت لسه جاي.")
            null -> store(order)
        }
    }

    private fun store(order: OrderEntity) {
        hideKeyboard()
        if (editingId != null) {
            if (original == null) return
            viewModel.save(order)
            close()
            main.message("التعديلات اتحفظت")
            return
        }
        views?.save?.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            val saved = viewModel.add(order)
            views?.save?.isEnabled = true
            if (saved == null) return@launch main.message("الأوردر متحفظش. اخرج وادخل تاني وجرب.")
            clear()
            main.showTab(R.id.nav_orders)
            val at = saved.reminderTime
            main.message(
                if (at == null) "أوردر ${saved.orderNumber} اتحفظ"
                else "أوردر ${saved.orderNumber} اتحفظ، وهنفكرك ${DueText.full(at, System.currentTimeMillis())}"
            )
        }
    }

    private fun clear() {
        fill(OrderEntity(orderType = TYPE_DELIVERY))
        views?.customerBox?.error = null
        views?.scroll?.scrollTo(0, 0)
    }

    private fun close() {
        hideKeyboard()
        if (!parentFragmentManager.isStateSaved) parentFragmentManager.popBackStack()
    }

    private fun hideKeyboard() {
        val manager = requireContext().getSystemService(InputMethodManager::class.java)
        view?.let { manager.hideSoftInputFromWindow(it.windowToken, 0) }
        view?.findFocus()?.clearFocus()
    }

    // ---- surviving rotation, theme change and being closed by Android ----

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (views == null) return
        outState.putLong(TIME, reminderTime ?: 0)
        outState.putStringArrayList(
            ROWS, ArrayList(rows().map(::read).flatMap { listOf(it.id, it.name, it.availability, it.warehouseName) })
        )
    }

    private fun restore(state: Bundle) {
        state.getStringArrayList(ROWS).orEmpty().chunked(4).forEach { (id, name, availability, warehouse) ->
            addRow(OrderItemEntity(id = id, name = name, availability = availability, warehouseName = warehouse))
        }
        if (views?.itemRows?.childCount == 0) addRow(OrderItemEntity())
        setReminder(state.getLong(TIME).takeIf { it > 0 })
    }

    private fun Sequence<View>?.orEmpty() = this ?: emptySequence()

    companion object {
        private const val ID = "id"
        private const val TIME = "time"
        private const val ROWS = "rows"
        fun editing(orderId: String) = OrderFormFragment().apply { arguments = bundleOf(ID to orderId) }
    }
}
