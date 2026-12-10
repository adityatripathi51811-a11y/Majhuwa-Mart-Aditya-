package com.example.data.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

data class ShopCartBill(
    val shopId: String,
    val shopName: String,
    val shopOwnerId: String,
    val shopkeeperName: String,
    val shopWhatsapp: String,
    val shopCountryCode: String,
    val whatsappPersonalStatus: String,
    val whatsappGroupName: String,
    val whatsappGroupId: String,
    val whatsappGroupInviteLink: String,
    val whatsappGroupEligible: Boolean,
    val whatsappGroupStatus: String,
    val deliveryAvailable: Boolean,
    val estimatedDeliveryText: String,
    val items: List<CartItem>,
    val itemsSubtotal: Double,
    val discountTotal: Double,
    val deliveryCharge: Double,
    val taxAmount: Double,
    val finalAmount: Double,
    val totalUnits: Long
)

data class MultiShopBillingSummary(
    val shopBills: List<ShopCartBill>,
    val grandSubtotal: Double,
    val grandDiscount: Double,
    val grandDelivery: Double,
    val grandTax: Double,
    val grandPayable: Double,
    val totalItemCount: Long
)

object BillingCalculator {
    private const val TAX_RATE = 0.05 // 5% GST summary estimate verified on backend

    fun roundCurrency(value: Double): Double =
        (value * 100.0).roundToInt() / 100.0

    fun formatInr(amount: Double): String {
        val rounded = roundCurrency(amount)
        return if (rounded % 1.0 == 0.0) {
            "₹${rounded.toLong()}"
        } else {
            String.format(Locale.US, "₹%.2f", rounded)
        }
    }

    fun calculateMultiShopBill(
        cartItems: List<CartItem>,
        shopsById: Map<String, Shop>
    ): MultiShopBillingSummary {
        if (cartItems.isEmpty()) {
            return MultiShopBillingSummary(
                shopBills = emptyList(),
                grandSubtotal = 0.0,
                grandDiscount = 0.0,
                grandDelivery = 0.0,
                grandTax = 0.0,
                grandPayable = 0.0,
                totalItemCount = 0L
            )
        }

        val grouped = cartItems.groupBy { it.shopId }
        val shopBills = grouped.map { (shopId, items) ->
            val shop = shopsById[shopId]
            val shopName = shop?.shopName?.ifBlank { null }
                ?: items.firstOrNull()?.shopName?.ifBlank { null }
                ?: "Local Shop"
            val subtotal = roundCurrency(items.sumOf { it.sellingPrice * it.quantity })
            val mrpTotal = roundCurrency(items.sumOf {
                maxOf(it.originalPrice, it.sellingPrice) * it.quantity
            })
            val discount = roundCurrency((mrpTotal - subtotal).coerceAtLeast(0.0))
            val deliveryCharge = when {
                shop == null -> 20.0
                !shop.deliveryAvailable -> 0.0
                subtotal >= shop.freeDeliveryAbove && shop.freeDeliveryAbove > 0.0 -> 0.0
                else -> roundCurrency(shop.deliveryFee)
            }
            val taxAmount = roundCurrency(subtotal * TAX_RATE)
            val finalAmount = roundCurrency(subtotal + deliveryCharge + taxAmount)
            val totalUnits = items.sumOf { it.quantity }

            ShopCartBill(
                shopId = shopId,
                shopName = shopName,
                shopOwnerId = shop?.ownerId.orEmpty(),
                shopkeeperName = shop?.shopkeeperName.orEmpty(),
                shopWhatsapp = shop?.whatsappNumber.orEmpty(),
                shopCountryCode = shop?.whatsappCountryCode?.ifBlank { "+91" } ?: "+91",
                whatsappPersonalStatus = shop?.whatsappPersonalStatus ?: "not_configured",
                whatsappGroupName = shop?.whatsappGroupName.orEmpty(),
                whatsappGroupId = shop?.whatsappGroupId.orEmpty(),
                whatsappGroupInviteLink = shop?.whatsappGroupInviteLink.orEmpty(),
                whatsappGroupEligible = shop?.whatsappGroupEligible ?: false,
                whatsappGroupStatus = shop?.whatsappGroupStatus ?: "not_configured",
                deliveryAvailable = shop?.deliveryAvailable ?: true,
                estimatedDeliveryText = if (shop?.deliveryAvailable == false) {
                    "Self Pickup"
                } else {
                    "${shop?.estimatedDeliveryMins ?: 30L} mins"
                },
                items = items,
                itemsSubtotal = subtotal,
                discountTotal = discount,
                deliveryCharge = deliveryCharge,
                taxAmount = taxAmount,
                finalAmount = finalAmount,
                totalUnits = totalUnits
            )
        }.sortedBy { it.shopName }

        return MultiShopBillingSummary(
            shopBills = shopBills,
            grandSubtotal = roundCurrency(shopBills.sumOf { it.itemsSubtotal }),
            grandDiscount = roundCurrency(shopBills.sumOf { it.discountTotal }),
            grandDelivery = roundCurrency(shopBills.sumOf { it.deliveryCharge }),
            grandTax = roundCurrency(shopBills.sumOf { it.taxAmount }),
            grandPayable = roundCurrency(shopBills.sumOf { it.finalAmount }),
            totalItemCount = shopBills.sumOf { it.totalUnits }
        )
    }

