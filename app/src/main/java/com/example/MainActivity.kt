package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.signOutFromApp
import com.example.data.model.AppRole
import com.example.data.model.NotificationRecord
import com.example.data.model.Product
import com.example.data.model.Shop
import com.example.data.repository.MarketplaceCatalogRepository
import com.example.data.repository.MarketplaceOrderRepository
import com.example.data.repository.OwnerSecurityRepository
import com.example.ui.components.MajhuwaTopBar
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CartAndCheckoutScreen
import com.example.ui.screens.CustomerHomeScreen
import com.example.ui.screens.CustomerOrdersScreen
import com.example.ui.screens.CustomerProfileScreen
import com.example.ui.screens.ShopkeeperPanelScreen
import com.example.ui.screens.StorefrontScreen
import com.example.ui.screens.SuperAdminPanelScreen
import com.example.ui.screens.WebsitePortalScreen
import com.example.ui.theme.MajhuwaMartTheme
import com.example.ui.viewmodel.MarketplaceViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class CustomerTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    CART("Cart", Icons.Filled.ShoppingCart, Icons.Outlined.ShoppingCart, "nav_cart"),
    ORDERS("Orders", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_orders"),
    PROFILE("Profile", Icons.Filled.Person, Icons.Outlined.Person, "nav_profile")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val deepLinkSlug = intent?.data?.let { uri ->
            val segments = uri.pathSegments
            if (segments.isNotEmpty()) segments.lastOrNull() else uri.lastPathSegment
        }?.takeIf { it.isNotBlank() }

        setContent {
            AppRoot(initialDeepLinkSlug = deepLinkSlug)
        }
    }
}

