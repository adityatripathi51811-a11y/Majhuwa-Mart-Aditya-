package com.example.data.repository

import com.example.data.firebase.ImageAssetKeys
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AuditLogEntry
import com.example.data.model.BillingCalculator
import com.example.data.model.MarketplaceConstants
import com.example.data.model.OtpChallenge
import com.example.data.model.OtpDispatchResult
import com.example.data.model.OwnerAccount
import com.example.data.model.ShopkeeperAccount
import com.example.data.model.ShopkeeperCreationResult
import com.example.data.security.SecurityAuthHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class OwnerSecurityRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val lastOtpSentByKey = mutableMapOf<String, Long>()

    private fun requireDesignatedOwnerUser(): Pair<String, String> {
        val user = auth.currentUser ?: throw IllegalStateException("Google Sign-In required.")
        val email = user.email.orEmpty()
        val verifiedBootstrap = email.equals(MarketplaceConstants.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
        if (!verifiedBootstrap) {
            throw SecurityException("Access Denied: Only the single verified Owner account may access Owner Security operations.")
        }
        return user.uid to email
    }

    private fun requireSignedInUser(): Pair<String, String> {
        val user = auth.currentUser ?: throw IllegalStateException("Google Sign-In required.")
        return user.uid to user.email.orEmpty()
    }

    private fun cleanId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(12)}"

    fun observePrimaryOwnerAccount(isDesignatedOwner: Boolean): Flow<OwnerAccount?> = flow {
        if (!isDesignatedOwner) {
            emit(null)
            return@flow
        }
        requireDesignatedOwnerUser()
        emitAll(
            db.collection("owners").document("primary")
                .snapshots()
                .map { it.toObject(OwnerAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.GET, "owners/primary")
                    throw e
                }
        )
    }

    fun observeAllShopkeepersOwner(isDesignatedOwner: Boolean): Flow<List<ShopkeeperAccount>> = flow {
        if (!isDesignatedOwner) {
            emit(emptyList())
            return@flow
        }
        requireDesignatedOwnerUser()
        emitAll(
            db.collection("shopkeepers")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ShopkeeperAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "shopkeepers")
                    throw e
                }
        )
    }

    fun observeMyInvitedOrClaimedShopkeepers(uid: String, email: String): Flow<List<ShopkeeperAccount>> = flow {
        requireSignedInUser()
        emitAll(
            db.collection("shopkeepers")
                .whereEqualTo("claimedUserId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ShopkeeperAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "shopkeepers")
                    throw e
                }
        )
    }

    fun observeInvitedShopkeepersByEmail(email: String): Flow<List<ShopkeeperAccount>> = flow {
        requireSignedInUser()
        if (email.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("shopkeepers")
                .whereEqualTo("email", email.trim())
                .snapshots()
                .map { snap ->
                    snap.toObjects(ShopkeeperAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.claimedUserId == "unclaimed" }
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "shopkeepers")
                    throw e
                }
        )
    }

    fun observeAuditLogs(isDesignatedOwner: Boolean, uid: String): Flow<List<AuditLogEntry>> = flow {
        requireSignedInUser()
        val query = if (isDesignatedOwner) {
            db.collection("audit_logs")
        } else {
            db.collection("audit_logs").whereEqualTo("actorId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(AuditLogEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.timestamp?.toDate()?.time ?: 0L }
                        .take(120)
                }
                .catch { e ->
                    if (e !is CancellationException) handleFirestoreError(e, OperationType.LIST, "audit_logs")
                    throw e
                }
        )
    }

    suspend fun sendMobileOtpChallenge(
        mobileNumber: String,
        purpose: String
    ): Result<OtpDispatchResult> = try {
        val (uid, _) = requireDesignatedOwnerUser()
        val normalized = SecurityAuthHelper.normalizeMobileDigits(mobileNumber)
        require(SecurityAuthHelper.isValidMobileNumber(normalized)) {
            "Enter a valid 10 to 15 digit registered mobile number."
        }
        require(purpose in setOf("OWNER_ACTIVATION", "SHOPKEEPER_VERIFICATION", "OWNER_RECOVERY")) {
            "Invalid OTP purpose."
        }

        val nowMs = System.currentTimeMillis()
        val rateKey = "$purpose:$normalized"
        val prevMs = lastOtpSentByKey[rateKey] ?: 0L
        val remainingSec = ((SecurityAuthHelper.OTP_COOLDOWN_MS - (nowMs - prevMs)) / 1000L)
        if (remainingSec > 0) {
            throw IllegalStateException("Please wait ${remainingSec}s before requesting another OTP.")
        }

        val otpCode = SecurityAuthHelper.generateNumericOtp(6)
        val otpHash = SecurityAuthHelper.hashOtp(otpCode)
        val challengeId = cleanId("otp")
        val expiresAt = nowMs + SecurityAuthHelper.OTP_EXPIRY_MS
        val logId = cleanId("log")

        val batch = db.batch()
        batch.set(
            db.collection("otp_challenges").document(challengeId),
            mapOf(
                "challengeId" to challengeId,
                "actorUid" to uid,
                "targetMobile" to normalized,
                "purpose" to purpose,
                "otpHash" to otpHash,
                "expiresAtEpochMs" to expiresAt,
                "attemptCount" to 0L,
                "maxAttempts" to 5L,
                "verified" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("audit_logs").document(logId),
            mapOf(
                "logId" to logId,
                "actorId" to uid,
                "actorRole" to "OWNER",
                "action" to "OTP_CHALLENGE_ISSUED",
                "targetAccountId" to normalized,
                "securityEventDetails" to "Issued salted SHA-256 OTP challenge ($purpose) for mobile ending ${normalized.takeLast(4)}",
                "timestamp" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        lastOtpSentByKey[rateKey] = nowMs

        Result.success(
            OtpDispatchResult(
                challengeId = challengeId,
                targetMobile = normalized,
                purpose = purpose,
                expiresAtEpochMs = expiresAt,
                previewDeliveryCode = otpCode
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "otp_challenges")
        Result.failure(e)
    }

    suspend fun verifyMobileOtpChallenge(
        challengeId: String,
        inputOtp: String
    ): Result<String> = try {
        val (uid, _) = requireDesignatedOwnerUser()
        require(challengeId.isNotBlank()) { "Request an OTP first." }
        val code = inputOtp.trim()
        require(code.length == 6 && code.all { it.isDigit() }) { "Enter the 6-digit OTP." }

        val ref = db.collection("otp_challenges").document(challengeId)
        val snap = ref.get().await()
        val challenge = snap.toObject(OtpChallenge::class.java)
            ?: throw IllegalStateException("OTP challenge not found or expired.")

        if (challenge.verified) {
            return Result.success(challenge.targetMobile)
        }
        val nowMs = System.currentTimeMillis()
        if (nowMs > challenge.expiresAtEpochMs) {
            throw IllegalStateException("OTP expired. Request a fresh OTP.")
        }
        if (challenge.attemptCount >= challenge.maxAttempts) {
            throw IllegalStateException("Maximum OTP verification attempts reached. Request a new OTP.")
        }

        val nextAttempts = challenge.attemptCount + 1L
        val matched = SecurityAuthHelper.verifyOtp(code, challenge.otpHash)
        val logId = cleanId("log")

        val batch = db.batch()
        batch.update(
            ref,
            mapOf(
                "attemptCount" to nextAttempts,
                "verified" to matched,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("audit_logs").document(logId),
            mapOf(
                "logId" to logId,
                "actorId" to uid,
                "actorRole" to "OWNER",
                "action" to if (matched) "OTP_VERIFIED" else "OTP_FAILED",
                "targetAccountId" to challenge.targetMobile,
                "securityEventDetails" to if (matched) {
                    "Mobile verified via OTP (${challenge.purpose}) for mobile ending ${challenge.targetMobile.takeLast(4)}"
                } else {
                    "Invalid OTP attempt #$nextAttempts for ${challenge.purpose}"
                },
                "timestamp" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()

        if (!matched) {
            throw IllegalArgumentException("Incorrect OTP. Attempt $nextAttempts of ${challenge.maxAttempts}.")
        }
        Result.success(challenge.targetMobile)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "otp_challenges/$challengeId")
        Result.failure(e)
    }

    suspend fun activatePrimaryOwnerAccount(
        fullName: String,
        mobileNumber: String,
        emailInput: String,
        password: String,
        confirmPassword: String,
        termsAccepted: Boolean,
        verifiedChallengeId: String
    ): Result<Unit> = try {
        val (uid, authEmail) = requireDesignatedOwnerUser()
        require(fullName.trim().length >= 2) { "Enter Owner Full Name." }
        val normalizedMobile = SecurityAuthHelper.normalizeMobileDigits(mobileNumber)
        require(SecurityAuthHelper.isValidMobileNumber(normalizedMobile)) {
            "Enter a valid 10 to 15 digit Owner mobile number."
        }
        require(emailInput.trim().equals(authEmail, ignoreCase = true)) {
            "Owner email must match your verified Google account ($authEmail)."
        }
        val pwCheck = SecurityAuthHelper.validateStrongPassword(password)
        require(pwCheck.valid) { pwCheck.message }
        require(password == confirmPassword) { "Passwords do not match." }
        require(termsAccepted) { "Please accept the Owner Security Terms to activate." }
        require(verifiedChallengeId.isNotBlank()) { "Complete Mobile OTP verification before activation." }

        val challengeSnap = db.collection("otp_challenges").document(verifiedChallengeId).get().await()
        val challenge = challengeSnap.toObject(OtpChallenge::class.java)
            ?: throw IllegalStateException("Verified OTP challenge record missing.")
        require(challenge.verified && challenge.purpose == "OWNER_ACTIVATION" && challenge.targetMobile == normalizedMobile) {
            "Mobile number verification does not match this Owner registration."
        }

        val existingOwner = db.collection("owners").document("primary").get().await()
        if (existingOwner.exists()) {
            throw IllegalStateException("Primary Owner account is already activated.")
        }

        val passwordHash = SecurityAuthHelper.hashPassword(password)
        val logId = cleanId("log")

        val batch = db.batch()
        batch.set(
            db.collection("owners").document("primary"),
            mapOf(
                "ownerId" to uid,
                "fullName" to fullName.trim().take(120),
                "verifiedMobileNumber" to normalizedMobile,
                "mobileVerified" to true,
                "email" to authEmail,
                "passwordHash" to passwordHash,
                "role" to "OWNER",
                "accountStatus" to "active",
                "failedLoginAttempts" to 0L,
                "lockedUntilEpochMs" to 0L,
                "securityTermsAccepted" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("admins").document(uid),
            mapOf(
                "userId" to uid,
                "email" to authEmail,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            db.collection("users").document(uid),
            mapOf(
                "fullName" to fullName.trim().take(120),
                "phone" to normalizedMobile,
                "role" to "admin",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("audit_logs").document(logId),
            mapOf(
                "logId" to logId,
                "actorId" to uid,
                "actorRole" to "OWNER",
                "action" to "OWNER_ACTIVATED",
                "targetAccountId" to uid,
                "securityEventDetails" to "Primary single-owner Super Admin activated for $authEmail (mobile ending ${normalizedMobile.takeLast(4)})",
                "timestamp" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "owners/primary")
        Result.failure(e)
    }

    suspend fun verifyOwnerStepUpPassword(password: String): Result<Unit> = try {
        val (uid, _) = requireDesignatedOwnerUser()
        require(password.isNotBlank()) { "Enter your Owner Super Admin password." }

        val ownerRef = db.collection("owners").document("primary")
        val ownerSnap = ownerRef.get().await()
        val owner = ownerSnap.toObject(OwnerAccount::class.java)
            ?: throw IllegalStateException("Owner account has not been activated yet.")

        val nowMs = System.currentTimeMillis()
        if (owner.lockedUntilEpochMs > nowMs) {
            val minsLeft = ((owner.lockedUntilEpochMs - nowMs) / 60_000L).coerceAtLeast(1L)
            throw IllegalStateException("Owner panel temporarily locked due to repeated failures. Try again in ~$minsLeft min or use Account Recovery.")
        }

        val ok = SecurityAuthHelper.verifyPassword(password, owner.passwordHash)
        val logId = cleanId("log")
        val batch = db.batch()
        if (ok) {
            batch.update(
                ownerRef,
                mapOf(
                    "accountStatus" to "active",
                    "failedLoginAttempts" to 0L,
                    "lockedUntilEpochMs" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(logId),
                mapOf(
                    "logId" to logId,
                    "actorId" to uid,
                    "actorRole" to "OWNER",
                    "action" to "OWNER_STEPUP_VERIFIED",
                    "targetAccountId" to uid,
                    "securityEventDetails" to "Owner step-up password verification succeeded.",
                    "timestamp" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } else {
            val nextFails = owner.failedLoginAttempts + 1L
            val shouldLock = nextFails >= SecurityAuthHelper.MAX_FAILED_OWNER_ATTEMPTS
            val lockedUntil = if (shouldLock) nowMs + SecurityAuthHelper.OWNER_LOCKOUT_DURATION_MS else 0L
            batch.update(
                ownerRef,
                mapOf(
                    "accountStatus" to if (shouldLock) "locked" else owner.accountStatus,
                    "failedLoginAttempts" to nextFails.coerceAtMost(20L),
                    "lockedUntilEpochMs" to lockedUntil,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("audit_logs").document(logId),
                mapOf(
                    "logId" to logId,
                    "actorId" to uid,
                    "actorRole" to "OWNER",
                    "action" to if (shouldLock) "OWNER_ACCOUNT_LOCKED" else "OWNER_LOGIN_FAILED",
                    "targetAccountId" to uid,
                    "securityEventDetails" to "Invalid Owner password attempt #$nextFails${if (shouldLock) " — account locked for 15 minutes" else ""}",
                    "timestamp" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            if (shouldLock) {
                throw IllegalArgumentException("Too many failed attempts. Owner panel locked for 15 minutes.")
            } else {
                val left = SecurityAuthHelper.MAX_FAILED_OWNER_ATTEMPTS - nextFails
                throw IllegalArgumentException("Incorrect Owner password. $left attempt(s) remaining before lockout.")
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "owners/primary")
        Result.failure(e)
    }

    suspend fun updateOwnerPassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String
    ): Result<Unit> = try {
        val (uid, _) = requireDesignatedOwnerUser()
        val ownerRef = db.collection("owners").document("primary")
        val owner = ownerRef.get().await().toObject(OwnerAccount::class.java)
            ?: throw IllegalStateException("Owner account not initialized.")

        require(SecurityAuthHelper.verifyPassword(currentPassword, owner.passwordHash)) {
            "Current Owner password is incorrect."
        }
        val pwCheck = SecurityAuthHelper.validateStrongPassword(newPassword)
        require(pwCheck.valid) { pwCheck.message }
        require(newPassword == confirmPassword) { "New passwords do not match." }

        val newHash = SecurityAuthHelper.hashPassword(newPassword)
        val logId = cleanId("log")

        val batch = db.batch()
        batch.update(
            ownerRef,
            mapOf(
                "passwordHash" to newHash,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("audit_logs").document(logId),
            mapOf(
                "logId" to logId,
                "actorId" to uid,
                "actorRole" to "OWNER",
                "action" to "OWNER_PASSWORD_CHANGED",
                "targetAccountId" to uid,
                "securityEventDetails" to "Owner rotated Super Admin password with PBKDF2-SHA256.",
                "timestamp" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "owners/primary")
        Result.failure(e)
    }

    suspend fun recoverOwnerAccount(
        registeredMobile: String,
        verifiedEmailInput: String,
        verifiedChallengeId: String,
        newPassword: String,
        confirmPassword: String
    ): Result<Unit> = try {
        val (uid, authEmail) = requireDesignatedOwnerUser()
        val normalizedInputMobile = SecurityAuthHelper.normalizeMobileDigits(registeredMobile)
        val ownerRef = db.collection("owners").document("primary")
        val owner = ownerRef.get().await().toObject(OwnerAccount::class.java)
            ?: throw IllegalStateException("Primary Owner account is not activated yet.")

        val logId = cleanId("log")
        val notifId = cleanId("notif")
        if (normalizedInputMobile != owner.verifiedMobileNumber ||
            !verifiedEmailInput.trim().equals(owner.email, ignoreCase = true) ||
            !authEmail.equals(owner.email, ignoreCase = true)
        ) {
            val batch = db.batch()
            batch.set(
                db.collection("audit_logs").document(logId),
                mapOf(
                    "logId" to logId,
                    "actorId" to uid,
                    "actorRole" to "OWNER",
                    "action" to "OWNER_RECOVERY_REJECTED",
                    "targetAccountId" to owner.ownerId,
                    "securityEventDetails" to "Owner recovery rejected: mobile/email did not match original registered Owner credentials.",
                    "timestamp" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(notifId),
                mapOf(
                    "recipientId" to owner.ownerId,
                    "type" to "OWNER_SECURITY",
                    "title" to "Owner Recovery Attempt Detected",
                    "message" to "A recovery check failed mobile/email verification for ${owner.email}.",
                    "relatedId" to logId,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            throw SecurityException("Mobile number or email does not match the original registered Owner account.")
        }

        val challenge = db.collection("otp_challenges").document(verifiedChallengeId).get().await()
            .toObject(OtpChallenge::class.java)
            ?: throw IllegalStateException("Verified OTP challenge is required.")
        require(challenge.verified && challenge.purpose == "OWNER_RECOVERY" && challenge.targetMobile == normalizedInputMobile) {
            "Complete Mobile OTP verification on the registered Owner number."
        }

        val pwCheck = SecurityAuthHelper.validateStrongPassword(newPassword)
        require(pwCheck.valid) { pwCheck.message }
        require(newPassword == confirmPassword) { "New passwords do not match." }

        val newHash = SecurityAuthHelper.hashPassword(newPassword)
        val batch = db.batch()
        batch.update(
            ownerRef,
            mapOf(
                "passwordHash" to newHash,
                "accountStatus" to "active",
                "failedLoginAttempts" to 0L,
                "lockedUntilEpochMs" to 0L,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("notifications").document(notifId),
            mapOf(
                "recipientId" to owner.ownerId,
                "type" to "OWNER_SECURITY",
                "title" to "Owner Account Password Recovered",
                "message" to "Your Owner Super Admin password was recovered and lockout reset after OTP + Email verification.",
                "relatedId" to logId,
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("audit_logs").document(logId),
            mapOf(
                "logId" to logId,
                "actorId" to uid,
                "actorRole" to "OWNER",
                "action" to "OWNER_RECOVERY_COMPLETED",
                "targetAccountId" to owner.ownerId,
                "securityEventDetails" to "Owner recovery completed via verified mobile + verified email + OTP challenge.",
                "timestamp" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "owners/primary")
        Result.failure(e)
    }

    suspend fun createShopkeeperWithOutlet(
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
    ): Result<ShopkeeperCreationResult> = try {
        val (ownerUid, _) = requireDesignatedOwnerUser()

        val ownerSnap = db.collection("owners").document("primary").get().await()
        val owner = ownerSnap.toObject(OwnerAccount::class.java)
            ?: throw IllegalStateException("Activate Owner Super Admin account before provisioning shopkeepers.")
        require(owner.accountStatus == "active") { "Owner account is not active." }

        val cleanName = fullName.trim().take(120)
        val cleanShopName = shopName.trim().take(120)
        val cleanMobile = SecurityAuthHelper.normalizeMobileDigits(mobileNumber)
        val cleanEmail = email.trim().take(200)
        val cleanAddress = shopAddress.trim().take(250)
        val cleanCategory = shopCategory.ifBlank { "Grocery" }.take(80)
        val cleanLoginId = loginId.trim().ifBlank { SecurityAuthHelper.generateShopkeeperLoginId(cleanShopName) }.take(80)
        val tempPass = temporaryPassword.trim().ifBlank { SecurityAuthHelper.generateTemporaryPassword() }

        require(cleanName.isNotBlank()) { "Shopkeeper Full Name is required." }
        require(cleanShopName.isNotBlank()) { "Shop Name is required." }
        require(SecurityAuthHelper.isValidMobileNumber(cleanMobile)) { "Valid 10-digit mobile number required." }
        require(cleanAddress.isNotBlank()) { "Shop Address is required." }
        require(verifiedChallengeId.isNotBlank()) { "Verify shopkeeper mobile number with OTP first." }
        val pwCheck = SecurityAuthHelper.validateStrongPassword(tempPass)
        require(pwCheck.valid) { "Temporary password rule: ${pwCheck.message}" }

        val challenge = db.collection("otp_challenges").document(verifiedChallengeId).get().await()
            .toObject(OtpChallenge::class.java)
            ?: throw IllegalStateException("Verified mobile OTP record not found.")
        require(challenge.verified && challenge.purpose == "SHOPKEEPER_VERIFICATION" && challenge.targetMobile == cleanMobile) {
            "Shopkeeper mobile number OTP is not verified."
        }

        val shopkeeperId = cleanId("sk")
        val outletId = cleanId("shop")
        val baseSlug = BillingCalculator.slugifyShopName(cleanShopName)
        val slug = "$baseSlug-${outletId.takeLast(5)}"
        val outletUrl = "majhuwamart.app/shop/$slug"
        val passwordHash = SecurityAuthHelper.hashPassword(tempPass)
        val normalizedStatus = accountStatus.ifBlank { "active" }.takeIf {
            it in setOf("pending", "active", "suspended", "deactivated")
        } ?: "active"
        val outletStatus = if (normalizedStatus == "active") "approved" else normalizedStatus
        val logId = cleanId("log")

        val batch = db.batch()
        batch.set(
            db.collection("shopkeepers").document(shopkeeperId),
            mapOf(
                "shopkeeperId" to shopkeeperId,
                "ownerId" to ownerUid,
                "claimedUserId" to "unclaimed",
                "fullName" to cleanName,
                "shopName" to cleanShopName,
                "mobileNumber" to cleanMobile,
                "verificationStatus" to "verified",
                "email" to cleanEmail,
                "shopAddress" to cleanAddress,
                "shopCategory" to cleanCategory,
                "profilePhotoUrl" to profilePhotoUrl.ifBlank { ImageAssetKeys.KIRANA_BANNER }.take(500),
                "coverPhotoUrl" to coverPhotoUrl.ifBlank { ImageAssetKeys.HERO_MARKETPLACE }.take(500),
                "loginId" to cleanLoginId,
                "passwordHash" to passwordHash,
                "mustChangePassword" to true,
                "outletId" to outletId,
                "outletUrl" to outletUrl,
                "accountStatus" to normalizedStatus,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        val shopPayload = mapOf(
            "ownerId" to "unclaimed",
            "invitedEmail" to cleanEmail.takeIf { it.isNotBlank() },
            "shopName" to cleanShopName,
            "slug" to slug,
            "outletUrl" to outletUrl,
            "shopkeeperName" to cleanName,
            "mobile" to cleanMobile,
            "whatsappNumber" to cleanMobile,
            "whatsappCountryCode" to "+91",
            "whatsappTemplateName" to "majhuwa_new_order_alert",
            "whatsappPersonalStatus" to "pending_verification",
            "whatsappGroupName" to "$cleanShopName Orders",
            "whatsappGroupEligible" to false,
            "whatsappGroupStatus" to "not_configured",
            "email" to cleanEmail.takeIf { it.isNotBlank() },
            "address" to cleanAddress,
            "locationArea" to "Majhuwa Chowk",
            "category" to cleanCategory,
            "description" to "Verified local outlet authorized by Majhuwa Mart Owner ($cleanCategory).",
            "logoUrl" to profilePhotoUrl.ifBlank { ImageAssetKeys.KIRANA_BANNER }.take(500),
            "bannerUrl" to coverPhotoUrl.ifBlank { ImageAssetKeys.HERO_MARKETPLACE }.take(500),
            "operatingHours" to "7:00 AM - 10:00 PM",
            "themeColorHex" to "#0B5D42",
            "layoutStyle" to "featured_showcase",
            "status" to outletStatus,
            "deliveryAvailable" to true,
            "deliveryFee" to 20.0,
            "freeDeliveryAbove" to 299.0,
            "estimatedDeliveryMins" to 30L,
            "ratingAverage" to 4.8,
            "ratingCount" to 0L,
            "featured" to false,
            "outletId" to outletId,
            "shopkeeperId" to shopkeeperId,
            "createdByOwnerId" to ownerUid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>

        batch.set(db.collection("shops").document(outletId), shopPayload)
        batch.set(
            db.collection("audit_logs").document(logId),
            mapOf(
                "logId" to logId,
                "actorId" to ownerUid,
                "actorRole" to "OWNER",
                "action" to "SHOPKEEPER_CREATED",
                "targetAccountId" to shopkeeperId,
                "securityEventDetails" to "Created verified shopkeeper $cleanName ($cleanLoginId) and outlet $cleanShopName ($outletId)",
                "timestamp" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()

        Result.success(
            ShopkeeperCreationResult(
                shopkeeperId = shopkeeperId,
                outletId = outletId,
                outletUrl = outletUrl,
                loginId = cleanLoginId,
                temporaryPassword = tempPass
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "shopkeepers")
        Result.failure(e)
    }

    suspend fun updateShopkeeperAccountStatusOwner(
        shopkeeper: ShopkeeperAccount,
        newAccountStatus: String,
        newVerificationStatus: String
    ): Result<Unit> = try {
        val (ownerUid, _) = requireDesignatedOwnerUser()
        val outletStatus = when (newAccountStatus) {
            "active" -> "approved"
            "pending" -> "pending"
            "suspended" -> "suspended"
            else -> "deactivated"
        }
        val logId = cleanId("log")
        val batch = db.batch()
        batch.update(
            db.collection("shopkeepers").document(shopkeeper.shopkeeperId),
            mapOf(
                "accountStatus" to newAccountStatus,
                "verificationStatus" to newVerificationStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        if (shopkeeper.outletId.isNotBlank()) {
            batch.update(
                db.collection("shops").document(shopkeeper.outletId),
                mapOf(
                    "status" to outletStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        if (shopkeeper.claimedUserId != "unclaimed" && shopkeeper.claimedUserId.isNotBlank()) {
            batch.update(
                db.collection("users").document(shopkeeper.claimedUserId),
                mapOf(
                    "active" to (newAccountStatus == "active"),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.set(
            db.collection("audit_logs").document(logId),
            mapOf(
                "logId" to logId,
                "actorId" to ownerUid,
                "actorRole" to "OWNER",
                "action" to "SHOPKEEPER_STATUS_UPDATED",
                "targetAccountId" to shopkeeper.shopkeeperId,
                "securityEventDetails" to "Updated ${shopkeeper.shopName} (${shopkeeper.loginId}) status=$newAccountStatus, verification=$newVerificationStatus",
                "timestamp" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "shopkeepers/${shopkeeper.shopkeeperId}")
        Result.failure(e)
    }

    suspend fun resetShopkeeperTempPasswordOwner(
        shopkeeper: ShopkeeperAccount
    ): Result<String> = try {
        val (ownerUid, _) = requireDesignatedOwnerUser()
        val tempPass = SecurityAuthHelper.generateTemporaryPassword()
        val newHash = SecurityAuthHelper.hashPassword(tempPass)
        val logId = cleanId("log")
        val batch = db.batch()
        batch.update(
            db.collection("shopkeepers").document(shopkeeper.shopkeeperId),
            mapOf(
                "passwordHash" to newHash,
                "mustChangePassword" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("audit_logs").document(logId),
            mapOf(
                "logId" to logId,
                "actorId" to ownerUid,
                "actorRole" to "OWNER",
                "action" to "SHOPKEEPER_TEMP_PASSWORD_ISSUED",
                "targetAccountId" to shopkeeper.shopkeeperId,
                "securityEventDetails" to "Owner issued new salted temporary password for ${shopkeeper.loginId}",
                "timestamp" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(tempPass)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "shopkeepers/${shopkeeper.shopkeeperId}")
        Result.failure(e)
    }

    suspend fun claimShopkeeperWithCredentials(
        shopkeeper: ShopkeeperAccount,
        loginIdInput: String,
        temporaryPasswordInput: String,
        newPasswordInput: String
    ): Result<Unit> = try {
        val (uid, email) = requireSignedInUser()
        require(shopkeeper.accountStatus == "active") {
            "Your shopkeeper account is currently ${shopkeeper.accountStatus}. Contact the Owner."
        }
        require(shopkeeper.email.isNotBlank() && shopkeeper.email.equals(email, ignoreCase = true)) {
            "Signed-in Gmail ($email) does not match Owner-invited Gmail (${shopkeeper.email})."
        }
        require(loginIdInput.trim().equals(shopkeeper.loginId, ignoreCase = true)) {
            "Shopkeeper Login ID does not match."
        }
        require(SecurityAuthHelper.verifyPassword(temporaryPasswordInput, shopkeeper.passwordHash)) {
            "Temporary password is incorrect."
        }
        val pwCheck = SecurityAuthHelper.validateStrongPassword(newPasswordInput)
        require(pwCheck.valid) { "New password rule: ${pwCheck.message}" }

        val updatedHash = SecurityAuthHelper.hashPassword(newPasswordInput)
        val logId = cleanId("log")
        val batch = db.batch()
        batch.update(
            db.collection("shopkeepers").document(shopkeeper.shopkeeperId),
            mapOf(
                "claimedUserId" to uid,
                "passwordHash" to updatedHash,
                "mustChangePassword" to false,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        if (shopkeeper.outletId.isNotBlank()) {
            batch.update(
                db.collection("shops").document(shopkeeper.outletId),
                mapOf(
                    "ownerId" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.set(
            db.collection("audit_logs").document(logId),
            mapOf(
                "logId" to logId,
                "actorId" to uid,
                "actorRole" to "SHOPKEEPER",
                "action" to "SHOPKEEPER_CLAIMED",
                "targetAccountId" to shopkeeper.shopkeeperId,
                "securityEventDetails" to "Verified shopkeeper ${shopkeeper.loginId} claimed outlet ${shopkeeper.outletId} and rotated temporary password.",
                "timestamp" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "shopkeepers/${shopkeeper.shopkeeperId}")
        Result.failure(e)
    }

    suspend fun changeShopkeeperPassword(
        shopkeeper: ShopkeeperAccount,
        currentPassword: String,
        newPassword: String,
        confirmPassword: String
    ): Result<Unit> = try {
        val (uid, _) = requireSignedInUser()
        require(shopkeeper.claimedUserId == uid) { "You can only update your own Shopkeeper password." }
        require(SecurityAuthHelper.verifyPassword(currentPassword, shopkeeper.passwordHash)) {
            "Current password is incorrect."
        }
        val pwCheck = SecurityAuthHelper.validateStrongPassword(newPassword)
        require(pwCheck.valid) { pwCheck.message }
        require(newPassword == confirmPassword) { "Passwords do not match." }

        val updatedHash = SecurityAuthHelper.hashPassword(newPassword)
        val logId = cleanId("log")
        val batch = db.batch()
        batch.update(
            db.collection("shopkeepers").document(shopkeeper.shopkeeperId),
            mapOf(
                "passwordHash" to updatedHash,
                "mustChangePassword" to false,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("audit_logs").document(logId),
            mapOf(
                "logId" to logId,
                "actorId" to uid,
                "actorRole" to "SHOPKEEPER",
                "action" to "SHOPKEEPER_PASSWORD_CHANGED",
                "targetAccountId" to shopkeeper.shopkeeperId,
                "securityEventDetails" to "Shopkeeper ${shopkeeper.loginId} changed password.",
                "timestamp" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "shopkeepers/${shopkeeper.shopkeeperId}")
        Result.failure(e)
    }

    suspend fun logOwnerAction(
        action: String,
        targetAccountId: String,
        details: String
    ) {
        runCatching {
            val (uid, _) = requireDesignatedOwnerUser()
            val logId = cleanId("log")
            db.collection("audit_logs").document(logId).set(
                mapOf(
                    "logId" to logId,
                    "actorId" to uid,
                    "actorRole" to "OWNER",
                    "action" to action.take(80),
                    "targetAccountId" to targetAccountId.take(128),
                    "securityEventDetails" to details.take(600),
                    "timestamp" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }
}
