package com.example.orderreminders.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.orderreminders.data.OrderEntity
import com.example.orderreminders.reminder.Reminders
import com.example.orderreminders.repository.OrderRepository
import com.example.orderreminders.repository.OrdersState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class OrderViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = OrderRepository(application)
    private val attempt = MutableStateFlow(0)

    /** One shared connection for every screen. */
    val state: StateFlow<OrdersState> = attempt
        .flatMapLatest { repository.observeOrders() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, OrdersState.Loading)

    /** Refreshes "after 20 minutes" texts and moves orders to "late" on time. */
    val clock = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(20_000)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), System.currentTimeMillis())

    init {
        viewModelScope.launch(Dispatchers.Default) {
            state.filterIsInstance<OrdersState.Ready>()
                .filterNot { it.offline && it.orders.isEmpty() }
                .map { it.orders }
                .distinctUntilChanged()
                .collect { Reminders.sync(getApplication(), it) }
        }
    }

    fun retry() { attempt.value++ }

    fun find(orderId: String): OrderEntity? =
        (state.value as? OrdersState.Ready)?.orders?.find { it.id == orderId }

    suspend fun add(order: OrderEntity) = repository.addOrder(order)
    fun save(order: OrderEntity) = repository.saveOrder(order)
    fun delete(order: OrderEntity) = repository.deleteOrder(order.id)
    fun setDone(order: OrderEntity, done: Boolean) = repository.markAsCompleted(order.id, done)
    fun setContacted(order: OrderEntity, contacted: Boolean) = repository.markContacted(order.id, contacted)
}
