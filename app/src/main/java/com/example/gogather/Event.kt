package com.example.gogather

import android.location.Location
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "events")
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String, val description: String, val category: String,
    val startTime: Long, val venue: String, val lat: Double, val lng: Double,
    val isFree: Boolean, val organizer: String, val price: Double = 0.0, val address: String = "",
    val organizerId: Int = 0,
    val status: String = "approved"   // "pending", "approved" or "rejected"
)

// Fallback position used until the phone's GPS location arrives.
const val SAMPLE_LAT = 14.55
const val SAMPLE_LNG = 121.05

fun Event.distanceKm(userLat: Double, userLng: Double): Double {
    val r = FloatArray(1)
    Location.distanceBetween(userLat, userLng, lat, lng, r)
    return r[0] / 1000.0
}

fun Event.hoursUntil(): Double = (startTime - System.currentTimeMillis()) / 3_600_000.0

fun Event.score(userLat: Double, userLng: Double): Double =
    hoursUntil() * 0.6 + distanceKm(userLat, userLng) * 0.4

fun Event.priceLabel(): String = when {
    isFree -> "Free"
    price <= 0.0 -> "Paid"
    price % 1.0 == 0.0 -> "₱" + "%,d".format(price.toLong())
    else -> "₱" + "%,.2f".format(price)
}

fun Event.mapQuery(): String = if (address.isBlank()) venue else "$venue, $address"