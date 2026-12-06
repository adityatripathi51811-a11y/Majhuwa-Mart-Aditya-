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
    val shopWhatsapp: String,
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
                shopWhatsapp = shop?.whatsappNumber.orEmpty(),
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

    fun formatWhatsAppOrderMessage(
        order: Order,
        items: List<OrderItem> = emptyList()
    ): String {
        val itemLines = if (items.isNotEmpty()) {
            items.joinToString("\n") {
                "• ${it.productName} (${it.unit}) x${it.quantity} = ${formatInr(it.lineTotal)}"
            }
        } else {
            "• ${order.itemsPreview}"
        }
        return buildString {
            appendLine("*MAJHUWA MART — NEW ORDER*")
            appendLine("Shop: ${order.shopName}")
            appendLine("Order ID: ${order.orderNumber}")
            appendLine("Customer: ${order.customerName}")
            appendLine("Phone: ${order.customerPhone}")
            appendLine("")
            appendLine("*Items:*")
            appendLine(itemLines)
            appendLine("")
            appendLine("Subtotal: ${formatInr(order.itemsSubtotal)}")
            appendLine("Delivery Charge: ${formatInr(order.deliveryCharge)}")
            appendLine("Tax (GST): ${formatInr(order.taxAmount)}")
            appendLine("*Final Amount: ${formatInr(order.finalAmount)}*")
            appendLine("Payment: ${order.paymentMethod} (${order.paymentStatus.uppercase(Locale.US)})")
            appendLine("Address: ${order.deliveryAddressText}, ${order.deliveryCity}")
        }.trim()
    }
}
