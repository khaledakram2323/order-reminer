package com.example.orderreminders.data

import androidx.annotation.ColorRes
import com.example.orderreminders.R

/** The names below are stored in the cloud: do not rename them. */
enum class Priority(val label: String, @ColorRes val color: Int) {
    NORMAL("عادي", R.color.accent),
    URGENT("مستعجل", R.color.urgent),
    SHORTAGE("نواقص", R.color.shortage);

    companion object {
        fun of(value: String) = entries.find { it.name == value } ?: NORMAL
    }
}

enum class Availability(val label: String, @ColorRes val color: Int) {
    AVAILABLE("متوفر", R.color.done),
    TO_BE_ORDERED("هيتطلب", R.color.shortage),
    ORDERED("اتطلب", R.color.accent),
    RECEIVED("وصل", R.color.done);

    companion object {
        fun of(value: String) = when (value) {
            "ORDERED_FROM_WAREHOUSE" -> ORDERED
            else -> entries.find { it.name == value } ?: AVAILABLE
        }
    }
}

const val TYPE_DELIVERY = "DELIVERY"
const val TYPE_PICKUP = "PICKUP"

val OrderEntity.isDelivery get() = orderType == TYPE_DELIVERY
val OrderEntity.typeLabel get() = if (isDelivery) "توصيل" else "استلام"