    fun generateOrderNumber(now: Date = Date()): String {
        val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(now)
        val suffix = Random.nextInt(1000, 9999)
        return "MM-$stamp-$suffix"
    }

    fun slugifyShopName(shopName: String): String {
        val base = shopName.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "majhuwa-shop" }
        return base.take(90)
    }

    fun computeDiscountPercent(originalPrice: Double, sellingPrice: Double): Long {
        if (originalPrice <= 0.0 || sellingPrice >= originalPrice) return 0L
        return (((originalPrice - sellingPrice) / originalPrice) * 100.0).roundToInt().toLong()
            .coerceIn(0L, 99L)
    }

    fun formatE164PhoneDigits(countryCode: String, number: String): String {
        val rawDigits = number.filter { it.isDigit() }
        if (rawDigits.isBlank()) return ""
        val ccDigits = countryCode.filter { it.isDigit() }.ifBlank { "91" }
        return if (rawDigits.length == 10 && !rawDigits.startsWith(ccDigits)) {
            "$ccDigits$rawDigits"
        } else {
            rawDigits
        }
    }

    fun formatWhatsAppOrderMessage(
        order: Order,
        items: List<OrderItem> = emptyList(),
        shopkeeperName: String = ""
    ): String {
        val orderDate = order.createdAt?.toDate() ?: Date()
        val formattedDate = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(orderDate)
        val itemLines = if (items.isNotEmpty()) {
            items.mapIndexed { idx, it ->
                "${idx + 1}. ${it.productName} (${it.unit}) x${it.quantity} - ${formatInr(it.lineTotal)}"
            }.joinToString("\n")
        } else {
            "1. ${order.itemsPreview} - ${formatInr(order.itemsSubtotal)}"
        }
        val statusHeading = when (order.status) {
            "New", "Order Placed" -> "NEW ORDER"
            else -> order.status.uppercase(Locale.US)
        }
        return buildString {
            appendLine("*MAJHUWA MART*")
            appendLine("*NEW CUSTOMER ORDER*")
            appendLine("")
            appendLine("*Order ID:* ${order.orderNumber}")
            appendLine("")
            appendLine("*OUTLET DETAILS:*")
            appendLine("Shop Name: ${order.shopName}")
            appendLine("Shopkeeper: ${shopkeeperName.ifBlank { "Outlet Partner" }}")
            appendLine("")
            appendLine("*CUSTOMER DETAILS:*")
            appendLine("Name: ${order.customerName}")
            appendLine("Mobile: ${order.customerPhone}")
            appendLine("Address: ${order.deliveryAddressText}, ${order.deliveryCity}")
            if (order.deliveryInstructions.isNotBlank()) {
                appendLine("Instructions: ${order.deliveryInstructions}")
            }
            appendLine("")
            appendLine("*ORDER PRODUCTS:*")
            appendLine(itemLines)
            appendLine("")
            appendLine("*BILL SUMMARY:*")
            appendLine("Subtotal: ${formatInr(order.itemsSubtotal)}")
            appendLine("Delivery Charge: ${formatInr(order.deliveryCharge)}")
            appendLine("Discount: -${formatInr(order.discountTotal)}")
            appendLine("Taxes & Charges: ${formatInr(order.taxAmount)}")
            appendLine("*GRAND TOTAL: ${formatInr(order.finalAmount)}*")
            appendLine("")
            appendLine("*Payment Method:* ${order.paymentMethod} (${order.paymentStatus.uppercase(Locale.US)})")
            appendLine("*Order Date:* $formattedDate")
            appendLine("*ORDER STATUS: $statusHeading*")
        }.trim()
    }
}
