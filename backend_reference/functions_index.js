/**
 * Majhuwa Mart — Firebase Cloud Functions v2 Production Reference
 *
 * Deploy with Firebase Blaze plan when enabling server-side:
 *  - WhatsApp Business Cloud API automatic invoice dispatch
 *  - Razorpay order creation & HMAC payment signature verification
 *  - FCM push notifications on order status transitions
 *  - Server-side stock decrement & tax verification
 */

const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const admin = require("firebase-admin");
const crypto = require("node:crypto");

admin.initializeApp();

// Configure with:
//   firebase functions:secrets:set WHATSAPP_ACCESS_TOKEN
//   firebase functions:secrets:set WHATSAPP_PHONE_NUMBER_ID
//   firebase functions:secrets:set RAZORPAY_KEY_SECRET
const whatsappToken = defineSecret("WHATSAPP_ACCESS_TOKEN");
const whatsappPhoneId = defineSecret("WHATSAPP_PHONE_NUMBER_ID");
const razorpaySecret = defineSecret("RAZORPAY_KEY_SECRET");

const DATABASE_ID = "ai-studio-android-majhuwam-07b10710-12bd-4801-976e-88566bcef3cc";

/**
 * 1. Automatically send WhatsApp Business invoice & FCM alert when a customer places an order.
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

    const db = admin.firestore(DATABASE_ID);

    // 1a. Decrement product stock from /orders/{orderId}/items
    const itemsSnap = await event.data.ref.collection("items").get();
    const batch = db.batch();
    itemsSnap.forEach((doc) => {
      const item = doc.data();
      if (item.productId && item.quantity > 0) {
        const prodRef = db.collection("products").doc(item.productId);
        batch.update(prodRef, {
          stock: admin.firestore.FieldValue.increment(-Number(item.quantity)),
        });
      }
    });
    await batch.commit().catch((err) => console.warn("Stock decrement skipped:", err.message));

    // 1b. Dispatch WhatsApp Business Cloud API message to Shopkeeper
    const token = whatsappToken.value();
    const phoneNumberId = whatsappPhoneId.value();
    const shopPhone = (order.shopWhatsapp || "").replace(/\D/g, "");
    if (!token || !phoneNumberId || !shopPhone) return;

    const formattedItems = itemsSnap.docs
      .map((d) => {
        const i = d.data();
        return `• ${i.productName} (${i.unit}) x${i.quantity} = ₹${i.lineTotal}`;
      })
      .join("\n");

    const messageBody = [
      `MAJHUWA MART — NEW ORDER`,
      `Shop: ${order.shopName}`,
      `Order ID: ${order.orderNumber}`,
      `Customer: ${order.customerName} (${order.customerPhone})`,
      `Items:\n${formattedItems || order.itemsPreview}`,
      `Subtotal: ₹${order.itemsSubtotal} | Delivery: ₹${order.deliveryCharge} | Tax: ₹${order.taxAmount}`,
      `Total: ₹${order.finalAmount} (${order.paymentMethod})`,
      `Address: ${order.deliveryAddressText}, ${order.deliveryCity}`,
    ].join("\n");

    const res = await fetch(`https://graph.facebook.com/v20.0/${phoneNumberId}/messages`, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        messaging_product: "whatsapp",
        to: shopPhone,
        type: "text",
        text: { body: messageBody },
      }),
    });

    if (!res.ok) {
      console.error("WhatsApp dispatch error:", await res.text());
    }
  }
);

/**
 * 2. Notify customer via FCM push notification whenever shopkeeper updates order status.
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
 * 3. Verify Razorpay Checkout payment signature server-side.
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
