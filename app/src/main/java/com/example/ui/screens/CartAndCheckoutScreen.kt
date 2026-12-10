package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import com.example.data.model.BillingCalculator
import com.example.data.model.DeliveryAddress
import com.example.data.model.MarketplaceConstants
import com.example.data.model.MultiShopBillingSummary
import com.example.data.model.Order
import com.example.data.model.UserProfile
import com.example.data.model.WhatsAppLog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusPill
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.OnGoldContainer
import com.example.ui.theme.StatusSuccess
import java.net.URLEncoder
import java.util.UUID

@Composable
fun CartAndCheckoutScreen(
    billingSummary: MultiShopBillingSummary,
    addresses: List<DeliveryAddress>,
    userProfile: UserProfile?,
    whatsappLogs: List<WhatsAppLog> = emptyList(),
    isBusy: Boolean,
    onUpdateCartQty: (String, Long) -> Unit,
    onSaveAddress: (DeliveryAddress) -> Unit,
    onPlaceOrder: (
        customerName: String,
        customerPhone: String,
        addressText: String,
        city: String,
        deliveryInstructions: String,
        paymentMethod: String,
        transactionRef: String,
        checkoutIdempotencyKey: String,
        onSuccess: (List<Order>) -> Unit
    ) -> Unit,
    onExploreShops: () -> Unit,
    onViewOrders: () -> Unit
) {
    val context = LocalContext.current
    var selectedAddressId by remember(addresses) {
        mutableStateOf(addresses.firstOrNull { it.defaultAddress }?.id ?: addresses.firstOrNull()?.id ?: "")
    }
    var customPhone by remember(userProfile) {
        mutableStateOf(userProfile?.phone.orEmpty().ifBlank { "9876543210" })
    }
    var customAddress by remember(userProfile) {
        mutableStateOf("Ward 4, Near Bazar Chowk, ${userProfile?.locationCity ?: "Majhuwa"}")
    }
    var deliveryInstructions by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf("COD") }
    var paymentRef by remember { mutableStateOf("") }
    var showAddAddressDialog by remember { mutableStateOf(false) }
    var confirmedOrders by remember { mutableStateOf<List<Order>?>(null) }

    val checkoutIdempotencyKey = remember(billingSummary.shopBills) {
        "chk_${UUID.randomUUID().toString().replace("-", "").take(12)}"
    }

    val selectedAddress = addresses.firstOrNull { it.id == selectedAddressId }

    // Order Confirmation Celebration View with WhatsApp Dispatch
    val placed = confirmedOrders
    if (placed != null) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = "Order Confirmed",
                            tint = StatusSuccess,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Order(s) Confirmed!",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "${placed.size} shop-specific order(s) saved & routed to each shopkeeper.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            items(placed, key = { it.id }) { order ->
                val groupLog = whatsappLogs.firstOrNull { it.orderId == order.id && it.destinationType == "group" }
                val personalLog = whatsappLogs.firstOrNull { it.orderId == order.id && it.destinationType == "personal" }
                val groupStatus = groupLog?.status ?: order.whatsappGroupDeliveryStatus
                val personalStatus = personalLog?.status ?: order.whatsappPersonalDeliveryStatus
                val formattedInvoice = BillingCalculator.formatWhatsAppOrderMessage(order)

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(order.shopName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Text(order.orderNumber, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(order.itemsPreview, style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "Total: ${BillingCalculator.formatInr(order.finalAmount)} • ${order.paymentMethod}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        HorizontalDivider()
                        Text(
                            "Dual WhatsApp Notification Status",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Group, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(6.dp))
                                Text("Shopkeeper Group", style = MaterialTheme.typography.bodySmall)
                            }
                            StatusPill(status = groupStatus)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(6.dp))
                                Text("Personal Business", style = MaterialTheme.typography.bodySmall)
                            }
                            StatusPill(status = personalStatus)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (order.shopWhatsapp.isNotBlank()) {
                                Button(
                                    onClick = {
                                        val msg = URLEncoder.encode(formattedInvoice, "UTF-8")
                                        val digits = BillingCalculator.formatE164PhoneDigits("+91", order.shopWhatsapp)
                                        val uri = Uri.parse("https://wa.me/$digits?text=$msg")
                                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Shop WhatsApp")
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, formattedInvoice)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Order to WhatsApp Group"))
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share Group")
                            }
                        }
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            confirmedOrders = null
                            onExploreShops()
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Continue Shopping")
                    }
                    Button(
                        onClick = {
                            confirmedOrders = null
                            onViewOrders()
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Track Orders")
                    }
                }
            }
        }
        return
    }

    if (billingSummary.shopBills.isEmpty()) {
        EmptyStateView(
            title = "Your Multi-Shop Cart is Empty",
            subtitle = "Add groceries, produce, or essentials from any local outlet. Items are automatically organized by shop.",
            actionLabel = "Browse Local Shops",
            onAction = onExploreShops,
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Multi-Shop Cart (${billingSummary.totalItemCount} items)",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                )
                Surface(color = GoldContainer, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = "${billingSummary.shopBills.size} Shop(s)",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = OnGoldContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            if (billingSummary.shopBills.size > 1) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Your cart includes ${billingSummary.shopBills.size} outlets. Checkout automatically generates a separate order and Dual WhatsApp dispatch for each shopkeeper.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Shop-Grouped Cart Sections with Automatic Subtotals
        items(billingSummary.shopBills, key = { it.shopId }) { bill ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = bill.shopName,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = bill.estimatedDeliveryText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    HorizontalDivider()

                    bill.items.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MarketplaceImage(
                                imageKeyOrUrl = item.productImageKey,
                                contentDescription = item.productName,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.productName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${BillingCalculator.formatInr(item.sellingPrice)} / ${item.unit}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onUpdateCartQty(item.id, item.quantity - 1) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Filled.Remove, contentDescription = "Decrease", modifier = Modifier.size(16.dp))
                                }
                                Text(
                                    text = item.quantity.toString(),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                IconButton(
                                    onClick = { onUpdateCartQty(item.id, item.quantity + 1) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Increase", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    InvoiceRow("Shop Subtotal", BillingCalculator.formatInr(bill.itemsSubtotal))
                    if (bill.discountTotal > 0.0) {
                        InvoiceRow("MRP Savings", "-${BillingCalculator.formatInr(bill.discountTotal)}", highlight = StatusSuccess)
                    }
                    InvoiceRow(
                        "Delivery Charge",
                        if (bill.deliveryCharge == 0.0) "FREE" else BillingCalculator.formatInr(bill.deliveryCharge)
                    )
                    InvoiceRow("Estimated Tax (5% GST)", BillingCalculator.formatInr(bill.taxAmount))
                    InvoiceRow(
                        "Shop Order Total",
                        BillingCalculator.formatInr(bill.finalAmount),
                        bold = true
                    )
                }
            }
        }

        // Delivery Address & Contact
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Delivery Details", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        TextButton(onClick = { showAddAddressDialog = true }) {
                            Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New Address")
                        }
                    }

                    if (addresses.isNotEmpty()) {
                        addresses.forEach { addr ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedAddressId == addr.id,
                                    onClick = { selectedAddressId = addr.id }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${addr.label} • ${addr.recipientName}", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${addr.streetLine}, ${addr.city} - ${addr.pincode} (${addr.phone})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = customPhone,
                            onValueChange = { customPhone = it },
                            label = { Text("Mobile Number") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = customAddress,
                            onValueChange = { customAddress = it },
                            label = { Text("Full Delivery Address") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = deliveryInstructions,
                        onValueChange = { deliveryInstructions = it },
                        label = { Text("Delivery Instructions (Optional)") },
                        placeholder = { Text("e.g. Ring bell twice, call on arrival") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("delivery_instructions_input")
                    )
                }
            }
        }

        // Payment Method Selector
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Payment, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Payment Method", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MarketplaceConstants.PAYMENT_METHODS.forEach { method ->
                            FilterChip(
                                selected = paymentMethod == method,
                                onClick = { paymentMethod = method },
                                label = {
                                    Text(
                                        when (method) {
                                            "COD" -> "Cash on Delivery"
                                            "UPI" -> "UPI Pay"
                                            else -> "Online Gateway"
                                        }
                                    )
                                }
                            )
                        }
                    }
                    if (paymentMethod == "UPI") {
                        OutlinedButton(
                            onClick = {
                                val upiUri = Uri.parse(
                                    "upi://pay?pa=majhuwamart@upi&pn=Majhuwa%20Mart&am=${billingSummary.grandPayable}&cu=INR&tn=MajhuwaMartOrder"
                                )
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, upiUri))
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Launch Installed UPI App (₹${billingSummary.grandPayable.toInt()})")
                        }
                        OutlinedTextField(
                            value = paymentRef,
                            onValueChange = { paymentRef = it },
                            label = { Text("UPI Transaction / UTR Reference (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (paymentMethod == "ONLINE") {
                        Text(
                            text = "Online gateway payments (Razorpay) are verified server-side upon merchant onboarding.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = paymentRef,
                            onValueChange = { paymentRef = it },
                            label = { Text("Payment Reference ID (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Combined Final Invoice & Place Order
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Combined Checkout Invoice",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    InvoiceRow("Combined Items Subtotal", BillingCalculator.formatInr(billingSummary.grandSubtotal))
                    InvoiceRow("Total Savings", "-${BillingCalculator.formatInr(billingSummary.grandDiscount)}", highlight = StatusSuccess)
                    InvoiceRow("Combined Delivery Fees", BillingCalculator.formatInr(billingSummary.grandDelivery))
                    InvoiceRow("Applicable Taxes (GST)", BillingCalculator.formatInr(billingSummary.grandTax))
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    InvoiceRow("Final Payable Amount", BillingCalculator.formatInr(billingSummary.grandPayable), bold = true)

                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            val name = selectedAddress?.recipientName
                                ?: userProfile?.fullName?.ifBlank { null }
                                ?: "Majhuwa Customer"
                            val phone = selectedAddress?.phone ?: customPhone
                            val addrText = if (selectedAddress != null) {
                                "${selectedAddress.streetLine}${if (selectedAddress.landmark.isNotBlank()) ", ${selectedAddress.landmark}" else ""} (${selectedAddress.pincode})"
                            } else {
                                customAddress
                            }
                            val city = selectedAddress?.city ?: userProfile?.locationCity ?: "Majhuwa"
                            onPlaceOrder(
                                name,
                                phone,
                                addrText,
                                city,
                                deliveryInstructions.trim(),
                                paymentMethod,
                                paymentRef,
                                checkoutIdempotencyKey
                            ) { created ->
                                confirmedOrders = created
                            }
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("confirm_order_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = "Confirm & Place ${billingSummary.shopBills.size} Order(s) • ${BillingCalculator.formatInr(billingSummary.grandPayable)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddAddressDialog) {
        AddAddressDialog(
            defaultName = userProfile?.fullName.orEmpty(),
            defaultPhone = userProfile?.phone.orEmpty(),
            defaultCity = userProfile?.locationCity.orEmpty().ifBlank { "Majhuwa" },
            onDismiss = { showAddAddressDialog = false },
            onSave = { addr ->
                onSaveAddress(addr)
                showAddAddressDialog = false
            }
        )
    }
}

@Composable
private fun InvoiceRow(
    label: String,
    value: String,
    bold: Boolean = false,
    highlight: androidx.compose.ui.graphics.Color? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium
        )
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium,
            color = highlight ?: if (bold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun AddAddressDialog(
    defaultName: String,
    defaultPhone: String,
    defaultCity: String,
    onDismiss: () -> Unit,
    onSave: (DeliveryAddress) -> Unit
) {
    var label by remember { mutableStateOf("Home") }
    var name by remember { mutableStateOf(defaultName) }
    var phone by remember { mutableStateOf(defaultPhone) }
    var street by remember { mutableStateOf("") }
    var landmark by remember { mutableStateOf("") }
    var city by remember { mutableStateOf(defaultCity) }
    var pincode by remember { mutableStateOf("845401") }
    var makeDefault by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Delivery Address") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Home", "Work", "Other").forEach { tag ->
                        FilterChip(selected = label == tag, onClick = { label = tag }, label = { Text(tag) })
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Recipient Name") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Mobile Number") }, singleLine = true)
                OutlinedTextField(value = street, onValueChange = { street = it }, label = { Text("House / Street / Locality") })
                OutlinedTextField(value = landmark, onValueChange = { landmark = it }, label = { Text("Landmark (Optional)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = pincode, onValueChange = { pincode = it }, label = { Text("PIN") }, modifier = Modifier.weight(0.8f), singleLine = true)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = makeDefault, onCheckedChange = { makeDefault = it })
                    Text("Set as default delivery address", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && phone.isNotBlank() && street.isNotBlank()) {
                        onSave(
                            DeliveryAddress(
                                label = label,
                                recipientName = name,
                                phone = phone,
                                streetLine = street,
                                landmark = landmark,
                                city = city,
                                pincode = pincode,
                                defaultAddress = makeDefault
                            )
                        )
                    }
                }
            ) {
                Text("Save Address")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
