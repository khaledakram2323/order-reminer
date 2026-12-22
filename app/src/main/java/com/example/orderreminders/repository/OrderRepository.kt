package com.example.orderreminders.repository

import android.content.Context
import android.util.Log
import com.example.orderreminders.Backend
import com.example.orderreminders.data.OrderEntity
import com.example.orderreminders.utils.NotificationHelper
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

sealed interface OrdersState {
    data object Loading : OrdersState
    data object Error : OrdersState
    data class Ready(val orders: List<OrderEntity>, val offline: Boolean) : OrdersState
}

/**
 * Writes return immediately: Firestore stores them on the phone, shows them at once and uploads
 * them when there is internet. Waiting for the server would freeze the app when offline.
 */
class OrderRepository(context: Context) {

    private val context = context.applicationContext
    private val db get() = Backend.db

    private fun orders(uid: String) = db.collection("Users").document(uid).collection("Orders")

    fun observeOrders(): Flow<OrdersState> = callbackFlow {
        val uid = Backend.uid
        if (uid == null) {
            trySend(OrdersState.Error)
            close()
            return@callbackFlow
        }
        var firstServerLoad = true
        val listener = orders(uid).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null || snapshot == null) {
                Log.e(TAG, "Listening to orders failed", error)
                trySend(OrdersState.Error)
                close()
                return@addSnapshotListener
            }
            if (!snapshot.metadata.isFromCache) {
                if (!firstServerLoad) announceOrdersFromOtherPhones(snapshot)
                firstServerLoad = false
            }
            trySend(OrdersState.Ready(snapshot.toOrders(), snapshot.metadata.isFromCache))
        }
        awaitClose { listener.remove() }
    }

    private fun announceOrdersFromOtherPhones(snapshot: QuerySnapshot) {
        snapshot.documentChanges
            .filter { it.type == DocumentChange.Type.ADDED && !it.document.metadata.hasPendingWrites() }
            .mapNotNull { it.document.toOrder() }
            // Orders this phone just created, or deleted and restored, also arrive as "added".
            .filter { !it.isCompleted && it.id !in writtenHere }
            .forEach { NotificationHelper.showNewOrder(context, it) }
    }

    /** One-off read for background work. Null when signed out or nothing could be read. */
    suspend fun fetchOrders(): List<OrderEntity>? {
        val uid = Backend.uid ?: return null
        val snapshot = runCatching { orders(uid).get().await() }
            .onFailure { Log.w(TAG, "Background fetch failed", it) }.getOrNull() ?: return null
        // An empty cache means "not downloaded yet", not "no orders".
        return if (snapshot.isEmpty && snapshot.metadata.isFromCache) null else snapshot.toOrders()
    }

    suspend fun addOrder(order: OrderEntity): OrderEntity? {
        val uid = Backend.uid ?: return null
        val known = runCatching { orders(uid).get(Source.CACHE).await().toOrders() }.getOrDefault(emptyList())
        val document = orders(uid).document()
        val numbered = order.copy(id = document.id, orderNumber = (known.maxOfOrNull { it.orderNumber } ?: 0) + 1)
        writtenHere += numbered.id
        document.set(numbered).reportErrors()
        return numbered
    }

    /** Saves the whole order; also used to bring back one that was just deleted. */
    fun saveOrder(order: OrderEntity) = write(order.id) { set(order) }

    fun deleteOrder(orderId: String) = write(orderId) { delete() }

    fun markAsCompleted(orderId: String, done: Boolean) = write(orderId) { update("isCompleted", done) }

    fun markContacted(orderId: String, contacted: Boolean) = write(orderId) { update("isContacted", contacted) }

    private fun write(orderId: String, action: com.google.firebase.firestore.DocumentReference.() -> Task<Void>) {
        val uid = Backend.uid ?: return
        writtenHere += orderId
        orders(uid).document(orderId).action().reportErrors()
    }

    private fun Task<Void>.reportErrors() = addOnFailureListener {
        Log.e(TAG, "Saving failed", it)
        errors.tryEmit(Unit)
    }

    private fun QuerySnapshot.toOrders() = documents.mapNotNull { it.toOrder() }

    /** One damaged order must not hide all the others. */
    private fun DocumentSnapshot.toOrder(): OrderEntity? =
        runCatching { toObject(OrderEntity::class.java)?.also { it.id = id } }
            .onFailure { Log.e(TAG, "Order $id could not be read", it) }.getOrNull()

    /**
     * Version 1.0 first kept "يسر" pharmacy's orders in a shared root collection.
     * Each batch copies and deletes together, so an interruption cannot lose an order.
     */
    suspend fun migrateLegacyDataIfNecessary(pharmacyName: String) {
        if (pharmacyName.trim() != "يسر") return
        val uid = Backend.uid ?: return
        try {
            for (name in listOf("orders", "Orders")) {
                db.collection(name).get().await().documents.chunked(200).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { doc ->
                        doc.data?.let {
                            batch.set(orders(uid).document(doc.id), it)
                            batch.delete(doc.reference)
                        }
                    }
                    batch.commit().await()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Legacy migration failed; it will be tried again at next login", e)
        }
    }

    companion object {
        private const val TAG = "OrderRepository"
        private val writtenHere = java.util.Collections.synchronizedSet(mutableSetOf<String>())
        private val errors = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        /** Emits when the server refuses a change. */
        val writeErrors: SharedFlow<Unit> = errors
    }
}
