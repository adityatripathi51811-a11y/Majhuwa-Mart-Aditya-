const test = require("node:test");
const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const {
  formatInr,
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

test("calculateShopOrderBill computes subtotal, discount, free delivery, tax, and total accurately", () => {
  const items = [
    { productId: "p1", productName: "Basmati Rice", unit: "kg", quantity: 2, sellingPrice: 120, originalPrice: 150 },
    { productId: "p2", productName: "Mustard Oil", unit: "L", quantity: 1, sellingPrice: 180, originalPrice: 200 },
  ];
  const bill = calculateShopOrderBill(items, {
    deliveryAvailable: true,
    deliveryFee: 20,
    freeDeliveryAbove: 300,
  });

  assert.equal(bill.itemsSubtotal, 420);
  assert.equal(bill.discountTotal, 80);
  assert.equal(bill.deliveryCharge, 0);
  assert.equal(bill.taxAmount, 21);
  assert.equal(bill.finalAmount, 441);
});

test("formatE164Digits normalizes 10-digit Indian mobile numbers with country code", () => {
  assert.equal(formatE164Digits("+91", "9876543210"), "919876543210");
  assert.equal(formatE164Digits("+91", "+91 98765-43210"), "919876543210");
  assert.equal(formatE164Digits("+1", "4155551234"), "14155551234");
  assert.equal(formatE164Digits("+91", ""), "");
});

test("buildDeterministicOrderId prevents duplicate order writes across retries", () => {
  assert.equal(buildDeterministicOrderId("chk_abc123", "shop_kirana"), "chk_abc123_shop_kirana");
  assert.equal(buildDeterministicOrderId("", "shop_kirana"), null);
});

test("formatWhatsAppOrderMessage matches the Dual WhatsApp Majhuwa Mart template", () => {
  const order = {
    orderNumber: "MM-20261208-4512",
    shopName: "Aditya Kirana Store",
    customerName: "Rahul Kumar",
    customerPhone: "9876543210",
    deliveryAddressText: "Ward 4, Main Road",
    deliveryCity: "Majhuwa",
    deliveryInstructions: "Call on arrival",
    itemsSubtotal: 240,
    deliveryCharge: 20,
    discountTotal: 30,
    taxAmount: 12,
    finalAmount: 272,
    paymentMethod: "COD",
    paymentStatus: "pending",
    status: "New",
    formattedOrderDate: "08 Dec 2026, 05:30 PM",
  };
  const items = [{ productName: "Aashirvaad Atta", unit: "5kg", quantity: 1, lineTotal: 240 }];

  const msg = formatWhatsAppOrderMessage(order, items, "Aditya Tripathi");

  assert.match(msg, /\*MAJHUWA MART\*/);
  assert.match(msg, /\*NEW CUSTOMER ORDER\*/);
  assert.match(msg, /\*Order ID:\* MM-20261208-4512/);
  assert.match(msg, /Shop Name: Aditya Kirana Store/);
  assert.match(msg, /Shopkeeper: Aditya Tripathi/);
  assert.match(msg, /Instructions: Call on arrival/);
  assert.match(msg, /1\. Aashirvaad Atta \(5kg\) x1 - ₹240/);
  assert.match(msg, /\*GRAND TOTAL: ₹272\*/);
  assert.match(msg, /\*ORDER STATUS: NEW ORDER\*/);
  assert.equal(formatInr(12.5), "₹12.50");
});

test("verifyMetaSignature validates X-Hub-Signature-256 using HMAC-SHA256", () => {
  const secret = "test_app_secret_123";
  const body = Buffer.from(JSON.stringify({ object: "whatsapp_business_account" }), "utf8");
  const validSig = "sha256=" + crypto.createHmac("sha256", secret).update(body).digest("hex");

  assert.equal(verifyMetaSignature(body, validSig, secret), true);
  assert.equal(verifyMetaSignature(body, "sha256=deadbeef", secret), false);
});

test("scrypt password hashing never stores plaintext and verifies constant-time", () => {
  const pw = "Majhuwa@2026!";
  assert.equal(validateStrongPassword(pw), null);
  assert.notEqual(validateStrongPassword("weakpass"), null);

  const h1 = hashPasswordScrypt(pw);
  const h2 = hashPasswordScrypt(pw);
  assert.ok(h1.startsWith("scrypt$"));
  assert.notEqual(h1, h2);
  assert.equal(h1.includes(pw), false);
  assert.equal(verifyPasswordScrypt(pw, h1), true);
  assert.equal(verifyPasswordScrypt("Wrong@2026!", h1), false);
});

test("salted SHA-256 OTP hash validates target mobile + OTP and rejects wrong OTP", () => {
  const hash = hashOtpSha256("482913", "+91 9876543210");
  assert.ok(hash.startsWith("sha256$"));
  assert.equal(hash.includes("482913"), false);
  assert.equal(normalizeMobile("+91 98765-43210"), "9876543210");
  assert.equal(verifyOtpSha256("482913", "9876543210", hash), true);
  assert.equal(verifyOtpSha256("999999", "9876543210", hash), false);
  assert.equal(verifyOtpSha256("482913", "9111111111", hash), false);
});

test("single-owner RBAC accepts only verified designated owner email", () => {
  assert.equal(isDesignatedOwnerCaller({ email: OWNER_EMAIL, email_verified: true }), true);
  assert.equal(isDesignatedOwnerCaller({ email: OWNER_EMAIL, email_verified: false }), false);
  assert.equal(isDesignatedOwnerCaller({ email: "other@gmail.com", email_verified: true }), false);
  assert.equal(isDesignatedOwnerCaller(null), false);
});
