package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.OtpDispatchResult
import com.example.data.model.OwnerAccount
import com.example.data.security.SecurityAuthHelper
import com.example.ui.components.StatusPill

@Composable
fun OwnerSignupActivationScreen(
    ownerEmail: String,
    defaultFullName: String,
    defaultMobile: String,
    isBusy: Boolean,
    otpDispatch: OtpDispatchResult?,
    verifiedChallengeId: String?,
    onSendOtp: (String) -> Unit,
    onVerifyOtp: (String, String) -> Unit,
    onActivateOwner: (
        fullName: String,
        mobile: String,
        email: String,
        password: String,
        confirmPassword: String,
        termsAccepted: Boolean,
        verifiedChallengeId: String
    ) -> Unit
) {
    var fullName by remember(defaultFullName) { mutableStateOf(defaultFullName) }
    var mobile by remember(defaultMobile) { mutableStateOf(defaultMobile) }
    var otpCode by remember { mutableStateOf("") }
    var email by remember(ownerEmail) { mutableStateOf(ownerEmail) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var termsAccepted by remember { mutableStateOf(false) }

    val pwValidation = remember(password) { SecurityAuthHelper.validateStrongPassword(password) }
    val normalizedMobile = remember(mobile) { SecurityAuthHelper.normalizeMobileDigits(mobile) }
    val mobileVerified = verifiedChallengeId != null &&
        otpDispatch?.purpose == "OWNER_ACTIVATION" &&
        otpDispatch.targetMobile == normalizedMobile

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "OWNER SUPER ADMIN ACTIVATION",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "Single-Owner Authorization System: Only the original verified owner ($ownerEmail) can activate this panel. Public users and ordinary shopkeepers are strictly blocked.",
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
                    Text("Step 1–4: Owner Identity & Mobile OTP", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("1. Owner Full Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("owner_full_name_input")
                    )

                    OutlinedTextField(
                        value = mobile,
                        onValueChange = { mobile = it },
                        label = { Text("2. Registered Mobile Number *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        trailingIcon = {
                            if (mobileVerified) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = "Verified", tint = MaterialTheme.colorScheme.primary)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("owner_mobile_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { onSendOtp(mobile) },
                            enabled = !isBusy && SecurityAuthHelper.isValidMobileNumber(mobile),
                            modifier = Modifier.weight(1f).testTag("owner_send_otp_button")
                        ) {
                            Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (otpDispatch == null) "Send Mobile OTP" else "Resend OTP")
                        }
                        if (mobileVerified) {
                            StatusPill(status = "connected")
                        }
                    }

                    if (otpDispatch != null && otpDispatch.purpose == "OWNER_ACTIVATION" && !mobileVerified) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Verification OTP (stored salted SHA-256 only): ${otpDispatch.previewDeliveryCode}",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = otpCode,
                                onValueChange = { if (it.length <= 6) otpCode = it },
                                label = { Text("3. Enter 6-Digit OTP *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("owner_otp_input")
                            )
                            Button(
                                onClick = { onVerifyOtp(otpDispatch.challengeId, otpCode) },
                                enabled = !isBusy && otpCode.length == 6,
                                modifier = Modifier.testTag("owner_verify_otp_button")
                            ) {
                                Text("Verify")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("4. Verified Owner Email Address *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("owner_email_input")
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
                    Text("Step 5–8: Strong Password & Activation", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("5. Create Strong Password *") },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "Toggle password visibility"
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("owner_password_input")
                    )
                    Text(
                        text = if (password.isEmpty()) "Min 10 chars with uppercase, lowercase, number, and symbol." else pwValidation.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (pwValidation.valid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it },
                        label = { Text("6. Confirm Password *") },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("owner_confirm_password_input")
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = termsAccepted,
                            onCheckedChange = { termsAccepted = it },
                            modifier = Modifier.testTag("owner_terms_checkbox")
                        )
                        Text(
                            text = "7. I accept the Single-Owner Super Admin Security Terms & immutable audit policy.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Button(
                        onClick = {
                            onActivateOwner(
                                fullName,
                                mobile,
                                email,
                                password,
                                confirmPassword,
                                termsAccepted,
                                verifiedChallengeId.orEmpty()
                            )
                        },
                        enabled = !isBusy &&
                            fullName.isNotBlank() &&
                            mobileVerified &&
                            pwValidation.valid &&
                            password == confirmPassword &&
                            termsAccepted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("activate_owner_button")
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("8. Complete Owner Account Activation")
                    }
                }
            }
        }
    }
}

