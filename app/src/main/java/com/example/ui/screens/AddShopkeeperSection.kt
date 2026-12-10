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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.firebase.ImageAssetKeys
import com.example.data.model.CategoryItem
import com.example.data.model.OtpDispatchResult
import com.example.data.model.ShopkeeperCreationResult
import com.example.data.security.SecurityAuthHelper
import com.example.ui.components.ImagePickerSection
import com.example.ui.components.StatusPill

@Composable
fun AddShopkeeperModuleScreen(
    categories: List<CategoryItem>,
    isBusy: Boolean,
    otpDispatch: OtpDispatchResult?,
    verifiedChallengeId: String?,
    lastCreatedResult: ShopkeeperCreationResult?,
    onSendMobileOtp: (String) -> Unit,
    onVerifyMobileOtp: (String, String) -> Unit,
    onCreateShopkeeperAccount: (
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
    ) -> Unit,
    onClearCreatedResult: () -> Unit
) {
    val context = LocalContext.current
    var fullName by remember { mutableStateOf("") }
    var shopName by remember { mutableStateOf("") }
    var mobileNumber by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var shopAddress by remember { mutableStateOf("") }
    var shopCategory by remember { mutableStateOf(categories.firstOrNull()?.name ?: "Grocery") }
    var profilePhotoUrl by remember { mutableStateOf(ImageAssetKeys.KIRANA_BANNER) }
    var coverPhotoUrl by remember { mutableStateOf(ImageAssetKeys.HERO_MARKETPLACE) }
    var loginId by remember { mutableStateOf(SecurityAuthHelper.generateShopkeeperLoginId("STORE")) }
    var temporaryPassword by remember { mutableStateOf(SecurityAuthHelper.generateTemporaryPassword()) }
    var accountStatus by remember { mutableStateOf("active") }

    val normalizedMobile = remember(mobileNumber) { SecurityAuthHelper.normalizeMobileDigits(mobileNumber) }
    val mobileVerified = verifiedChallengeId != null &&
        otpDispatch?.purpose == "SHOPKEEPER_VERIFICATION" &&
        otpDispatch.targetMobile == normalizedMobile
    val tempPwCheck = remember(temporaryPassword) { SecurityAuthHelper.validateStrongPassword(temporaryPassword) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "ADD NEW SHOPKEEPER",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "Owner-Exclusive Provisioning: Automatically creates the verified Shopkeeper Account, unique Shopkeeper ID, independent Outlet ID in ONLINE OUTLETS, and salted temporary credentials.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Shopkeeper & Outlet Identity", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Shopkeeper Full Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sk_full_name_input")
                    )

                    OutlinedTextField(
                        value = shopName,
                        onValueChange = { next ->
                            shopName = next
                            if (loginId.startsWith("MM-SK-STORE") || loginId.isBlank()) {
                                loginId = SecurityAuthHelper.generateShopkeeperLoginId(next)
                            }
                        },
                        label = { Text("Shop Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sk_shop_name_input")
                    )

                    OutlinedTextField(
                        value = mobileNumber,
                        onValueChange = { mobileNumber = it },
                        label = { Text("Registered Mobile Number *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        trailingIcon = {
                            if (mobileVerified) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = "Mobile Verified", tint = MaterialTheme.colorScheme.primary)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("sk_mobile_input")
                    )

                    Button(
                        onClick = { onSendMobileOtp(mobileNumber) },
                        enabled = !isBusy && SecurityAuthHelper.isValidMobileNumber(mobileNumber),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("verify_mobile_number_button")
                    ) {
                        Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (mobileVerified) "MOBILE VERIFIED" else "VERIFY MOBILE NUMBER")
                    }

                    if (otpDispatch != null && otpDispatch.purpose == "SHOPKEEPER_VERIFICATION" && !mobileVerified) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Mobile OTP Challenge (${otpDispatch.targetMobile}) preview code: ${otpDispatch.previewDeliveryCode}",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = otpCode,
                                onValueChange = { if (it.length <= 6) otpCode = it },
                                label = { Text("Mobile OTP Verification *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("sk_otp_input")
                            )
                            Button(
                                onClick = { onVerifyMobileOtp(otpDispatch.challengeId, otpCode) },
                                enabled = !isBusy && otpCode.length == 6,
                                modifier = Modifier.testTag("sk_confirm_otp_button")
                            ) {
                                Text("Confirm OTP")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email Address (Shopkeeper Gmail to claim) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sk_email_input")
                    )

                    OutlinedTextField(
                        value = shopAddress,
                        onValueChange = { shopAddress = it },
                        label = { Text("Shop Address *") },
                        modifier = Modifier.fillMaxWidth().testTag("sk_address_input")
                    )

                    Text("Shop Category", style = MaterialTheme.typography.labelLarge)
                    val categoryNames = remember(categories) {
                        categories.map { it.name }.ifEmpty {
                            listOf("Grocery", "Fruits & Vegetables", "Dairy Products", "Household Items", "Bakery", "Medical Supplies")
                        }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categoryNames.forEach { cat ->
                            FilterChip(
                                selected = shopCategory == cat,
                                onClick = { shopCategory = cat },
                                label = { Text(cat) }
                            )
                        }
                    }

                    ImagePickerSection(
                        label = "Shop Profile Photo",
                        selectedValue = profilePhotoUrl,
                        onValueSelected = { profilePhotoUrl = it }
                    )
                    ImagePickerSection(
                        label = "Shop Cover Photo",
                        selectedValue = coverPhotoUrl,
                        onValueSelected = { coverPhotoUrl = it }
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Login Credentials & Account Status", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))

                    OutlinedTextField(
                        value = loginId,
                        onValueChange = { loginId = it },
                        label = { Text("Login ID *") },
                        leadingIcon = { Icon(Icons.Filled.Badge, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { loginId = SecurityAuthHelper.generateShopkeeperLoginId(shopName) }) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Regenerate Login ID")
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sk_login_id_input")
                    )

                    OutlinedTextField(
                        value = temporaryPassword,
                        onValueChange = { temporaryPassword = it },
                        label = { Text("Temporary Password (Stored Salted PBKDF2) *") },
                        leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { temporaryPassword = SecurityAuthHelper.generateTemporaryPassword() }) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Generate Strong Temp Password")
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sk_temp_password_input")
                    )
                    Text(
                        text = tempPwCheck.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (tempPwCheck.valid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )

                    Text("Account Status", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("active", "pending", "suspended").forEach { st ->
                            FilterChip(
                                selected = accountStatus == st,
                                onClick = { accountStatus = st },
                                label = { Text(st.replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = {
                            onCreateShopkeeperAccount(
                                fullName,
                                shopName,
                                mobileNumber,
                                verifiedChallengeId.orEmpty(),
                                email,
                                shopAddress,
                                shopCategory,
                                profilePhotoUrl,
                                coverPhotoUrl,
                                loginId,
                                temporaryPassword,
                                accountStatus
                            )
                        },
                        enabled = !isBusy &&
                            fullName.isNotBlank() &&
                            shopName.isNotBlank() &&
                            mobileVerified &&
                            shopAddress.isNotBlank() &&
                            loginId.isNotBlank() &&
                            tempPwCheck.valid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("create_shopkeeper_account_button")
                    ) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("CREATE SHOPKEEPER ACCOUNT")
                    }
                }
            }
        }
    }

    if (lastCreatedResult != null) {
        AlertDialog(
            onDismissRequest = onClearCreatedResult,
            title = { Text("Shopkeeper & Outlet Activated!") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(status = "approved")
                    Text("Shopkeeper ID: ${lastCreatedResult.shopkeeperId}", style = MaterialTheme.typography.bodySmall)
                    Text("Outlet ID: ${lastCreatedResult.outletId}", style = MaterialTheme.typography.bodySmall)
                    Text("Outlet URL: ${lastCreatedResult.outletUrl}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    Text("Login ID: ${lastCreatedResult.loginId}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text("Temporary Password: ${lastCreatedResult.temporaryPassword}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text(
                        text = "The password above is shown once for onboarding and stored only as a salted PBKDF2 hash. The shopkeeper must set a new password upon claiming their outlet.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val msg = "Welcome to Majhuwa Mart!\nOutlet URL: ${lastCreatedResult.outletUrl}\nShopkeeper ID: ${lastCreatedResult.shopkeeperId}\nLogin ID: ${lastCreatedResult.loginId}\nTemporary Password: ${lastCreatedResult.temporaryPassword}"
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Majhuwa Mart Shopkeeper Credentials")
                            putExtra(Intent.EXTRA_TEXT, msg)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Shopkeeper Onboarding"))
                    }
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share Credentials")
                }
            },
            dismissButton = {
                TextButton(onClick = onClearCreatedResult) { Text("Done") }
            }
        )
    }
}
