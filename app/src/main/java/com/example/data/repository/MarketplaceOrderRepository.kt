package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.BillingCalculator
import com.example.data.model.CartItem
import com.example.data.model.DeliveryAddress
import com.example.data.model.MarketplaceConstants
import com.example.data.model.NotificationRecord
import com.example.data.model.Order
import com.example.data.model.OrderItem
import com.example.data.model.PaymentRecord
import com.example.data.model.Product
import com.example.data.model.ShopCartBill
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class MarketplaceOrderRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUid(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google.")

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> = try {
        val docRef = db.collection("users").document(user.uid)
        val existing = docRef.get().await()
        val isBootstrapAdmin = user.email.equals(MarketplaceConstants.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true) &&
            user.isEmailVerified
        if (!existing.exists()) {
            val payload = mapOf(
                "userId" to user.uid,
                "fullName" to (user.displayName?.takeIf { it.isNotBlank() } ?: "Majhuwa User").take(120),
                "email" to (user.email ?: "user@majhuwamart.app").take(200),
                "phone" to (user.phoneNumber?.takeIf { it.isNotBlank() } ?: ""),
                "photoUrl" to user.photoUrl?.toString()?.take(500),
                "role" to if (isBootstrapAdmin) "admin" else "customer",
                "locationCity" to "Majhuwa Chowk",
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
        }
        if (isBootstrapAdmin) {
            val adminRef = db.collection("admins").document(user.uid)
            val adminSnap = adminRef.get().await()
            if (!adminSnap.exists()) {
                adminRef.set(
                    mapOf(
                        "userId" to user.uid,
                        "email" to (user.email ?: MarketplaceConstants.BOOTSTRAP_ADMIN_EMAIL),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/${user.uid}")
        Result.failure(e)
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        requireUid()
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.GET, "users/$uid")
                    throw e
                }
        )
    }

    fun observeIsAdmin(uid: String): Flow<Boolean> = flow {
        requireUid()
        val emailAdmin = auth.currentUser?.let {
            it.email.equals(MarketplaceConstants.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true) && it.isEmailVerified
        } ?: false
        emitAll(
            db.collection("admins").document(uid)
                .snapshots()
                .map { snap -> emailAdmin || snap.exists() }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.GET, "admins/$uid")
                    throw e
                }
        )
    }

    fun observeAllUsersAdmin(): Flow<List<UserProfile>> = flow {
        requireUid()
        emitAll(
            db.collection("users")
                .snapshots()
                .map { it.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "users")
                    throw e
                }
        )
    }

    suspend fun updateUserProfile(
        uid: String,
        fullName: String,
        phone: String,
        locationCity: String,
        photoUrl: String? = null
    ): Result<Unit> = try {
        val currentUid = requireUid()
        check(currentUid == uid)
        val updates = mutableMapOf<String, Any>(
            "fullName" to fullName.trim().take(120),
            "phone" to phone.trim().take(25),
            "locationCity" to locationCity.trim().take(100),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!photoUrl.isNullOrBlank()) {
            updates["photoUrl"] = photoUrl.take(500)
        }
        db.collection("users").document(uid).update(updates).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
        Result.failure(e)
    }

    suspend fun updateUserRoleAndActiveAdmin(uid: String, role: String, active: Boolean): Result<Unit> = try {
        requireUid()
        db.collection("users").document(uid).update(
            mapOf(
                "role" to role,
                "active" to active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
        Result.failure(e)
    }

    fun observeAddresses(uid: String): Flow<List<DeliveryAddress>> = flow {
        requireUid()
        emitAll(
            db.collection("users").document(uid).collection("addresses")
                .snapshots()
                .map { snap ->
                    snap.toObjects(DeliveryAddress::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.defaultAddress }
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "users/$uid/addresses")
                    throw e
                }
        )
    }

    suspend fun saveAddress(uid: String, address: DeliveryAddress): Result<String> = try {
        val currentUid = requireUid()
        check(currentUid == uid)
        val colRef = db.collection("users").document(uid).collection("addresses")
        val docRef = if (address.id.isBlank()) colRef.document() else colRef.document(address.id)
        if (address.id.isBlank()) {
            val payload = mapOf(
                "userId" to uid,
                "label" to address.label.ifBlank { "Home" }.take(40),
                "recipientName" to address.recipientName.trim().take(120),
                "phone" to address.phone.trim().take(25),
                "streetLine" to address.streetLine.trim().take(250),
                "landmark" to address.landmark.trim().takeIf { it.isNotBlank() },
                "city" to address.city.ifBlank { "Majhuwa" }.take(100),
                "pincode" to address.pincode.trim().take(20),
                "defaultAddress" to address.defaultAddress,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
        } else {
            val payload = mapOf(
                "label" to address.label.ifBlank { "Home" }.take(40),
                "recipientName" to address.recipientName.trim().take(120),
                "phone" to address.phone.trim().take(25),
                "streetLine" to address.streetLine.trim().take(250),
                "landmark" to address.landmark.trim().take(120),
                "city" to address.city.ifBlank { "Majhuwa" }.take(100),
                "pincode" to address.pincode.trim().take(20),
                "defaultAddress" to address.defaultAddress,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(payload).await()
        }
        if (address.defaultAddress) {
            db.collection("users").document(uid).update(
                mapOf("defaultAddressId" to docRef.id, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }
        Result.success(docRef.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$uid/addresses")
        Result.failure(e)
    }

    suspend fun deleteAddress(uid: String, addressId: String): Result<Unit> = try {
        val currentUid = requireUid()
        check(currentUid == uid)
        db.collection("users").document(uid).collection("addresses").document(addressId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "users/$uid/addresses/$addressId")
        Result.failure(e)
    }

    fun observeCartItems(uid: String): Flow<List<CartItem>> = flow {
        requireUid()
        emitAll(
            db.collection("users").document(uid).collection("cart_items")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CartItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.shopName }
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "users/$uid/cart_items")
                    throw e
                }
        )
    }

    suspend fun addOrIncrementCartItem(uid: String, product: Product, quantityDelta: Long = 1L): Result<Unit> = try {
        val currentUid = requireUid()
        check(currentUid == uid)
        val cartDocId = "${product.shopId}_${product.id}".take(120)
        val docRef = db.collection("users").document(uid).collection("cart_items").document(cartDocId)
        val snap = docRef.get().await()
        if (snap.exists()) {
            val currentQty = snap.getLong("quantity") ?: 1L
            val nextQty = (currentQty + quantityDelta).coerceIn(1L, 999L)
            docRef.update(
                mapOf(
                    "quantity" to nextQty,
                    "sellingPrice" to product.sellingPrice,
                    "originalPrice" to product.originalPrice,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            val payload = mapOf(
                "userId" to uid,
                "shopId" to product.shopId,
                "shopName" to product.shopName.take(120),
                "productId" to product.id,
                "productName" to product.name.take(160),
                "productImageKey" to product.imageUrls.firstOrNull()?.take(500),
                "unit" to product.unitQuantityLabel.ifBlank { product.unit }.take(30),
                "sellingPrice" to product.sellingPrice,
                "originalPrice" to product.originalPrice,
                "quantity" to quantityDelta.coerceIn(1L, 999L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$uid/cart_items")
        Result.failure(e)
    }

    suspend fun updateCartItemQuantity(uid: String, cartItemId: String, quantity: Long): Result<Unit> = try {
        val currentUid = requireUid()
        check(currentUid == uid)
        val docRef = db.collection("users").document(uid).collection("cart_items").document(cartItemId)
        if (quantity <= 0L) {
            docRef.delete().await()
        } else {
            docRef.update(
                mapOf(
                    "quantity" to quantity.coerceIn(1L, 999L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$uid/cart_items/$cartItemId")
        Result.failure(e)
    }

    suspend fun placeMultiShopOrders(
        uid: String,
        customerName: String,
        customerPhone: String,
        deliveryAddressText: String,
        deliveryCity: String,
        paymentMethod: String,
        transactionRef: String,
        shopBills: List<ShopCartBill>
    ): Result<List<Order>> = try {
        val currentUid = requireUid()
        check(currentUid == uid)
        require(shopBills.isNotEmpty()) { "Cart is empty" }
        val checkoutGroupId = "chk_${UUID.randomUUID().toString().take(12)}"
        val now = FieldValue.serverTimestamp()
        val batch = db.batch()
        val createdOrders = mutableListOf<Order>()
        val paymentStatus = if (paymentMethod == "COD") "pending" else "paid"

        shopBills.forEach { bill ->
            val orderRef = db.collection("orders").document()
            val orderNumber = BillingCalculator.generateOrderNumber()
            val itemsPreview = bill.items.joinToString(", ") { "${it.productName} x${it.quantity}" }.take(390)

            val orderPayload = mapOf(
                "orderNumber" to orderNumber,
                "checkoutGroupId" to checkoutGroupId,
                "customerId" to uid,
                "customerName" to customerName.ifBlank { "Majhuwa Customer" }.take(120),
                "customerPhone" to customerPhone.ifBlank { "9999999999" }.take(25),
                "shopId" to bill.shopId,
                "shopOwnerId" to bill.shopOwnerId.ifBlank { "unclaimed" },
                "shopName" to bill.shopName.take(120),
                "shopWhatsapp" to bill.shopWhatsapp.takeIf { it.isNotBlank() },
                "deliveryAddressText" to deliveryAddressText.trim().take(400),
                "deliveryCity" to deliveryCity.ifBlank { "Majhuwa" }.take(100),
                "paymentMethod" to paymentMethod,
                "paymentStatus" to paymentStatus,
                "status" to "Order Placed",
                "itemsSubtotal" to bill.itemsSubtotal,
                "discountTotal" to bill.discountTotal,
                "deliveryCharge" to bill.deliveryCharge,
                "taxAmount" to bill.taxAmount,
                "finalAmount" to bill.finalAmount,
                "itemCount" to bill.totalUnits.coerceIn(1L, 1000L),
                "itemsPreview" to itemsPreview.ifBlank { "Marketplace Items" },
                "estimatedDeliveryText" to bill.estimatedDeliveryText.take(100),
                "createdAt" to now,
                "updatedAt" to now
            ).filterValues { it != null } as Map<String, Any>
            batch.set(orderRef, orderPayload)

            bill.items.forEach { item ->
                val itemRef = orderRef.collection("items").document()
                batch.set(
                    itemRef,
                    mapOf(
                        "orderId" to orderRef.id,
                        "shopId" to bill.shopId,
                        "shopOwnerId" to bill.shopOwnerId.ifBlank { "unclaimed" },
                        "customerId" to uid,
                        "productId" to item.productId,
                        "productName" to item.productName.take(160),
                        "unit" to item.unit.take(40),
                        "quantity" to item.quantity.coerceIn(1L, 999L),
                        "unitPrice" to item.sellingPrice,
                        "originalPrice" to item.originalPrice,
                        "lineTotal" to BillingCalculator.roundCurrency(item.sellingPrice * item.quantity),
                        "createdAt" to now
                    )
                )
                batch.delete(db.collection("users").document(uid).collection("cart_items").document(item.id))
            }

            // Payment record
            val paymentRef = db.collection("payments").document()
            batch.set(
                paymentRef,
                mapOf(
                    "orderId" to orderRef.id,
                    "orderNumber" to orderNumber,
                    "customerId" to uid,
                    "shopId" to bill.shopId,
                    "shopOwnerId" to bill.shopOwnerId.ifBlank { "unclaimed" },
                    "shopName" to bill.shopName.take(120),
                    "amount" to bill.finalAmount,
                    "method" to paymentMethod,
                    "status" to paymentStatus,
                    "transactionRef" to transactionRef.takeIf { it.isNotBlank() },
                    "createdAt" to now,
                    "updatedAt" to now
                ).filterValues { it != null } as Map<String, Any>
            )

            // Shopkeeper notification
            if (bill.shopOwnerId.isNotBlank() && bill.shopOwnerId != "unclaimed") {
                val shopNotifRef = db.collection("notifications").document()
                batch.set(
                    shopNotifRef,
                    mapOf(
                        "recipientId" to bill.shopOwnerId,
                        "type" to "NEW_ORDER",
                        "title" to "New Order $orderNumber",
                        "message" to "$customerName placed an order for ${BillingCalculator.formatInr(bill.finalAmount)} ($itemsPreview)",
                        "relatedId" to orderRef.id,
                        "read" to false,
                        "createdAt" to now
                    )
                )
            }

            // Customer confirmation notification
            val custNotifRef = db.collection("notifications").document()
            batch.set(
                custNotifRef,
                mapOf(
                    "recipientId" to uid,
                    "type" to "ORDER_STATUS",
                    "title" to "Order Confirmed: $orderNumber",
                    "message" to "Your order from ${bill.shopName} for ${BillingCalculator.formatInr(bill.finalAmount)} has been placed.",
                    "relatedId" to orderRef.id,
                    "read" to false,
                    "createdAt" to now
                )
            )

            // Admin marketplace oversight notification
            val adminNotifRef = db.collection("notifications").document()
            batch.set(
                adminNotifRef,
                mapOf(
                    "recipientId" to "admin",
                    "type" to "NEW_ORDER",
                    "title" to "New Order $orderNumber",
                    "message" to "$customerName ordered ${BillingCalculator.formatInr(bill.finalAmount)} at ${bill.shopName}.",
                    "relatedId" to orderRef.id,
                    "read" to false,
                    "createdAt" to now
                )
            )

            createdOrders.add(
                Order(
                    id = orderRef.id,
                    orderNumber = orderNumber,
                    checkoutGroupId = checkoutGroupId,
                    customerId = uid,
                    customerName = customerName,
                    customerPhone = customerPhone,
                    shopId = bill.shopId,
                    shopOwnerId = bill.shopOwnerId,
                    shopName = bill.shopName,
                    shopWhatsapp = bill.shopWhatsapp,
                    deliveryAddressText = deliveryAddressText,
                    deliveryCity = deliveryCity,
                    paymentMethod = paymentMethod,
                    paymentStatus = paymentStatus,
                    status = "Order Placed",
                    itemsSubtotal = bill.itemsSubtotal,
                    discountTotal = bill.discountTotal,
                    deliveryCharge = bill.deliveryCharge,
                    taxAmount = bill.taxAmount,
                    finalAmount = bill.finalAmount,
                    itemCount = bill.totalUnits,
                    itemsPreview = itemsPreview,
                    estimatedDeliveryText = bill.estimatedDeliveryText
                )
            )
        }

        batch.commit().await()
        Result.success(createdOrders)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "orders_batch")
        Result.failure(e)
    }

    fun observeCustomerOrders(uid: String): Flow<List<Order>> = flow {
        requireUid()
        emitAll(
            db.collection("orders")
                .whereEqualTo("customerId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "orders")
                    throw e
                }
        )
    }

    fun observeShopOrders(uid: String): Flow<List<Order>> = flow {
        requireUid()
        emitAll(
            db.collection("orders")
                .whereEqualTo("shopOwnerId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "orders")
                    throw e
                }
        )
    }

    fun observeAllOrdersAdmin(): Flow<List<Order>> = flow {
        requireUid()
        emitAll(
            db.collection("orders")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "orders")
                    throw e
                }
        )
    }

    suspend fun getOrderItems(orderId: String, uid: String, asShopkeeper: Boolean, asAdmin: Boolean): Result<List<OrderItem>> = try {
        requireUid()
        val colRef = db.collection("orders").document(orderId).collection("items")
        val query = when {
            asAdmin -> colRef
            asShopkeeper -> colRef.whereEqualTo("shopOwnerId", uid)
            else -> colRef.whereEqualTo("customerId", uid)
        }
        val items = query.get().await()
            .toObjects(OrderItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        Result.success(items)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "orders/$orderId/items")
        Result.failure(e)
    }

    suspend fun updateOrderStatus(
        order: Order,
        newStatus: String,
        newPaymentStatus: String? = null,
        deliveryPartnerName: String? = null,
        deliveryPartnerPhone: String? = null,
        notifyShopkeeper: Boolean = false
    ): Result<Unit> = try {
        requireUid()
        val updates = mutableMapOf<String, Any>(
            "status" to newStatus,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!newPaymentStatus.isNullOrBlank()) {
            updates["paymentStatus"] = newPaymentStatus
        } else if (newStatus == "Delivered" && order.paymentStatus == "pending") {
            updates["paymentStatus"] = "paid"
        } else if (newStatus == "Refunded") {
            updates["paymentStatus"] = "refunded"
        }
        if (!deliveryPartnerName.isNullOrBlank()) {
            updates["deliveryPartnerName"] = deliveryPartnerName.trim().take(120)
        }
        if (!deliveryPartnerPhone.isNullOrBlank()) {
            updates["deliveryPartnerPhone"] = deliveryPartnerPhone.trim().take(25)
        }

        val batch = db.batch()
        batch.update(db.collection("orders").document(order.id), updates)

        val targetRecipient = if (notifyShopkeeper) {
            if (order.shopOwnerId.isNotBlank() && order.shopOwnerId != "unclaimed") order.shopOwnerId else "admin"
        } else {
            order.customerId
        }
        val notifRef = db.collection("notifications").document()
        batch.set(
            notifRef,
            mapOf(
                "recipientId" to targetRecipient,
                "type" to "ORDER_STATUS",
                "title" to "Order ${order.orderNumber}: $newStatus",
                "message" to if (notifyShopkeeper) {
                    "${order.customerName} updated ${order.shopName} order to $newStatus."
                } else {
                    "Your order from ${order.shopName} is now $newStatus."
                },
                "relatedId" to order.id,
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        if (notifyShopkeeper && targetRecipient != "admin") {
            val adminAlertRef = db.collection("notifications").document()
            batch.set(
                adminAlertRef,
                mapOf(
                    "recipientId" to "admin",
                    "type" to "ORDER_STATUS",
                    "title" to "Order ${order.orderNumber}: $newStatus",
                    "message" to "${order.customerName} marked ${order.shopName} order as $newStatus.",
                    "relatedId" to order.id,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "orders/${order.id}")
        Result.failure(e)
    }

    fun observeCustomerPayments(uid: String): Flow<List<PaymentRecord>> = flow {
        requireUid()
        emitAll(
            db.collection("payments")
                .whereEqualTo("customerId", uid)
                .snapshots()
                .map { it.toObjects(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "payments")
                    throw e
                }
        )
    }

    fun observeAllPaymentsAdmin(): Flow<List<PaymentRecord>> = flow {
        requireUid()
        emitAll(
            db.collection("payments")
                .snapshots()
                .map { it.toObjects(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "payments")
                    throw e
                }
        )
    }

    suspend fun updatePaymentStatusAdmin(paymentId: String, status: String): Result<Unit> = try {
        requireUid()
        db.collection("payments").document(paymentId).update(
            mapOf(
                "status" to status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "payments/$paymentId")
        Result.failure(e)
    }

    fun observeNotifications(uid: String, isAdmin: Boolean): Flow<List<NotificationRecord>> = flow {
        requireUid()
        val personalFlow = db.collection("notifications")
            .whereEqualTo("recipientId", uid)
            .snapshots()
            .map { it.toObjects(NotificationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        val promoFlow = db.collection("notifications")
            .whereEqualTo("recipientId", "all")
            .snapshots()
            .map { it.toObjects(NotificationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

        val combined = if (isAdmin) {
            val adminFlow = db.collection("notifications")
                .whereEqualTo("recipientId", "admin")
                .snapshots()
                .map { it.toObjects(NotificationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            combine(personalFlow, promoFlow, adminFlow) { a, b, c ->
                (a + b + c).distinctBy { it.id }
                    .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
            }
        } else {
            combine(personalFlow, promoFlow) { a, b ->
                (a + b).distinctBy { it.id }
                    .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
            }
        }

        emitAll(
            combined.catch { e ->
                if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "notifications")
                throw e
            }
        )
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> = try {
        requireUid()
        db.collection("notifications").document(notificationId).update("read", true).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "notifications/$notificationId")
        Result.failure(e)
    }

    suspend fun sendNotification(
        recipientId: String,
        type: String,
        title: String,
        message: String,
        relatedId: String = ""
    ): Result<Unit> = try {
        requireUid()
        val docRef = db.collection("notifications").document()
        val payload = mapOf(
            "recipientId" to recipientId,
            "type" to type,
            "title" to title.trim().take(120),
            "message" to message.trim().take(500),
            "relatedId" to relatedId.takeIf { it.isNotBlank() },
            "read" to false,
            "createdAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
        docRef.set(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "notifications")
        Result.failure(e)
    }
}
