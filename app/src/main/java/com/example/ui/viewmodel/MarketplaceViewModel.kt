package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.unwrapFirestoreStreamError
import com.example.data.model.AppRole
import com.example.data.model.AuditLogEntry
import com.example.data.model.BillingCalculator
import com.example.data.model.CartItem
import com.example.data.model.CategoryItem
import com.example.data.model.DeliveryAddress
import com.example.data.model.FavoriteProduct
import com.example.data.model.MarketplaceConstants
import com.example.data.model.MultiShopBillingSummary
import com.example.data.model.NotificationRecord
import com.example.data.model.Order
import com.example.data.model.OrderItem
import com.example.data.model.OtpDispatchResult
import com.example.data.model.OwnerAccount
import com.example.data.model.PaymentRecord
import com.example.data.model.Product
import com.example.data.model.Review
import com.example.data.model.Shop
import com.example.data.model.ShopkeeperAccount
import com.example.data.model.ShopkeeperCreationResult
import com.example.data.model.UserProfile
import com.example.data.model.WhatsAppLog
import com.example.data.repository.MarketplaceCatalogRepository
import com.example.data.repository.MarketplaceOrderRepository
import com.example.data.repository.OwnerSecurityRepository
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@OptIn(ExperimentalCoroutinesApi::class)
class MarketplaceViewModel(
    private val catalogRepo: MarketplaceCatalogRepository,
    private val orderRepo: MarketplaceOrderRepository,
    private val ownerRepo: OwnerSecurityRepository,
    val currentUserId: String,
    private val currentUserEmail: String
) : ViewModel() {

    private val _activePanel = MutableStateFlow(AppRole.CUSTOMER)
    val activePanel: StateFlow<AppRole> = _activePanel.asStateFlow()

    private val _darkThemeOverride = MutableStateFlow<Boolean?>(null)
    val darkThemeOverride: StateFlow<Boolean?> = _darkThemeOverride.asStateFlow()

    private val _selectedLocation = MutableStateFlow("Majhuwa Chowk")
    val selectedLocation: StateFlow<String> = _selectedLocation.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = _selectedCategory.asStateFlow()

    private val _favoritesOnly = MutableStateFlow(false)
    val favoritesOnly: StateFlow<Boolean> = _favoritesOnly.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessages = _toastMessages.asSharedFlow()

    val isAdmin: StateFlow<Boolean> = orderRepo.observeIsAdmin(currentUserId)
        .catch { e ->
            val root = unwrapFirestoreStreamError(e)
            Log.w(TAG, "Admin check failed", root)
            emit(false)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    val userProfile: StateFlow<UserProfile?> = orderRepo.observeUserProfile(currentUserId)
        .catch { e ->
            val root = unwrapFirestoreStreamError(e)
            Log.w(TAG, "Profile observe failed", root)
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val categoriesState: StateFlow<UiState<List<CategoryItem>>> = catalogRepo.observeCategories()
        .map<List<CategoryItem>, UiState<List<CategoryItem>>> { UiState.Success(it) }
        .catch { e ->
            val root = unwrapFirestoreStreamError(e)
            emit(UiState.Error(root.message ?: "Failed to load categories"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val approvedShopsState: StateFlow<UiState<List<Shop>>> = catalogRepo.observeApprovedShops()
        .map<List<Shop>, UiState<List<Shop>>> { UiState.Success(it) }
        .catch { e ->
            val root = unwrapFirestoreStreamError(e)
            emit(UiState.Error(root.message ?: "Failed to load shops"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val availableProductsState: StateFlow<UiState<List<Product>>> = catalogRepo.observeAvailableProducts()
        .map<List<Product>, UiState<List<Product>>> { UiState.Success(it) }
        .catch { e ->
            val root = unwrapFirestoreStreamError(e)
            emit(UiState.Error(root.message ?: "Failed to load products"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val cartItems: StateFlow<List<CartItem>> = orderRepo.observeCartItems(currentUserId)
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val billingSummary: StateFlow<MultiShopBillingSummary> = combine(
        cartItems,
        approvedShopsState
    ) { items, shopsState ->
        val shops = (shopsState as? UiState.Success)?.data.orEmpty()
        BillingCalculator.calculateMultiShopBill(items, shops.associateBy { it.id })
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        BillingCalculator.calculateMultiShopBill(emptyList(), emptyMap())
    )

    val addresses: StateFlow<List<DeliveryAddress>> = orderRepo.observeAddresses(currentUserId)
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val customerOrders: StateFlow<List<Order>> = orderRepo.observeCustomerOrders(currentUserId)
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val customerPayments: StateFlow<List<PaymentRecord>> = orderRepo.observeCustomerPayments(currentUserId)
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val favorites: StateFlow<List<FavoriteProduct>> = orderRepo.observeFavorites(currentUserId)
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val favoriteProductIds: StateFlow<Set<String>> = favorites
        .map { list -> list.map { it.productId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptySet())

    val customerWhatsAppLogs: StateFlow<List<WhatsAppLog>> = orderRepo.observeCustomerWhatsAppLogs(currentUserId)
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    // Shopkeeper scoped streams
    val myShops: StateFlow<List<Shop>> = catalogRepo.observeShopkeeperShops(currentUserId)
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val invitedShops: StateFlow<List<Shop>> = catalogRepo.observeInvitedShops(currentUserEmail)
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val myShopProducts: StateFlow<List<Product>> = catalogRepo.observeShopkeeperProducts(currentUserId)
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val myShopOrders: StateFlow<List<Order>> = orderRepo.observeShopOrders(currentUserId)
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val myShopWhatsAppLogs: StateFlow<List<WhatsAppLog>> = orderRepo.observeShopWhatsAppLogs(currentUserId)
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    // Notifications (personal + promo + admin if admin)
    val notifications: StateFlow<List<NotificationRecord>> = isAdmin
        .flatMapLatest { admin -> orderRepo.observeNotifications(currentUserId, admin) }
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    // Admin-only streams (strictly gated behind isAdmin == true!)
    val allShopsAdmin: StateFlow<List<Shop>> = isAdmin
        .flatMapLatest { admin -> if (admin) catalogRepo.observeAllShopsAdmin() else flowOf(emptyList()) }
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val allProductsAdmin: StateFlow<List<Product>> = isAdmin
        .flatMapLatest { admin -> if (admin) catalogRepo.observeAllProductsAdmin() else flowOf(emptyList()) }
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val allOrdersAdmin: StateFlow<List<Order>> = isAdmin
        .flatMapLatest { admin -> if (admin) orderRepo.observeAllOrdersAdmin() else flowOf(emptyList()) }
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val allUsersAdmin: StateFlow<List<UserProfile>> = isAdmin
        .flatMapLatest { admin -> if (admin) orderRepo.observeAllUsersAdmin() else flowOf(emptyList()) }
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val allPaymentsAdmin: StateFlow<List<PaymentRecord>> = isAdmin
        .flatMapLatest { admin -> if (admin) orderRepo.observeAllPaymentsAdmin() else flowOf(emptyList()) }
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val allWhatsAppLogsAdmin: StateFlow<List<WhatsAppLog>> = isAdmin
        .flatMapLatest { admin -> if (admin) orderRepo.observeAllWhatsAppLogsAdmin() else flowOf(emptyList()) }
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    // Single-Owner Security, Shopkeeper Accounts, OTP & Audit Streams
    val primaryOwnerAccount: StateFlow<OwnerAccount?> = isAdmin
        .flatMapLatest { admin -> ownerRepo.observePrimaryOwnerAccount(admin) }
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private val _ownerStepUpUnlocked = MutableStateFlow(false)
    val ownerStepUpUnlocked: StateFlow<Boolean> = _ownerStepUpUnlocked.asStateFlow()

    val allShopkeepersOwner: StateFlow<List<ShopkeeperAccount>> = isAdmin
        .flatMapLatest { admin -> ownerRepo.observeAllShopkeepersOwner(admin) }
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val myClaimedShopkeepers: StateFlow<List<ShopkeeperAccount>> =
        ownerRepo.observeMyInvitedOrClaimedShopkeepers(currentUserId, currentUserEmail)
            .catch { e ->
                unwrapFirestoreStreamError(e)
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val invitedShopkeepers: StateFlow<List<ShopkeeperAccount>> =
        ownerRepo.observeInvitedShopkeepersByEmail(currentUserEmail)
            .catch { e ->
                unwrapFirestoreStreamError(e)
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val auditLogs: StateFlow<List<AuditLogEntry>> = isAdmin
        .flatMapLatest { admin -> ownerRepo.observeAuditLogs(admin, currentUserId) }
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _otpDispatchResult = MutableStateFlow<OtpDispatchResult?>(null)
    val otpDispatchResult: StateFlow<OtpDispatchResult?> = _otpDispatchResult.asStateFlow()

    private val _otpVerifiedChallengeId = MutableStateFlow<String?>(null)
    val otpVerifiedChallengeId: StateFlow<String?> = _otpVerifiedChallengeId.asStateFlow()

    private val _lastCreatedShopkeeper = MutableStateFlow<ShopkeeperCreationResult?>(null)
    val lastCreatedShopkeeper: StateFlow<ShopkeeperCreationResult?> = _lastCreatedShopkeeper.asStateFlow()

    fun syncSignedInUser(user: FirebaseUser) {
        viewModelScope.launch {
            orderRepo.ensureUserProfile(user)
        }
    }

    fun switchPanel(role: AppRole) {
        _activePanel.value = role
    }

    fun toggleThemeMode(systemDark: Boolean) {
        val current = _darkThemeOverride.value ?: systemDark
        _darkThemeOverride.value = !current
    }

    fun setLocation(area: String) {
        _selectedLocation.value = area
        viewModelScope.launch {
            val profile = userProfile.value ?: return@launch
            orderRepo.updateUserProfile(
                uid = currentUserId,
                fullName = profile.fullName,
                phone = profile.phone,
                locationCity = area
            )
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedCategory(category: String?) {
        _selectedCategory.value = category
    }

    fun toggleFavoritesFilter() {
        _favoritesOnly.value = !_favoritesOnly.value
    }

    fun emitMessage(msg: String) {
        _toastMessages.tryEmit(msg)
    }

    fun toggleFavorite(product: Product) {
        val currentlyFav = favoriteProductIds.value.contains(product.id)
        viewModelScope.launch {
            orderRepo.toggleFavorite(currentUserId, product, currentlyFav)
                .onSuccess { added ->
                    emitMessage(if (added) "Saved ${product.name} to favorites" else "Removed from favorites")
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to update favorites") }
        }
    }

    fun addToCart(product: Product, qty: Long = 1L) {
        viewModelScope.launch {
            orderRepo.addOrIncrementCartItem(currentUserId, product, qty)
                .onSuccess { emitMessage("Added ${product.name} to cart") }
                .onFailure { emitMessage(it.localizedMessage ?: "Could not add to cart") }
        }
    }

    fun replaceCartWithProduct(product: Product, qty: Long = 1L) {
        viewModelScope.launch {
            orderRepo.replaceCartWithProduct(currentUserId, cartItems.value, product, qty)
                .onSuccess { emitMessage("Started fresh cart for ${product.shopName}") }
                .onFailure { emitMessage(it.localizedMessage ?: "Could not update cart") }
        }
    }

    fun updateCartQuantity(cartItemId: String, qty: Long) {
        viewModelScope.launch {
            orderRepo.updateCartItemQuantity(currentUserId, cartItemId, qty)
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to update cart") }
        }
    }

    fun placeOrder(
        customerName: String,
        customerPhone: String,
        deliveryAddressText: String,
        deliveryCity: String,
        deliveryInstructions: String,
        paymentMethod: String,
        transactionRef: String,
        checkoutIdempotencyKey: String,
        onSuccess: (List<Order>) -> Unit
    ) {
        val summary = billingSummary.value
        if (summary.shopBills.isEmpty()) {
            emitMessage("Your cart is empty")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            orderRepo.placeMultiShopOrders(
                uid = currentUserId,
                customerName = customerName,
                customerPhone = customerPhone,
                deliveryAddressText = deliveryAddressText,
                deliveryCity = deliveryCity,
                deliveryInstructions = deliveryInstructions,
                paymentMethod = paymentMethod,
                transactionRef = transactionRef,
                checkoutIdempotencyKey = checkoutIdempotencyKey,
                shopBills = summary.shopBills
            ).onSuccess { createdOrders ->
                emitMessage("Placed ${createdOrders.size} shop order(s)!")
                onSuccess(createdOrders)
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Order placement failed")
            }
            _isBusy.value = false
        }
    }

    fun saveAddress(address: DeliveryAddress, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            orderRepo.saveAddress(currentUserId, address)
                .onSuccess {
                    emitMessage("Delivery address saved")
                    onDone()
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to save address") }
            _isBusy.value = false
        }
    }

    fun deleteAddress(addressId: String) {
        viewModelScope.launch {
            orderRepo.deleteAddress(currentUserId, addressId)
                .onSuccess { emitMessage("Address removed") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to remove address") }
        }
    }

    fun updateProfile(fullName: String, phone: String, city: String, photoUrl: String? = null) {
        viewModelScope.launch {
            _isBusy.value = true
            orderRepo.updateUserProfile(currentUserId, fullName, phone, city, photoUrl)
                .onSuccess { emitMessage("Profile updated") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to update profile") }
            _isBusy.value = false
        }
    }

    fun observeShopReviews(shopId: String) = catalogRepo.observeShopReviews(shopId)
        .catch { e ->
            unwrapFirestoreStreamError(e)
            emit(emptyList())
        }

    fun submitReview(shopId: String, productId: String, rating: Long, comment: String, onDone: () -> Unit = {}) {
        val name = userProfile.value?.fullName ?: "Majhuwa Customer"
        viewModelScope.launch {
            catalogRepo.submitReview(shopId, productId, name, rating, comment)
                .onSuccess {
                    emitMessage("Thank you for your review!")
                    onDone()
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to post review") }
        }
    }

    suspend fun loadOrderItems(orderId: String, asShopkeeper: Boolean, asAdmin: Boolean): List<OrderItem> =
        orderRepo.getOrderItems(orderId, currentUserId, asShopkeeper, asAdmin)
            .getOrDefault(emptyList())

    fun updateOrderStatus(
        order: Order,
        newStatus: String,
        newPaymentStatus: String? = null,
        deliveryPartnerName: String? = null,
        deliveryPartnerPhone: String? = null,
        notifyShopkeeper: Boolean = false
    ) {
        viewModelScope.launch {
            orderRepo.updateOrderStatus(
                order = order,
                newStatus = newStatus,
                newPaymentStatus = newPaymentStatus,
                deliveryPartnerName = deliveryPartnerName,
                deliveryPartnerPhone = deliveryPartnerPhone,
                notifyShopkeeper = notifyShopkeeper
            ).onSuccess {
                emitMessage("Order ${order.orderNumber} updated to $newStatus")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Order update failed")
            }
        }
    }

    fun registerOrCreateShop(shop: Shop, isAdminCreating: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            catalogRepo.createOrRegisterShop(shop, isAdminCreating)
                .onSuccess { shopId ->
                    val msg = if (isAdminCreating) {
                        "Outlet '${shop.shopName}' created & ready"
                    } else {
                        "Shop application submitted for admin approval"
                    }
                    emitMessage(msg)
                    if (!isAdminCreating) {
                        orderRepo.sendNotification(
                            recipientId = "admin",
                            type = "SHOP_REGISTRATION",
                            title = "New Shop Registration",
                            message = "${shop.shopName} (${shop.shopkeeperName}) requested marketplace approval.",
                            relatedId = shopId
                        )
                    }
                    onDone()
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Shop creation failed") }
            _isBusy.value = false
        }
    }

    fun updateShopProfile(shop: Shop, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            catalogRepo.updateShopProfile(shop)
                .onSuccess {
                    emitMessage("Shop storefront updated")
                    onDone()
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Shop update failed") }
            _isBusy.value = false
        }
    }

    fun claimInvitedShop(shop: Shop) {
        viewModelScope.launch {
            _isBusy.value = true
            catalogRepo.claimInvitedShop(shop.id)
                .onSuccess {
                    emitMessage("Welcome! You now manage ${shop.shopName}")
                    _activePanel.value = AppRole.SHOPKEEPER
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Could not claim shop") }
            _isBusy.value = false
        }
    }

    fun saveProduct(product: Product, isNew: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            catalogRepo.saveProduct(product, isNew)
                .onSuccess {
                    emitMessage(if (isNew) "Product published" else "Product updated")
                    onDone()
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to save product") }
            _isBusy.value = false
        }
    }

    fun deleteProduct(productId: String) {
        viewModelScope.launch {
            catalogRepo.deleteProduct(productId)
                .onSuccess { emitMessage("Product removed") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to delete product") }
        }
    }

    // Admin actions
    fun updateShopStatusAdmin(shop: Shop, status: String, featured: Boolean) {
        viewModelScope.launch {
            catalogRepo.updateShopStatusAdmin(shop.id, status, featured)
                .onSuccess {
                    emitMessage("${shop.shopName} marked as $status")
                    if (shop.ownerId.isNotBlank() && shop.ownerId != "unclaimed") {
                        orderRepo.sendNotification(
                            recipientId = shop.ownerId,
                            type = "SHOP_APPROVAL",
                            title = "Shop Status: ${status.uppercase()}",
                            message = "Your outlet ${shop.shopName} status is now $status.",
                            relatedId = shop.id
                        )
                    }
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to update shop status") }
        }
    }

    fun saveCategoryAdmin(
        categoryId: String? = null,
        name: String,
        iconName: String,
        accentHex: String,
        displayOrder: Long,
        active: Boolean = true,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            catalogRepo.saveCategory(categoryId, name, iconName, accentHex, displayOrder, active)
                .onSuccess {
                    emitMessage("Category '$name' saved")
                    onDone()
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to save category") }
        }
    }

    fun deleteCategoryAdmin(categoryId: String) {
        viewModelScope.launch {
            catalogRepo.deleteCategory(categoryId)
                .onSuccess { emitMessage("Category deleted") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to delete category") }
        }
    }

    fun updateUserRoleAdmin(uid: String, role: String, active: Boolean) {
        viewModelScope.launch {
            orderRepo.updateUserRoleAndActiveAdmin(uid, role, active)
                .onSuccess { emitMessage("User permissions updated") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to update user") }
        }
    }

    fun updatePaymentStatusAdmin(paymentId: String, status: String) {
        viewModelScope.launch {
            orderRepo.updatePaymentStatusAdmin(paymentId, status)
                .onSuccess { emitMessage("Payment status updated to $status") }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to update payment") }
        }
    }

    fun broadcastPromoAdmin(title: String, message: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            orderRepo.sendNotification(
                recipientId = "all",
                type = "PROMO",
                title = title,
                message = message
            ).onSuccess {
                emitMessage("Promotional notification broadcast sent")
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Broadcast failed")
            }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            orderRepo.markNotificationRead(id)
        }
    }

    fun retryWhatsAppLog(log: WhatsAppLog) {
        viewModelScope.launch {
            orderRepo.retryWhatsAppLog(log)
                .onSuccess { emitMessage("Re-queued ${log.destinationType} WhatsApp alert for ${log.orderNumber}") }
                .onFailure { emitMessage(it.localizedMessage ?: "Retry failed") }
        }
    }

    fun seedSampleMarketplace() {
        viewModelScope.launch {
            _isBusy.value = true
            catalogRepo.seedMarketplaceCatalog(
                adminUid = currentUserId,
                adminEmail = currentUserEmail.ifBlank { MarketplaceConstants.BOOTSTRAP_ADMIN_EMAIL }
            ).onSuccess {
                ownerRepo.logOwnerAction(
                    action = "MARKETPLACE_SEEDED",
                    targetAccountId = "catalog",
                    details = "Owner initialized sample stores & categories."
                )
                emitMessage("Majhuwa Mart catalog initialized with 4 local outlets & 10 categories!")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Catalog initialization failed")
            }
            _isBusy.value = false
        }
    }

    // --- Single-Owner Security & Shopkeeper Provisioning ---

    fun sendOtpChallenge(mobileNumber: String, purpose: String) {
        viewModelScope.launch {
            _isBusy.value = true
            ownerRepo.sendMobileOtpChallenge(mobileNumber, purpose)
                .onSuccess { res ->
                    _otpDispatchResult.value = res
                    _otpVerifiedChallengeId.value = null
                    emitMessage("6-digit verification OTP generated for ${res.targetMobile}")
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to send OTP") }
            _isBusy.value = false
        }
    }

    fun verifyOtpChallenge(challengeId: String, inputOtp: String, onVerified: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            ownerRepo.verifyMobileOtpChallenge(challengeId, inputOtp)
                .onSuccess { mobile ->
                    _otpVerifiedChallengeId.value = challengeId
                    emitMessage("Mobile number $mobile verified via OTP!")
                    onVerified(challengeId)
                }
                .onFailure { emitMessage(it.localizedMessage ?: "OTP verification failed") }
            _isBusy.value = false
        }
    }

    fun clearOtpSession() {
        _otpDispatchResult.value = null
        _otpVerifiedChallengeId.value = null
    }

    fun activatePrimaryOwnerAccount(
        fullName: String,
        mobileNumber: String,
        emailInput: String,
        password: String,
        confirmPassword: String,
        termsAccepted: Boolean,
        verifiedChallengeId: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            ownerRepo.activatePrimaryOwnerAccount(
                fullName = fullName,
                mobileNumber = mobileNumber,
                emailInput = emailInput,
                password = password,
                confirmPassword = confirmPassword,
                termsAccepted = termsAccepted,
                verifiedChallengeId = verifiedChallengeId
            ).onSuccess {
                _ownerStepUpUnlocked.value = true
                clearOtpSession()
                emitMessage("Owner Super Admin account activated successfully!")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Owner activation failed")
            }
            _isBusy.value = false
        }
    }

    fun verifyOwnerStepUpPassword(password: String) {
        viewModelScope.launch {
            _isBusy.value = true
            ownerRepo.verifyOwnerStepUpPassword(password)
                .onSuccess {
                    _ownerStepUpUnlocked.value = true
                    emitMessage("Owner Super Admin Panel unlocked")
                }
                .onFailure {
                    emitMessage(it.localizedMessage ?: "Owner verification failed")
                }
            _isBusy.value = false
        }
    }

    fun lockOwnerPanel() {
        _ownerStepUpUnlocked.value = false
        emitMessage("Owner Super Admin session locked")
    }

    fun updateOwnerPassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            ownerRepo.updateOwnerPassword(currentPassword, newPassword, confirmPassword)
                .onSuccess {
                    emitMessage("Owner password updated securely")
                    onDone()
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to update password") }
            _isBusy.value = false
        }
    }

    fun recoverOwnerAccount(
        registeredMobile: String,
        verifiedEmailInput: String,
        verifiedChallengeId: String,
        newPassword: String,
        confirmPassword: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            ownerRepo.recoverOwnerAccount(
                registeredMobile = registeredMobile,
                verifiedEmailInput = verifiedEmailInput,
                verifiedChallengeId = verifiedChallengeId,
                newPassword = newPassword,
                confirmPassword = confirmPassword
            ).onSuccess {
                _ownerStepUpUnlocked.value = true
                clearOtpSession()
                emitMessage("Owner account recovered and password reset!")
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Owner account recovery failed")
            }
            _isBusy.value = false
        }
    }

    fun createShopkeeperWithOutlet(
        fullName: String,
        shopName: String,
        mobileNumber: String,
        verifiedChallengeId: String,
        email: String,
        shopAddress: String,
        shopCategory: String,
        profilePhotoUrl: String,
        coverPhotoUrl: String,
        loginId: String,
        temporaryPassword: String,
        accountStatus: String
    ) {
        if (!isAdmin.value || !_ownerStepUpUnlocked.value) {
            emitMessage("Only the unlocked verified Owner can create shopkeeper accounts.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            ownerRepo.createShopkeeperWithOutlet(
                fullName = fullName,
                shopName = shopName,
                mobileNumber = mobileNumber,
                verifiedChallengeId = verifiedChallengeId,
                email = email,
                shopAddress = shopAddress,
                shopCategory = shopCategory,
                profilePhotoUrl = profilePhotoUrl,
                coverPhotoUrl = coverPhotoUrl,
                loginId = loginId,
                temporaryPassword = temporaryPassword,
                accountStatus = accountStatus
            ).onSuccess { res ->
                _lastCreatedShopkeeper.value = res
                clearOtpSession()
                emitMessage("Shopkeeper ${res.loginId} and Outlet ${res.outletId} activated!")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Shopkeeper creation failed")
            }
            _isBusy.value = false
        }
    }

    fun clearLastCreatedShopkeeper() {
        _lastCreatedShopkeeper.value = null
    }

    fun updateShopkeeperStatusOwner(
        shopkeeper: ShopkeeperAccount,
        newAccountStatus: String,
        newVerificationStatus: String
    ) {
        viewModelScope.launch {
            ownerRepo.updateShopkeeperAccountStatusOwner(shopkeeper, newAccountStatus, newVerificationStatus)
                .onSuccess {
                    emitMessage("${shopkeeper.shopName} status set to $newAccountStatus")
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to update shopkeeper") }
        }
    }

    fun resetShopkeeperTempPasswordOwner(
        shopkeeper: ShopkeeperAccount,
        onIssued: (String) -> Unit
    ) {
        viewModelScope.launch {
            ownerRepo.resetShopkeeperTempPasswordOwner(shopkeeper)
                .onSuccess { tempPw ->
                    emitMessage("Temporary password rotated for ${shopkeeper.loginId}")
                    onIssued(tempPw)
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Failed to rotate temporary password") }
        }
    }

    fun claimShopkeeperWithCredentials(
        shopkeeper: ShopkeeperAccount,
        loginIdInput: String,
        temporaryPasswordInput: String,
        newPasswordInput: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            ownerRepo.claimShopkeeperWithCredentials(
                shopkeeper = shopkeeper,
                loginIdInput = loginIdInput,
                temporaryPasswordInput = temporaryPasswordInput,
                newPasswordInput = newPasswordInput
            ).onSuccess {
                emitMessage("Welcome! Your Shopkeeper account & outlet are now active.")
                _activePanel.value = AppRole.SHOPKEEPER
                onDone()
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Account verification failed")
            }
            _isBusy.value = false
        }
    }

    fun changeShopkeeperPassword(
        shopkeeper: ShopkeeperAccount,
        currentPassword: String,
        newPassword: String,
        confirmPassword: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            ownerRepo.changeShopkeeperPassword(shopkeeper, currentPassword, newPassword, confirmPassword)
                .onSuccess {
                    emitMessage("Shopkeeper password updated")
                    onDone()
                }
                .onFailure { emitMessage(it.localizedMessage ?: "Password update failed") }
            _isBusy.value = false
        }
    }

    private companion object {
        const val TAG = "MarketplaceVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