@Composable
fun OwnerStepUpLoginScreen(
    owner: OwnerAccount,
    isBusy: Boolean,
    otpDispatch: OtpDispatchResult?,
    verifiedChallengeId: String?,
    onUnlockWithPassword: (String) -> Unit,
    onSendRecoveryOtp: (String) -> Unit,
    onVerifyRecoveryOtp: (String, String) -> Unit,
    onRecoverOwnerAccount: (String, String, String, String, String, () -> Unit) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showRecoveryDialog by remember { mutableStateOf(false) }

    val nowMs = System.currentTimeMillis()
    val isLocked = owner.lockedUntilEpochMs > nowMs
    val maskedMobile = remember(owner.verifiedMobileNumber) {
        val m = owner.verifiedMobileNumber
        if (m.length >= 4) "${"*".repeat((m.length - 4).coerceAtLeast(2))}${m.takeLast(4)}" else m
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("OWNER SUPER ADMIN PANEL", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Text("Step-Up Password Verification Required", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill(status = owner.accountStatus)
                    }

                    Text("Owner: ${owner.fullName} (${owner.email})", style = MaterialTheme.typography.bodySmall)
                    Text("Verified Mobile: $maskedMobile • Role: ${owner.role}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)

                    if (isLocked) {
                        val mins = ((owner.lockedUntilEpochMs - nowMs) / 60_000L).coerceAtLeast(1L)
                        Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Panel locked for ~$mins min after repeated failed attempts. Use Verified Owner Recovery below if needed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else if (owner.failedLoginAttempts > 0) {
                        Text(
                            text = "Failed attempts recorded: ${owner.failedLoginAttempts} / ${SecurityAuthHelper.MAX_FAILED_OWNER_ATTEMPTS}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Owner Super Admin Password *") },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "Toggle password"
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("owner_stepup_password_input")
                    )

                    Button(
                        onClick = { onUnlockWithPassword(password) },
                        enabled = !isBusy && password.isNotBlank() && !isLocked,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("unlock_owner_button")
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Unlock Owner Super Admin Panel")
                    }

                    OutlinedButton(
                        onClick = { showRecoveryDialog = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_owner_recovery_button")
                    ) {
                        Icon(Icons.Filled.LockReset, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Owner Account Recovery (Verified Mobile + Email)")
                    }
                }
            }
        }
    }

    if (showRecoveryDialog) {
        OwnerRecoveryDialog(
            ownerEmailHint = owner.email,
            isBusy = isBusy,
            otpDispatch = otpDispatch,
            verifiedChallengeId = verifiedChallengeId,
            onDismiss = { showRecoveryDialog = false },
            onSendOtp = onSendRecoveryOtp,
            onVerifyOtp = onVerifyRecoveryOtp,
            onRecover = { mobile, email, chId, npw, cpw ->
                onRecoverOwnerAccount(mobile, email, chId, npw, cpw) {
                    showRecoveryDialog = false
                }
            }
        )
    }
}

@Composable
fun OwnerRecoveryDialog(
    ownerEmailHint: String,
    isBusy: Boolean,
    otpDispatch: OtpDispatchResult?,
    verifiedChallengeId: String?,
    onDismiss: () -> Unit,
    onSendOtp: (String) -> Unit,
    onVerifyOtp: (String, String) -> Unit,
    onRecover: (String, String, String, String, String) -> Unit
) {
    var mobile by remember { mutableStateOf("") }
    var email by remember(ownerEmailHint) { mutableStateOf(ownerEmailHint) }
    var otpInput by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    val pwCheck = remember(newPassword) { SecurityAuthHelper.validateStrongPassword(newPassword) }
    val normalizedMobile = remember(mobile) { SecurityAuthHelper.normalizeMobileDigits(mobile) }
    val otpVerified = verifiedChallengeId != null &&
        otpDispatch?.purpose == "OWNER_RECOVERY" &&
        otpDispatch.targetMobile == normalizedMobile

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Verified Owner Account Recovery") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Only the original registered mobile number and verified Owner email can reset access. All recovery attempts are logged and alerted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it },
                    label = { Text("Registered Owner Mobile *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("recovery_mobile_input")
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Verified Owner Email *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("recovery_email_input")
                )
                OutlinedButton(
                    onClick = { onSendOtp(mobile) },
                    enabled = !isBusy && SecurityAuthHelper.isValidMobileNumber(mobile),
                    modifier = Modifier.fillMaxWidth().testTag("recovery_send_otp_button")
                ) {
                    Text(if (otpVerified) "Mobile Verified via OTP" else "Send Recovery OTP")
                }
                if (otpDispatch != null && otpDispatch.purpose == "OWNER_RECOVERY" && !otpVerified) {
                    Text("Recovery OTP preview: ${otpDispatch.previewDeliveryCode}", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = otpInput,
                            onValueChange = { if (it.length <= 6) otpInput = it },
                            label = { Text("6-Digit OTP") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("recovery_otp_input")
                        )
                        Button(
                            onClick = { onVerifyOtp(otpDispatch.challengeId, otpInput) },
                            enabled = !isBusy && otpInput.length == 6,
                            modifier = Modifier.testTag("recovery_verify_otp_button")
                        ) { Text("Verify") }
                    }
                }
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = { Text("New Strong Password *") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("recovery_new_password_input")
                )
                Text(pwCheck.message, style = MaterialTheme.typography.labelSmall)
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirm New Password *") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("recovery_confirm_password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onRecover(mobile, email, verifiedChallengeId.orEmpty(), newPassword, confirmPassword)
                },
                enabled = !isBusy && otpVerified && pwCheck.valid && newPassword == confirmPassword,
                modifier = Modifier.testTag("complete_owner_recovery_button")
            ) {
                Text("Reset & Unlock")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun OwnerSecuritySettingsTab(
    owner: OwnerAccount?,
    isBusy: Boolean,
    otpDispatch: OtpDispatchResult?,
    verifiedChallengeId: String?,
    onLockSession: () -> Unit,
    onUpdatePassword: (String, String, String, () -> Unit) -> Unit,
    onSendRecoveryOtp: (String) -> Unit,
    onVerifyRecoveryOtp: (String, String) -> Unit,
    onRecoverOwnerAccount: (String, String, String, String, String, () -> Unit) -> Unit
) {
    var currentPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var confirmPw by remember { mutableStateOf("") }
    var showRecoveryDialog by remember { mutableStateOf(false) }

    val pwCheck = remember(newPw) { SecurityAuthHelper.validateStrongPassword(newPw) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (owner != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Single-Owner Security Profile", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            StatusPill(status = owner.accountStatus)
                        }
                        Text("Owner Name: ${owner.fullName}", style = MaterialTheme.typography.bodySmall)
                        Text("Owner UID: ${owner.ownerId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Verified Email: ${owner.email}", style = MaterialTheme.typography.bodySmall)
                        Text("Verified Mobile: ${owner.verifiedMobileNumber}", style = MaterialTheme.typography.bodySmall)
                        Text("Password Storage: Salted PBKDF2-SHA256 (120k rounds) • Role: ${owner.role}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = onLockSession,
                            modifier = Modifier.fillMaxWidth().testTag("lock_owner_session_button")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Lock Owner Super Admin Session")
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Rotate Owner Password", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    OutlinedTextField(
                        value = currentPw,
                        onValueChange = { currentPw = it },
                        label = { Text("Current Password *") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("change_owner_current_pw")
                    )
                    OutlinedTextField(
                        value = newPw,
                        onValueChange = { newPw = it },
                        label = { Text("New Strong Password *") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("change_owner_new_pw")
                    )
                    Text(pwCheck.message, style = MaterialTheme.typography.labelSmall)
                    OutlinedTextField(
                        value = confirmPw,
                        onValueChange = { confirmPw = it },
                        label = { Text("Confirm New Password *") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("change_owner_confirm_pw")
                    )
                    Button(
                        onClick = {
                            onUpdatePassword(currentPw, newPw, confirmPw) {
                                currentPw = ""
                                newPw = ""
                                confirmPw = ""
                            }
                        },
                        enabled = !isBusy && currentPw.isNotBlank() && pwCheck.valid && newPw == confirmPw,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_owner_password_button")
                    ) {
                        Text("Update Owner Password")
                    }
                    OutlinedButton(
                        onClick = { showRecoveryDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.LockReset, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Run Owner Account Recovery Check")
                    }
                }
            }
        }
    }

    if (showRecoveryDialog && owner != null) {
        OwnerRecoveryDialog(
            ownerEmailHint = owner.email,
            isBusy = isBusy,
            otpDispatch = otpDispatch,
            verifiedChallengeId = verifiedChallengeId,
            onDismiss = { showRecoveryDialog = false },
            onSendOtp = onSendRecoveryOtp,
            onVerifyOtp = onVerifyRecoveryOtp,
            onRecover = { mobile, email, chId, npw, cpw ->
                onRecoverOwnerAccount(mobile, email, chId, npw, cpw) {
                    showRecoveryDialog = false
                }
            }
        )
    }
}
