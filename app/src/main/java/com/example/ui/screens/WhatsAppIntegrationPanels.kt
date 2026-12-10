package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.BillingCalculator
import com.example.data.model.Shop
import com.example.data.model.WhatsAppLog
import com.example.ui.components.StatusPill
import java.net.URLEncoder

@Composable
fun ShopkeeperWhatsAppTab(
    shop: Shop,
    logs: List<WhatsAppLog>,
    onSaveDualWhatsApp: (Shop) -> Unit,
    onRetryLog: (WhatsAppLog) -> Unit
) {
    val context = LocalContext.current

    var countryCode by remember(shop.id, shop.whatsappCountryCode) {
        mutableStateOf(shop.whatsappCountryCode.ifBlank { "+91" })
    }
    var personalNumber by remember(shop.id, shop.whatsappNumber) {
        mutableStateOf(shop.whatsappNumber)
    }
    var wabaId by remember(shop.id, shop.whatsappBusinessAccountId) {
        mutableStateOf(shop.whatsappBusinessAccountId)
    }
    var phoneNumberId by remember(shop.id, shop.whatsappPhoneNumberId) {
        mutableStateOf(shop.whatsappPhoneNumberId)
    }
    var templateName by remember(shop.id, shop.whatsappTemplateName) {
        mutableStateOf(shop.whatsappTemplateName.ifBlank { "majhuwa_new_order_alert" })
    }

    var groupName by remember(shop.id, shop.whatsappGroupName) {
        mutableStateOf(shop.whatsappGroupName)
    }
    var groupId by remember(shop.id, shop.whatsappGroupId) {
        mutableStateOf(shop.whatsappGroupId)
    }
    var groupInviteLink by remember(shop.id, shop.whatsappGroupInviteLink) {
        mutableStateOf(shop.whatsappGroupInviteLink)
    }
    var groupEligible by remember(shop.id, shop.whatsappGroupEligible) {
        mutableStateOf(shop.whatsappGroupEligible)
    }

    val shopLogs = remember(logs, shop.id) { logs.filter { it.shopId == shop.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Dual WhatsApp Order Automation",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        "Confirmed orders trigger two independent delivery targets: (1) your Shopkeeper Order Group and (2) your Personal WhatsApp Business number. Failure or manual fallback on one destination never blocks the other.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // Destination 1: Shopkeeper WhatsApp Group
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("1. Shopkeeper WhatsApp Group", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        }
                        StatusPill(status = shop.whatsappGroupStatus)
                    }

                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = { Text("WhatsApp Group Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("wa_group_name_input")
                    )
                    OutlinedTextField(
                        value = groupId,
                        onValueChange = { groupId = it },
                        label = { Text("Meta WhatsApp Group ID (if API eligible)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = groupInviteLink,
                        onValueChange = { groupInviteLink = it },
                        label = { Text("Group Invite Link (Fallback Share)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Meta Groups API Eligible", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Enable only if your WABA has verified Meta Groups API access; otherwise manual share / invite link fallback is used.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = groupEligible, onCheckedChange = { groupEligible = it })
                    }

                    if (groupInviteLink.startsWith("https://chat.whatsapp.com/")) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(groupInviteLink)))
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Connected WhatsApp Group")
                        }
                    }
                }
            }
        }

        // Destination 2: Shopkeeper Personal WhatsApp Business
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("2. Personal WhatsApp Business", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        }
                        StatusPill(status = shop.whatsappPersonalStatus)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = countryCode,
                            onValueChange = { countryCode = it },
                            label = { Text("Code") },
                            singleLine = true,
                            modifier = Modifier.width(88.dp)
                        )
                        OutlinedTextField(
                            value = personalNumber,
                            onValueChange = { personalNumber = it },
                            label = { Text("Personal WhatsApp Business Number") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("wa_personal_number_input")
                        )
                    }
                    OutlinedTextField(
                        value = wabaId,
                        onValueChange = { wabaId = it },
                        label = { Text("WhatsApp Business Account ID (WABA ID)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phoneNumberId,
                        onValueChange = { phoneNumberId = it },
                        label = { Text("Meta Cloud API Phone Number ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = templateName,
                        onValueChange = { templateName = it },
                        label = { Text("Approved Cloud API Template Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            Button(
                onClick = {
                    onSaveDualWhatsApp(
                        shop.copy(
                            whatsappCountryCode = countryCode,
                            whatsappNumber = personalNumber,
                            whatsappBusinessAccountId = wabaId,
                            whatsappPhoneNumberId = phoneNumberId,
                            whatsappTemplateName = templateName,
                            whatsappGroupName = groupName,
                            whatsappGroupId = groupId,
                            whatsappGroupInviteLink = groupInviteLink,
                            whatsappGroupEligible = groupEligible
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_dual_whatsapp_button")
            ) {
                Text("Save Dual WhatsApp Configuration")
            }
        }

        item {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                "Recent WhatsApp Dispatch Logs (${shopLogs.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }

        if (shopLogs.isEmpty()) {
            item {
                Text(
                    "No order notification dispatches recorded yet for ${shop.shopName}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(shopLogs, key = { it.id }) { log ->
                WhatsAppLogCard(
                    log = log,
                    shop = shop,
                    onRetry = { onRetryLog(log) },
                    onManualSend = {
                        val previewText = log.messagePreview.ifBlank { "New Order ${log.orderNumber} at ${log.shopName}" }
                        if (log.destinationType == "personal") {
                            val digits = BillingCalculator.formatE164PhoneDigits(shop.whatsappCountryCode, log.recipientTarget)
                            if (digits.isNotBlank()) {
                                val uri = Uri.parse("https://wa.me/$digits?text=${URLEncoder.encode(previewText, "UTF-8")}")
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            }
                        } else {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, previewText)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Order to WhatsApp Group"))
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun AdminWhatsAppMonitoringTab(
    allShops: List<Shop>,
    allLogs: List<WhatsAppLog>,
    onRetryLog: (WhatsAppLog) -> Unit
) {
    val context = LocalContext.current
    var filterMode by remember { mutableStateOf("all") }

    val groupLogs = remember(allLogs) { allLogs.filter { it.destinationType == "group" } }
    val personalLogs = remember(allLogs) { allLogs.filter { it.destinationType == "personal" } }
    val groupOk = remember(groupLogs) { groupLogs.count { it.status in listOf("sent", "delivered", "read") } }
    val groupFallbackOrFail = remember(groupLogs) { groupLogs.count { it.status in listOf("failed", "fallback_manual_required") } }
    val personalOk = remember(personalLogs) { personalLogs.count { it.status in listOf("sent", "delivered", "read") } }
    val personalFail = remember(personalLogs) { personalLogs.count { it.status in listOf("failed", "fallback_manual_required") } }

    val visibleLogs = remember(allLogs, filterMode) {
        when (filterMode) {
            "group" -> allLogs.filter { it.destinationType == "group" }
            "personal" -> allLogs.filter { it.destinationType == "personal" }
            "issues" -> allLogs.filter { it.status in listOf("failed", "fallback_manual_required") }
            else -> allLogs
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                "Dual WhatsApp Automation Monitor",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiSmallCard("Group Sent / Delivered", "$groupOk / ${groupLogs.size}", Modifier.weight(1f))
                KpiSmallCard("Personal Sent / Delivered", "$personalOk / ${personalLogs.size}", Modifier.weight(1f))
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiSmallCard("Group Fallback / Failed", groupFallbackOrFail.toString(), Modifier.weight(1f))
                KpiSmallCard("Personal Fallback / Failed", personalFail.toString(), Modifier.weight(1f))
            }
        }

        item {
            Text("Per-Shop Dual WhatsApp Connection Status", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        }
        items(allShops, key = { "wa_shop_${it.id}" }) { shop ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(shop.shopName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Group: ${shop.whatsappGroupName.ifBlank { "Not set" }}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        StatusPill(status = shop.whatsappGroupStatus)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Personal: ${shop.whatsappCountryCode} ${shop.whatsappNumber.ifBlank { "Missing" }}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(status = shop.whatsappPersonalStatus)
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "all" to "All Logs (${allLogs.size})",
                    "group" to "Group (${groupLogs.size})",
                    "personal" to "Personal (${personalLogs.size})",
                    "issues" to "Fallbacks / Failed"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = filterMode == key,
                        onClick = { filterMode = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        items(visibleLogs, key = { "admin_log_${it.id}" }) { log ->
            val parentShop = allShops.firstOrNull { it.id == log.shopId }
            WhatsAppLogCard(
                log = log,
                shop = parentShop,
                onRetry = { onRetryLog(log) },
                onManualSend = {
                    val preview = log.messagePreview.ifBlank { "Order ${log.orderNumber} — ${log.shopName}" }
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, preview)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share Order Alert"))
                }
            )
        }
    }
}

@Composable
private fun WhatsAppLogCard(
    log: WhatsAppLog,
    shop: Shop?,
    onRetry: () -> Unit,
    onManualSend: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${log.orderNumber} • ${if (log.destinationType == "group") "Destination 1: Group" else "Destination 2: Personal"}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "${log.shopName} → ${log.recipientTarget}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(status = log.status)
            }
            Text(
                text = "Attempts: ${log.attemptCount}${if (log.providerMessageId.isNotBlank()) " • WAMID: ${log.providerMessageId.take(18)}…" else ""}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (log.errorMessage.isNotBlank()) {
                Text(
                    text = log.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (log.status in listOf("failed", "fallback_manual_required")) {
                    OutlinedButton(onClick = onRetry, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retry Queue")
                    }
                }
                TextButton(onClick = onManualSend, modifier = Modifier.weight(1f)) {
                    Icon(
                        if (log.destinationType == "group") Icons.Filled.Share else Icons.Filled.Chat,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (log.destinationType == "group") "Share to Group" else "Open WhatsApp")
                }
            }
        }
    }
}
