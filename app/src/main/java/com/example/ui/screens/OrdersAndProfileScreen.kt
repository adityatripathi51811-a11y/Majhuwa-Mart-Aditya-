package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firebase.MarketplaceImage
import com.example.data.firebase.persistPickedPhotoLocally
import com.example.data.model.BillingCalculator
import com.example.data.model.DeliveryAddress
import com.example.data.model.MarketplaceConstants
import com.example.data.model.Order
import com.example.data.model.OrderItem
import com.example.data.model.PaymentRecord
import com.example.data.model.Shop
import com.example.data.model.ShopkeeperAccount
import com.example.data.model.UserProfile
import com.example.data.model.WhatsAppLog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusPill
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.OnGoldContainer
import java.net.URLEncoder

@Composable
fun CustomerOrdersScreen(
    orders: List<Order>,
    whatsappLogs: List<WhatsAppLog> = emptyList(),
    onLoadOrderItems: suspend (String) -> List<OrderItem>,
    onCancelOrder: (Order) -> Unit,
    onRequestRefund: (Order) -> Unit,
    onExploreShops: () -> Unit
) {
    val context = LocalContext.current

    if (orders.isEmpty()) {
        EmptyStateView(
            title = "No Orders Yet",
            subtitle = "Once you place an order from any local store, real-time tracking and invoices appear here.",
            actionLabel = "Explore Shops",
            onAction = onExploreShops,
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "My Orders (${orders.size})",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
            )
        }

        items(orders, key = { it.id }) { order ->
            var expanded by remember(order.id) { mutableStateOf(false) }
            var lineItems by remember(order.id) { mutableStateOf<List<OrderItem>>(emptyList()) }

            LaunchedEffect(expanded) {
                if (expanded && lineItems.isEmpty()) {
                    lineItems = onLoadOrderItems(order.id)
                }
            }

            Card(
                onClick = { expanded = !expanded },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth().testTag("order_card_${order.id}")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(order.shopName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Text(
                                "${order.orderNumber} • ${order.itemCount} item(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(status = order.status)
                    }

                    Text(order.itemsPreview, style = MaterialTheme.typography.bodySmall)

                    // Visual Order Progress Bar
                    val progress = orderStatusProgress(order.status)
                    if (progress >= 0f) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${BillingCalculator.formatInr(order.finalAmount)} • ${order.paymentMethod} (${order.paymentStatus})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (expanded) "Hide Details ▲" else "Details ▼",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (expanded) {
                        HorizontalDivider()
                        if (lineItems.isNotEmpty()) {
                            lineItems.forEach { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${item.productName} (${item.unit}) x${item.quantity}", style = MaterialTheme.typography.bodySmall)
                                    Text(BillingCalculator.formatInr(item.lineTotal), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            HorizontalDivider()
                        }
                        Text("Address: ${order.deliveryAddressText}, ${order.deliveryCity}", style = MaterialTheme.typography.bodySmall)
                        if (order.deliveryInstructions.isNotBlank()) {
                            Text(
                                "Instructions: ${order.deliveryInstructions}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            "Subtotal ${BillingCalculator.formatInr(order.itemsSubtotal)} + Delivery ${BillingCalculator.formatInr(order.deliveryCharge)} + Tax ${BillingCalculator.formatInr(order.taxAmount)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                            Text("WA Group:", style = MaterialTheme.typography.labelSmall)
                            StatusPill(status = groupStatus)
                            Spacer(Modifier.width(4.dp))
                            Text("Personal:", style = MaterialTheme.typography.labelSmall)
                            StatusPill(status = personalStatus)
                        }
                        if (order.deliveryPartnerName.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Delivery Partner: ${order.deliveryPartnerName} (${order.deliveryPartnerPhone})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (order.shopWhatsapp.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        val msg = URLEncoder.encode(BillingCalculator.formatWhatsAppOrderMessage(order, lineItems), "UTF-8")
                                        val digits = BillingCalculator.formatE164PhoneDigits("+91", order.shopWhatsapp)
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits?text=$msg")))
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("WhatsApp")
                                }
                            }
                            if (order.status in MarketplaceConstants.CUSTOMER_CANCELLABLE_STATUSES) {
                                OutlinedButton(
                                    onClick = { onCancelOrder(order) },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Cancel Order")
                                }
                            } else if (order.status == "Delivered") {
                                OutlinedButton(
                                    onClick = { onRequestRefund(order) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Request Refund")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun orderStatusProgress(status: String): Float = when (status) {
    "New", "Order Placed" -> 0.15f
    "Confirmed", "Order Confirmed", "Order Accepted" -> 0.35f
    "Processing", "Preparing" -> 0.55f
    "Ready", "Ready for Pickup" -> 0.75f
    "Out for Delivery" -> 0.90f
    "Delivered" -> 1.0f
    else -> -1f
}

@Composable
fun CustomerProfileScreen(
    userProfile: UserProfile?,
    addresses: List<DeliveryAddress>,
    payments: List<PaymentRecord>,
    invitedShops: List<Shop>,
    invitedShopkeepers: List<ShopkeeperAccount> = emptyList(),
    hasShop: Boolean,
    isAdmin: Boolean,
    onUpdateProfile: (String, String, String, String?) -> Unit,
    onSaveAddress: (DeliveryAddress) -> Unit,
    onDeleteAddress: (String) -> Unit,
    onClaimShop: (Shop) -> Unit,
    onClaimShopkeeperWithCredentials: (ShopkeeperAccount, String, String, String, () -> Unit) -> Unit = { _, _, _, _, _ -> },
    onOpenShopStudio: () -> Unit,
    onOpenAdminConsole: () -> Unit,
    onOpenWebsite: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var showEditProfile by remember { mutableStateOf(false) }
    var showAddAddress by remember { mutableStateOf(false) }
    var claimingShopkeeper by remember { mutableStateOf<ShopkeeperAccount?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // User Identity Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MarketplaceImage(
                        imageKeyOrUrl = userProfile?.photoUrl,
                        contentDescription = "Profile photo",
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userProfile?.fullName?.ifBlank { "Majhuwa User" } ?: "Majhuwa User",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = userProfile?.email.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${userProfile?.phone?.ifBlank { "Add phone number" } ?: "Add phone"} • ${userProfile?.locationCity ?: "Majhuwa"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { showEditProfile = true }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit profile")
                    }
                }
            }
        }

        // Owner-Provisioned Shopkeeper Credential Invitation Banner
        items(invitedShopkeepers, key = { "inv_sk_${it.shopkeeperId}" }) { sk ->
            Card(
                colors = CardDefaults.cardColors(containerColor = GoldContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Owner Authorized Your Outlet: ${sk.shopName}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = OnGoldContainer
                    )
                    Text(
                        "Login ID: ${sk.loginId} • Outlet: ${sk.outletUrl}. Verify your temporary password to activate.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OnGoldContainer
                    )
                    Button(onClick = { claimingShopkeeper = sk }) {
                        Text("Verify Credentials & Activate Outlet")
                    }
                }
            }
        }

        // Legacy Invited Shopkeeper Claim Banner
        items(invitedShops.filter { s -> invitedShopkeepers.none { it.outletId == s.id } }, key = { "inv_${it.id}" }) { invited ->
            Card(
                colors = CardDefaults.cardColors(containerColor = GoldContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "You're Invited to Manage ${invited.shopName}!",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = OnGoldContainer
                    )
                    Text(
                        "Owner pre-created your outlet (${invited.outletUrl}). Activate your Shopkeeper Studio now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = OnGoldContainer
                    )
                    Button(onClick = { onClaimShop(invited) }) {
                        Text("Activate & Claim Outlet")
                    }
                }
            }
        }

        // Role Quick Entry Cards
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Marketplace Partner & Owner Access", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    if (!hasShop && invitedShopkeepers.isEmpty() && invitedShops.isEmpty() && !isAdmin) {
                        Text(
                            text = "New shopkeeper accounts and digital outlets are exclusively authorized by the Majhuwa Mart Owner.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (hasShop || invitedShops.isNotEmpty() || invitedShopkeepers.isNotEmpty()) {
                            Button(onClick = onOpenShopStudio, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Shop Studio")
                            }
                        }
                        if (isAdmin) {
                            Button(onClick = onOpenAdminConsole, modifier = Modifier.weight(1f)) {
                                Text("Owner Super Admin")
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenWebsite,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_website_button")
                    ) {
                        Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open Majhuwa Mart Website")
                    }
                }
            }
        }

        // Saved Delivery Addresses
        item {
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
                        Text("Saved Delivery Addresses (${addresses.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        TextButton(onClick = { showAddAddress = true }) {
                            Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                    if (addresses.isEmpty()) {
                        Text(
                            "No saved addresses yet. Add Home or Office for 1-tap checkout.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        addresses.forEach { addr ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("${addr.label} • ${addr.recipientName}", style = MaterialTheme.typography.titleSmall)
                                        if (addr.defaultAddress) {
                                            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(6.dp)) {
                                                Text(
                                                    "Default",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        "${addr.streetLine}, ${addr.city} - ${addr.pincode} • ${addr.phone}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDeleteAddress(addr.id) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete address")
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }

        // Payment Transactions
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Payment, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Recent Payments (${payments.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    }
                    if (payments.isEmpty()) {
                        Text(
                            "Your payment receipts and transaction history will appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        payments.take(6).forEach { p ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("${p.orderNumber} • ${p.shopName}", style = MaterialTheme.typography.titleSmall)
                                    Text("${p.method} • ${BillingCalculator.formatInr(p.amount)}", style = MaterialTheme.typography.bodySmall)
                                }
                                StatusPill(status = p.status)
                            }
                        }
                    }
                }
            }
        }

        // Sign Out
        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }

    if (showEditProfile) {
        var fullName by remember { mutableStateOf(userProfile?.fullName.orEmpty()) }
        var phone by remember { mutableStateOf(userProfile?.phone.orEmpty()) }
        var city by remember { mutableStateOf(userProfile?.locationCity.orEmpty().ifBlank { "Majhuwa Chowk" }) }
        var photoUrl by remember { mutableStateOf(userProfile?.photoUrl.orEmpty()) }

        val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
            if (uri != null) {
                persistPickedPhotoLocally(context, uri)?.let { photoUrl = it }
            }
        }

        AlertDialog(
            onDismissRequest = { showEditProfile = false },
            title = { Text("Edit Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Text("Choose Profile Photo")
                    }
                    OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Mobile Number") }, singleLine = true)
                    OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("Area / City") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (fullName.isNotBlank()) {
                        onUpdateProfile(fullName, phone, city, photoUrl.takeIf { it.isNotBlank() })
                        showEditProfile = false
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfile = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddAddress) {
        AddAddressDialog(
            defaultName = userProfile?.fullName.orEmpty(),
            defaultPhone = userProfile?.phone.orEmpty(),
            defaultCity = userProfile?.locationCity.orEmpty().ifBlank { "Majhuwa" },
            onDismiss = { showAddAddress = false },
            onSave = { addr ->
                onSaveAddress(addr)
                showAddAddress = false
            }
        )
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
}
