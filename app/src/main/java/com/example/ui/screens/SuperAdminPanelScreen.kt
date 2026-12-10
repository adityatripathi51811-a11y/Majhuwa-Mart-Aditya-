package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.VerifiedUser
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AuditLogEntry
import com.example.data.model.BillingCalculator
import com.example.data.model.CategoryItem
import com.example.data.model.MarketplaceConstants
import com.example.data.model.Order
import com.example.data.model.OtpDispatchResult
import com.example.data.model.OwnerAccount
import com.example.data.model.PaymentRecord
import com.example.data.model.Product
import com.example.data.model.Shop
import com.example.data.model.ShopkeeperAccount
import com.example.data.model.ShopkeeperCreationResult
import com.example.data.model.UserProfile
import com.example.data.model.WhatsAppLog
import com.example.ui.components.StatusPill
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

@Composable
fun SuperAdminPanelScreen(
    ownerEmail: String,
    ownerDisplayName: String,
    ownerDefaultMobile: String,
    primaryOwner: OwnerAccount?,
    ownerUnlocked: Boolean,
    isBusy: Boolean,
    otpDispatch: OtpDispatchResult?,
    verifiedChallengeId: String?,
    lastCreatedShopkeeper: ShopkeeperCreationResult?,
    allShopkeepers: List<ShopkeeperAccount>,
    auditLogs: List<AuditLogEntry>,
    allShops: List<Shop>,
    allUsers: List<UserProfile>,
    allProducts: List<Product>,
    allOrders: List<Order>,
    allPayments: List<PaymentRecord>,
    allWhatsAppLogs: List<WhatsAppLog> = emptyList(),
    categories: List<CategoryItem>,
    onSendOtpChallenge: (String, String) -> Unit,
    onVerifyOtpChallenge: (String, String) -> Unit,
    onActivatePrimaryOwner: (String, String, String, String, String, Boolean, String) -> Unit,
    onUnlockOwnerWithPassword: (String) -> Unit,
    onLockOwnerSession: () -> Unit,
    onUpdateOwnerPassword: (String, String, String, () -> Unit) -> Unit,
    onRecoverOwnerAccount: (String, String, String, String, String, () -> Unit) -> Unit,
    onCreateShopkeeperWithOutlet: (String, String, String, String, String, String, String, String, String, String, String, String) -> Unit,
    onClearCreatedShopkeeper: () -> Unit,
    onUpdateShopkeeperStatus: (ShopkeeperAccount, String, String) -> Unit,
    onRotateShopkeeperTempPassword: (ShopkeeperAccount, (String) -> Unit) -> Unit,
    onSeedCatalog: () -> Unit,
    onCreateShopAdmin: (Shop) -> Unit,
    onUpdateShopStatus: (Shop, String, Boolean) -> Unit,
    onUpdateOrderStatus: (Order, String) -> Unit,
    onUpdatePaymentStatus: (String, String) -> Unit,
    onSaveCategory: (String, String, String, Long) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onUpdateUserRole: (String, String, Boolean) -> Unit,
    onBroadcastPromo: (String, String) -> Unit,
    onRetryWhatsAppLog: (WhatsAppLog) -> Unit = {}
) {
    // 1. First-time Single Owner Signup & Activation Gate
    if (primaryOwner == null) {
        OwnerSignupActivationScreen(
            ownerEmail = ownerEmail,
            defaultFullName = ownerDisplayName,
            defaultMobile = ownerDefaultMobile,
            isBusy = isBusy,
            otpDispatch = otpDispatch,
            verifiedChallengeId = verifiedChallengeId,
            onSendOtp = { mobile -> onSendOtpChallenge(mobile, "OWNER_ACTIVATION") },
            onVerifyOtp = onVerifyOtpChallenge,
            onActivateOwner = onActivatePrimaryOwner
        )
        return
    }

    // 2. Step-Up Password Lock Gate (protects Owner Super Admin Dashboard)
    if (!ownerUnlocked) {
        OwnerStepUpLoginScreen(
            owner = primaryOwner,
            isBusy = isBusy,
            otpDispatch = otpDispatch,
            verifiedChallengeId = verifiedChallengeId,
            onUnlockWithPassword = onUnlockOwnerWithPassword,
            onSendRecoveryOtp = { mobile -> onSendOtpChallenge(mobile, "OWNER_RECOVERY") },
            onVerifyRecoveryOtp = onVerifyOtpChallenge,
            onRecoverOwnerAccount = onRecoverOwnerAccount
        )
        return
    }

    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateShop by remember { mutableStateOf(false) }
    var showAddCategory by remember { mutableStateOf(false) }
    var showPromoDialog by remember { mutableStateOf(false) }
    var issuedTempPwBanner by remember { mutableStateOf<Pair<String, String>?>(null) }

    val nowMs = System.currentTimeMillis()
    val dailyOrders = remember(allOrders) {
        allOrders.count { (nowMs - (it.createdAt?.toDate()?.time ?: nowMs)) <= TimeUnit.DAYS.toMillis(1) }
    }
    val weeklyOrders = remember(allOrders) {
        allOrders.count { (nowMs - (it.createdAt?.toDate()?.time ?: nowMs)) <= TimeUnit.DAYS.toMillis(7) }
    }
    val monthlyOrders = remember(allOrders) {
        allOrders.count { (nowMs - (it.createdAt?.toDate()?.time ?: nowMs)) <= TimeUnit.DAYS.toMillis(30) }
    }
    val totalSales = remember(allOrders) {
        allOrders.filter { it.status !in MarketplaceConstants.TERMINAL_ORDER_STATUSES }.sumOf { it.finalAmount }
    }
    val pendingOrders = remember(allOrders) {
        allOrders.count { it.status != "Delivered" && it.status !in MarketplaceConstants.TERMINAL_ORDER_STATUSES }
    }
    val completedOrders = remember(allOrders) {
        allOrders.count { it.status == "Delivered" }
    }
    val pendingPaymentsTotal = remember(allPayments) {
        allPayments.filter { it.status == "pending" }.sumOf { it.amount }
    }

    val totalShopkeepersCount = remember(allShopkeepers, allShops) {
        maxOf(
            allShopkeepers.size,
            allShops.map { it.ownerId }.filter { it != "unclaimed" }.distinct().size
        )
    }
    val activeShopkeepersCount = remember(allShopkeepers) {
        allShopkeepers.count { it.accountStatus == "active" }
    }
    val pendingApprovalsCount = remember(allShopkeepers, allShops) {
        allShopkeepers.count { it.accountStatus == "pending" } +
            allShops.count { it.status == "pending" && it.shopkeeperId.isBlank() }
    }
    val suspendedAccountsCount = remember(allShopkeepers, allShops, allUsers) {
        allShopkeepers.count { it.accountStatus == "suspended" || it.accountStatus == "deactivated" } +
            allShops.count { (it.status == "suspended" || it.status == "deactivated") && it.shopkeeperId.isBlank() } +
            allUsers.count { !it.active }
    }
    val customerCount = remember(allUsers) { allUsers.count { it.role == "customer" } }

    Scaffold(
        floatingActionButton = {
            when (selectedTab) {
                3 -> FloatingActionButton(onClick = { showCreateShop = true }) {
                    Icon(Icons.Filled.Add, contentDescription = "Add Outlet")
                }
                8 -> FloatingActionButton(onClick = { showAddCategory = true }) {
                    Icon(Icons.Filled.Category, contentDescription = "Add Category")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Single-Owner Banner Header
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "OWNER SUPER ADMIN PANEL",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${primaryOwner.fullName} • Verified Single Owner",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onLockOwnerSession,
                        modifier = Modifier.testTag("top_lock_owner_button")
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Lock")
                    }
                }
            }

            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Dashboard") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Add Shopkeeper") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Shopkeepers (${allShopkeepers.size})") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Outlets (${allShops.size})") })
                Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("Orders (${allOrders.size})") })
                Tab(selected = selectedTab == 5, onClick = { selectedTab = 5 }, text = { Text("WhatsApp (${allWhatsAppLogs.size})") })
                Tab(selected = selectedTab == 6, onClick = { selectedTab = 6 }, text = { Text("Security") })
                Tab(selected = selectedTab == 7, onClick = { selectedTab = 7 }, text = { Text("Activity Logs (${auditLogs.size})") })
                Tab(selected = selectedTab == 8, onClick = { selectedTab = 8 }, text = { Text("More") })
            }

            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { selectedTab = 1 }, modifier = Modifier.weight(1f).testTag("quick_add_shopkeeper_button")) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Shopkeeper")
                                }
                                OutlinedButton(onClick = onSeedCatalog, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Seed Stores")
                                }
                            }
                        }

                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiSmallCard("Total Shopkeepers", totalShopkeepersCount.toString(), Modifier.weight(1f))
                                KpiSmallCard("Registered Outlets", allShops.size.toString(), Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiSmallCard("Active Shopkeepers", activeShopkeepersCount.toString(), Modifier.weight(1f))
                                KpiSmallCard("Pending Approvals", pendingApprovalsCount.toString(), Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiSmallCard("Suspended Accounts", suspendedAccountsCount.toString(), Modifier.weight(1f))
                                KpiSmallCard("Customers", customerCount.toString(), Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiSmallCard("Total Sales", BillingCalculator.formatInr(totalSales), Modifier.weight(1f))
                                KpiSmallCard("Orders (Pend: $pendingOrders)", "${allOrders.size} ($completedOrders done)", Modifier.weight(1f))
                            }
                        }

                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Order & Revenue Breakdown", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                    Text("Daily: $dailyOrders • Weekly: $weeklyOrders • Monthly: $monthlyOrders • Products: ${allProducts.size}", style = MaterialTheme.typography.bodySmall)
                                    Text("Pending Payments: ${BillingCalculator.formatInr(pendingPaymentsTotal)}", style = MaterialTheme.typography.bodySmall)
                                    HorizontalDivider()
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { showPromoDialog = true },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Filled.Campaign, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Broadcast")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val report = buildString {
                                                    appendLine("MAJHUWA MART OWNER REPORT")
                                                    appendLine("Outlets: ${allShops.size}, Shopkeepers: $totalShopkeepersCount, Customers: $customerCount")
                                                    appendLine("Total Sales: ${BillingCalculator.formatInr(totalSales)}, Orders: ${allOrders.size}")
                                                    appendLine("orderNumber,shopName,customerName,status,paymentMethod,finalAmount")
                                                    allOrders.forEach { o ->
                                                        appendLine("${o.orderNumber},\"${o.shopName}\",\"${o.customerName}\",${o.status},${o.paymentMethod},${o.finalAmount}")
                                                    }
                                                }
                                                val share = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/csv"
                                                    putExtra(Intent.EXTRA_SUBJECT, "Majhuwa Mart Owner Revenue Report")
                                                    putExtra(Intent.EXTRA_TEXT, report)
                                                }
                                                context.startActivity(Intent.createChooser(share, "Export Owner Report"))
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Export CSV")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    AddShopkeeperModuleScreen(
                        categories = categories,
                        isBusy = isBusy,
                        otpDispatch = otpDispatch,
                        verifiedChallengeId = verifiedChallengeId,
                        lastCreatedResult = lastCreatedShopkeeper,
                        onSendMobileOtp = { mobile -> onSendOtpChallenge(mobile, "SHOPKEEPER_VERIFICATION") },
                        onVerifyMobileOtp = onVerifyOtpChallenge,
                        onCreateShopkeeperAccount = onCreateShopkeeperWithOutlet,
                        onClearCreatedResult = onClearCreatedShopkeeper
                    )
                }

                2 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (allShopkeepers.isEmpty()) {
                            item {
                                Text(
                                    text = "No owner-provisioned shopkeepers yet. Open 'Add Shopkeeper' to verify a shopkeeper's mobile and create their outlet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(allShopkeepers, key = { it.shopkeeperId }) { sk ->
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
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(sk.shopName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                                Text("${sk.fullName} • Mobile: ${sk.mobileNumber}", style = MaterialTheme.typography.bodySmall)
                                                Text("Login ID: ${sk.loginId} • Outlet ID: ${sk.outletId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                                Text(
                                                    text = if (sk.claimedUserId == "unclaimed") "Awaiting Shopkeeper Claim (${sk.email})" else "Claimed UID: ${sk.claimedUserId.take(10)}...",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            StatusPill(status = sk.accountStatus)
                                        }

                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            listOf("active", "pending", "suspended", "deactivated").forEach { st ->
                                                FilterChip(
                                                    selected = sk.accountStatus == st,
                                                    onClick = { onUpdateShopkeeperStatus(sk, st, sk.verificationStatus) },
                                                    label = { Text(st.replaceFirstChar { it.uppercase() }) }
                                                )
                                            }
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                onRotateShopkeeperTempPassword(sk) { tempPw ->
                                                    issuedTempPwBanner = sk.loginId to tempPw
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Re-Issue Temporary Password")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(allShops, key = { it.id }) { shop ->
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
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(shop.shopName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                            Text("${shop.shopkeeperName} • ${shop.category}", style = MaterialTheme.typography.bodySmall)
                                            Text(shop.outletUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                            if (shop.ownerId == "unclaimed" && shop.invitedEmail.isNotBlank()) {
                                                Text("Invited: ${shop.invitedEmail} (Unclaimed)", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                        StatusPill(status = shop.status)
                                    }

                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf("approved", "pending", "suspended", "deactivated").forEach { st ->
                                            FilterChip(
                                                selected = shop.status == st,
                                                onClick = { onUpdateShopStatus(shop, st, shop.featured) },
                                                label = { Text(st.replaceFirstChar { it.uppercase() }) }
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Feature on Home Screen", style = MaterialTheme.typography.bodySmall)
                                        Switch(
                                            checked = shop.featured,
                                            onCheckedChange = { feat -> onUpdateShopStatus(shop, shop.status, feat) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                4 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(allOrders, key = { it.id }) { order ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${order.orderNumber} • ${order.shopName}", style = MaterialTheme.typography.titleSmall)
                                        StatusPill(status = order.status)
                                    }
                                    Text("Customer: ${order.customerName} (${order.customerPhone})", style = MaterialTheme.typography.bodySmall)
                                    Text("${order.itemsPreview} • ${BillingCalculator.formatInr(order.finalAmount)} (${order.paymentMethod}: ${order.paymentStatus})", style = MaterialTheme.typography.bodySmall)
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf("New", "Confirmed", "Processing", "Ready", "Out for Delivery", "Delivered", "Rejected", "Cancelled", "Refunded").forEach { st ->
                                            FilterChip(
                                                selected = order.status == st,
                                                onClick = { onUpdateOrderStatus(order, st) },
                                                label = { Text(st) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (allPayments.isNotEmpty()) {
                            item {
                                Text("Payments Ledger (${allPayments.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            }
                            items(allPayments, key = { "pay_${it.id}" }) { payment ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${payment.orderNumber} • ${payment.shopName}", style = MaterialTheme.typography.titleSmall)
                                            Text("${payment.method} • ${BillingCalculator.formatInr(payment.amount)}", style = MaterialTheme.typography.bodySmall)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            StatusPill(status = payment.status)
                                            if (payment.status != "paid" && payment.status != "refunded") {
                                                TextButton(onClick = { onUpdatePaymentStatus(payment.id, "paid") }) {
                                                    Text("Mark Paid")
                                                }
                                            }
                                            if (payment.status == "refund_requested") {
                                                TextButton(onClick = { onUpdatePaymentStatus(payment.id, "refunded") }) {
                                                    Text("Refund")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                5 -> {
                    AdminWhatsAppMonitoringTab(
                        allShops = allShops,
                        allLogs = allWhatsAppLogs,
                        onRetryLog = onRetryWhatsAppLog
                    )
                }

                6 -> {
                    OwnerSecuritySettingsTab(
                        owner = primaryOwner,
                        isBusy = isBusy,
                        otpDispatch = otpDispatch,
                        verifiedChallengeId = verifiedChallengeId,
                        onLockSession = onLockOwnerSession,
                        onUpdatePassword = onUpdateOwnerPassword,
                        onSendRecoveryOtp = { mobile -> onSendOtpChallenge(mobile, "OWNER_RECOVERY") },
                        onVerifyRecoveryOtp = onVerifyOtpChallenge,
                        onRecoverOwnerAccount = onRecoverOwnerAccount
                    )
                }

                7 -> {
                    val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()) }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("Immutable Security Audit Logs", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                        if (auditLogs.isEmpty()) {
                            item {
                                Text("No security audit events recorded yet.", style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            items(auditLogs, key = { it.logId.ifBlank { it.id } }) { entry ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(entry.action, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                                            Text(
                                                entry.timestamp?.toDate()?.let { dateFmt.format(it) } ?: "Now",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(entry.securityEventDetails, style = MaterialTheme.typography.bodySmall)
                                        Text("Actor: ${entry.actorRole} • Target: ${entry.targetAccountId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                8 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text("Categories (${categories.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        }
                        items(categories, key = { "cat_${it.id}" }) { cat ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${cat.displayOrder}. ${cat.name}", style = MaterialTheme.typography.titleSmall)
                                    IconButton(onClick = { onDeleteCategory(cat.id) }) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete category")
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(Modifier.height(6.dp))
                            Text("Registered Users (${allUsers.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        }
                        items(allUsers, key = { "usr_${it.id}" }) { u ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column {
                                            Text(u.fullName, style = MaterialTheme.typography.titleSmall)
                                            Text(u.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        StatusPill(status = u.role)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("customer", "shopkeeper").forEach { r ->
                                            FilterChip(
                                                selected = u.role == r,
                                                onClick = { onUpdateUserRole(u.userId, r, u.active) },
                                                label = { Text(r.replaceFirstChar { it.uppercase() }) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val tempPwPair = issuedTempPwBanner
    if (tempPwPair != null) {
        AlertDialog(
            onDismissRequest = { issuedTempPwBanner = null },
            title = { Text("New Temporary Password Issued") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Login ID: ${tempPwPair.first}", style = MaterialTheme.typography.titleSmall)
                    Text("Temporary Password: ${tempPwPair.second}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text("Stored only as salted PBKDF2-SHA256 hash. Shopkeeper must change on claim.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = { issuedTempPwBanner = null }) { Text("Done") }
            }
        )
    }

    if (showCreateShop) {
        ShopRegistrationDialog(
            isAdminMode = true,
            defaultOwnerName = "",
            defaultEmail = "",
            defaultMobile = "",
            onDismiss = { showCreateShop = false },
            onSave = {
                onCreateShopAdmin(it)
                showCreateShop = false
            }
        )
    }

    if (showAddCategory) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCategory = false },
            title = { Text("Create Category") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Category Name") }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onSaveCategory(name, "store", "#0B5D42", (categories.size + 1).toLong())
                        showAddCategory = false
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddCategory = false }) { Text("Cancel") }
            }
        )
    }

    if (showPromoDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPromoDialog = false },
            title = { Text("Broadcast Marketplace Notification") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Announcement Message") }, minLines = 3)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (title.isNotBlank() && body.isNotBlank()) {
                        onBroadcastPromo(title, body)
                        showPromoDialog = false
                    }
                }) { Text("Send to All Users") }
            },
            dismissButton = {
                TextButton(onClick = { showPromoDialog = false }) { Text("Cancel") }
            }
        )
    }
}
