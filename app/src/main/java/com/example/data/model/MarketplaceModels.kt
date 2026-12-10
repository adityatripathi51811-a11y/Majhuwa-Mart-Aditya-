package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AppRole(val wireValue: String, val displayLabel: String) {
    CUSTOMER("customer", "Customer"),
    SHOPKEEPER("shopkeeper", "Shopkeeper"),
    ADMIN("admin", "Owner Panel");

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
        "New",
        "Confirmed",
        "Processing",
        "Ready",
        "Out for Delivery",
        "Delivered",
        "Cancelled",
        "Rejected",
        "Refund Requested",
        "Refunded",
        "Order Placed",
        "Order Confirmed",
        "Order Accepted",
        "Preparing",
        "Ready for Pickup"
    )

    val SHOPKEEPER_NEXT_STATUSES = listOf(
        "Confirmed",
        "Processing",
        "Ready",
        "Out for Delivery",
        "Delivered",
        "Rejected",
        "Cancelled",
        "Refunded"
    )

    val TERMINAL_ORDER_STATUSES = setOf("Cancelled", "Rejected", "Refunded")

    val CUSTOMER_CANCELLABLE_STATUSES = setOf("New", "Confirmed", "Order Placed", "Order Confirmed")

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
data class OwnerAccount(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val fullName: String = "",
    val verifiedMobileNumber: String = "",
    val mobileVerified: Boolean = false,
    val email: String = "",
    val passwordHash: String = "",
    val role: String = "OWNER",
    val accountStatus: String = "active",
    val failedLoginAttempts: Long = 0L,
    val lockedUntilEpochMs: Long = 0L,
    val securityTermsAccepted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ShopkeeperAccount(
    @DocumentId val id: String = "",
    val shopkeeperId: String = "",
    val ownerId: String = "",
    val claimedUserId: String = "unclaimed",
    val fullName: String = "",
    val shopName: String = "",
    val mobileNumber: String = "",
    val verificationStatus: String = "verified",
    val email: String = "",
    val shopAddress: String = "",
    val shopCategory: String = "Grocery",
    val profilePhotoUrl: String = "",
    val coverPhotoUrl: String = "",
    val loginId: String = "",
    val passwordHash: String = "",
    val mustChangePassword: Boolean = true,
    val outletId: String = "",
    val outletUrl: String = "",
    val accountStatus: String = "active",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OtpChallenge(
    @DocumentId val id: String = "",
    val challengeId: String = "",
    val actorUid: String = "",
    val targetMobile: String = "",
    val purpose: String = "",
    val otpHash: String = "",
    val expiresAtEpochMs: Long = 0L,
    val attemptCount: Long = 0L,
    val maxAttempts: Long = 5L,
    val verified: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLogEntry(
    @DocumentId val id: String = "",
    val logId: String = "",
    val actorId: String = "",
    val actorRole: String = "OWNER",
    val action: String = "",
    val targetAccountId: String = "",
    val securityEventDetails: String = "",
    @ServerTimestamp val timestamp: Timestamp? = null
)

data class OtpDispatchResult(
    val challengeId: String,
    val targetMobile: String,
    val purpose: String,
    val expiresAtEpochMs: Long,
    val previewDeliveryCode: String
)

data class ShopkeeperCreationResult(
    val shopkeeperId: String,
    val outletId: String,
    val outletUrl: String,
    val loginId: String,
    val temporaryPassword: String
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
    val whatsappCountryCode: String = "+91",
    val whatsappBusinessAccountId: String = "",
    val whatsappPhoneNumberId: String = "",
    val whatsappTemplateName: String = "majhuwa_new_order_alert",
    val whatsappPersonalStatus: String = "not_configured",
    val whatsappGroupName: String = "",
    val whatsappGroupId: String = "",
    val whatsappGroupInviteLink: String = "",
    val whatsappGroupEligible: Boolean = false,
    val whatsappGroupStatus: String = "not_configured",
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
    val outletId: String = "",
    val shopkeeperId: String = "",
    val createdByOwnerId: String = "",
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
    val idempotencyKey: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val shopId: String = "",
    val shopOwnerId: String = "",
    val shopName: String = "",
    val shopWhatsapp: String = "",
    val deliveryAddressText: String = "",
    val deliveryCity: String = "",
    val deliveryInstructions: String = "",
    val paymentMethod: String = "COD",
    val paymentStatus: String = "pending",
    val status: String = "New",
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
    val whatsappGroupDeliveryStatus: String = "fallback_manual_required",
    val whatsappPersonalDeliveryStatus: String = "queued",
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

@Keep
@IgnoreExtraProperties
data class FavoriteProduct(
    @DocumentId val id: String = "",
    val userId: String = "",
    val productId: String = "",
    val shopId: String = "",
    val shopName: String = "",
    val productName: String = "",
    val sellingPrice: Double = 0.0,
    val imageKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WhatsAppLog(
    @DocumentId val id: String = "",
    val orderId: String = "",
    val orderNumber: String = "",
    val shopId: String = "",
    val shopOwnerId: String = "",
    val shopName: String = "",
    val customerId: String = "",
    val destinationType: String = "personal",
    val recipientTarget: String = "",
    val status: String = "queued",
    val providerMessageId: String = "",
    val errorMessage: String = "",
    val attemptCount: Long = 1L,
    val idempotencyKey: String = "",
    val messagePreview: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
