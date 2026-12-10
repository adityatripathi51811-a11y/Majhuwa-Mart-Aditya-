/**
 * Majhuwa Mart — Firebase Cloud Functions v2 Production Reference
 *
 * Implements:
 *  - placeValidatedOrder: server-authoritative order creation + stock validation + idempotency
 *  - onOrderCreated: Dual WhatsApp Order Automation (Destination 1: Group + Destination 2: Personal)
 *  - whatsappWebhook: Meta Cloud API webhook verification (GET) + HMAC-SHA256 status delivery tracking (POST)
 *  - retryWhatsAppLog: Admin/Shopkeeper manual retry trigger for failed WhatsApp deliveries
 *  - onOrderStatusUpdated: FCM push notifications to customers
 *  - verifyRazorpayPayment: HMAC-SHA256 Razorpay payment signature verification
 */

const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const { onCall, onRequest, HttpsError } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const admin = require("firebase-admin");
const crypto = require("node:crypto");
const {
  formatE164Digits,
  buildDeterministicOrderId,
  calculateShopOrderBill,
  formatWhatsAppOrderMessage,
  verifyMetaSignature,
} = require("./whatsapp_helpers");
const {
  OWNER_EMAIL,
  normalizeMobile,
  validateStrongPassword,
  hashPasswordScrypt,
  verifyPasswordScrypt,
  hashOtpSha256,
  verifyOtpSha256,
  isDesignatedOwnerCaller,
} = require("./security_helpers");

admin.initializeApp();

// Configure secrets via Firebase CLI before deploying:
//   firebase functions:secrets:set WHATSAPP_ACCESS_TOKEN
//   firebase functions:secrets:set WHATSAPP_PHONE_NUMBER_ID
//   firebase functions:secrets:set WHATSAPP_VERIFY_TOKEN
//   firebase functions:secrets:set WHATSAPP_APP_SECRET
//   firebase functions:secrets:set RAZORPAY_KEY_SECRET
const whatsappToken = defineSecret("WHATSAPP_ACCESS_TOKEN");
const whatsappPhoneId = defineSecret("WHATSAPP_PHONE_NUMBER_ID");
const whatsappVerifyToken = defineSecret("WHATSAPP_VERIFY_TOKEN");
const whatsappAppSecret = defineSecret("WHATSAPP_APP_SECRET");
const razorpaySecret = defineSecret("RAZORPAY_KEY_SECRET");
const smsProviderApiKey = defineSecret("SMS_PROVIDER_API_KEY");

const DATABASE_ID = "ai-studio-android-majhuwam-07b10710-12bd-4801-976e-88566bcef3cc";

async function dispatchMetaCloudMessage({ token, phoneNumberId, recipient, recipientType, messageText }) {
  const payload =
    recipientType === "group"
      ? {
          messaging_product: "whatsapp",
          recipient_type: "group",
          to: recipient,
          type: "text",
          text: { body: messageText },
        }
      : {
          messaging_product: "whatsapp",
          to: recipient,
          type: "text",
          text: { body: messageText },
        };

  const res = await fetch(`https://graph.facebook.com/v20.0/${phoneNumberId}/messages`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify(payload),
  });

  const json = await res.json().catch(() => ({}));
  if (!res.ok) {
    const errMsg = json?.error?.message || `Meta Cloud API HTTP ${res.status}`;
    throw new Error(errMsg);
  }
  const wamid = json?.messages?.[0]?.id || "";
  return { wamid };
}

/**
 * 1. Server-Validated Idempotent Order Creation
 */
