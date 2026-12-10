package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.ImageAssetKeys
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.BillingCalculator
import com.example.data.model.CategoryItem
import com.example.data.model.Product
import com.example.data.model.Review
import com.example.data.model.Shop
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MarketplaceCatalogRepository(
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

    fun observeCategories(): Flow<List<CategoryItem>> = flow {
        requireUid()
        emitAll(
            db.collection("categories")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CategoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayOrder }
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "categories")
                    throw e
                }
        )
    }

    fun observeApprovedShops(): Flow<List<Shop>> = flow {
        requireUid()
        emitAll(
            db.collection("shops")
                .whereEqualTo("status", "approved")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Shop::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.featured }
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "shops")
                    throw e
                }
        )
    }

    fun observeShopkeeperShops(uid: String): Flow<List<Shop>> = flow {
        requireUid()
        emitAll(
            db.collection("shops")
                .whereEqualTo("ownerId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Shop::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "shops")
                    throw e
                }
        )
    }

    fun observeInvitedShops(email: String): Flow<List<Shop>> = flow {
        requireUid()
        if (email.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("shops")
                .whereEqualTo("invitedEmail", email)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Shop::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.ownerId == "unclaimed" }
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "shops")
                    throw e
                }
        )
    }

    fun observeAllShopsAdmin(): Flow<List<Shop>> = flow {
        requireUid()
        emitAll(
            db.collection("shops")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Shop::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.shopName }
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "shops")
                    throw e
                }
        )
    }

    fun observeAvailableProducts(): Flow<List<Product>> = flow {
        requireUid()
        emitAll(
            db.collection("products")
                .whereEqualTo("available", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "products")
                    throw e
                }
        )
    }

    fun observeShopkeeperProducts(uid: String): Flow<List<Product>> = flow {
        requireUid()
        emitAll(
            db.collection("products")
                .whereEqualTo("shopOwnerId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "products")
                    throw e
                }
        )
    }

    fun observeAllProductsAdmin(): Flow<List<Product>> = flow {
        requireUid()
        emitAll(
            db.collection("products")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "products")
                    throw e
                }
        )
    }

    fun observeShopReviews(shopId: String): Flow<List<Review>> = flow {
        requireUid()
        emitAll(
            db.collection("reviews")
                .whereEqualTo("shopId", shopId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Review::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "reviews")
                    throw e
                }
        )
    }

    suspend fun saveCategory(
        categoryId: String? = null,
        name: String,
        iconName: String,
        accentHex: String,
        displayOrder: Long,
        active: Boolean = true
    ): Result<Unit> = try {
        requireUid()
        require(name.isNotBlank()) { "Category name required" }
        val docRef = if (categoryId.isNullOrBlank()) {
            db.collection("categories").document()
        } else {
            db.collection("categories").document(categoryId)
        }
        if (categoryId.isNullOrBlank()) {
            docRef.set(
                mapOf(
                    "name" to name.trim().take(80),
                    "iconName" to iconName.ifBlank { "store" },
                    "accentHex" to accentHex.ifBlank { "#0B5D42" },
                    "displayOrder" to displayOrder,
                    "active" to active,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            docRef.update(
                mapOf(
                    "name" to name.trim().take(80),
                    "iconName" to iconName.ifBlank { "store" },
                    "accentHex" to accentHex.ifBlank { "#0B5D42" },
                    "displayOrder" to displayOrder,
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "categories")
        Result.failure(e)
    }

    suspend fun deleteCategory(categoryId: String): Result<Unit> = try {
        requireUid()
        db.collection("categories").document(categoryId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "categories/$categoryId")
        Result.failure(e)
    }

    suspend fun createOrRegisterShop(
        shop: Shop,
        isAdminCreating: Boolean
    ): Result<String> = try {
        val uid = requireUid()
        if (!isAdminCreating) {
            throw SecurityException("Only the verified Majhuwa Mart Owner can register and authorize new outlets.")
        }
        val slug = BillingCalculator.slugifyShopName(shop.shopName)
        val docRef = db.collection("shops").document()
        val ownerId = if (shop.ownerId.isNotBlank()) shop.ownerId else "unclaimed"
        val status = shop.status.ifBlank { "approved" }
        val personalStatus = when (shop.whatsappPersonalStatus) {
            "connected", "pending_verification", "not_configured" -> shop.whatsappPersonalStatus
            else -> if (shop.whatsappNumber.isNotBlank()) "pending_verification" else "not_configured"
        }
        val groupStatus = when (shop.whatsappGroupStatus) {
            "connected", "pending_verification", "fallback_invite_only", "not_configured" -> shop.whatsappGroupStatus
            else -> when {
                shop.whatsappGroupId.isNotBlank() && shop.whatsappGroupEligible -> "connected"
                shop.whatsappGroupInviteLink.isNotBlank() -> "fallback_invite_only"
                shop.whatsappGroupName.isNotBlank() -> "pending_verification"
                else -> "not_configured"
            }
        }
        val payload = mapOf(
            "ownerId" to ownerId,
            "invitedEmail" to shop.invitedEmail.trim().takeIf { it.isNotBlank() },
            "shopName" to shop.shopName.trim().take(120),
            "slug" to "$slug-${docRef.id.take(4)}",
            "outletUrl" to "majhuwamart.app/shop/$slug-${docRef.id.take(4)}",
            "shopkeeperName" to shop.shopkeeperName.trim().take(120),
            "mobile" to shop.mobile.trim().take(25),
            "whatsappNumber" to shop.whatsappNumber.ifBlank { shop.mobile }.trim().take(25),
            "whatsappCountryCode" to shop.whatsappCountryCode.ifBlank { "+91" }.trim().take(12),
            "whatsappBusinessAccountId" to shop.whatsappBusinessAccountId.trim().takeIf { it.isNotBlank() }?.take(120),
            "whatsappPhoneNumberId" to shop.whatsappPhoneNumberId.trim().takeIf { it.isNotBlank() }?.take(120),
            "whatsappTemplateName" to shop.whatsappTemplateName.ifBlank { "majhuwa_new_order_alert" }.trim().take(120),
            "whatsappPersonalStatus" to personalStatus,
            "whatsappGroupName" to shop.whatsappGroupName.trim().takeIf { it.isNotBlank() }?.take(120),
            "whatsappGroupId" to shop.whatsappGroupId.trim().takeIf { it.isNotBlank() }?.take(160),
            "whatsappGroupInviteLink" to shop.whatsappGroupInviteLink.trim().takeIf { it.isNotBlank() }?.take(300),
            "whatsappGroupEligible" to shop.whatsappGroupEligible,
            "whatsappGroupStatus" to groupStatus,
            "email" to shop.email.trim().takeIf { it.isNotBlank() },
            "address" to shop.address.trim().take(250),
            "locationArea" to shop.locationArea.ifBlank { "Majhuwa Chowk" }.take(100),
            "category" to shop.category.ifBlank { "Grocery" }.take(80),
            "description" to shop.description.trim().takeIf { it.isNotBlank() },
            "logoUrl" to shop.logoUrl.ifBlank { ImageAssetKeys.KIRANA_BANNER }.take(500),
            "bannerUrl" to shop.bannerUrl.ifBlank { ImageAssetKeys.KIRANA_BANNER }.take(500),
            "operatingHours" to shop.operatingHours.ifBlank { "7:00 AM - 10:00 PM" }.take(100),
            "themeColorHex" to shop.themeColorHex.ifBlank { "#0B5D42" }.take(16),
            "layoutStyle" to shop.layoutStyle.ifBlank { "featured_showcase" },
            "status" to status,
            "deliveryAvailable" to shop.deliveryAvailable,
            "deliveryFee" to shop.deliveryFee.coerceAtLeast(0.0),
            "freeDeliveryAbove" to shop.freeDeliveryAbove.coerceAtLeast(0.0),
            "estimatedDeliveryMins" to shop.estimatedDeliveryMins.coerceIn(5L, 1440L),
            "ratingAverage" to shop.ratingAverage.coerceIn(0.0, 5.0),
            "ratingCount" to shop.ratingCount.coerceAtLeast(0L),
            "featured" to shop.featured,
            "outletId" to shop.outletId.ifBlank { docRef.id },
            "shopkeeperId" to shop.shopkeeperId.takeIf { it.isNotBlank() },
            "createdByOwnerId" to shop.createdByOwnerId.ifBlank { uid },
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>

        docRef.set(payload).await()
        Result.success(docRef.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "shops")
        Result.failure(e)
    }

    suspend fun updateShopProfile(shop: Shop): Result<Unit> = try {
        requireUid()
        require(shop.id.isNotBlank()) { "Shop ID required" }
        val resolvedPersonalStatus = when {
            shop.whatsappNumber.isBlank() -> "not_configured"
            shop.whatsappBusinessAccountId.isNotBlank() && shop.whatsappPhoneNumberId.isNotBlank() -> "connected"
            else -> "pending_verification"
        }
        val resolvedGroupStatus = when {
            shop.whatsappGroupId.isNotBlank() && shop.whatsappGroupEligible -> "connected"
            shop.whatsappGroupInviteLink.isNotBlank() -> "fallback_invite_only"
            shop.whatsappGroupName.isNotBlank() -> "pending_verification"
            else -> "not_configured"
        }
        val payload = mapOf(
            "shopName" to shop.shopName.trim().take(120),
            "shopkeeperName" to shop.shopkeeperName.trim().take(120),
            "mobile" to shop.mobile.trim().take(25),
            "whatsappNumber" to shop.whatsappNumber.ifBlank { shop.mobile }.trim().take(25),
            "whatsappCountryCode" to shop.whatsappCountryCode.ifBlank { "+91" }.trim().take(12),
            "whatsappBusinessAccountId" to shop.whatsappBusinessAccountId.trim().take(120),
            "whatsappPhoneNumberId" to shop.whatsappPhoneNumberId.trim().take(120),
            "whatsappTemplateName" to shop.whatsappTemplateName.ifBlank { "majhuwa_new_order_alert" }.trim().take(120),
            "whatsappPersonalStatus" to resolvedPersonalStatus,
            "whatsappGroupName" to shop.whatsappGroupName.trim().take(120),
            "whatsappGroupId" to shop.whatsappGroupId.trim().take(160),
            "whatsappGroupInviteLink" to shop.whatsappGroupInviteLink.trim().take(300),
            "whatsappGroupEligible" to shop.whatsappGroupEligible,
            "whatsappGroupStatus" to resolvedGroupStatus,
            "email" to shop.email.trim().take(200),
            "address" to shop.address.trim().take(250),
            "locationArea" to shop.locationArea.ifBlank { "Majhuwa Chowk" }.take(100),
            "category" to shop.category.ifBlank { "Grocery" }.take(80),
            "description" to shop.description.trim().take(600),
            "logoUrl" to shop.logoUrl.take(500),
            "bannerUrl" to shop.bannerUrl.take(500),
            "operatingHours" to shop.operatingHours.ifBlank { "7:00 AM - 10:00 PM" }.take(100),
            "themeColorHex" to shop.themeColorHex.ifBlank { "#0B5D42" }.take(16),
            "layoutStyle" to shop.layoutStyle,
            "deliveryAvailable" to shop.deliveryAvailable,
            "deliveryFee" to shop.deliveryFee.coerceAtLeast(0.0),
            "freeDeliveryAbove" to shop.freeDeliveryAbove.coerceAtLeast(0.0),
            "estimatedDeliveryMins" to shop.estimatedDeliveryMins.coerceIn(5L, 1440L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("shops").document(shop.id).update(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "shops/${shop.id}")
        Result.failure(e)
    }

    suspend fun updateShopStatusAdmin(shopId: String, status: String, featured: Boolean): Result<Unit> = try {
        requireUid()
        db.collection("shops").document(shopId).update(
            mapOf(
                "status" to status,
                "featured" to featured,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "shops/$shopId")
        Result.failure(e)
    }

    suspend fun claimInvitedShop(shopId: String): Result<Unit> = try {
        val uid = requireUid()
        db.collection("shops").document(shopId).update(
            mapOf(
                "ownerId" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "shops/$shopId")
        Result.failure(e)
    }

    suspend fun saveProduct(product: Product, isNew: Boolean): Result<String> = try {
        val uid = requireUid()
        val docRef = if (isNew || product.id.isBlank()) {
            db.collection("products").document()
        } else {
            db.collection("products").document(product.id)
        }
        val discount = BillingCalculator.computeDiscountPercent(product.originalPrice, product.sellingPrice)
        val images = product.imageUrls.filter { it.isNotBlank() }.take(6).ifEmpty {
            listOf(ImageAssetKeys.KIRANA_BANNER)
        }
        if (isNew || product.id.isBlank()) {
            val payload = mapOf(
                "shopId" to product.shopId,
                "shopOwnerId" to product.shopOwnerId.ifBlank { uid },
                "shopName" to product.shopName.take(120),
                "name" to product.name.trim().take(160),
                "description" to product.description.trim().takeIf { it.isNotBlank() },
                "category" to product.category.ifBlank { "Grocery" }.take(80),
                "brand" to product.brand.trim().takeIf { it.isNotBlank() },
                "imageUrls" to images,
                "sellingPrice" to product.sellingPrice.coerceAtLeast(0.0),
                "originalPrice" to maxOf(product.originalPrice, product.sellingPrice),
                "discountPercent" to discount,
                "unit" to product.unit.ifBlank { "piece" },
                "unitQuantityLabel" to product.unitQuantityLabel.ifBlank { "1 ${product.unit}" }.take(40),
                "stock" to product.stock.coerceAtLeast(0L),
                "available" to product.available,
                "featured" to product.featured,
                "ratingAverage" to product.ratingAverage.coerceIn(0.0, 5.0),
                "ratingCount" to product.ratingCount.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
        } else {
            val payload = mapOf(
                "shopName" to product.shopName.take(120),
                "name" to product.name.trim().take(160),
                "description" to product.description.trim().take(1000),
                "category" to product.category.ifBlank { "Grocery" }.take(80),
                "brand" to product.brand.trim().take(80),
                "imageUrls" to images,
                "sellingPrice" to product.sellingPrice.coerceAtLeast(0.0),
                "originalPrice" to maxOf(product.originalPrice, product.sellingPrice),
                "discountPercent" to discount,
                "unit" to product.unit.ifBlank { "piece" },
                "unitQuantityLabel" to product.unitQuantityLabel.ifBlank { "1 ${product.unit}" }.take(40),
                "stock" to product.stock.coerceAtLeast(0L),
                "available" to product.available,
                "featured" to product.featured,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(payload).await()
        }
        Result.success(docRef.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "products")
        Result.failure(e)
    }

    suspend fun deleteProduct(productId: String): Result<Unit> = try {
        requireUid()
        db.collection("products").document(productId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "products/$productId")
        Result.failure(e)
    }

    suspend fun submitReview(
        shopId: String,
        productId: String,
        customerName: String,
        rating: Long,
        comment: String
    ): Result<Unit> = try {
        val uid = requireUid()
        require(comment.isNotBlank()) { "Review comment cannot be empty" }
        val docRef = db.collection("reviews").document()
        val payload = mapOf(
            "shopId" to shopId,
            "productId" to productId.takeIf { it.isNotBlank() },
            "customerId" to uid,
            "customerName" to customerName.ifBlank { "Majhuwa Shopper" }.take(120),
            "rating" to rating.coerceIn(1L, 5L),
            "comment" to comment.trim().take(600),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
        docRef.set(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "reviews")
        Result.failure(e)
    }

    suspend fun seedMarketplaceCatalog(adminUid: String, adminEmail: String): Result<Unit> = try {
        requireUid()
        val batch = db.batch()
        val now = FieldValue.serverTimestamp()

        val categories = listOf(
            Triple("cat_grocery", "Grocery", "shopping_basket") to "#0B5D42",
            Triple("cat_fruits_veg", "Fruits & Vegetables", "eco") to "#15803D",
            Triple("cat_dairy", "Dairy Products", "local_drink") to "#0284C7",
            Triple("cat_bakery", "Bakery", "bakery_dining") to "#C8920B",
            Triple("cat_personal", "Personal Care", "spa") to "#7C3AED",
            Triple("cat_household", "Household Items", "cleaning_services") to "#0F766E",
            Triple("cat_electronics", "Electronics", "devices") to "#2563EB",
            Triple("cat_clothing", "Clothing", "checkroom") to "#BE185D",
            Triple("cat_stationery", "Stationery", "menu_book") to "#B45309",
            Triple("cat_medical", "Medical Supplies", "medical_services") to "#DC2626"
        )
        categories.forEachIndexed { idx, (triple, hex) ->
            val (id, name, icon) = triple
            batch.set(
                db.collection("categories").document(id),
                mapOf(
                    "name" to name,
                    "iconName" to icon,
                    "accentHex" to hex,
                    "displayOrder" to (idx + 1).toLong(),
                    "active" to true,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
        }

        // 4 iconic local stores from specification
        val shops = listOf(
            mapOf(
                "id" to "shop_aditya_kirana",
                "ownerId" to adminUid,
                "shopName" to "Aditya Kirana Store",
                "slug" to "aditya-kirana-store",
                "outletUrl" to "majhuwamart.app/shop/aditya-kirana-store",
                "shopkeeperName" to "Aditya Tripathi",
                "mobile" to "9876543210",
                "whatsappNumber" to "919876543210",
                "email" to adminEmail,
                "address" to "Main Bazar Chowk, Majhuwa",
                "locationArea" to "Majhuwa Chowk",
                "category" to "Grocery",
                "description" to "Trusted family kirana store offering premium grains, cold-pressed oils, spices, and fast neighborhood delivery.",
                "logoUrl" to ImageAssetKeys.KIRANA_BANNER,
                "bannerUrl" to ImageAssetKeys.KIRANA_BANNER,
                "operatingHours" to "6:30 AM - 10:30 PM",
                "themeColorHex" to "#0B5D42",
                "layoutStyle" to "featured_showcase",
                "status" to "approved",
                "deliveryAvailable" to true,
                "deliveryFee" to 20.0,
                "freeDeliveryAbove" to 299.0,
                "estimatedDeliveryMins" to 25L,
                "ratingAverage" to 4.9,
                "ratingCount" to 128L,
                "featured" to true
            ),
            mapOf(
                "id" to "shop_sharma_general",
                "ownerId" to "vendor_sharma_001",
                "shopName" to "Sharma General Store",
                "slug" to "sharma-general-store",
                "outletUrl" to "majhuwamart.app/shop/sharma-general-store",
                "shopkeeperName" to "Rajesh Sharma",
                "mobile" to "9812345670",
                "whatsappNumber" to "919812345670",
                "email" to "sharma.store@example.com",
                "address" to "Station Road, Near Bus Stand, Majhuwa",
                "locationArea" to "Station Road",
                "category" to "Household Items",
                "description" to "Complete household essentials, personal care, stationery, and everyday family supplies.",
                "logoUrl" to ImageAssetKeys.HERO_MARKETPLACE,
                "bannerUrl" to ImageAssetKeys.HERO_MARKETPLACE,
                "operatingHours" to "7:30 AM - 10:00 PM",
                "themeColorHex" to "#0F766E",
                "layoutStyle" to "classic_grid",
                "status" to "approved",
                "deliveryAvailable" to true,
                "deliveryFee" to 25.0,
                "freeDeliveryAbove" to 399.0,
                "estimatedDeliveryMins" to 35L,
                "ratingAverage" to 4.7,
                "ratingCount" to 84L,
                "featured" to true
            ),
            mapOf(
                "id" to "shop_gupta_fresh",
                "ownerId" to "vendor_gupta_001",
                "shopName" to "Gupta Fresh Mart",
                "slug" to "gupta-fresh-mart",
                "outletUrl" to "majhuwamart.app/shop/gupta-fresh-mart",
                "shopkeeperName" to "Suresh Gupta",
                "mobile" to "9822334455",
                "whatsappNumber" to "919822334455",
                "email" to "gupta.fresh@example.com",
                "address" to "Gandhi Nagar Market, Majhuwa",
                "locationArea" to "Gandhi Nagar",
                "category" to "Fruits & Vegetables",
                "description" to "Farm-fresh seasonal fruits, leafy vegetables, A2 dairy milk, and morning bakery loaves delivered fresh.",
                "logoUrl" to ImageAssetKeys.FRESH_BANNER,
                "bannerUrl" to ImageAssetKeys.FRESH_BANNER,
                "operatingHours" to "6:00 AM - 9:30 PM",
                "themeColorHex" to "#15803D",
                "layoutStyle" to "featured_showcase",
                "status" to "approved",
                "deliveryAvailable" to true,
                "deliveryFee" to 15.0,
                "freeDeliveryAbove" to 249.0,
                "estimatedDeliveryMins" to 20L,
                "ratingAverage" to 4.8,
                "ratingCount" to 96L,
                "featured" to true
            ),
            mapOf(
                "id" to "shop_verma_grocery",
                "ownerId" to "vendor_verma_001",
                "shopName" to "Verma Grocery Store",
                "slug" to "verma-grocery-store",
                "outletUrl" to "majhuwamart.app/shop/verma-grocery-store",
                "shopkeeperName" to "Manoj Verma",
                "mobile" to "9833445566",
                "whatsappNumber" to "919833445566",
                "email" to "verma.grocery@example.com",
                "address" to "Bazar Samiti Gate 2, Majhuwa",
                "locationArea" to "Bazar Samiti",
                "category" to "Grocery",
                "description" to "Wholesale-rate staples, pulses, atta, dairy, and medical essentials at neighborhood prices.",
                "logoUrl" to ImageAssetKeys.WELCOME_MART,
                "bannerUrl" to ImageAssetKeys.KIRANA_BANNER,
                "operatingHours" to "7:00 AM - 9:30 PM",
                "themeColorHex" to "#B45309",
                "layoutStyle" to "compact_express",
                "status" to "approved",
                "deliveryAvailable" to true,
                "deliveryFee" to 20.0,
                "freeDeliveryAbove" to 349.0,
                "estimatedDeliveryMins" to 30L,
                "ratingAverage" to 4.6,
                "ratingCount" to 63L,
                "featured" to false
            )
        )

        shops.forEach { s ->
            val id = s["id"] as String
            val slug = s["slug"] as String
            val shopName = s["shopName"] as String
            val dualDefaults = mapOf(
                "whatsappCountryCode" to "+91",
                "whatsappTemplateName" to "majhuwa_new_order_alert",
                "whatsappPersonalStatus" to "pending_verification",
                "whatsappGroupName" to "$shopName Orders Group",
                "whatsappGroupInviteLink" to "https://chat.whatsapp.com/majhuwa-$slug",
                "whatsappGroupEligible" to false,
                "whatsappGroupStatus" to "fallback_invite_only"
            )
            val data = s.filterKeys { it != "id" } + dualDefaults + mapOf("createdAt" to now, "updatedAt" to now)
            batch.set(db.collection("shops").document(id), data)
        }

        val products = listOf(
            // Aditya Kirana Store
            mapOf(
                "id" to "prod_aditya_rice",
                "shopId" to "shop_aditya_kirana",
                "shopOwnerId" to adminUid,
                "shopName" to "Aditya Kirana Store",
                "name" to "Royal Heritage Basmati Rice",
                "description" to "Extra-long grain aged basmati rice ideal for biryani and daily family meals.",
                "category" to "Grocery",
                "brand" to "Royal",
                "imageUrls" to listOf(ImageAssetKeys.KIRANA_BANNER, ImageAssetKeys.HERO_MARKETPLACE),
                "sellingPrice" to 128.0,
                "originalPrice" to 155.0,
                "discountPercent" to 17L,
                "unit" to "kg",
                "unitQuantityLabel" to "1 kg",
                "stock" to 85L,
                "available" to true,
                "featured" to true,
                "ratingAverage" to 4.9,
                "ratingCount" to 42L
            ),
            mapOf(
                "id" to "prod_aditya_oil",
                "shopId" to "shop_aditya_kirana",
                "shopOwnerId" to adminUid,
                "shopName" to "Aditya Kirana Store",
                "name" to "Kachi Ghani Mustard Oil",
                "description" to "Cold-pressed pure mustard oil with rich traditional aroma.",
                "category" to "Grocery",
                "brand" to "Dhara",
                "imageUrls" to listOf(ImageAssetKeys.KIRANA_BANNER),
                "sellingPrice" to 165.0,
                "originalPrice" to 190.0,
                "discountPercent" to 13L,
                "unit" to "L",
                "unitQuantityLabel" to "1 L",
                "stock" to 50L,
                "available" to true,
                "featured" to true,
                "ratingAverage" to 4.8,
                "ratingCount" to 31L
            ),
            mapOf(
                "id" to "prod_aditya_dal",
                "shopId" to "shop_aditya_kirana",
                "shopOwnerId" to adminUid,
                "shopName" to "Aditya Kirana Store",
                "name" to "Unpolished Toor Dal",
                "description" to "Protein-rich farm-sourced arhar dal, clean and stone-free.",
                "category" to "Grocery",
                "brand" to "Sampann",
                "imageUrls" to listOf(ImageAssetKeys.HERO_MARKETPLACE),
                "sellingPrice" to 148.0,
                "originalPrice" to 175.0,
                "discountPercent" to 15L,
                "unit" to "kg",
                "unitQuantityLabel" to "1 kg",
                "stock" to 64L,
                "available" to true,
                "featured" to false,
                "ratingAverage" to 4.7,
                "ratingCount" to 19L
            ),
            // Gupta Fresh Mart
            mapOf(
                "id" to "prod_gupta_tomato",
                "shopId" to "shop_gupta_fresh",
                "shopOwnerId" to "vendor_gupta_001",
                "shopName" to "Gupta Fresh Mart",
                "name" to "Farm Fresh Vine Tomatoes",
                "description" to "Handpicked juicy red tomatoes harvested this morning.",
                "category" to "Fruits & Vegetables",
                "brand" to "Majhuwa Farms",
                "imageUrls" to listOf(ImageAssetKeys.FRESH_BANNER),
                "sellingPrice" to 38.0,
                "originalPrice" to 50.0,
                "discountPercent" to 24L,
                "unit" to "kg",
                "unitQuantityLabel" to "1 kg",
                "stock" to 120L,
                "available" to true,
                "featured" to true,
                "ratingAverage" to 4.8,
                "ratingCount" to 28L
            ),
            mapOf(
                "id" to "prod_gupta_milk",
                "shopId" to "shop_gupta_fresh",
                "shopOwnerId" to "vendor_gupta_001",
                "shopName" to "Gupta Fresh Mart",
                "name" to "Pure Farm Full Cream Milk",
                "description" to "Fresh chilled pasteurized milk delivered in glass-safe bottle.",
                "category" to "Dairy Products",
                "brand" to "Sudha Fresh",
                "imageUrls" to listOf(ImageAssetKeys.FRESH_BANNER),
                "sellingPrice" to 64.0,
                "originalPrice" to 68.0,
                "discountPercent" to 6L,
                "unit" to "L",
                "unitQuantityLabel" to "1 L",
                "stock" to 45L,
                "available" to true,
                "featured" to true,
                "ratingAverage" to 4.9,
                "ratingCount" to 54L
            ),
            mapOf(
                "id" to "prod_gupta_bread",
                "shopId" to "shop_gupta_fresh",
                "shopOwnerId" to "vendor_gupta_001",
                "shopName" to "Gupta Fresh Mart",
                "name" to "Artisan Whole Wheat Bread",
                "description" to "Soft oven-fresh multigrain loaf baked daily.",
                "category" to "Bakery",
                "brand" to "Majhuwa Bakes",
                "imageUrls" to listOf(ImageAssetKeys.WELCOME_MART),
                "sellingPrice" to 45.0,
                "originalPrice" to 55.0,
                "discountPercent" to 18L,
                "unit" to "packet",
                "unitQuantityLabel" to "400 g packet",
                "stock" to 30L,
                "available" to true,
                "featured" to false,
                "ratingAverage" to 4.6,
                "ratingCount" to 16L
            ),
            // Sharma General Store
            mapOf(
                "id" to "prod_sharma_detergent",
                "shopId" to "shop_sharma_general",
                "shopOwnerId" to "vendor_sharma_001",
                "shopName" to "Sharma General Store",
                "name" to "Sparkle Fresh Laundry Liquid",
                "description" to "Concentrated gentle fabric wash for bright and fresh clothes.",
                "category" to "Household Items",
                "brand" to "Sparkle",
                "imageUrls" to listOf(ImageAssetKeys.HERO_MARKETPLACE),
                "sellingPrice" to 195.0,
                "originalPrice" to 240.0,
                "discountPercent" to 19L,
                "unit" to "L",
                "unitQuantityLabel" to "1 L",
                "stock" to 35L,
                "available" to true,
                "featured" to true,
                "ratingAverage" to 4.7,
                "ratingCount" to 21L
            ),
            mapOf(
                "id" to "prod_sharma_soap",
                "shopId" to "shop_sharma_general",
                "shopOwnerId" to "vendor_sharma_001",
                "shopName" to "Sharma General Store",
                "name" to "Herbal Neem & Aloe Bath Pack",
                "description" to "Pack of 4 gentle moisturizing herbal bath bars.",
                "category" to "Personal Care",
                "brand" to "AyurCare",
                "imageUrls" to listOf(ImageAssetKeys.WELCOME_MART),
                "sellingPrice" to 132.0,
                "originalPrice" to 160.0,
                "discountPercent" to 18L,
                "unit" to "packet",
                "unitQuantityLabel" to "4 pcs packet",
                "stock" to 48L,
                "available" to true,
                "featured" to false,
                "ratingAverage" to 4.6,
                "ratingCount" to 14L
            ),
            // Verma Grocery Store
            mapOf(
                "id" to "prod_verma_atta",
                "shopId" to "shop_verma_grocery",
                "shopOwnerId" to "vendor_verma_001",
                "shopName" to "Verma Grocery Store",
                "name" to "Chakki Fresh Whole Wheat Atta",
                "description" to "Stone-ground 100% MP Sharbati wheat flour for soft rotis.",
                "category" to "Grocery",
                "brand" to "Aashirvaad",
                "imageUrls" to listOf(ImageAssetKeys.KIRANA_BANNER),
                "sellingPrice" to 235.0,
                "originalPrice" to 270.0,
                "discountPercent" to 13L,
                "unit" to "kg",
                "unitQuantityLabel" to "5 kg",
                "stock" to 40L,
                "available" to true,
                "featured" to true,
                "ratingAverage" to 4.8,
                "ratingCount" to 37L
            ),
            mapOf(
                "id" to "prod_verma_bananas",
                "shopId" to "shop_verma_grocery",
                "shopOwnerId" to "vendor_verma_001",
                "shopName" to "Verma Grocery Store",
                "name" to "Sweet Robusta Bananas",
                "description" to "Naturally ripened potassium-rich fresh bananas.",
                "category" to "Fruits & Vegetables",
                "brand" to "Local Harvest",
                "imageUrls" to listOf(ImageAssetKeys.FRESH_BANNER),
                "sellingPrice" to 52.0,
                "originalPrice" to 65.0,
                "discountPercent" to 20L,
                "unit" to "dozen",
                "unitQuantityLabel" to "1 dozen",
                "stock" to 55L,
                "available" to true,
                "featured" to false,
                "ratingAverage" to 4.5,
                "ratingCount" to 18L
            )
        )

        products.forEach { p ->
            val id = p["id"] as String
            val data = p.filterKeys { it != "id" } + mapOf("createdAt" to now, "updatedAt" to now)
            batch.set(db.collection("products").document(id), data)
        }

        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "catalog_seed")
        Result.failure(e)
    }
}