@Composable
private fun AppRoot(initialDeepLinkSlug: String? = null) {
    val authUser by Firebase.auth.authStateFlow().collectAsStateWithLifecycle(
        initialValue = Firebase.auth.currentUser
    )
    val systemDark = isSystemInDarkTheme()
    var darkThemeOverride by remember { mutableStateOf<Boolean?>(null) }

    MajhuwaMartTheme(darkTheme = darkThemeOverride ?: systemDark) {
        val currentUser = authUser
        if (currentUser == null) {
            AuthScreen(onAuthSuccess = {})
        } else {
            key(currentUser.uid) {
                SignedInMarketplaceShell(
                    firebaseUser = currentUser,
                    initialDeepLinkSlug = initialDeepLinkSlug,
                    isDarkTheme = darkThemeOverride ?: systemDark,
                    onToggleTheme = {
                        darkThemeOverride = !(darkThemeOverride ?: systemDark)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignedInMarketplaceShell(
    firebaseUser: FirebaseUser,
    initialDeepLinkSlug: String?,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val db = remember(context) {
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    }

    val viewModel: MarketplaceViewModel = viewModel(
        key = firebaseUser.uid,
        factory = viewModelFactory {
            initializer {
                MarketplaceViewModel(
                    catalogRepo = MarketplaceCatalogRepository(db),
                    orderRepo = MarketplaceOrderRepository(db),
                    ownerRepo = OwnerSecurityRepository(db),
                    currentUserId = firebaseUser.uid,
                    currentUserEmail = firebaseUser.email.orEmpty()
                )
            }
        }
    )

    LaunchedEffect(firebaseUser.uid) {
        viewModel.syncSignedInUser(firebaseUser)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.toastMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val activePanel by viewModel.activePanel.collectAsStateWithLifecycle()
    val selectedLocation by viewModel.selectedLocation.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val categoriesState by viewModel.categoriesState.collectAsStateWithLifecycle()
    val approvedShopsState by viewModel.approvedShopsState.collectAsStateWithLifecycle()
    val availableProductsState by viewModel.availableProductsState.collectAsStateWithLifecycle()
    val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
    val billingSummary by viewModel.billingSummary.collectAsStateWithLifecycle()
    val addresses by viewModel.addresses.collectAsStateWithLifecycle()
    val customerOrders by viewModel.customerOrders.collectAsStateWithLifecycle()
    val customerPayments by viewModel.customerPayments.collectAsStateWithLifecycle()
    val myShops by viewModel.myShops.collectAsStateWithLifecycle()
    val invitedShops by viewModel.invitedShops.collectAsStateWithLifecycle()
    val myShopProducts by viewModel.myShopProducts.collectAsStateWithLifecycle()
    val myShopOrders by viewModel.myShopOrders.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()

    val allShopsAdmin by viewModel.allShopsAdmin.collectAsStateWithLifecycle()
    val allProductsAdmin by viewModel.allProductsAdmin.collectAsStateWithLifecycle()
    val allOrdersAdmin by viewModel.allOrdersAdmin.collectAsStateWithLifecycle()
    val allUsersAdmin by viewModel.allUsersAdmin.collectAsStateWithLifecycle()
    val allPaymentsAdmin by viewModel.allPaymentsAdmin.collectAsStateWithLifecycle()
    val favoriteProductIds by viewModel.favoriteProductIds.collectAsStateWithLifecycle()
    val favoritesOnly by viewModel.favoritesOnly.collectAsStateWithLifecycle()
    val customerWhatsAppLogs by viewModel.customerWhatsAppLogs.collectAsStateWithLifecycle()
    val myShopWhatsAppLogs by viewModel.myShopWhatsAppLogs.collectAsStateWithLifecycle()
    val allWhatsAppLogsAdmin by viewModel.allWhatsAppLogsAdmin.collectAsStateWithLifecycle()

    val primaryOwnerAccount by viewModel.primaryOwnerAccount.collectAsStateWithLifecycle()
    val ownerStepUpUnlocked by viewModel.ownerStepUpUnlocked.collectAsStateWithLifecycle()
    val allShopkeepersOwner by viewModel.allShopkeepersOwner.collectAsStateWithLifecycle()
    val myClaimedShopkeepers by viewModel.myClaimedShopkeepers.collectAsStateWithLifecycle()
    val invitedShopkeepers by viewModel.invitedShopkeepers.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val otpDispatchResult by viewModel.otpDispatchResult.collectAsStateWithLifecycle()
    val otpVerifiedChallengeId by viewModel.otpVerifiedChallengeId.collectAsStateWithLifecycle()
    val lastCreatedShopkeeper by viewModel.lastCreatedShopkeeper.collectAsStateWithLifecycle()

    val categories = (categoriesState as? UiState.Success)?.data.orEmpty()
    val approvedShops = (approvedShopsState as? UiState.Success)?.data.orEmpty()
    val availableProducts = (availableProductsState as? UiState.Success)?.data.orEmpty()
    val unreadCount = remember(notifications) { notifications.count { !it.read } }
    val canAccessShopkeeper = myShops.isNotEmpty() ||
        invitedShops.isNotEmpty() ||
        invitedShopkeepers.isNotEmpty() ||
        myClaimedShopkeepers.isNotEmpty() ||
        userProfile?.role == "shopkeeper" ||
        isAdmin

    var activeCustomerTab by remember { mutableStateOf(CustomerTab.HOME) }
    var openStorefrontShop by remember { mutableStateOf<Shop?>(null) }
    var openStorefrontInitialProduct by remember { mutableStateOf<Product?>(null) }
    var openWebsiteShopSlug by remember { mutableStateOf<String?>(null) }
    var deepLinkConsumed by remember(initialDeepLinkSlug) { mutableStateOf(false) }
    var showNotificationsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(initialDeepLinkSlug, approvedShops) {
        if (!deepLinkConsumed && !initialDeepLinkSlug.isNullOrBlank() && approvedShops.isNotEmpty()) {
            val matched = approvedShops.firstOrNull {
                it.slug.equals(initialDeepLinkSlug, ignoreCase = true) ||
                    it.id.equals(initialDeepLinkSlug, ignoreCase = true)
            }
            if (matched != null) {
                openStorefrontShop = matched
                deepLinkConsumed = true
            }
        }
    }

    val websiteSlug = openWebsiteShopSlug
    if (websiteSlug != null) {
        WebsitePortalScreen(
            initialShopSlug = websiteSlug,
            location = selectedLocation,
            categories = categories,
            shops = approvedShops,
            products = availableProducts,
            cartItems = cartItems,
            onBack = { openWebsiteShopSlug = null },
            onAddProductToCart = { product -> viewModel.addToCart(product, 1L) },
            onOpenCart = {
                openWebsiteShopSlug = null
                openStorefrontShop = null
                viewModel.switchPanel(AppRole.CUSTOMER)
                activeCustomerTab = CustomerTab.CART
            }
        )
        return
    }

    // If an individual storefront is open, render the full Storefront digital outlet experience
    val storefront = openStorefrontShop
    if (activePanel == AppRole.CUSTOMER && storefront != null) {
        val shopReviews by remember(storefront.id) {
            viewModel.observeShopReviews(storefront.id)
        }.collectAsStateWithLifecycle(initialValue = emptyList())

        StorefrontScreen(
            shop = storefront,
            products = availableProducts,
            reviews = shopReviews,
            cartItems = cartItems,
            favoriteIds = favoriteProductIds,
            initialSelectedProduct = openStorefrontInitialProduct,
            onBack = {
                openStorefrontShop = null
                openStorefrontInitialProduct = null
            },
            onAddToCart = { product, qty -> viewModel.addToCart(product, qty) },
            onReplaceCartWithProduct = { product, qty -> viewModel.replaceCartWithProduct(product, qty) },
            onUpdateCartQty = { cartId, qty -> viewModel.updateCartQuantity(cartId, qty) },
            onBuyNow = { product, qty ->
                viewModel.addToCart(product, qty)
                openStorefrontShop = null
                openStorefrontInitialProduct = null
                activeCustomerTab = CustomerTab.CART
            },
            onToggleFavorite = viewModel::toggleFavorite,
            onGoToCart = {
                openStorefrontShop = null
                openStorefrontInitialProduct = null
                activeCustomerTab = CustomerTab.CART
            },
            onSubmitReview = { rating, comment ->
                viewModel.submitReview(
                    shopId = storefront.id,
                    productId = openStorefrontInitialProduct?.id.orEmpty(),
                    rating = rating,
                    comment = comment
                )
            },
            onOpenWebOutlet = {
                openWebsiteShopSlug = storefront.slug.ifBlank { storefront.id }
            }
        )
        return
    }

    if (activePanel != AppRole.CUSTOMER) {
        BackHandler { viewModel.switchPanel(AppRole.CUSTOMER) }
    } else if (activeCustomerTab != CustomerTab.HOME) {
        BackHandler { activeCustomerTab = CustomerTab.HOME }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                MajhuwaTopBar(
                    selectedLocation = selectedLocation,
                    onLocationSelected = viewModel::setLocation,
                    unreadNotifications = unreadCount,
                    onOpenNotifications = { showNotificationsSheet = true },
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = onToggleTheme,
                    activePanel = activePanel,
                    canAccessShopkeeper = canAccessShopkeeper,
                    canAccessAdmin = isAdmin,
                    onSwitchPanel = { role ->
                        openStorefrontShop = null
                        openStorefrontInitialProduct = null
                        viewModel.switchPanel(role)
                    },
                    modifier = Modifier.statusBarsPadding()
                )
            },
            bottomBar = {
                if (activePanel == AppRole.CUSTOMER && !useRail) {
                    CustomerBottomBar(
                        activeTab = activeCustomerTab,
                        cartCount = billingSummary.totalItemCount,
                        onSelectTab = { activeCustomerTab = it },
                        modifier = Modifier.navigationBarsPadding()
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (activePanel == AppRole.CUSTOMER && useRail) {
                    CustomerNavigationRail(
                        activeTab = activeCustomerTab,
                        cartCount = billingSummary.totalItemCount,
                        onSelectTab = { activeCustomerTab = it }
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 1040.dp)
                            .fillMaxSize()
                    ) {
                        when (activePanel) {
                            AppRole.CUSTOMER -> {
                                when (activeCustomerTab) {
                                    CustomerTab.HOME -> {
                                        CustomerHomeScreen(
                                            categoriesState = categoriesState,
                                            shopsState = approvedShopsState,
                                            productsState = availableProductsState,
                                            cartItems = cartItems,
                                            favoriteIds = favoriteProductIds,
                                            favoritesOnly = favoritesOnly,
                                            searchQuery = searchQuery,
                                            selectedCategory = selectedCategory,
                                            isAdmin = isAdmin,
                                            onSearchQueryChange = viewModel::setSearchQuery,
                                            onCategorySelect = viewModel::setSelectedCategory,
                                            onToggleFavoritesOnly = viewModel::toggleFavoritesFilter,
                                            onToggleFavorite = viewModel::toggleFavorite,
                                            onOpenShop = { shop ->
                                                openStorefrontInitialProduct = null
                                                openStorefrontShop = shop
                                            },
                                            onOpenProductDetail = { product, parentShop ->
                                                val targetShop = parentShop ?: approvedShops.firstOrNull { it.id == product.shopId }
                                                if (targetShop != null) {
                                                    openStorefrontInitialProduct = product
                                                    openStorefrontShop = targetShop
                                                } else {
                                                    viewModel.addToCart(product, 1L)
                                                }
                                            },
                                            onAddToCart = { product -> viewModel.addToCart(product, 1L) },
                                            onUpdateCartQty = viewModel::updateCartQuantity,
                                            onSeedCatalog = viewModel::seedSampleMarketplace
                                        )
                                    }

                                    CustomerTab.CART -> {
                                        CartAndCheckoutScreen(
                                            billingSummary = billingSummary,
                                            addresses = addresses,
                                            userProfile = userProfile,
                                            whatsappLogs = customerWhatsAppLogs,
                                            isBusy = isBusy,
                                            onUpdateCartQty = viewModel::updateCartQuantity,
                                            onSaveAddress = { addr -> viewModel.saveAddress(addr) },
                                            onPlaceOrder = { name, phone, addrText, city, instructions, method, ref, idempotencyKey, onSuccess ->
                                                viewModel.placeOrder(
                                                    customerName = name,
                                                    customerPhone = phone,
                                                    deliveryAddressText = addrText,
                                                    deliveryCity = city,
                                                    deliveryInstructions = instructions,
                                                    paymentMethod = method,
                                                    transactionRef = ref,
                                                    checkoutIdempotencyKey = idempotencyKey,
                                                    onSuccess = onSuccess
                                                )
                                            },
                                            onExploreShops = { activeCustomerTab = CustomerTab.HOME },
                                            onViewOrders = { activeCustomerTab = CustomerTab.ORDERS }
                                        )
                                    }

                                    CustomerTab.ORDERS -> {
                                        CustomerOrdersScreen(
                                            orders = customerOrders,
                                            whatsappLogs = customerWhatsAppLogs,
                                            onLoadOrderItems = { orderId ->
                                                viewModel.loadOrderItems(orderId, asShopkeeper = false, asAdmin = false)
                                            },
                                            onCancelOrder = { order ->
                                                viewModel.updateOrderStatus(
                                                    order = order,
                                                    newStatus = "Cancelled",
                                                    notifyShopkeeper = true
                                                )
                                            },
                                            onRequestRefund = { order ->
                                                viewModel.updateOrderStatus(
                                                    order = order,
                                                    newStatus = "Refund Requested",
                                                    newPaymentStatus = "refund_requested",
                                                    notifyShopkeeper = true
                                                )
                                            },
                                            onExploreShops = { activeCustomerTab = CustomerTab.HOME }
                                        )
                                    }

                                    CustomerTab.PROFILE -> {
                                        CustomerProfileScreen(
                                            userProfile = userProfile,
                                            addresses = addresses,
                                            payments = customerPayments,
                                            invitedShops = invitedShops,
                                            invitedShopkeepers = invitedShopkeepers,
                                            hasShop = myShops.isNotEmpty(),
                                            isAdmin = isAdmin,
                                            onUpdateProfile = { name, phone, city, photo ->
                                                viewModel.updateProfile(name, phone, city, photo)
                                            },
                                            onSaveAddress = { addr -> viewModel.saveAddress(addr) },
                                            onDeleteAddress = viewModel::deleteAddress,
                                            onClaimShop = viewModel::claimInvitedShop,
                                            onClaimShopkeeperWithCredentials = viewModel::claimShopkeeperWithCredentials,
                                            onOpenShopStudio = { viewModel.switchPanel(AppRole.SHOPKEEPER) },
                                            onOpenAdminConsole = { viewModel.switchPanel(AppRole.ADMIN) },
                                            onOpenWebsite = { openWebsiteShopSlug = "" },
                                            onSignOut = {
                                                signOutFromApp(credentialManager, scope)
                                            }
                                        )
                                    }
                                }
                            }

                            AppRole.SHOPKEEPER -> {
                                ShopkeeperPanelScreen(
                                    myShops = myShops,
                                    invitedShops = invitedShops,
                                    invitedShopkeepers = invitedShopkeepers,
                                    claimedShopkeepers = myClaimedShopkeepers,
                                    myProducts = myShopProducts,
                                    myOrders = myShopOrders,
                                    whatsappLogs = myShopWhatsAppLogs,
                                    categories = categories,
                                    userProfile = userProfile,
                                    onClaimInvitedShop = viewModel::claimInvitedShop,
                                    onClaimShopkeeperWithCredentials = viewModel::claimShopkeeperWithCredentials,
                                    onChangeShopkeeperPassword = viewModel::changeShopkeeperPassword,
                                    onUpdateShop = { shop -> viewModel.updateShopProfile(shop) },
                                    onSaveProduct = { prod, isNew -> viewModel.saveProduct(prod, isNew) },
                                    onDeleteProduct = viewModel::deleteProduct,
                                    onUpdateOrderStatus = { order, newStatus, partnerName, partnerPhone ->
                                        viewModel.updateOrderStatus(
                                            order = order,
                                            newStatus = newStatus,
                                            deliveryPartnerName = partnerName,
                                            deliveryPartnerPhone = partnerPhone,
                                            notifyShopkeeper = false
                                        )
                                    },
                                    onRetryWhatsAppLog = viewModel::retryWhatsAppLog
                                )
                            }

                            AppRole.ADMIN -> {
                                if (isAdmin) {
                                    SuperAdminPanelScreen(
                                        ownerEmail = firebaseUser.email.orEmpty(),
                                        ownerDisplayName = firebaseUser.displayName ?: userProfile?.fullName.orEmpty(),
                                        ownerDefaultMobile = userProfile?.phone.orEmpty(),
                                        primaryOwner = primaryOwnerAccount,
                                        ownerUnlocked = ownerStepUpUnlocked,
                                        isBusy = isBusy,
                                        otpDispatch = otpDispatchResult,
                                        verifiedChallengeId = otpVerifiedChallengeId,
                                        lastCreatedShopkeeper = lastCreatedShopkeeper,
                                        allShopkeepers = allShopkeepersOwner,
                                        auditLogs = auditLogs,
                                        allShops = allShopsAdmin,
                                        allUsers = allUsersAdmin,
                                        allProducts = allProductsAdmin,
                                        allOrders = allOrdersAdmin,
                                        allPayments = allPaymentsAdmin,
                                        allWhatsAppLogs = allWhatsAppLogsAdmin,
                                        categories = categories,
                                        onSendOtpChallenge = viewModel::sendOtpChallenge,
                                        onVerifyOtpChallenge = { challengeId, otp ->
                                            viewModel.verifyOtpChallenge(challengeId, otp)
                                        },
                                        onActivatePrimaryOwner = viewModel::activatePrimaryOwnerAccount,
                                        onUnlockOwnerWithPassword = viewModel::verifyOwnerStepUpPassword,
                                        onLockOwnerSession = viewModel::lockOwnerPanel,
                                        onUpdateOwnerPassword = viewModel::updateOwnerPassword,
                                        onRecoverOwnerAccount = viewModel::recoverOwnerAccount,
                                        onCreateShopkeeperWithOutlet = viewModel::createShopkeeperWithOutlet,
                                        onClearCreatedShopkeeper = viewModel::clearLastCreatedShopkeeper,
                                        onUpdateShopkeeperStatus = viewModel::updateShopkeeperStatusOwner,
                                        onRotateShopkeeperTempPassword = viewModel::resetShopkeeperTempPasswordOwner,
                                        onSeedCatalog = viewModel::seedSampleMarketplace,
                                        onCreateShopAdmin = { shop ->
                                            viewModel.registerOrCreateShop(shop, isAdminCreating = true)
                                        },
                                        onUpdateShopStatus = viewModel::updateShopStatusAdmin,
                                        onUpdateOrderStatus = { order, status ->
                                            viewModel.updateOrderStatus(order = order, newStatus = status)
                                        },
                                        onUpdatePaymentStatus = viewModel::updatePaymentStatusAdmin,
                                        onSaveCategory = { name, icon, hex, order ->
                                            viewModel.saveCategoryAdmin(
                                                name = name,
                                                iconName = icon,
                                                accentHex = hex,
                                                displayOrder = order
                                            )
                                        },
                                        onDeleteCategory = viewModel::deleteCategoryAdmin,
                                        onUpdateUserRole = viewModel::updateUserRoleAdmin,
                                        onBroadcastPromo = { title, msg ->
                                            viewModel.broadcastPromoAdmin(title, msg)
                                        },
                                        onRetryWhatsAppLog = viewModel::retryWhatsAppLog
                                    )
                                } else {
                                    LaunchedEffect(Unit) { viewModel.switchPanel(AppRole.CUSTOMER) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNotificationsSheet) {
        ModalBottomSheet(onDismissRequest = { showNotificationsSheet = false }) {
            NotificationsSheetContent(
                notifications = notifications,
                onMarkRead = viewModel::markNotificationRead
            )
        }
    }
}

@Composable
private fun CustomerBottomBar(
    activeTab: CustomerTab,
    cartCount: Long,
    onSelectTab: (CustomerTab) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(modifier = modifier) {
        CustomerTab.entries.forEach { tab ->
            val selected = activeTab == tab
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    if (tab == CustomerTab.CART && cartCount > 0) {
                        BadgedBox(badge = { Badge { Text(cartCount.coerceAtMost(99).toString()) } }) {
                            Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label)
                        }
                    } else {
                        Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label)
                    }
                },
                label = { Text(tab.label) },
                modifier = Modifier.testTag(tab.tag)
            )
        }
    }
}

@Composable
private fun CustomerNavigationRail(
    activeTab: CustomerTab,
    cartCount: Long,
    onSelectTab: (CustomerTab) -> Unit
) {
    NavigationRail(modifier = Modifier.fillMaxHeight()) {
        CustomerTab.entries.forEach { tab ->
            val selected = activeTab == tab
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    if (tab == CustomerTab.CART && cartCount > 0) {
                        BadgedBox(badge = { Badge { Text(cartCount.coerceAtMost(99).toString()) } }) {
                            Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label)
                        }
                    } else {
                        Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label)
                    }
                },
                label = { Text(tab.label) },
                modifier = Modifier.testTag("rail_${tab.tag}")
            )
        }
    }
}

@Composable
private fun NotificationsSheetContent(
    notifications: List<NotificationRecord>,
    onMarkRead: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.widthIn(min = 8.dp))
            Text(
                text = "Marketplace Alerts (${notifications.size})",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        }
        if (notifications.isEmpty()) {
            Text(
                text = "You're all caught up! Order updates and promotional deals will appear here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(340.dp)
            ) {
                items(notifications, key = { it.id }) { notif ->
                    Card(
                        onClick = { if (!notif.read) onMarkRead(notif.id) },
                        colors = CardDefaults.cardColors(
                            containerColor = if (notif.read) {
                                MaterialTheme.colorScheme.surface
                            } else {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            }
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = notif.title,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = if (notif.read) FontWeight.Medium else FontWeight.Bold
                                    )
                                )
                                if (!notif.read) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text(
                                            text = "NEW",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(notif.message, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
