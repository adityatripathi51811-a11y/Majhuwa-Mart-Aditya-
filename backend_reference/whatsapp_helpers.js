"use strict";

const crypto = require("node:crypto");

const TAX_RATE = 0.05;

function roundCurrency(value) {
  return Math.round(Number(value || 0) * 100) / 100;
}

function formatInr(amount) {
  const rounded = roundCurrency(amount);
  return Number.isInteger(rounded) ? `₹${rounded}` : `₹${rounded.toFixed(2)}`;
}

function formatE164Digits(countryCode, number) {
  const rawDigits = String(number || "").replace(/\D/g, "");
  if (!rawDigits) return "";
  const ccDigits = String(countryCode || "+91").replace(/\D/g, "") || "91";
  if (rawDigits.length === 10 && !rawDigits.startsWith(ccDigits)) {
    return `${ccDigits}${rawDigits}`;
  }
  return rawDigits;
}

function buildDeterministicOrderId(checkoutIdempotencyKey, shopId) {
  const cleanKey = String(checkoutIdempotencyKey || "")
    .replace(/[^a-zA-Z0-9_-]/g, "")
    .slice(0, 48);
  const cleanShop = String(shopId || "")
    .replace(/[^a-zA-Z0-9_-]/g, "")
    .slice(0, 32);
  if (!cleanKey) return null;
  return `${cleanKey}_${cleanShop}`;
}

function calculateShopOrderBill(items, shop = {}) {
  const itemsSubtotal = roundCurrency(
    items.reduce((sum, item) => sum + Number(item.sellingPrice || 0) * Number(item.quantity || 0), 0)
  );
  const mrpTotal = roundCurrency(
    items.reduce(
      (sum, item) =>
        sum + Math.max(Number(item.originalPrice || 0), Number(item.sellingPrice || 0)) * Number(item.quantity || 0),
      0
    )
  );
  const discountTotal = roundCurrency(Math.max(0, mrpTotal - itemsSubtotal));
  const freeAbove = Number(shop.freeDeliveryAbove || 0);
  const deliveryCharge =
    shop.deliveryAvailable === false
      ? 0
      : freeAbove > 0 && itemsSubtotal >= freeAbove
      ? 0
      : roundCurrency(shop.deliveryFee ?? 20);
  const taxAmount = roundCurrency(itemsSubtotal * TAX_RATE);
  const finalAmount = roundCurrency(itemsSubtotal + deliveryCharge + taxAmount);

  return {
    itemsSubtotal,
    discountTotal,
    deliveryCharge,
    taxAmount,
    finalAmount,
  };
}

function formatWhatsAppOrderMessage(order, items = [], shopkeeperName = "") {
  const itemLines =
    items.length > 0
      ? items
          .map(
            (it, idx) =>
              `${idx + 1}. ${it.productName} (${it.unit || "piece"}) x${it.quantity} - ${formatInr(it.lineTotal)}`
          )
          .join("\n")
      : `1. ${order.itemsPreview || "Order Items"} - ${formatInr(order.itemsSubtotal)}`;

  const statusHeading =
    order.status === "New" || order.status === "Order Placed"
      ? "NEW ORDER"
      : String(order.status || "NEW ORDER").toUpperCase();

  const lines = [
    "*MAJHUWA MART*",
    "*NEW CUSTOMER ORDER*",
    "",
    `*Order ID:* ${order.orderNumber}`,
    "",
    "*OUTLET DETAILS:*",
    `Shop Name: ${order.shopName}`,
    `Shopkeeper: ${shopkeeperName || "Outlet Partner"}`,
    "",
    "*CUSTOMER DETAILS:*",
    `Name: ${order.customerName}`,
    `Mobile: ${order.customerPhone}`,
    `Address: ${order.deliveryAddressText}, ${order.deliveryCity}`,
  ];
  if (order.deliveryInstructions) {
    lines.push(`Instructions: ${order.deliveryInstructions}`);
  }
  lines.push(
    "",
    "*ORDER PRODUCTS:*",
    itemLines,
    "",
    "*BILL SUMMARY:*",
    `Subtotal: ${formatInr(order.itemsSubtotal)}`,
    `Delivery Charge: ${formatInr(order.deliveryCharge)}`,
    `Discount: -${formatInr(order.discountTotal)}`,
    `Taxes & Charges: ${formatInr(order.taxAmount)}`,
    `*GRAND TOTAL: ${formatInr(order.finalAmount)}*`,
    "",
    `*Payment Method:* ${order.paymentMethod} (${String(order.paymentStatus || "pending").toUpperCase()})`,
    `*Order Date:* ${order.formattedOrderDate || new Date().toUTCString()}`,
    `*ORDER STATUS: ${statusHeading}*`
  );
  return lines.join("\n");
}

function verifyMetaSignature(rawBodyBuffer, signatureHeader, appSecret) {
  if (!rawBodyBuffer || !signatureHeader || !appSecret) return false;
  const expected =
    "sha256=" + crypto.createHmac("sha256", appSecret).update(rawBodyBuffer).digest("hex");
  const sigBuf = Buffer.from(String(signatureHeader), "utf8");
  const expBuf = Buffer.from(expected, "utf8");
  if (sigBuf.length !== expBuf.length) return false;
  return crypto.timingSafeEqual(sigBuf, expBuf);
}

module.exports = {
  roundCurrency,
  formatInr,
  formatE164Digits,
  buildDeterministicOrderId,
  calculateShopOrderBill,
  formatWhatsAppOrderMessage,
  verifyMetaSignature,
};
