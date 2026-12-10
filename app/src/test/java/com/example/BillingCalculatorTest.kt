package com.example

import com.example.data.model.BillingCalculator
import com.example.data.model.CartItem
import com.example.data.model.Order
import com.example.data.model.OrderItem
import com.example.data.model.Shop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BillingCalculatorTest {

    @Test
    fun `empty cart produces zeroed multi-shop summary`() {
        val summary = BillingCalculator.calculateMultiShopBill(emptyList(), emptyMap())
        assertTrue(summary.shopBills.isEmpty())
        assertEquals(0.0, summary.grandPayable, 0.001)
        assertEquals(0L, summary.totalItemCount)
    }

    @Test
    fun `multi-shop cart splits bills per shop with free delivery threshold and GST`() {
        val shopA = Shop(
            id = "shop_a",
            ownerId = "owner_a",
            shopName = "Aditya Kirana Store",
            whatsappNumber = "919800000001",
            deliveryAvailable = true,
            deliveryFee = 20.0,
            freeDeliveryAbove = 299.0,
            estimatedDeliveryMins = 25L
        )
        val shopB = Shop(
            id = "shop_b",
            ownerId = "owner_b",
            shopName = "Gupta Fresh Mart",
            whatsappNumber = "919800000002",
            deliveryAvailable = true,
            deliveryFee = 25.0,
            freeDeliveryAbove = 400.0,
            estimatedDeliveryMins = 30L
        )

        val cart = listOf(
            CartItem(
                id = "c1",
                shopId = "shop_a",
                shopName = "Aditya Kirana Store",
                productId = "p1",
                productName = "Basmati Rice",
                unit = "1 kg",
                sellingPrice = 160.0,
                originalPrice = 200.0,
                quantity = 2L // subtotal 320 >= 299 -> FREE delivery, discount 80, tax 16.0 -> total 336.0
            ),
            CartItem(
                id = "c2",
                shopId = "shop_b",
                shopName = "Gupta Fresh Mart",
                productId = "p2",
                productName = "Fresh Tomatoes",
                unit = "1 kg",
                sellingPrice = 60.0,
                originalPrice = 80.0,
                quantity = 1L // subtotal 60 < 400 -> delivery 25, discount 20, tax 3.0 -> total 88.0
            )
        )

        val summary = BillingCalculator.calculateMultiShopBill(
            cartItems = cart,
            shopsById = mapOf("shop_a" to shopA, "shop_b" to shopB)
        )

        assertEquals(2, summary.shopBills.size)
        val billA = summary.shopBills.first { it.shopId == "shop_a" }
        val billB = summary.shopBills.first { it.shopId == "shop_b" }

        assertEquals(320.0, billA.itemsSubtotal, 0.01)
        assertEquals(80.0, billA.discountTotal, 0.01)
        assertEquals(0.0, billA.deliveryCharge, 0.01)
        assertEquals(16.0, billA.taxAmount, 0.01)
        assertEquals(336.0, billA.finalAmount, 0.01)

        assertEquals(60.0, billB.itemsSubtotal, 0.01)
        assertEquals(20.0, billB.discountTotal, 0.01)
        assertEquals(25.0, billB.deliveryCharge, 0.01)
        assertEquals(3.0, billB.taxAmount, 0.01)
        assertEquals(88.0, billB.finalAmount, 0.01)

        assertEquals(380.0, summary.grandSubtotal, 0.01)
        assertEquals(100.0, summary.grandDiscount, 0.01)
        assertEquals(25.0, summary.grandDelivery, 0.01)
        assertEquals(19.0, summary.grandTax, 0.01)
        assertEquals(424.0, summary.grandPayable, 0.01)
        assertEquals(3L, summary.totalItemCount)
    }

    @Test
    fun `slugify and discount computation produce clean storefront slugs and percentages`() {
        assertEquals("aditya-kirana-store", BillingCalculator.slugifyShopName("Aditya Kirana Store!"))
        assertEquals(20L, BillingCalculator.computeDiscountPercent(100.0, 80.0))
        assertEquals(0L, BillingCalculator.computeDiscountPercent(80.0, 100.0))
    }

    @Test
    fun `whatsapp invoice formatting contains exact template sections, numbered items, and grand total`() {
        val order = Order(
            orderNumber = "MM-20261205-4421",
            customerName = "Rohan Sharma",
            customerPhone = "9811122233",
            shopName = "Aditya Kirana Store",
            deliveryAddressText = "Ward 4, Main Road",
            deliveryCity = "Majhuwa",
            deliveryInstructions = "Ring the bell twice",
            paymentMethod = "UPI",
            paymentStatus = "paid",
            status = "New",
            itemsSubtotal = 320.0,
            discountTotal = 40.0,
            deliveryCharge = 0.0,
            taxAmount = 16.0,
            finalAmount = 336.0,
            itemsPreview = "Basmati Rice x2"
        )
        val items = listOf(
            OrderItem(productName = "Basmati Rice", unit = "1 kg", quantity = 2L, lineTotal = 320.0)
        )
        val message = BillingCalculator.formatWhatsAppOrderMessage(order, items, "Aditya Tripathi")
        assertTrue(message.contains("MAJHUWA MART"))
        assertTrue(message.contains("NEW CUSTOMER ORDER"))
        assertTrue(message.contains("MM-20261205-4421"))
        assertTrue(message.contains("Aditya Kirana Store"))
        assertTrue(message.contains("Aditya Tripathi"))
        assertTrue(message.contains("1. Basmati Rice (1 kg) x2 - ₹320"))
        assertTrue(message.contains("GRAND TOTAL: ₹336"))
        assertTrue(message.contains("ORDER STATUS: NEW ORDER"))
        assertTrue(message.contains("Ring the bell twice"))

        assertEquals("919876543210", BillingCalculator.formatE164PhoneDigits("+91", "98765 43210"))
        assertEquals("919876543210", BillingCalculator.formatE164PhoneDigits("+91", "919876543210"))
    }
}
