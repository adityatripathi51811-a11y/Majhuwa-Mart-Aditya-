package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.BillingCalculator
import com.example.data.model.CartItem
import com.example.data.model.DeliveryAddress
import com.example.data.model.FavoriteProduct
import com.example.data.model.MarketplaceConstants
import com.example.data.model.NotificationRecord
import com.example.data.model.Order
import com.example.data.model.OrderItem
import com.example.data.model.PaymentRecord
import com.example.data.model.Product
import com.example.data.model.ShopCartBill
import com.example.data.model.UserProfile
import com.example.data.model.WhatsAppLog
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

    fun observeFavorites(uid: String): Flow<List<FavoriteProduct>> = flow {
        requireUid()
        emitAll(
            db.collection("users").document(uid).collection("favorites")
                .snapshots()
                .map { snap ->
                    snap.toObjects(FavoriteProduct::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "users/$uid/favorites")
                    throw e
                }
        )
    }

    suspend fun toggleFavorite(uid: String, product: Product, currentlyFavorited: Boolean): Result<Boolean> = try {
        val currentUid = requireUid()
        check(currentUid == uid)
        val docRef = db.collection("users").document(uid).collection("favorites").document(product.id)
        if (currentlyFavorited) {
            docRef.delete().await()
            Result.success(false)
        } else {
            val payload = mapOf(
                "userId" to uid,
                "productId" to product.id,
                "shopId" to product.shopId,
                "shopName" to product.shopName.take(120),
                "productName" to product.name.take(160),
                "sellingPrice" to product.sellingPrice,
                "imageKey" to product.imageUrls.firstOrNull()?.take(500),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(true)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$uid/favorites/${product.id}")
        Result.failure(e)
    }

    suspend fun replaceCartWithProduct(
        uid: String,
        existingCart: List<CartItem>,
        product: Product,
        quantity: Long = 1L
    ): Result<Unit> = try {
        val currentUid = requireUid()
        check(currentUid == uid)
        val batch = db.batch()
        val colRef = db.collection("users").document(uid).collection("cart_items")
        existingCart.forEach { oldItem ->
            batch.delete(colRef.document(oldItem.id))
        }
        val cartDocId = "${product.shopId}_${product.id}".take(120)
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
            "quantity" to quantity.coerceIn(1L, 999L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
        batch.set(colRef.document(cartDocId), payload)
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$uid/cart_items")
        Result.failure(e)
    }

    suspend fun placeMultiShopOrders(
        uid: String,
        customerName: String,
        customerPhone: String,
        deliveryAddressText: String,
        deliveryCity: String,
        deliveryInstructions: String,
        paymentMethod: String,
        transactionRef: String,
        checkoutIdempotencyKey: String,
        shopBills: List<ShopCartBill>
    ): Result<List<Order>> = try {
        val currentUid = requireUid()
        check(currentUid == uid)
        require(shopBills.isNotEmpty()) { "Cart is empty" }
        val cleanCheckoutKey = checkoutIdempotencyKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank {
            "chk_${UUID.randomUUID().toString().take(12)}"
        }
        val checkoutGroupId = cleanCheckoutKey.take(60)
        val now = FieldValue.serverTimestamp()
        val batch = db.batch()
        val createdOrders = mutableListOf<Order>()
        val paymentStatus = if (paymentMethod == "COD") "pending" else "paid"

        shopBills.forEach { bill ->
            val orderDocId = "${cleanCheckoutKey}_${bill.shopId}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
            val orderRef = db.collection("orders").document(orderDocId)
            val existingOrderSnap = orderRef.get().await()
            if (existingOrderSnap.exists()) {
                val existingOrder = existingOrderSnap.toObject(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existingOrder != null) {
                    createdOrders.add(existingOrder)
                    return@forEach
                }
            }

            val orderNumber = BillingCalculator.generateOrderNumber()
            val itemsPreview = bill.items.joinToString(", ") { "${it.productName} x${it.quantity}" }.take(390)
            val e164ShopPhone = BillingCalculator.formatE164PhoneDigits(bill.shopCountryCode, bill.shopWhatsapp)

            // Honest Dual WhatsApp status evaluation:
            // Destination 1: Group dispatch only queued if explicitly eligible + Group ID connected; otherwise manual invite fallback
            val groupLogStatus = if (bill.whatsappGroupEligible && bill.whatsappGroupId.isNotBlank() && bill.whatsappGroupStatus == "connected") {
                "queued"
            } else {
                "fallback_manual_required"
            }
            val groupTarget = bill.whatsappGroupId.ifBlank {
                bill.whatsappGroupInviteLink.ifBlank {
                    bill.whatsappGroupName.ifBlank { "${bill.shopName} Group (Not Linked)" }
                }
            }.take(290)

            // Destination 2: Shopkeeper personal WhatsApp Business number
            val personalLogStatus = if (e164ShopPhone.isNotBlank()) "queued" else "fallback_manual_required"
            val personalTarget = if (e164ShopPhone.isNotBlank()) "+$e164ShopPhone" else "${bill.shopName} Phone (Missing)"

            val draftOrder = Order(
                id = orderRef.id,
                orderNumber = orderNumber,
                checkoutGroupId = checkoutGroupId,
                idempotencyKey = orderDocId,
                customerId = uid,
                customerName = customerName.ifBlank { "Majhuwa Customer" }.take(120),
                customerPhone = customerPhone.ifBlank { "9999999999" }.take(25),
                shopId = bill.shopId,
                shopOwnerId = bill.shopOwnerId.ifBlank { "unclaimed" },
                shopName = bill.shopName.take(120),
                shopWhatsapp = e164ShopPhone.ifBlank { bill.shopWhatsapp },
                deliveryAddressText = deliveryAddressText.trim().take(400),
                deliveryCity = deliveryCity.ifBlank { "Majhuwa" }.take(100),
                deliveryInstructions = deliveryInstructions.trim().take(250),
                paymentMethod = paymentMethod,
                paymentStatus = paymentStatus,
                status = "New",
                itemsSubtotal = bill.itemsSubtotal,
                discountTotal = bill.discountTotal,
                deliveryCharge = bill.deliveryCharge,
                taxAmount = bill.taxAmount,
                finalAmount = bill.finalAmount,
                itemCount = bill.totalUnits.coerceIn(1L, 1000L),
                itemsPreview = itemsPreview.ifBlank { "Marketplace Items" },
                estimatedDeliveryText = bill.estimatedDeliveryText.take(100),
                whatsappGroupDeliveryStatus = groupLogStatus,
                whatsappPersonalDeliveryStatus = personalLogStatus
            )
            val draftOrderItems = bill.items.map { item ->
                OrderItem(
                    orderId = orderRef.id,
                    shopId = bill.shopId,
                    shopOwnerId = draftOrder.shopOwnerId,
                    customerId = uid,
                    productId = item.productId,
                    productName = item.productName.take(160),
                    unit = item.unit.take(40),
                    quantity = item.quantity.coerceIn(1L, 999L),
                    unitPrice = item.sellingPrice,
                    originalPrice = item.originalPrice,
                    lineTotal = BillingCalculator.roundCurrency(item.sellingPrice * item.quantity)
                )
            }
            val messagePreview = BillingCalculator.formatWhatsAppOrderMessage(
                order = draftOrder,
                items = draftOrderItems,
                shopkeeperName = bill.shopkeeperName
            ).take(1900)

            val orderPayload = mapOf(
                "orderNumber" to orderNumber,
                "checkoutGroupId" to checkoutGroupId,
                "idempotencyKey" to orderDocId,
                "customerId" to uid,
                "customerName" to draftOrder.customerName,
                "customerPhone" to draftOrder.customerPhone,
                "shopId" to bill.shopId,
                "shopOwnerId" to draftOrder.shopOwnerId,
                "shopName" to draftOrder.shopName,
                "shopWhatsapp" to draftOrder.shopWhatsapp.takeIf { it.isNotBlank() },
                "deliveryAddressText" to draftOrder.deliveryAddressText,
                "deliveryCity" to draftOrder.deliveryCity,
                "deliveryInstructions" to draftOrder.deliveryInstructions.takeIf { it.isNotBlank() },
                "paymentMethod" to paymentMethod,
                "paymentStatus" to paymentStatus,
                "status" to "New",
                "itemsSubtotal" to bill.itemsSubtotal,
                "discountTotal" to bill.discountTotal,
                "deliveryCharge" to bill.deliveryCharge,
                "taxAmount" to bill.taxAmount,
                "finalAmount" to bill.finalAmount,
                "itemCount" to draftOrder.itemCount,
                "itemsPreview" to draftOrder.itemsPreview,
                "estimatedDeliveryText" to draftOrder.estimatedDeliveryText,
                "whatsappGroupDeliveryStatus" to groupLogStatus,
                "whatsappPersonalDeliveryStatus" to personalLogStatus,
                "createdAt" to now,
                "updatedAt" to now
            ).filterValues { it != null } as Map<String, Any>
            batch.set(orderRef, orderPayload)

            bill.items.forEachIndexed { idx, item ->
                val itemRef = orderRef.collection("items").document()
                val orderItem = draftOrderItems[idx]
                batch.set(
                    itemRef,
                    mapOf(
                        "orderId" to orderRef.id,
                        "shopId" to bill.shopId,
                        "shopOwnerId" to draftOrder.shopOwnerId,
                        "customerId" to uid,
                        "productId" to orderItem.productId,
                        "productName" to orderItem.productName,
                        "unit" to orderItem.unit,
                        "quantity" to orderItem.quantity,
                        "unitPrice" to orderItem.unitPrice,
                        "originalPrice" to orderItem.originalPrice,
                        "lineTotal" to orderItem.lineTotal,
                        "createdAt" to now
                    )
                )
                batch.delete(db.collection("users").document(uid).collection("cart_items").document(item.id))
            }

            // Dual WhatsApp Destination 1: Shopkeeper WhatsApp Group Log
            val groupLogId = "${orderDocId}_group".take(120)
            batch.set(
                db.collection("whatsapp_logs").document(groupLogId),
                mapOf(
                    "orderId" to orderRef.id,
                    "orderNumber" to orderNumber,
                    "shopId" to bill.shopId,
                    "shopOwnerId" to draftOrder.shopOwnerId,
                    "shopName" to draftOrder.shopName,
                    "customerId" to uid,
                    "destinationType" to "group",
                    "recipientTarget" to groupTarget,
                    "status" to groupLogStatus,
                    "errorMessage" to if (groupLogStatus == "fallback_manual_required") {
                        "Meta Groups API requires verified Group ID eligibility; use manual group share or invite link."
                    } else null,
                    "attemptCount" to if (groupLogStatus == "queued") 1L else 0L,
                    "idempotencyKey" to groupLogId,
                    "messagePreview" to messagePreview,
                    "createdAt" to now,
                    "updatedAt" to now
                ).filterValues { it != null } as Map<String, Any>
            )

            // Dual WhatsApp Destination 2: Shopkeeper Personal WhatsApp Business Log
            val personalLogId = "${orderDocId}_personal".take(120)
            batch.set(
                db.collection("whatsapp_logs").document(personalLogId),
                mapOf(
                    "orderId" to orderRef.id,
                    "orderNumber" to orderNumber,
                    "shopId" to bill.shopId,
                    "shopOwnerId" to draftOrder.shopOwnerId,
                    "shopName" to draftOrder.shopName,
                    "customerId" to uid,
                    "destinationType" to "personal",
                    "recipientTarget" to personalTarget,
                    "status" to personalLogStatus,
                    "errorMessage" to if (personalLogStatus == "fallback_manual_required") {
                        "Shopkeeper personal WhatsApp Business number missing."
                    } else null,
                    "attemptCount" to if (personalLogStatus == "queued") 1L else 0L,
                    "idempotencyKey" to personalLogId,
                    "messagePreview" to messagePreview,
                    "createdAt" to now,
                    "updatedAt" to now
                ).filterValues { it != null } as Map<String, Any>
            )

            // Payment record
            val paymentRef = db.collection("payments").document()
            batch.set(
                paymentRef,
                mapOf(
                    "orderId" to orderRef.id,
                    "orderNumber" to orderNumber,
                    "customerId" to uid,
                    "shopId" to bill.shopId,
                    "shopOwnerId" to draftOrder.shopOwnerId,
                    "shopName" to draftOrder.shopName,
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

            createdOrders.add(draftOrder)
        }

        if (batch != null) {
            batch.commit().await()
        }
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

    fun observeCustomerWhatsAppLogs(uid: String): Flow<List<WhatsAppLog>> = flow {
        requireUid()
        emitAll(
            db.collection("whatsapp_logs")
                .whereEqualTo("customerId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(WhatsAppLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "whatsapp_logs")
                    throw e
                }
        )
    }

    fun observeShopWhatsAppLogs(uid: String): Flow<List<WhatsAppLog>> = flow {
        requireUid()
        emitAll(
            db.collection("whatsapp_logs")
                .whereEqualTo("shopOwnerId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(WhatsAppLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "whatsapp_logs")
                    throw e
                }
        )
    }

    fun observeAllWhatsAppLogsAdmin(): Flow<List<WhatsAppLog>> = flow {
        requireUid()
        emitAll(
            db.collection("whatsapp_logs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(WhatsAppLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "whatsapp_logs")
                    throw e
                }
        )
    }

    suspend fun retryWhatsAppLog(log: WhatsAppLog): Result<Unit> = try {
        requireUid()
        db.collection("whatsapp_logs").document(log.id).update(
            mapOf(
                "status" to "queued",
                "attemptCount" to (log.attemptCount + 1L).coerceAtMost(100L),
                "errorMessage" to "",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "whatsapp_logs/${log.id}")
        Result.failure(e)
    }
}
