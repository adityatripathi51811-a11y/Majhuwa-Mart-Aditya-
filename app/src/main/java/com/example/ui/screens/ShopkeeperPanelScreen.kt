package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firebase.ImageAssetKeys
import com.example.data.firebase.MarketplaceImage
import com.example.data.model.BillingCalculator
import com.example.data.model.CategoryItem
import com.example.data.model.MarketplaceConstants
import com.example.data.model.Order
import com.example.data.model.Product
import com.example.data.model.Shop
import com.example.data.model.ShopLayoutStyle
import com.example.data.model.ShopkeeperAccount
import com.example.data.model.UserProfile
import com.example.data.model.WhatsAppLog
import com.example.data.security.SecurityAuthHelper
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ImagePickerSection
import com.example.ui.components.StatusPill
import com.example.ui.theme.parseHexColor
import java.net.URLEncoder
import androidx.compose.ui.text.input.PasswordVisualTransformation

@Composable
fun ShopkeeperPanelScreen(
    myShops: List<Shop>,
    invitedShops: List<Shop>,
    invitedShopkeepers: List<ShopkeeperAccount> = emptyList(),
    claimedShopkeepers: List<ShopkeeperAccount> = emptyList(),
    myProducts: List<Product>,
    myOrders: List<Order>,
    whatsappLogs: List<WhatsAppLog> = emptyList(),
    categories: List<CategoryItem>,
    userProfile: UserProfile?,
    onClaimInvitedShop: (Shop) -> Unit,
    onClaimShopkeeperWithCredentials: (ShopkeeperAccount, String, String, String, () -> Unit) -> Unit = { _, _, _, _, _ -> },
    onChangeShopkeeperPassword: (ShopkeeperAccount, String, String, String, () -> Unit) -> Unit = { _, _, _, _, _ -> },
    onUpdateShop: (Shop) -> Unit,
    onSaveProduct: (Product, Boolean) -> Unit,
    onDeleteProduct: (String) -> Unit,
    onUpdateOrderStatus: (Order, String, String?, String?) -> Unit,
    onRetryWhatsAppLog: (WhatsAppLog) -> Unit = {}
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var claimingShopkeeper by remember { mutableStateOf<ShopkeeperAccount?>(null) }
    var showChangePassword by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showNewProductDialog by remember { mutableStateOf(false) }
    var deliveryOrderTarget by remember { mutableStateOf<Order?>(null) }

    val activeShop = myShops.firstOrNull()
    val claimedAccount = claimedShopkeepers.firstOrNull()

    if (activeShop == null) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(invitedShopkeepers, key = { it.shopkeeperId }) { sk ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Owner-Authorized Outlet Ready: ${sk.shopName}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            "Shopkeeper: ${sk.fullName} • Login ID: ${sk.loginId}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Outlet URL: ${sk.outletUrl} • Status: ${sk.accountStatus}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Button(onClick = { claimingShopkeeper = sk }) {
                            Text("Verify Credentials & Activate Outlet")
                        }
                    }
                }
            }
            items(invitedShops.filter { s -> invitedShopkeepers.none { it.outletId == s.id } }, key = { it.id }) { invited ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Pending Outlet Invitation: ${invited.shopName}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text("Address: ${invited.address} • ${invited.outletUrl}", style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { onClaimInvitedShop(invited) }) {
                            Text("Claim & Open Shopkeeper Dashboard")
                        }
                    }
                }
            }
            item {
                EmptyStateView(
                    title = "Owner-Authorized Shopkeeper Access Only",
                    subtitle = "Only the single verified Majhuwa Mart Owner can register and authorize new shopkeeper accounts and outlets. Ask the Owner to invite your Gmail and issue your Login ID."
                )
            }
        }
        val targetSk = claimingShopkeeper
        if (targetSk != null) {
            ShopkeeperCredentialClaimDialog(
                shopkeeper = targetSk,
                onDismiss = { claimingShopkeeper = null },
                onSubmit = { loginId, tempPw, newPw ->
                    onClaimShopkeeperWithCredentials(targetSk, loginId, tempPw, newPw) {
                        claimingShopkeeper = null
                    }
                }
            )
        }
        return
    }

    val shopProducts = remember(myProducts, activeShop.id) { myProducts.filter { it.shopId == activeShop.id } }
    val shopOrders = remember(myOrders, activeShop.id) { myOrders.filter { it.shopId == activeShop.id } }
    val totalRevenue = remember(shopOrders) {
        shopOrders.filter { it.status !in MarketplaceConstants.TERMINAL_ORDER_STATUSES }.sumOf { it.finalAmount }
    }
    val pendingOrderCount = remember(shopOrders) {
        shopOrders.count { it.status != "Delivered" && it.status !in MarketplaceConstants.TERMINAL_ORDER_STATUSES }
    }

    Scaffold(
        floatingActionButton = {
            if (selectedTab == 1) {
                FloatingActionButton(
                    onClick = { showNewProductDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add Product")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Shopkeeper Header Banner
            Surface(
                color = parseHexColor(activeShop.themeColorHex, MaterialTheme.colorScheme.primary).copy(alpha = 0.1f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(activeShop.shopName, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                        Text(activeShop.outletUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    StatusPill(status = activeShop.status)
                }
            }

            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Overview") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Products (${shopProducts.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Orders (${shopOrders.size})") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("WhatsApp") })
                Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("Storefront") })
            }

            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                KpiSmallCard("Total Sales", BillingCalculator.formatInr(totalRevenue), Modifier.weight(1f))
                                KpiSmallCard("Active Orders", pendingOrderCount.toString(), Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                KpiSmallCard("Total Orders", shopOrders.size.toString(), Modifier.weight(1f))
                                KpiSmallCard("Catalog Items", shopProducts.size.toString(), Modifier.weight(1f))
                            }
                        }
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Home Delivery Availability", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            if (activeShop.deliveryAvailable) "Delivering in ${activeShop.estimatedDeliveryMins} mins" else "Store Pickup Only",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = activeShop.deliveryAvailable,
                                        onCheckedChange = { enabled ->
                                            onUpdateShop(activeShop.copy(deliveryAvailable = enabled))
                                        }
                                    )
                                }
                            }
                        }
                        item {
                            val lowStock = shopProducts.filter { it.stock <= 5L }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Inventory Alerts", style = MaterialTheme.typography.titleSmall)
                                    if (lowStock.isEmpty()) {
                                        Text("All products have healthy stock levels.", style = MaterialTheme.typography.bodySmall)
                                    } else {
                                        lowStock.forEach { p ->
                                            Text("• ${p.name}: only ${p.stock} left", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                        if (claimedAccount != null) {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Shopkeeper Credentials", style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "Login ID: ${claimedAccount.loginId} • Scoped strictly to ${activeShop.shopName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        OutlinedButton(onClick = { showChangePassword = true }) {
                                            Text("Change Password")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (shopProducts.isEmpty()) {
                        EmptyStateView(
                            title = "No Products Yet",
                            subtitle = "Tap + to add your first product with unit pricing, discounts, and images.",
                            actionLabel = "Add First Product",
                            onAction = { showNewProductDialog = true }
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(shopProducts, key = { it.id }) { prod ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        MarketplaceImage(
                                            imageKeyOrUrl = prod.imageUrls.firstOrNull(),
                                            contentDescription = prod.name,
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(prod.name, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "${BillingCalculator.formatInr(prod.sellingPrice)} / ${prod.unitQuantityLabel} • Stock: ${prod.stock}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            Text(
                                                if (prod.available) "Visible in Storefront" else "Hidden",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (prod.available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                            )
                                        }
                                        IconButton(onClick = { editingProduct = prod }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit product")
                                        }
                                        IconButton(onClick = { onDeleteProduct(prod.id) }) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete product")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    if (shopOrders.isEmpty()) {
                        EmptyStateView(
                            title = "No Customer Orders Yet",
                            subtitle = "Incoming orders placed at ${activeShop.shopName} will appear here in real time."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(shopOrders, key = { it.id }) { order ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("${order.orderNumber} • ${order.customerName}", style = MaterialTheme.typography.titleSmall)
                                            StatusPill(status = order.status)
                                        }
                                        Text(order.itemsPreview, style = MaterialTheme.typography.bodySmall)
                                        Text(
                                            "Payable: ${BillingCalculator.formatInr(order.finalAmount)} (${order.paymentMethod}) • Phone: ${order.customerPhone}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text("Deliver to: ${order.deliveryAddressText}, ${order.deliveryCity}", style = MaterialTheme.typography.bodySmall)
                                        if (order.deliveryInstructions.isNotBlank()) {
                                            Text(
                                                "Instructions: ${order.deliveryInstructions}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        val groupStatus = whatsappLogs.firstOrNull {
                                            it.orderId == order.id && it.destinationType == "group"
                                        }?.status ?: order.whatsappGroupDeliveryStatus
                                        val personalStatus = whatsappLogs.firstOrNull {
                                            it.orderId == order.id && it.destinationType == "personal"
                                        }?.status ?: order.whatsappPersonalDeliveryStatus
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Group:", style = MaterialTheme.typography.labelSmall)
                                            StatusPill(status = groupStatus)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Personal:", style = MaterialTheme.typography.labelSmall)
                                            StatusPill(status = personalStatus)
                                        }

                                        if (order.status !in MarketplaceConstants.TERMINAL_ORDER_STATUSES) {
                                            Row(
                                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                MarketplaceConstants.SHOPKEEPER_NEXT_STATUSES.forEach { st ->
                                                    FilterChip(
                                                        selected = order.status == st,
                                                        onClick = {
                                                            if (st == "Out for Delivery") {
                                                                deliveryOrderTarget = order
                                                            } else {
                                                                onUpdateOrderStatus(order, st, null, null)
                                                            }
                                                        },
                                                        label = { Text(st) }
                                                    )
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    val msg = URLEncoder.encode(
                                                        "Hello ${order.customerName}, update for your Majhuwa Mart order ${order.orderNumber} from ${order.shopName}: Status is now ${order.status}.",
                                                        "UTF-8"
                                                    )
                                                    val digits = BillingCalculator.formatE164PhoneDigits(activeShop.whatsappCountryCode, order.customerPhone)
                                                    if (digits.isNotBlank()) {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits?text=$msg")))
                                                    }
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Notify")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val invoice = BillingCalculator.formatWhatsAppOrderMessage(
                                                        order = order,
                                                        shopkeeperName = activeShop.shopkeeperName
                                                    )
                                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_TEXT, invoice)
                                                    }
                                                    context.startActivity(Intent.createChooser(shareIntent, "Share Order Invoice"))
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Share Invoice")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    ShopkeeperWhatsAppTab(
                        shop = activeShop,
                        logs = whatsappLogs,
                        onSaveDualWhatsApp = onUpdateShop,
                        onRetryLog = onRetryWhatsAppLog
                    )
                }

                4 -> {
                    ShopBrandingEditorTab(
                        shop = activeShop,
                        categories = categories,
                        onSaveShop = onUpdateShop
                    )
                }
            }
        }
    }

    if (showNewProductDialog || editingProduct != null) {
        ProductEditorDialog(
            initial = editingProduct ?: Product(
                shopId = activeShop.id,
                shopOwnerId = activeShop.ownerId,
                shopName = activeShop.shopName,
                category = activeShop.category,
                imageUrls = listOf(ImageAssetKeys.KIRANA_BANNER),
                unit = "kg",
                unitQuantityLabel = "1 kg",
                stock = 25L,
                available = true
            ),
            categories = categories,
            isNew = editingProduct == null,
            onDismiss = {
                showNewProductDialog = false
                editingProduct = null
            },
            onSave = { prod, isNew ->
                onSaveProduct(prod, isNew)
                showNewProductDialog = false
                editingProduct = null
            }
        )
    }

    val assignOrder = deliveryOrderTarget
    if (assignOrder != null) {
        var partnerName by remember { mutableStateOf(assignOrder.deliveryPartnerName) }
        var partnerPhone by remember { mutableStateOf(assignOrder.deliveryPartnerPhone) }
        AlertDialog(
            onDismissRequest = { deliveryOrderTarget = null },
            title = { Text("Dispatch Out for Delivery") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = partnerName, onValueChange = { partnerName = it }, label = { Text("Delivery Partner Name") }, singleLine = true)
                    OutlinedTextField(value = partnerPhone, onValueChange = { partnerPhone = it }, label = { Text("Delivery Partner Phone") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateOrderStatus(assignOrder, "Out for Delivery", partnerName, partnerPhone)
                    deliveryOrderTarget = null
                }) {
                    Text("Confirm Dispatch")
                }
            },
            dismissButton = {
                TextButton(onClick = { deliveryOrderTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showChangePassword && claimedAccount != null) {
        var currentPw by remember { mutableStateOf("") }
        var newPw by remember { mutableStateOf("") }
        var confirmPw by remember { mutableStateOf("") }
        val pwCheck = remember(newPw) { SecurityAuthHelper.validateStrongPassword(newPw) }
        AlertDialog(
            onDismissRequest = { showChangePassword = false },
            title = { Text("Change Shopkeeper Password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = currentPw,
                        onValueChange = { currentPw = it },
                        label = { Text("Current Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newPw,
                        onValueChange = { newPw = it },
                        label = { Text("New Strong Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    Text(pwCheck.message, style = MaterialTheme.typography.labelSmall)
                    OutlinedTextField(
                        value = confirmPw,
                        onValueChange = { confirmPw = it },
                        label = { Text("Confirm New Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onChangeShopkeeperPassword(claimedAccount, currentPw, newPw, confirmPw) {
                            showChangePassword = false
                        }
                    },
                    enabled = currentPw.isNotBlank() && pwCheck.valid && newPw == confirmPw
                ) { Text("Update Password") }
            },
            dismissButton = {
                TextButton(onClick = { showChangePassword = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ShopBrandingEditorTab(
    shop: Shop,
    categories: List<CategoryItem>,
    onSaveShop: (Shop) -> Unit
) {
    var shopName by remember(shop.id) { mutableStateOf(shop.shopName) }
    var description by remember(shop.id) { mutableStateOf(shop.description) }
    var address by remember(shop.id) { mutableStateOf(shop.address) }
    var hours by remember(shop.id) { mutableStateOf(shop.operatingHours) }
    var mobile by remember(shop.id) { mutableStateOf(shop.mobile) }
    var whatsapp by remember(shop.id) { mutableStateOf(shop.whatsappNumber) }
    var deliveryFee by remember(shop.id) { mutableStateOf(shop.deliveryFee.toString()) }
    var freeAbove by remember(shop.id) { mutableStateOf(shop.freeDeliveryAbove.toString()) }
    var themeHex by remember(shop.id) { mutableStateOf(shop.themeColorHex) }
    var layoutStyle by remember(shop.id) { mutableStateOf(shop.layoutStyle) }
    var bannerUrl by remember(shop.id) { mutableStateOf(shop.bannerUrl) }
    var logoUrl by remember(shop.id) { mutableStateOf(shop.logoUrl) }

    val colorChoices = listOf("#0B5D42", "#0F766E", "#15803D", "#B45309", "#1D4ED8", "#7C3AED")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Customize Storefront Appearance", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        OutlinedTextField(value = shopName, onValueChange = { shopName = it }, label = { Text("Shop Name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Storefront Tagline & Bio") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Shop Address") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = hours, onValueChange = { hours = it }, label = { Text("Operating Hours") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = mobile, onValueChange = { mobile = it }, label = { Text("Mobile") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(value = whatsapp, onValueChange = { whatsapp = it }, label = { Text("WhatsApp") }, modifier = Modifier.weight(1f), singleLine = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = deliveryFee, onValueChange = { deliveryFee = it }, label = { Text("Delivery Fee ₹") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(value = freeAbove, onValueChange = { freeAbove = it }, label = { Text("Free Delivery > ₹") }, modifier = Modifier.weight(1f), singleLine = true)
        }

        Text("Storefront Accent Color", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            colorChoices.forEach { hex ->
                val c = parseHexColor(hex)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(c)
                        .clickable { themeHex = hex },
                    contentAlignment = Alignment.Center
                ) {
                    if (themeHex.equals(hex, ignoreCase = true)) {
                        Surface(shape = CircleShape, color = Color.White, modifier = Modifier.size(12.dp)) {}
                    }
                }
            }
        }

        Text("Storefront Layout Style", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShopLayoutStyle.entries.forEach { style ->
                FilterChip(
                    selected = layoutStyle == style.wireValue,
                    onClick = { layoutStyle = style.wireValue },
                    label = { Text(style.label) }
                )
            }
        }

        ImagePickerSection(label = "Cover Banner", selectedValue = bannerUrl, onValueSelected = { bannerUrl = it })
        ImagePickerSection(label = "Shop Logo", selectedValue = logoUrl, onValueSelected = { logoUrl = it })

        Button(
            onClick = {
                onSaveShop(
                    shop.copy(
                        shopName = shopName,
                        description = description,
                        address = address,
                        operatingHours = hours,
                        mobile = mobile,
                        whatsappNumber = whatsapp,
                        deliveryFee = deliveryFee.toDoubleOrNull() ?: shop.deliveryFee,
                        freeDeliveryAbove = freeAbove.toDoubleOrNull() ?: shop.freeDeliveryAbove,
                        themeColorHex = themeHex,
                        layoutStyle = layoutStyle,
                        bannerUrl = bannerUrl,
                        logoUrl = logoUrl
                    )
                )
            },
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("Save Storefront Settings")
        }
    }
}

@Composable
fun KpiSmallCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun ShopRegistrationDialog(
    isAdminMode: Boolean,
    defaultOwnerName: String,
    defaultEmail: String,
    defaultMobile: String,
    onDismiss: () -> Unit,
    onSave: (Shop) -> Unit
) {
    var shopName by remember { mutableStateOf("") }
    var ownerName by remember { mutableStateOf(defaultOwnerName) }
    var mobile by remember { mutableStateOf(defaultMobile) }
    var whatsapp by remember { mutableStateOf(defaultMobile) }
    var email by remember { mutableStateOf(defaultEmail) }
    var invitedEmail by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var locationArea by remember { mutableStateOf("Majhuwa Chowk") }
    var category by remember { mutableStateOf("Grocery") }
    var description by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf("7:00 AM - 10:00 PM") }
    var bannerUrl by remember { mutableStateOf(ImageAssetKeys.KIRANA_BANNER) }
    var logoUrl by remember { mutableStateOf(ImageAssetKeys.KIRANA_BANNER) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAdminMode) "Add & Provision New Shop" else "Register Your Shop") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = shopName, onValueChange = { shopName = it }, label = { Text("Shop Name *") }, singleLine = true)
                OutlinedTextField(value = ownerName, onValueChange = { ownerName = it }, label = { Text("Shopkeeper Full Name *") }, singleLine = true)
                OutlinedTextField(value = mobile, onValueChange = { mobile = it }, label = { Text("Mobile Number *") }, singleLine = true)
                OutlinedTextField(value = whatsapp, onValueChange = { whatsapp = it }, label = { Text("WhatsApp Number *") }, singleLine = true)
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email Address") }, singleLine = true)
                if (isAdminMode) {
                    OutlinedTextField(
                        value = invitedEmail,
                        onValueChange = { invitedEmail = it },
                        label = { Text("Invite Shopkeeper Gmail (to claim)") },
                        singleLine = true
                    )
                }
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Full Shop Address *") })
                OutlinedTextField(value = locationArea, onValueChange = { locationArea = it }, label = { Text("Locality / Area") }, singleLine = true)
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                OutlinedTextField(value = hours, onValueChange = { hours = it }, label = { Text("Operating Hours") }, singleLine = true)
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, minLines = 2)
                ImagePickerSection(label = "Banner", selectedValue = bannerUrl, onValueSelected = { bannerUrl = it })
                ImagePickerSection(label = "Logo", selectedValue = logoUrl, onValueSelected = { logoUrl = it })
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (shopName.isNotBlank() && ownerName.isNotBlank() && mobile.isNotBlank() && address.isNotBlank()) {
                        onSave(
                            Shop(
                                ownerId = if (isAdminMode) "unclaimed" else "",
                                invitedEmail = invitedEmail.ifBlank { if (isAdminMode) email else "" },
                                shopName = shopName,
                                shopkeeperName = ownerName,
                                mobile = mobile,
                                whatsappNumber = whatsapp.ifBlank { mobile },
                                email = email,
                                address = address,
                                locationArea = locationArea,
                                category = category,
                                description = description,
                                operatingHours = hours,
                                bannerUrl = bannerUrl,
                                logoUrl = logoUrl,
                                status = if (isAdminMode) "approved" else "pending"
                            )
                        )
                    }
                }
            ) {
                Text(if (isAdminMode) "Create Outlet" else "Submit Application")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ShopkeeperCredentialClaimDialog(
    shopkeeper: ShopkeeperAccount,
    onDismiss: () -> Unit,
    onSubmit: (String, String, String) -> Unit
) {
    var loginId by remember { mutableStateOf(shopkeeper.loginId) }
    var tempPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    val passwordValidation = remember(newPassword) { SecurityAuthHelper.validateStrongPassword(newPassword) }
    val canSubmit = loginId.isNotBlank() &&
        tempPassword.isNotBlank() &&
        passwordValidation.valid &&
        newPassword == confirmPassword

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Activate ${shopkeeper.shopName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Enter the Shopkeeper Login ID & Temporary Password issued by the Majhuwa Mart Owner, then set your personal password.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Shopkeeper ID: ${shopkeeper.shopkeeperId} • Outlet ID: ${shopkeeper.outletId}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = loginId,
                    onValueChange = { loginId = it },
                    label = { Text("Shopkeeper Login ID *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tempPassword,
                    onValueChange = { tempPassword = it },
                    label = { Text("Owner-Issued Temporary Password *") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = { Text("Create Permanent Password *") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    isError = newPassword.isNotEmpty() && !passwordValidation.valid,
                    supportingText = if (newPassword.isNotEmpty() && !passwordValidation.valid) {
                        { Text(passwordValidation.message) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirm Permanent Password *") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    isError = confirmPassword.isNotEmpty() && confirmPassword != newPassword,
                    supportingText = if (confirmPassword.isNotEmpty() && confirmPassword != newPassword) {
                        { Text("Passwords do not match") }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(loginId.trim(), tempPassword, newPassword) },
                enabled = canSubmit
            ) {
                Text("Verify & Activate")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ProductEditorDialog(
    initial: Product,
    categories: List<CategoryItem>,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (Product, Boolean) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var description by remember { mutableStateOf(initial.description) }
    var category by remember { mutableStateOf(initial.category) }
    var brand by remember { mutableStateOf(initial.brand) }
    var sellingPrice by remember { mutableStateOf(if (initial.sellingPrice > 0) initial.sellingPrice.toString() else "") }
    var originalPrice by remember { mutableStateOf(if (initial.originalPrice > 0) initial.originalPrice.toString() else "") }
    var unit by remember { mutableStateOf(initial.unit) }
    var unitQty by remember { mutableStateOf(initial.unitQuantityLabel) }
    var stock by remember { mutableStateOf(initial.stock.toString()) }
    var available by remember { mutableStateOf(initial.available) }
    var featured by remember { mutableStateOf(initial.featured) }
    var primaryImage by remember { mutableStateOf(initial.imageUrls.firstOrNull() ?: ImageAssetKeys.KIRANA_BANNER) }
    var secondaryImage by remember { mutableStateOf(initial.imageUrls.getOrNull(1) ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add Product" else "Edit Product") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name *") }, singleLine = true)
                OutlinedTextField(value = brand, onValueChange = { brand = it }, label = { Text("Brand") }, singleLine = true)
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, minLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = sellingPrice, onValueChange = { sellingPrice = it }, label = { Text("Selling ₹ *") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = originalPrice, onValueChange = { originalPrice = it }, label = { Text("MRP ₹") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Text("Unit of Measurement", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MarketplaceConstants.PRODUCT_UNITS.forEach { u ->
                        FilterChip(selected = unit == u, onClick = { unit = u }, label = { Text(u) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = unitQty, onValueChange = { unitQty = it }, label = { Text("Pack Label (e.g. 1 kg)") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = stock, onValueChange = { stock = it }, label = { Text("Stock") }, modifier = Modifier.weight(0.7f), singleLine = true)
                }
                ImagePickerSection(label = "Primary Image", selectedValue = primaryImage, onValueSelected = { primaryImage = it })
                ImagePickerSection(label = "Gallery Image #2 (Optional)", selectedValue = secondaryImage, onValueSelected = { secondaryImage = it })
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Available for Purchase")
                    Switch(checked = available, onCheckedChange = { available = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Featured in Storefront")
                    Switch(checked = featured, onCheckedChange = { featured = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val sp = sellingPrice.toDoubleOrNull() ?: 0.0
                val op = originalPrice.toDoubleOrNull() ?: sp
                if (name.isNotBlank() && sp > 0.0) {
                    onSave(
                        initial.copy(
                            name = name,
                            description = description,
                            category = category,
                            brand = brand,
                            sellingPrice = sp,
                            originalPrice = maxOf(op, sp),
                            unit = unit,
                            unitQuantityLabel = unitQty.ifBlank { "1 $unit" },
                            stock = stock.toLongOrNull() ?: 0L,
                            available = available,
                            featured = featured,
                            imageUrls = listOfNotNull(
                                primaryImage.takeIf { it.isNotBlank() },
                                secondaryImage.takeIf { it.isNotBlank() }
                            )
                        ),
                        isNew
                    )
                }
            }) {
                Text(if (isNew) "Publish" else "Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
