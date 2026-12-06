package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.unwrapFirestoreStreamError
import com.example.data.model.AppRole
import com.example.data.model.BillingCalculator
import com.example.data.model.CartItem
import com.example.data.model.CategoryItem
import com.example.data.model.DeliveryAddress
import com.example.data.model.MarketplaceConstants
import com.example.data.model.MultiShopBillingSummary
import com.example.data.model.NotificationRecord
import com.example.data.model.Order
import com.example.data.model.OrderItem
import com.example.data.model.PaymentRecord
import com.example.data.model.Product
import com.example.data.model.Review
import com.example.data.model.Shop
import com.example.data.model.UserProfile
import com.example.data.repository.MarketplaceCatalogRepository
import com.example.data.repository.MarketplaceOrderRepository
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

    fun emitMessage(msg: String) {
        _toastMessages.tryEmit(msg)
    }

    fun addToCart(product: Product, qty: Long = 1L) {
        viewModelScope.launch {
            orderRepo.addOrIncrementCartItem(currentUserId, product, qty)
                .onSuccess { emitMessage("Added ${product.name} to cart") }
                .onFailure { emitMessage(it.localizedMessage ?: "Could not add to cart") }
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
        paymentMethod: String,
        transactionRef: String,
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
                paymentMethod = paymentMethod,
                transactionRef = transactionRef,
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

    fun seedSampleMarketplace() {
        viewModelScope.launch {
            _isBusy.value = true
            catalogRepo.seedMarketplaceCatalog(
                adminUid = currentUserId,
                adminEmail = currentUserEmail.ifBlank { MarketplaceConstants.BOOTSTRAP_ADMIN_EMAIL }
            ).onSuccess {
                emitMessage("Majhuwa Mart catalog initialized with 4 local outlets & 10 categories!")
            }.onFailure {
                emitMessage(it.localizedMessage ?: "Catalog initialization failed")
            }
            _isBusy.value = false
        }
    }

    private companion object {
        const val TAG = "MarketplaceVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