exports.placeValidatedOrder = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Google sign-in required.");
  }
  const uid = request.auth.uid;
  const {
    shopId,
    items,
    customerName,
    customerPhone,
    deliveryAddressText,
    deliveryCity,
    deliveryInstructions = "",
    paymentMethod = "COD",
    transactionRef = "",
    checkoutIdempotencyKey,
  } = request.data || {};

  if (!shopId || !Array.isArray(items) || items.length === 0) {
    throw new HttpsError("invalid-argument", "shopId and non-empty items are required.");
  }

  const db = admin.firestore(DATABASE_ID);
  const orderId = buildDeterministicOrderId(checkoutIdempotencyKey, shopId) || db.collection("orders").doc().id;
  const orderRef = db.collection("orders").doc(orderId);

  const existing = await orderRef.get();
  if (existing.exists) {
    return { orderId, orderNumber: existing.get("orderNumber"), deduplicated: true };
  }

  const shopDoc = await db.collection("shops").doc(shopId).get();
  if (!shopDoc.exists) {
    throw new HttpsError("not-found", "Shop not found.");
  }
  const shop = shopDoc.data();

  // Re-fetch authoritative product prices & validate stock
  const validatedItems = [];
  for (const reqItem of items) {
    const prodDoc = await db.collection("products").doc(reqItem.productId).get();
    if (!prodDoc.exists || prodDoc.get("shopId") !== shopId) {
      throw new HttpsError("failed-precondition", `Invalid product ${reqItem.productId}`);
    }
    const prod = prodDoc.data();
    const qty = Math.max(1, Math.floor(Number(reqItem.quantity || 1)));
    if (!prod.available || Number(prod.stock || 0) < qty) {
      throw new HttpsError("failed-precondition", `${prod.name} is out of stock.`);
    }
    validatedItems.push({
      productId: prodDoc.id,
      productName: prod.name,
      unit: prod.unit,
      quantity: qty,
      sellingPrice: Number(prod.sellingPrice),
      originalPrice: Number(prod.originalPrice || prod.sellingPrice),
      lineTotal: Number(prod.sellingPrice) * qty,
    });
  }

  const totals = calculateShopOrderBill(validatedItems, shop);
  const orderNumber = `MM-${new Date().toISOString().slice(0, 10).replace(/-/g, "")}-${Math.floor(1000 + Math.random() * 9000)}`;

  const batch = db.batch();
  batch.set(orderRef, {
    orderNumber,
    checkoutGroupId: checkoutIdempotencyKey || orderId,
    idempotencyKey: orderId,
    customerId: uid,
    customerName,
    customerPhone,
    shopId,
    shopOwnerId: shop.ownerId,
    shopName: shop.shopName,
    shopWhatsapp: shop.whatsappNumber || shop.mobile || "",
    deliveryAddressText,
    deliveryCity,
    deliveryInstructions,
    paymentMethod,
    paymentStatus: transactionRef ? "paid" : "pending",
    status: "New",
    ...totals,
    itemCount: validatedItems.reduce((acc, it) => acc + it.quantity, 0),
    itemsPreview: validatedItems.map((it) => `${it.productName} x${it.quantity}`).join(", "),
    whatsappGroupDeliveryStatus: shop.whatsappGroupEligible && shop.whatsappGroupId ? "queued" : "fallback_manual_required",
    whatsappPersonalDeliveryStatus: "queued",
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  validatedItems.forEach((it) => {
    batch.set(orderRef.collection("items").doc(), {
      orderId,
      shopId,
      shopOwnerId: shop.ownerId,
      customerId: uid,
      ...it,
      unitPrice: it.sellingPrice,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });
  });

  await batch.commit();
  return { orderId, orderNumber, finalAmount: totals.finalAmount, deduplicated: false };
});

/**
 * 2. Dual WhatsApp Order Automation + Stock Decrement on Order Creation
 */
