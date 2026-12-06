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
import androidx.compose.material.icons.filled.RocketLaunch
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.BillingCalculator
import com.example.data.model.CategoryItem
import com.example.data.model.MarketplaceConstants
import com.example.data.model.Order
import com.example.data.model.PaymentRecord
import com.example.data.model.Product
import com.example.data.model.Shop
import com.example.data.model.UserProfile
import com.example.ui.components.StatusPill
import java.util.concurrent.TimeUnit

@Composable
fun SuperAdminPanelScreen(
    allShops: List<Shop>,
    allUsers: List<UserProfile>,
    allProducts: List<Product>,
    allOrders: List<Order>,
    allPayments: List<PaymentRecord>,
    categories: List<CategoryItem>,
    onSeedCatalog: () -> Unit,
    onCreateShopAdmin: (Shop) -> Unit,
    onUpdateShopStatus: (Shop, String, Boolean) -> Unit,
    onUpdateOrderStatus: (Order, String) -> Unit,
    onUpdatePaymentStatus: (String, String) -> Unit,
    onSaveCategory: (String, String, String, Long) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onUpdateUserRole: (String, String, Boolean) -> Unit,
    onBroadcastPromo: (String, String) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateShop by remember { mutableStateOf(false) }
    var showAddCategory by remember { mutableStateOf(false) }
    var showPromoDialog by remember { mutableStateOf(false) }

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
        allOrders.filter { it.status !in listOf("Cancelled", "Refunded") }.sumOf { it.finalAmount }
    }
    val pendingOrders = remember(allOrders) {
        allOrders.count { it.status !in listOf("Delivered", "Cancelled", "Refunded") }
    }
    val completedOrders = remember(allOrders) {
        allOrders.count { it.status == "Delivered" }
    }
    val cancelledOrders = remember(allOrders) {
        allOrders.count { it.status == "Cancelled" }
    }
    val pendingPaymentsTotal = remember(allPayments) {
        allPayments.filter { it.status == "pending" }.sumOf { it.amount }
    }
    val shopkeeperCount = remember(allShops, allUsers) {
        maxOf(
            allShops.map { it.ownerId }.filter { it != "unclaimed" }.distinct().size,
            allUsers.count { it.role == "shopkeeper" }
        )
    }
    val customerCount = remember(allUsers) { allUsers.count { it.role == "customer" } }

    Scaffold(
        floatingActionButton = {
            when (selectedTab) {
                1 -> FloatingActionButton(onClick = { showCreateShop = true }) {
                    Icon(Icons.Filled.Add, contentDescription = "Add Shop")
                }
                3 -> FloatingActionButton(onClick = { showAddCategory = true }) {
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
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Analytics") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Shops (${allShops.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Orders (${allOrders.size})") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("More") })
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onSeedCatalog,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Seed Stores")
                                }
                                OutlinedButton(
                                    onClick = { showPromoDialog = true },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Broadcast")
                                }
                            }
                        }

                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiSmallCard("Total Shops", allShops.size.toString(), Modifier.weight(1f))
                                KpiSmallCard("Shopkeepers", shopkeeperCount.toString(), Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiSmallCard("Customers", customerCount.toString(), Modifier.weight(1f))
                                KpiSmallCard("Products", allProducts.size.toString(), Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiSmallCard("Total Sales", BillingCalculator.formatInr(totalSales), Modifier.weight(1f))
                                KpiSmallCard("Total Orders", allOrders.size.toString(), Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KpiSmallCard("Pending Orders", pendingOrders.toString(), Modifier.weight(1f))
                                KpiSmallCard("Completed", completedOrders.toString(), Modifier.weight(1f))
                            }
                        }

                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Order & Revenue Breakdown", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                    Text("Daily Orders: $dailyOrders • Weekly: $weeklyOrders • Monthly: $monthlyOrders", style = MaterialTheme.typography.bodySmall)
                                    Text("Pending Payments: ${BillingCalculator.formatInr(pendingPaymentsTotal)} • Cancelled Orders: $cancelledOrders", style = MaterialTheme.typography.bodySmall)
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    Text("Shop-Wise Sales", style = MaterialTheme.typography.titleSmall)
                                    val byShop = allOrders
                                        .filter { it.status !in listOf("Cancelled", "Refunded") }
                                        .groupBy { it.shopName }
                                    if (byShop.isEmpty()) {
                                        Text("No completed or active sales recorded yet.", style = MaterialTheme.typography.bodySmall)
                                    } else {
                                        byShop.forEach { (shopName, shopOrders) ->
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("$shopName (${shopOrders.size})", style = MaterialTheme.typography.bodySmall)
                                                Text(
                                                    BillingCalculator.formatInr(shopOrders.sumOf { it.finalAmount }),
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    OutlinedButton(
                                        onClick = {
                                            val report = buildString {
                                                appendLine("MAJHUWA MART ADMIN REPORT")
                                                appendLine("Total Shops: ${allShops.size}, Shopkeepers: $shopkeeperCount, Customers: $customerCount, Products: ${allProducts.size}")
                                                appendLine("Orders: ${allOrders.size} (Daily: $dailyOrders, Weekly: $weeklyOrders, Monthly: $monthlyOrders)")
                                                appendLine("Pending: $pendingOrders, Completed: $completedOrders, Cancelled: $cancelledOrders")
                                                appendLine("Total Sales: ${BillingCalculator.formatInr(totalSales)}, Pending Payments: ${BillingCalculator.formatInr(pendingPaymentsTotal)}")
                                                appendLine("")
                                                appendLine("orderNumber,shopName,customerName,status,paymentMethod,finalAmount")
                                                allOrders.forEach { o ->
                                                    appendLine("${o.orderNumber},\"${o.shopName}\",\"${o.customerName}\",${o.status},${o.paymentMethod},${o.finalAmount}")
                                                }
                                            }
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/csv"
                                                putExtra(Intent.EXTRA_SUBJECT, "Majhuwa Mart Revenue Report")
                                                putExtra(Intent.EXTRA_TEXT, report)
                                            }
                                            context.startActivity(Intent.createChooser(share, "Export Marketplace Report"))
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Export Sales & Orders Report (CSV)")
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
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

                2 -> {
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
                                        listOf("Order Confirmed", "Preparing", "Out for Delivery", "Delivered", "Cancelled", "Refunded").forEach { st ->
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

                3 -> {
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
                                        listOf("customer", "shopkeeper", "admin").forEach { r ->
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
