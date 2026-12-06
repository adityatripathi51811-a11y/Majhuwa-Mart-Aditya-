package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AppRole(val wireValue: String, val displayLabel: String) {
    CUSTOMER("customer", "Customer"),
    SHOPKEEPER("shopkeeper", "Shopkeeper"),
    ADMIN("admin", "Super Admin");

    companion object {
        fun fromWire(value: String?): AppRole =
            entries.firstOrNull { it.wireValue == value } ?: CUSTOMER
    }
}

enum class ShopLayoutStyle(val wireValue: String, val label: String) {
    CLASSIC_GRID("classic_grid", "Classic Grid"),
    FEATURED_SHOWCASE("featured_showcase", "Featured Showcase"),
    COMPACT_EXPRESS("compact_express", "Express List");

    companion object {
        fun fromWire(value: String?): ShopLayoutStyle =
            entries.firstOrNull { it.wireValue == value } ?: FEATURED_SHOWCASE
    }
}

object MarketplaceConstants {
    const val BOOTSTRAP_ADMIN_EMAIL = "adityatripathi51811@gmail.com"

    val PRODUCT_UNITS = listOf("kg", "g", "L", "mL", "piece", "packet", "dozen")

    val ORDER_STATUSES = listOf(
        "Order Placed",
        "Order Confirmed",
        "Order Accepted",
        "Preparing",
        "Ready for Pickup",
        "Out for Delivery",
        "Delivered",
        "Cancelled",
        "Refund Requested",
        "Refunded"
    )

    val SHOPKEEPER_NEXT_STATUSES = listOf(
        "Order Confirmed",
        "Order Accepted",
        "Preparing",
        "Ready for Pickup",
        "Out for Delivery",
        "Delivered",
        "Cancelled",
        "Refunded"
    )

    val PAYMENT_METHODS = listOf("COD", "UPI", "ONLINE")

    val DEFAULT_LOCATIONS = listOf(
        "Majhuwa Chowk",
        "Station Road",
        "Gandhi Nagar",
        "Bazar Samiti",
        "College Road"
    )
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val photoUrl: String = "",
    val role: String = "customer",
    val defaultAddressId: String = "",
    val locationCity: String = "Majhuwa Chowk",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DeliveryAddress(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "Home",
    val recipientName: String = "",
    val phone: String = "",
    val streetLine: String = "",
    val landmark: String = "",
    val city: String = "Majhuwa",
    val pincode: String = "",
    val defaultAddress: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CartItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val shopId: String = "",
    val shopName: String = "",
    val productId: String = "",
    val productName: String = "",
    val productImageKey: String = "",
    val unit: String = "piece",
    val sellingPrice: Double = 0.0,
    val originalPrice: Double = 0.0,
    val quantity: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CategoryItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val iconName: String = "store",
    val accentHex: String = "#0B5D42",
    val displayOrder: Long = 0L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Shop(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val invitedEmail: String = "",
    val shopName: String = "",
    val slug: String = "",
    val outletUrl: String = "",
    val shopkeeperName: String = "",
    val mobile: String = "",
    val whatsappNumber: String = "",
    val email: String = "",
    val address: String = "",
    val locationArea: String = "Majhuwa Chowk",
    val category: String = "Grocery",
    val description: String = "",
    val logoUrl: String = "",
    val bannerUrl: String = "",
    val operatingHours: String = "7:00 AM - 10:00 PM",
    val themeColorHex: String = "#0B5D42",
    val layoutStyle: String = "featured_showcase",
    val status: String = "pending",
    val deliveryAvailable: Boolean = true,
    val deliveryFee: Double = 20.0,
    val freeDeliveryAbove: Double = 299.0,
    val estimatedDeliveryMins: Long = 30L,
    val ratingAverage: Double = 4.6,
    val ratingCount: Long = 0L,
    val featured: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val shopOwnerId: String = "",
    val shopName: String = "",
    val name: String = "",
    val description: String = "",
    val category: String = "Grocery",
    val brand: String = "",
    val imageUrls: List<String> = emptyList(),
    val sellingPrice: Double = 0.0,
    val originalPrice: Double = 0.0,
    val discountPercent: Long = 0L,
    val unit: String = "piece",
    val unitQuantityLabel: String = "1 piece",
    val stock: Long = 0L,
    val available: Boolean = true,
    val featured: Boolean = false,
    val ratingAverage: Double = 4.5,
    val ratingCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Order(
    @DocumentId val id: String = "",
    val orderNumber: String = "",
    val checkoutGroupId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val shopId: String = "",
    val shopOwnerId: String = "",
    val shopName: String = "",
    val shopWhatsapp: String = "",
    val deliveryAddressText: String = "",
    val deliveryCity: String = "",
    val paymentMethod: String = "COD",
    val paymentStatus: String = "pending",
    val status: String = "Order Placed",
    val itemsSubtotal: Double = 0.0,
    val discountTotal: Double = 0.0,
    val deliveryCharge: Double = 0.0,
    val taxAmount: Double = 0.0,
    val finalAmount: Double = 0.0,
    val itemCount: Long = 1L,
    val itemsPreview: String = "",
    val deliveryPartnerName: String = "",
    val deliveryPartnerPhone: String = "",
    val estimatedDeliveryText: String = "30-45 mins",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OrderItem(
    @DocumentId val id: String = "",
    val orderId: String = "",
    val shopId: String = "",
    val shopOwnerId: String = "",
    val customerId: String = "",
    val productId: String = "",
    val productName: String = "",
    val unit: String = "",
    val quantity: Long = 1L,
    val unitPrice: Double = 0.0,
    val originalPrice: Double = 0.0,
    val lineTotal: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val orderId: String = "",
    val orderNumber: String = "",
    val customerId: String = "",
    val shopId: String = "",
    val shopOwnerId: String = "",
    val shopName: String = "",
    val amount: Double = 0.0,
    val method: String = "COD",
    val status: String = "pending",
    val transactionRef: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Review(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val productId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val rating: Long = 5L,
    val comment: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationRecord(
    @DocumentId val id: String = "",
    val recipientId: String = "",
    val type: String = "ORDER_STATUS",
    val title: String = "",
    val message: String = "",
    val relatedId: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)