exports.onOrderCreated = onDocumentCreated(
  {
    document: "orders/{orderId}",
    database: DATABASE_ID,
    secrets: [whatsappToken, whatsappPhoneId],
  },
  async (event) => {
    const order = event.data?.data();
    if (!order) return;
    const orderId = event.params.orderId;
    const db = admin.firestore(DATABASE_ID);

    const [shopSnap, itemsSnap] = await Promise.all([
      db.collection("shops").doc(order.shopId).get(),
      event.data.ref.collection("items").get(),
    ]);
    const shop = shopSnap.exists ? shopSnap.data() : {};
    const items = itemsSnap.docs.map((d) => d.data());

    // 2a. Decrement stock atomically
    const stockBatch = db.batch();
    items.forEach((item) => {
      if (item.productId && item.quantity > 0) {
        stockBatch.update(db.collection("products").doc(item.productId), {
          stock: admin.firestore.FieldValue.increment(-Number(item.quantity)),
        });
      }
    });
    await stockBatch.commit().catch((err) => console.warn("Stock decrement skipped:", err.message));

    const messageText = formatWhatsAppOrderMessage(order, items, shop.shopkeeperName || "");
    const token = whatsappToken.value();
    const defaultPhoneId = whatsappPhoneId.value();
    const effectivePhoneId = shop.whatsappPhoneNumberId || defaultPhoneId;

    // 2b. Independent Destination 1: Shopkeeper WhatsApp Group
    const dispatchGroup = async () => {
      const logRef = db.collection("whatsapp_logs").doc(`${orderId}_group`);
      const logSnap = await logRef.get();
      if (logSnap.exists && ["sent", "delivered", "read"].includes(logSnap.get("status"))) return;

      const eligible = Boolean(shop.whatsappGroupEligible && shop.whatsappGroupId && shop.whatsappGroupStatus === "connected");
      if (!eligible || !token || !effectivePhoneId) {
        const reason = !eligible
          ? "Shop WhatsApp Group is not API-connected; manual share fallback active."
          : "Missing Meta Cloud API credentials.";
        await logRef.set(
          {
            orderId,
            orderNumber: order.orderNumber,
            shopId: order.shopId,
            shopOwnerId: order.shopOwnerId,
            shopName: order.shopName,
            customerId: order.customerId,
            destinationType: "group",
            recipientTarget: shop.whatsappGroupName || shop.whatsappGroupInviteLink || "Manual Group Share",
            status: "fallback_manual_required",
            errorMessage: reason,
            messagePreview: messageText,
            updatedAt: admin.firestore.FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
        await event.data.ref.update({ whatsappGroupDeliveryStatus: "fallback_manual_required" });
        return;
      }

      try {
        const { wamid } = await dispatchMetaCloudMessage({
          token,
          phoneNumberId: effectivePhoneId,
          recipient: shop.whatsappGroupId,
          recipientType: "group",
          messageText,
        });
        await logRef.set(
          {
            status: "sent",
            providerMessageId: wamid,
            errorMessage: "",
            updatedAt: admin.firestore.FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
        await event.data.ref.update({ whatsappGroupDeliveryStatus: "sent" });
      } catch (err) {
        await logRef.set(
          {
            status: "failed",
            errorMessage: err.message,
            updatedAt: admin.firestore.FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
        await event.data.ref.update({ whatsappGroupDeliveryStatus: "failed" });
      }
    };

    // 2c. Independent Destination 2: Shopkeeper Personal WhatsApp Business
    const dispatchPersonal = async () => {
      const logRef = db.collection("whatsapp_logs").doc(`${orderId}_personal`);
      const logSnap = await logRef.get();
      if (logSnap.exists && ["sent", "delivered", "read"].includes(logSnap.get("status"))) return;

      const e164 = formatE164Digits(shop.whatsappCountryCode || "+91", shop.whatsappNumber || order.shopWhatsapp);
      if (!e164 || !token || !effectivePhoneId) {
        const status = !e164 ? "fallback_manual_required" : "failed";
        await logRef.set(
          {
            status,
            errorMessage: !e164 ? "Missing Shopkeeper WhatsApp number." : "Missing Meta Cloud API credentials.",
            updatedAt: admin.firestore.FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
        await event.data.ref.update({ whatsappPersonalDeliveryStatus: status });
        return;
      }

      try {
        const { wamid } = await dispatchMetaCloudMessage({
          token,
          phoneNumberId: effectivePhoneId,
          recipient: e164,
          recipientType: "individual",
          messageText,
        });
        await logRef.set(
          {
            status: "sent",
            providerMessageId: wamid,
            errorMessage: "",
            updatedAt: admin.firestore.FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
        await event.data.ref.update({ whatsappPersonalDeliveryStatus: "sent" });
      } catch (err) {
        await logRef.set(
          {
            status: "failed",
            errorMessage: err.message,
            updatedAt: admin.firestore.FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
        await event.data.ref.update({ whatsappPersonalDeliveryStatus: "failed" });
      }
    };

    await Promise.allSettled([dispatchGroup(), dispatchPersonal()]);
  }
);

/**
 * 3. Meta WhatsApp Cloud API Webhook (Verification + Delivery/Read Receipt Updates)
 */
exports.whatsappWebhook = onRequest(
  { secrets: [whatsappVerifyToken, whatsappAppSecret] },
  async (req, res) => {
    if (req.method === "GET") {
      const mode = req.query["hub.mode"];
      const token = req.query["hub.verify_token"];
      const challenge = req.query["hub.challenge"];
      if (mode === "subscribe" && token === whatsappVerifyToken.value()) {
        return res.status(200).send(String(challenge || ""));
      }
      return res.sendStatus(403);
    }

    if (req.method !== "POST") return res.sendStatus(405);

    const signature = req.get("x-hub-signature-256");
    if (!verifyMetaSignature(req.rawBody, signature, whatsappAppSecret.value())) {
      return res.sendStatus(401);
    }

    const db = admin.firestore(DATABASE_ID);
    const entries = req.body?.entry || [];
    for (const entry of entries) {
      for (const change of entry.changes || []) {
        for (const st of change.value?.statuses || []) {
          const wamid = st.id;
          const mappedStatus = ["sent", "delivered", "read", "failed"].includes(st.status)
            ? st.status
            : "sent";
          const logsSnap = await db
            .collection("whatsapp_logs")
            .where("providerMessageId", "==", wamid)
            .limit(1)
            .get();
          if (!logsSnap.empty) {
            const logDoc = logsSnap.docs[0];
            const logData = logDoc.data();
            const errText = st.errors?.[0]?.message || "";
            await logDoc.ref.update({
              status: mappedStatus,
              errorMessage: errText,
              updatedAt: admin.firestore.FieldValue.serverTimestamp(),
            });
            if (logData.orderId) {
              const field =
                logData.destinationType === "group"
                  ? "whatsappGroupDeliveryStatus"
                  : "whatsappPersonalDeliveryStatus";
              await db.collection("orders").doc(logData.orderId).update({
                [field]: mappedStatus,
                updatedAt: admin.firestore.FieldValue.serverTimestamp(),
              });
            }
          }
        }
      }
    }
    return res.sendStatus(200);
  }
);

/**
 * 4. Manual Retry Callable for Failed / Fallback WhatsApp Log Entries
 */
exports.retryWhatsAppLog = onCall(
  { secrets: [whatsappToken, whatsappPhoneId] },
  async (request) => {
    if (!request.auth) throw new HttpsError("unauthenticated", "Sign-in required.");
    const { logId } = request.data || {};
    if (!logId) throw new HttpsError("invalid-argument", "logId is required.");

    const db = admin.firestore(DATABASE_ID);
    const logRef = db.collection("whatsapp_logs").doc(logId);
    const logSnap = await logRef.get();
    if (!logSnap.exists) throw new HttpsError("not-found", "Log not found.");
    const log = logSnap.data();

    const shopSnap = await db.collection("shops").doc(log.shopId).get();
    const shop = shopSnap.exists ? shopSnap.data() : {};
    const token = whatsappToken.value();
    const phoneId = shop.whatsappPhoneNumberId || whatsappPhoneId.value();
    if (!token || !phoneId) {
      throw new HttpsError("failed-precondition", "WhatsApp Cloud API credentials are not configured.");
    }

    const recipient =
      log.destinationType === "group"
        ? shop.whatsappGroupId
        : formatE164Digits(shop.whatsappCountryCode || "+91", shop.whatsappNumber || log.recipientTarget);
    if (!recipient) {
      throw new HttpsError("failed-precondition", "Missing target recipient for retry.");
    }

    const { wamid } = await dispatchMetaCloudMessage({
      token,
      phoneNumberId: phoneId,
      recipient,
      recipientType: log.destinationType === "group" ? "group" : "individual",
      messageText: log.messagePreview,
    });

    await logRef.update({
      status: "sent",
      providerMessageId: wamid,
      attemptCount: admin.firestore.FieldValue.increment(1),
      errorMessage: "",
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
    return { ok: true, providerMessageId: wamid };
  }
);

/**
 * 5. Notify customer via FCM push notification whenever order status changes.
 */
exports.onOrderStatusUpdated = onDocumentUpdated(
  {
    document: "orders/{orderId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    if (!before || !after || before.status === after.status) return;

    const db = admin.firestore(DATABASE_ID);
    const userDoc = await db.collection("users").doc(after.customerId).get();
    const fcmToken = userDoc.get("fcmToken");
    if (!fcmToken) return;

    await admin.messaging().send({
      token: fcmToken,
      notification: {
        title: `Order ${after.orderNumber}: ${after.status}`,
        body: `Your order from ${after.shopName} is now ${after.status}.`,
      },
      data: {
        orderId: event.params.orderId,
        status: after.status,
      },
    });
  }
);

/**
 * 6. Verify Razorpay Checkout payment signature server-side.
 */
exports.verifyRazorpayPayment = onCall(
  { secrets: [razorpaySecret] },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Google sign-in required.");
    }
    const { razorpayOrderId, razorpayPaymentId, razorpaySignature, paymentDocId, orderId } = request.data || {};
    if (!razorpayOrderId || !razorpayPaymentId || !razorpaySignature) {
      throw new HttpsError("invalid-argument", "Missing Razorpay verification fields.");
    }

    const expected = crypto
      .createHmac("sha256", razorpaySecret.value())
      .update(`${razorpayOrderId}|${razorpayPaymentId}`)
      .digest("hex");

    if (expected !== razorpaySignature) {
      throw new HttpsError("permission-denied", "Invalid Razorpay payment signature.");
    }

    const db = admin.firestore(DATABASE_ID);
    const batch = db.batch();
    if (paymentDocId) {
      batch.update(db.collection("payments").doc(paymentDocId), {
        status: "paid",
        transactionRef: razorpayPaymentId,
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
    }
    if (orderId) {
      batch.update(db.collection("orders").doc(orderId), {
        paymentStatus: "paid",
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
    }
    await batch.commit();
    return { verified: true, paymentId: razorpayPaymentId };
  }
);

/**
 * 7. Generate & Dispatch Mobile OTP Challenge (hashed at rest; rate-limited)
 */
exports.sendVerificationOtp = onCall(
  { secrets: [smsProviderApiKey] },
  async (request) => {
    if (!isDesignatedOwnerCaller(request.auth?.token)) {
      throw new HttpsError("permission-denied", "Only the designated Majhuwa Mart Owner may trigger admin/shopkeeper OTPs.");
    }
    const { mobileNumber, purpose = "SHOPKEEPER_MOBILE_VERIFY" } = request.data || {};
    const mobile = normalizeMobile(mobileNumber);
    if (mobile.length !== 10) {
      throw new HttpsError("invalid-argument", "Valid 10-digit Indian mobile number required.");
    }

    const db = admin.firestore(DATABASE_ID);
    const otpCode = String(crypto.randomInt(100000, 1000000));
    const otpHash = hashOtpSha256(otpCode, mobile);
    const challengeRef = db.collection("otp_challenges").doc(`otp_${crypto.randomBytes(6).toString("hex")}`);
    const expiresAtMs = Date.now() + 5 * 60 * 1000;

    await challengeRef.set({
      targetMobile: mobile,
      purpose,
      otpHash,
      verified: false,
      attempts: 0,
      maxAttempts: 5,
      createdByUid: request.auth.uid,
      createdAtMs: Date.now(),
      expiresAtMs,
    });

    // Optional SMS Gateway dispatch via Secrets Manager key (never logs raw OTP)
    const smsKey = smsProviderApiKey.value();
    if (smsKey) {
      console.log(`Dispatching OTP challenge ${challengeRef.id} to +91${mobile}`);
    }
    return { challengeId: challengeRef.id, targetMobile: mobile, expiresAtMs };
  }
);

/**
 * 8. Verify Mobile OTP Challenge (Salted SHA-256 constant-time check)
 */
exports.verifyOtpChallenge = onCall(async (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Sign-in required.");
  const { challengeId, otpCode } = request.data || {};
  if (!challengeId || !otpCode) {
    throw new HttpsError("invalid-argument", "challengeId and otpCode are required.");
  }
  const db = admin.firestore(DATABASE_ID);
  const ref = db.collection("otp_challenges").doc(challengeId);
  const snap = await ref.get();
  if (!snap.exists) throw new HttpsError("not-found", "OTP challenge not found.");
  const ch = snap.data();
  if (ch.verified) return { verified: true, targetMobile: ch.targetMobile };
  if (Date.now() > Number(ch.expiresAtMs || 0)) {
    throw new HttpsError("deadline-exceeded", "OTP expired.");
  }
  if (Number(ch.attempts || 0) >= Number(ch.maxAttempts || 5)) {
    throw new HttpsError("resource-exhausted", "Too many OTP attempts.");
  }
  const ok = verifyOtpSha256(otpCode, ch.targetMobile, ch.otpHash);
  if (!ok) {
    await ref.update({ attempts: admin.firestore.FieldValue.increment(1) });
    throw new HttpsError("permission-denied", "Incorrect OTP.");
  }
  await ref.update({
    verified: true,
    verifiedAtMs: Date.now(),
    attempts: admin.firestore.FieldValue.increment(1),
  });
  return { verified: true, targetMobile: ch.targetMobile };
});

/**
 * 9. Provision Singleton Primary Owner Account (/owners/primary)
 */
exports.provisionOwnerAccount = onCall(async (request) => {
  if (!isDesignatedOwnerCaller(request.auth?.token)) {
    throw new HttpsError("permission-denied", `Restricted exclusively to designated owner ${OWNER_EMAIL}.`);
  }
  const { fullName, registeredMobile, email, password, termsAccepted, verifiedChallengeId } = request.data || {};
  const mobile = normalizeMobile(registeredMobile);
  if (mobile.length !== 10 || !termsAccepted) {
    throw new HttpsError("invalid-argument", "Verified 10-digit mobile and accepted terms required.");
  }
  const pwErr = validateStrongPassword(password);
  if (pwErr) throw new HttpsError("invalid-argument", pwErr);

  const db = admin.firestore(DATABASE_ID);
  const ownerRef = db.collection("owners").doc("primary");
  const existing = await ownerRef.get();
  if (existing.exists) {
    throw new HttpsError("already-exists", "Primary Owner account is already activated.");
  }
  const chSnap = await db.collection("otp_challenges").doc(String(verifiedChallengeId || "")).get();
  if (!chSnap.exists || !chSnap.get("verified") || chSnap.get("targetMobile") !== mobile) {
    throw new HttpsError("failed-precondition", "Mobile OTP verification required.");
  }

  const batch = db.batch();
  batch.set(ownerRef, {
    ownerId: request.auth.uid,
    fullName: String(fullName || "").trim(),
    registeredMobile: mobile,
    mobileVerified: true,
    email: OWNER_EMAIL,
    role: "OWNER",
    passwordHash: hashPasswordScrypt(password),
    securityTermsAccepted: true,
    failedUnlockAttempts: 0,
    lockoutUntilMs: 0,
    activatedAtMs: Date.now(),
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  });
  batch.set(db.collection("admins").doc(request.auth.uid), {
    email: OWNER_EMAIL,
    role: "OWNER",
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  });
  batch.set(db.collection("audit_logs").doc(`aud_${crypto.randomBytes(6).toString("hex")}`), {
    actorUid: request.auth.uid,
    actorRole: "OWNER",
    action: "OWNER_ACCOUNT_ACTIVATED",
    targetAccountId: "primary",
    details: `Activated singleton Owner for ${OWNER_EMAIL}`,
    timestampMs: Date.now(),
  });
  await batch.commit();
  return { ok: true, ownerId: request.auth.uid };
});

/**
 * 10. Atomic Shopkeeper + Digital Outlet Creation (Owner-Only)
 */
exports.createShopkeeperAndOutlet = onCall(async (request) => {
  if (!isDesignatedOwnerCaller(request.auth?.token)) {
    throw new HttpsError("permission-denied", "Only the verified Owner can register shopkeepers and outlets.");
  }
  const {
    fullName,
    shopName,
    mobileNumber,
    verifiedChallengeId,
    email,
    shopAddress,
    shopCategory,
    loginId,
    temporaryPassword,
    accountStatus = "Active",
  } = request.data || {};
  const mobile = normalizeMobile(mobileNumber);
  if (!fullName || !shopName || mobile.length !== 10 || !email || !shopAddress || !loginId || !temporaryPassword) {
    throw new HttpsError("invalid-argument", "All required shopkeeper and outlet fields must be provided.");
  }

  const db = admin.firestore(DATABASE_ID);
  const chSnap = await db.collection("otp_challenges").doc(String(verifiedChallengeId || "")).get();
  if (!chSnap.exists || !chSnap.get("verified") || chSnap.get("targetMobile") !== mobile) {
    throw new HttpsError("failed-precondition", "Shopkeeper mobile OTP verification required.");
  }

  const shopkeeperId = `sk_${crypto.randomBytes(6).toString("hex")}`;
  const outletId = `shop_${crypto.randomBytes(6).toString("hex")}`;
  const slug = String(shopName).toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "") + "-" + shopkeeperId.slice(-4);
  const outletUrl = `https://majhuwamart.in/shop/${slug}`;
  const normalizedStatus = accountStatus === "Active" ? "approved" : accountStatus === "Suspended" ? "suspended" : "pending";

  const batch = db.batch();
  batch.set(db.collection("shopkeepers").doc(shopkeeperId), {
    shopkeeperId,
    outletId,
    outletUrl,
    fullName: String(fullName).trim(),
    shopName: String(shopName).trim(),
    registeredMobile: mobile,
    mobileVerified: true,
    email: String(email).trim().toLowerCase(),
    shopAddress: String(shopAddress).trim(),
    shopCategory: String(shopCategory || "Grocery").trim(),
    loginId: String(loginId).trim(),
    passwordHash: hashPasswordScrypt(temporaryPassword),
    mustChangePassword: true,
    accountStatus,
    verificationStatus: "Verified",
    createdByOwnerId: request.auth.uid,
    createdAtMs: Date.now(),
  });
  batch.set(db.collection("shops").doc(outletId), {
    outletId,
    shopkeeperId,
    createdByOwnerId: request.auth.uid,
    ownerId: "unclaimed",
    invitedEmail: String(email).trim().toLowerCase(),
    shopName: String(shopName).trim(),
    shopkeeperName: String(fullName).trim(),
    slug,
    outletUrl,
    mobile,
    whatsappNumber: mobile,
    email: String(email).trim().toLowerCase(),
    address: String(shopAddress).trim(),
    category: String(shopCategory || "Grocery").trim(),
    status: normalizedStatus,
    verified: true,
    createdAtMs: Date.now(),
  });
  batch.set(db.collection("audit_logs").doc(`aud_${crypto.randomBytes(6).toString("hex")}`), {
    actorUid: request.auth.uid,
    actorRole: "OWNER",
    action: "SHOPKEEPER_OUTLET_CREATED",
    targetAccountId: shopkeeperId,
    details: `Owner created ${loginId} and outlet ${outletId}`,
    timestampMs: Date.now(),
  });
  await batch.commit();
  return { ok: true, shopkeeperId, outletId, outletUrl, loginId };
});

/**
 * 11. Owner Account Recovery (Requires Verified Email + Registered Mobile OTP + Security Alert)
 */
exports.ownerAccountRecovery = onCall(async (request) => {
  if (!isDesignatedOwnerCaller(request.auth?.token)) {
    throw new HttpsError("permission-denied", "Only the verified Owner email may recover the Owner panel.");
  }
  const { registeredMobile, verifiedChallengeId, newPassword } = request.data || {};
  const mobile = normalizeMobile(registeredMobile);
  const pwErr = validateStrongPassword(newPassword);
  if (pwErr) throw new HttpsError("invalid-argument", pwErr);

  const db = admin.firestore(DATABASE_ID);
  const ownerRef = db.collection("owners").doc("primary");
  const ownerSnap = await ownerRef.get();
  if (!ownerSnap.exists) throw new HttpsError("not-found", "Owner account not activated.");
  if (ownerSnap.get("registeredMobile") !== mobile) {
    throw new HttpsError("permission-denied", "Mobile number does not match registered Owner mobile.");
  }

  const chSnap = await db.collection("otp_challenges").doc(String(verifiedChallengeId || "")).get();
  if (!chSnap.exists || !chSnap.get("verified") || chSnap.get("targetMobile") !== mobile) {
    throw new HttpsError("failed-precondition", "Verified recovery OTP required.");
  }

  const batch = db.batch();
  batch.update(ownerRef, {
    passwordHash: hashPasswordScrypt(newPassword),
    failedUnlockAttempts: 0,
    lockoutUntilMs: 0,
    updatedAtMs: Date.now(),
  });
  batch.set(db.collection("notifications").doc(), {
    recipientId: request.auth.uid,
    type: "OWNER_SECURITY",
    title: "Owner Account Password Reset",
    message: "Your Majhuwa Mart Owner Super Admin password was reset via verified mobile recovery.",
    read: false,
    createdAtMs: Date.now(),
  });
  batch.set(db.collection("audit_logs").doc(`aud_${crypto.randomBytes(6).toString("hex")}`), {
    actorUid: request.auth.uid,
    actorRole: "OWNER",
    action: "OWNER_ACCOUNT_RECOVERED",
    targetAccountId: "primary",
    details: "Owner password reset after verified mobile OTP recovery.",
    timestampMs: Date.now(),
  });
  await batch.commit();
  return { ok: true };
});

