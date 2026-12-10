const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_001";
const ADMIN_EMAIL = "adityatripathi51811@gmail.com";
const SHOPKEEPER_UID = "shop_owner_001";
const SHOPKEEPER_EMAIL = "aditya.kirana@example.com";
const OTHER_SHOP_UID = "shop_owner_002";
const CUSTOMER_UID = "customer_001";
const OTHER_CUSTOMER_UID = "customer_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function adminCtx() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function shopkeeperCtx() {
  return testEnv.authenticatedContext(SHOPKEEPER_UID, {
    email: SHOPKEEPER_EMAIL,
    email_verified: true,
  });
}

function validShopPayload(overrides = {}) {
  const now = pastDate();
  return {
    ownerId: SHOPKEEPER_UID,
    invitedEmail: SHOPKEEPER_EMAIL,
    shopName: "Aditya Kirana Store",
    slug: "aditya-kirana-store",
    outletUrl: "majhuwamart.app/shop/aditya-kirana-store",
    shopkeeperName: "Aditya Kumar",
    mobile: "9876543210",
    whatsappNumber: "919876543210",
    email: SHOPKEEPER_EMAIL,
    address: "Main Chowk, Majhuwa",
    locationArea: "Majhuwa Chowk",
    category: "Grocery",
    description: "Daily essentials and fresh staples",
    logoUrl: "preset:kirana_logo",
    bannerUrl: "preset:kirana_banner",
    operatingHours: "7:00 AM - 10:00 PM",
    themeColorHex: "#0D6E4F",
    layoutStyle: "featured_showcase",
    status: "approved",
    deliveryAvailable: true,
    deliveryFee: 20,
    freeDeliveryAbove: 299,
    estimatedDeliveryMins: 30,
    ratingAverage: 4.8,
    ratingCount: 12,
    featured: true,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validProductPayload(shopId = "shop_aditya", overrides = {}) {
  const now = pastDate();
  return {
    shopId,
    shopOwnerId: SHOPKEEPER_UID,
    shopName: "Aditya Kirana Store",
    name: "Premium Basmati Rice",
    description: "Aged aromatic long-grain basmati rice",
    category: "Grocery",
    brand: "India Gate",
    imageUrls: ["preset:kirana_banner"],
    sellingPrice: 120,
    originalPrice: 145,
    discountPercent: 17,
    unit: "kg",
    unitQuantityLabel: "1 kg",
    stock: 40,
    available: true,
    featured: true,
    ratingAverage: 4.7,
    ratingCount: 8,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("shops").where("status", "==", "approved").get());
  await assertFails(unauthDb.collection("products").where("available", "==", true).get());
  await assertFails(unauthDb.collection("categories").get());
  await assertFails(unauthDb.collection("users").doc(CUSTOMER_UID).get());
  await assertFails(unauthDb.collection("orders").where("customerId", "==", CUSTOMER_UID).get());
});

test("User profile isolation, privilege escalation block, and spoofed admin email rejection", async () => {
  const now = pastDate();
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID, {
    email: "cust@example.com",
    email_verified: true,
  }).firestore();

  // Customer cannot self-assign admin or shopkeeper role
  await assertFails(
    customerDb.collection("users").doc(CUSTOMER_UID).set({
      userId: CUSTOMER_UID,
      fullName: "Hacker",
      email: "cust@example.com",
      role: "admin",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Customer can create valid customer profile
  await assertSucceeds(
    customerDb.collection("users").doc(CUSTOMER_UID).set({
      userId: CUSTOMER_UID,
      fullName: "Rohan Sharma",
      email: "cust@example.com",
      phone: "9811122233",
      role: "customer",
      locationCity: "Majhuwa",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Customer cannot escalate role on update
  await assertFails(
    customerDb.collection("users").doc(CUSTOMER_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Customer can update allowed profile fields
  await assertSucceeds(
    customerDb.collection("users").doc(CUSTOMER_UID).update({
      fullName: "Rohan K. Sharma",
      phone: "9811122244",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Other customer cannot read PII
  const otherDb = testEnv.authenticatedContext(OTHER_CUSTOMER_UID).firestore();
  await assertFails(otherDb.collection("users").doc(CUSTOMER_UID).get());

  // Spoofed unverified admin email cannot list users or create categories
  const spoofDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(spoofDb.collection("users").get());
  await assertFails(
    spoofDb.collection("categories").doc("cat_test").set({
      name: "Spoof",
      iconName: "store",
      accentHex: "#0B4F3A",
      displayOrder: 1,
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Shop lifecycle: admin creation, invitation claim, shopkeeper branding update, customer query alignment", async () => {
  const adminDb = adminCtx().firestore();
  const shopkeeperDb = shopkeeperCtx().firestore();
  const otherShopDb = testEnv.authenticatedContext(OTHER_SHOP_UID).firestore();
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();

  // Admin creates an unclaimed pre-approved shop for invited shopkeeper email
  await assertSucceeds(
    adminDb.collection("shops").doc("shop_aditya").set(
      validShopPayload({ ownerId: "unclaimed", status: "approved" })
    )
  );

  // Invited verified shopkeeper can query by invitedEmail and claim ownership
  await assertSucceeds(
    shopkeeperDb.collection("shops").where("invitedEmail", "==", SHOPKEEPER_EMAIL).get()
  );
  await assertSucceeds(
    shopkeeperDb.collection("shops").doc("shop_aditya").update({
      ownerId: SHOPKEEPER_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Shopkeeper can update own branding, but NOT status or featured
  await assertSucceeds(
    shopkeeperDb.collection("shops").doc("shop_aditya").update({
      themeColorHex: "#14532D",
      layoutStyle: "classic_grid",
      deliveryFee: 15,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    shopkeeperDb.collection("shops").doc("shop_aditya").update({
      featured: true,
      status: "suspended",
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Another shopkeeper cannot modify Aditya Kirana Store
  await assertFails(
    otherShopDb.collection("shops").doc("shop_aditya").update({
      shopName: "Hijacked Store",
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Customer filtered query succeeds; unfiltered query fails
  await assertSucceeds(
    customerDb.collection("shops").where("status", "==", "approved").get()
  );
  await assertFails(customerDb.collection("shops").get());
});

test("Products: shop ownership enforcement, @DocumentId trap protection, and query alignment", async () => {
  const adminDb = adminCtx().firestore();
  const shopkeeperDb = shopkeeperCtx().firestore();
  const otherShopDb = testEnv.authenticatedContext(OTHER_SHOP_UID).firestore();
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("shops").doc("shop_aditya").set(validShopPayload());
  });

  // Reject payload containing extra 'id' key (@DocumentId parity)
  await assertFails(
    shopkeeperDb.collection("products").doc("prod_1").set(
      validProductPayload("shop_aditya", { id: "prod_1" })
    )
  );

  // Shopkeeper creates product in own shop
  await assertSucceeds(
    shopkeeperDb.collection("products").doc("prod_1").set(validProductPayload("shop_aditya"))
  );

  // Other shopkeeper cannot create or edit product in Aditya Kirana Store
  await assertFails(
    otherShopDb.collection("products").doc("prod_2").set(
      validProductPayload("shop_aditya", { shopOwnerId: OTHER_SHOP_UID })
    )
  );
  await assertFails(
    otherShopDb.collection("products").doc("prod_1").update({
      sellingPrice: 1,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Customer filtered queries succeed; unfiltered fails
  await assertSucceeds(
    customerDb.collection("products").where("available", "==", true).get()
  );
  await assertSucceeds(
    customerDb.collection("products")
      .where("shopId", "==", "shop_aditya")
      .where("available", "==", true)
      .get()
  );
  await assertFails(customerDb.collection("products").get());

  // Admin can query unfiltered
  await assertSucceeds(adminDb.collection("products").get());
});

test("Orders & Order Items: multi-shop split isolation, atomic batch, status transitions, and terminal lock", async () => {
  const shopkeeperDb = shopkeeperCtx().firestore();
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const otherCustomerDb = testEnv.authenticatedContext(OTHER_CUSTOMER_UID).firestore();
  const now = pastDate(5000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("shops").doc("shop_aditya").set(validShopPayload());
  });

  // Customer places order + line item atomically
  const batch = customerDb.batch();
  const orderRef = customerDb.collection("orders").doc("order_1");
  const itemRef = orderRef.collection("items").doc("item_1");
  batch.set(orderRef, {
    orderNumber: "MM-20261205-1001",
    checkoutGroupId: "grp_1",
    customerId: CUSTOMER_UID,
    customerName: "Rohan Sharma",
    customerPhone: "9811122233",
    shopId: "shop_aditya",
    shopOwnerId: SHOPKEEPER_UID,
    shopName: "Aditya Kirana Store",
    shopWhatsapp: "919876543210",
    deliveryAddressText: "House 12, Majhuwa Road",
    deliveryCity: "Majhuwa",
    paymentMethod: "UPI",
    paymentStatus: "paid",
    status: "Order Placed",
    itemsSubtotal: 240,
    discountTotal: 50,
    deliveryCharge: 20,
    taxAmount: 12,
    finalAmount: 272,
    itemCount: 2,
    itemsPreview: "Premium Basmati Rice x2",
    estimatedDeliveryText: "30 mins",
    createdAt: now,
    updatedAt: now,
  });
  batch.set(itemRef, {
    orderId: "order_1",
    shopId: "shop_aditya",
    shopOwnerId: SHOPKEEPER_UID,
    customerId: CUSTOMER_UID,
    productId: "prod_1",
    productName: "Premium Basmati Rice",
    unit: "1 kg",
    quantity: 2,
    unitPrice: 120,
    originalPrice: 145,
    lineTotal: 240,
    createdAt: now,
  });
  await assertSucceeds(batch.commit());

  // Customer & shopkeeper filtered queries work (including subcollection items)
  await assertSucceeds(
    customerDb.collection("orders").where("customerId", "==", CUSTOMER_UID).get()
  );
  await assertSucceeds(
    customerDb.collection("orders").doc("order_1").collection("items")
      .where("customerId", "==", CUSTOMER_UID).get()
  );
  await assertSucceeds(
    shopkeeperDb.collection("orders").where("shopOwnerId", "==", SHOPKEEPER_UID).get()
  );
  await assertSucceeds(
    shopkeeperDb.collection("orders").doc("order_1").collection("items")
      .where("shopOwnerId", "==", SHOPKEEPER_UID).get()
  );

  // Other customer cannot read or list
  await assertFails(otherCustomerDb.collection("orders").doc("order_1").get());
  await assertFails(otherCustomerDb.collection("orders").get());

  // Shopkeeper advances status and assigns delivery partner
  await assertSucceeds(
    shopkeeperDb.collection("orders").doc("order_1").update({
      status: "Out for Delivery",
      deliveryPartnerName: "Vikram Yadav",
      deliveryPartnerPhone: "9899001122",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Customer cannot cancel once Out for Delivery
  await assertFails(
    customerDb.collection("orders").doc("order_1").update({
      status: "Cancelled",
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Shopkeeper marks Delivered -> Customer requests refund -> Admin refunds -> Terminal state locked for shopkeeper
  await assertSucceeds(
    shopkeeperDb.collection("orders").doc("order_1").update({
      status: "Delivered",
      updatedAt: new Date(Date.now() - 250),
    })
  );
  await assertSucceeds(
    customerDb.collection("orders").doc("order_1").update({
      status: "Refund Requested",
      paymentStatus: "refund_requested",
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertSucceeds(
    adminCtx().firestore().collection("orders").doc("order_1").update({
      status: "Refunded",
      paymentStatus: "refunded",
      updatedAt: new Date(Date.now() - 150),
    })
  );
  await assertFails(
    shopkeeperDb.collection("orders").doc("order_1").update({
      status: "Preparing",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Notifications: recipient isolation and promo broadcast restriction", async () => {
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const adminDb = adminCtx().firestore();
  const now = pastDate();

  // Non-admin cannot send global PROMO broadcast
  await assertFails(
    customerDb.collection("notifications").doc("notif_promo").set({
      recipientId: "all",
      type: "PROMO",
      title: "Fake Promo",
      message: "Free stuff",
      read: false,
      createdAt: now,
    })
  );

  // Customer can notify shopkeeper on new order
  await assertSucceeds(
    customerDb.collection("notifications").doc("notif_order").set({
      recipientId: SHOPKEEPER_UID,
      type: "NEW_ORDER",
      title: "New Order Received",
      message: "Order MM-1001 for Rs. 272",
      relatedId: "order_1",
      read: false,
      createdAt: now,
    })
  );

  // Admin can send global PROMO
  await assertSucceeds(
    adminDb.collection("notifications").doc("notif_promo").set({
      recipientId: "all",
      type: "PROMO",
      title: "Weekend Mega Saver",
      message: "Save up to 25% across Majhuwa Mart stores",
      read: false,
      createdAt: now,
    })
  );

  // Shopkeeper can read own notifications and mark read
  await assertSucceeds(
    shopkeeperCtx().firestore().collection("notifications")
      .where("recipientId", "==", SHOPKEEPER_UID).get()
  );
  await assertSucceeds(
    shopkeeperCtx().firestore().collection("notifications").doc("notif_order").update({
      read: true,
    })
  );
});

test("User addresses, cart_items, payments, and reviews enforce ownership and validation", async () => {
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const otherCustomerDb = testEnv.authenticatedContext(OTHER_CUSTOMER_UID).firestore();
  const shopkeeperDb = shopkeeperCtx().firestore();
  const now = pastDate();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("shops").doc("shop_aditya").set(validShopPayload());
  });

  // Addresses: owner CRUD works, other customer blocked
  await assertSucceeds(
    customerDb.collection("users").doc(CUSTOMER_UID).collection("addresses").doc("addr_1").set({
      userId: CUSTOMER_UID,
      label: "Home",
      recipientName: "Rohan Sharma",
      phone: "9811122233",
      streetLine: "Ward 4, Main Bazar",
      city: "Majhuwa",
      pincode: "845401",
      defaultAddress: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    otherCustomerDb.collection("users").doc(CUSTOMER_UID).collection("addresses").get()
  );

  // Cart items: owner CRUD works, other customer blocked
  await assertSucceeds(
    customerDb.collection("users").doc(CUSTOMER_UID).collection("cart_items").doc("c_1").set({
      userId: CUSTOMER_UID,
      shopId: "shop_aditya",
      shopName: "Aditya Kirana Store",
      productId: "prod_1",
      productName: "Basmati Rice",
      unit: "1 kg",
      sellingPrice: 120,
      originalPrice: 145,
      quantity: 2,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    otherCustomerDb.collection("users").doc(CUSTOMER_UID).collection("cart_items").doc("c_1").delete()
  );

  // Payments: customer creates, shopkeeper marks paid, refunded state is terminal for non-admin
  await assertSucceeds(
    customerDb.collection("payments").doc("pay_1").set({
      orderId: "order_1",
      orderNumber: "MM-20261205-1001",
      customerId: CUSTOMER_UID,
      shopId: "shop_aditya",
      shopOwnerId: SHOPKEEPER_UID,
      shopName: "Aditya Kirana Store",
      amount: 272,
      method: "COD",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    shopkeeperDb.collection("payments").doc("pay_1").update({
      status: "paid",
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    otherCustomerDb.collection("payments").doc("pay_1").get()
  );

  // Reviews: customer creates verified review, cannot spoof another customerId
  await assertSucceeds(
    customerDb.collection("reviews").doc("rev_1").set({
      shopId: "shop_aditya",
      productId: "prod_1",
      customerId: CUSTOMER_UID,
      customerName: "Rohan Sharma",
      rating: 5,
      comment: "Super fast delivery and fresh grains!",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    otherCustomerDb.collection("reviews").doc("rev_2").set({
      shopId: "shop_aditya",
      customerId: CUSTOMER_UID,
      customerName: "Impersonator",
      rating: 1,
      comment: "Fake",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Favorites and Dual WhatsApp logs enforce ownership, honest statuses, and retry rules", async () => {
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const otherCustomerDb = testEnv.authenticatedContext(OTHER_CUSTOMER_UID).firestore();
  const shopkeeperDb = shopkeeperCtx().firestore();
  const adminDb = adminCtx().firestore();
  const now = pastDate(3000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("shops").doc("shop_aditya").set(
      validShopPayload({
        whatsappCountryCode: "+91",
        whatsappPersonalStatus: "connected",
        whatsappGroupName: "Majhuwa Dispatch Group",
        whatsappGroupInviteLink: "https://chat.whatsapp.com/test",
        whatsappGroupEligible: false,
        whatsappGroupStatus: "fallback_invite_only",
      })
    );
  });

  // Favorites: customer creates/deletes own favorite; other customer blocked
  await assertSucceeds(
    customerDb.collection("users").doc(CUSTOMER_UID).collection("favorites").doc("prod_1").set({
      userId: CUSTOMER_UID,
      productId: "prod_1",
      shopId: "shop_aditya",
      shopName: "Aditya Kirana Store",
      productName: "Premium Basmati Rice",
      sellingPrice: 120,
      imageKey: "preset:kirana_banner",
      createdAt: now,
    })
  );
  await assertFails(
    otherCustomerDb.collection("users").doc(CUSTOMER_UID).collection("favorites").get()
  );

  // Batch create New order + Dual WhatsApp logs (group fallback + personal queued)
  const batch = customerDb.batch();
  const orderRef = customerDb.collection("orders").doc("order_dual_1");
  const groupLogRef = customerDb.collection("whatsapp_logs").doc("order_dual_1_group");
  const personalLogRef = customerDb.collection("whatsapp_logs").doc("order_dual_1_personal");

  batch.set(orderRef, {
    orderNumber: "MM-20261208-2001",
    checkoutGroupId: "grp_dual_1",
    idempotencyKey: "idem_dual_1_shop_aditya",
    customerId: CUSTOMER_UID,
    customerName: "Rohan Sharma",
    customerPhone: "9811122233",
    shopId: "shop_aditya",
    shopOwnerId: SHOPKEEPER_UID,
    shopName: "Aditya Kirana Store",
    shopWhatsapp: "919876543210",
    deliveryAddressText: "Ward 4, Majhuwa",
    deliveryCity: "Majhuwa",
    deliveryInstructions: "Leave at front gate",
    paymentMethod: "UPI",
    paymentStatus: "pending",
    status: "New",
    itemsSubtotal: 120,
    discountTotal: 25,
    deliveryCharge: 20,
    taxAmount: 6,
    finalAmount: 146,
    itemCount: 1,
    itemsPreview: "Premium Basmati Rice x1",
    whatsappGroupDeliveryStatus: "fallback_manual_required",
    whatsappPersonalDeliveryStatus: "queued",
    createdAt: now,
    updatedAt: now,
  });
  batch.set(groupLogRef, {
    orderId: "order_dual_1",
    orderNumber: "MM-20261208-2001",
    shopId: "shop_aditya",
    shopOwnerId: SHOPKEEPER_UID,
    shopName: "Aditya Kirana Store",
    customerId: CUSTOMER_UID,
    destinationType: "group",
    recipientTarget: "Majhuwa Dispatch Group",
    status: "fallback_manual_required",
    attemptCount: 0,
    idempotencyKey: "idem_dual_1_shop_aditya_group",
    messagePreview: "MAJHUWA MART / NEW CUSTOMER ORDER",
    createdAt: now,
    updatedAt: now,
  });
  batch.set(personalLogRef, {
    orderId: "order_dual_1",
    orderNumber: "MM-20261208-2001",
    shopId: "shop_aditya",
    shopOwnerId: SHOPKEEPER_UID,
    shopName: "Aditya Kirana Store",
    customerId: CUSTOMER_UID,
    destinationType: "personal",
    recipientTarget: "+919876543210",
    status: "queued",
    attemptCount: 1,
    idempotencyKey: "idem_dual_1_shop_aditya_personal",
    messagePreview: "MAJHUWA MART / NEW CUSTOMER ORDER",
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  // Customer cannot forge a 'sent' WhatsApp log
  await assertFails(
    customerDb.collection("whatsapp_logs").doc("order_dual_1_forged").set({
      orderId: "order_dual_1",
      orderNumber: "MM-20261208-2001",
      shopId: "shop_aditya",
      shopOwnerId: SHOPKEEPER_UID,
      shopName: "Aditya Kirana Store",
      customerId: CUSTOMER_UID,
      destinationType: "personal",
      recipientTarget: "+919876543210",
      status: "sent",
      attemptCount: 1,
      idempotencyKey: "forged_key",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Shopkeeper can read own logs and re-queue a failed/fallback log; cannot spoof 'delivered'
  await assertSucceeds(
    shopkeeperDb.collection("whatsapp_logs").where("shopOwnerId", "==", SHOPKEEPER_UID).get()
  );
  await assertSucceeds(
    shopkeeperDb.collection("whatsapp_logs").doc("order_dual_1_group").update({
      status: "queued",
      attemptCount: 1,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    shopkeeperDb.collection("whatsapp_logs").doc("order_dual_1_personal").update({
      status: "delivered",
      attemptCount: 2,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Admin can record webhook 'sent'/'delivered' and read all logs
  await assertSucceeds(adminDb.collection("whatsapp_logs").get());
  await assertSucceeds(
    adminDb.collection("whatsapp_logs").doc("order_dual_1_personal").update({
      status: "delivered",
      providerMessageId: "wamid.HBgMOTE5ODc2NTQzMjEw",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Other customer cannot view logs
  await assertFails(otherCustomerDb.collection("whatsapp_logs").doc("order_dual_1_personal").get());

  // Shopkeeper can mark order Rejected (and Rejected becomes terminal for shopkeeper)
  await assertSucceeds(
    shopkeeperDb.collection("orders").doc("order_dual_1").update({
      status: "Rejected",
      updatedAt: new Date(Date.now() - 150),
    })
  );
  await assertFails(
    shopkeeperDb.collection("orders").doc("order_dual_1").update({
      status: "Confirmed",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Single-Owner RBAC: blocks public owner claim, enforces salted hashes, restricts shopkeeper & outlet creation, and locks audit logs", async () => {
  const adminDb = adminCtx().firestore();
  const shopkeeperDb = shopkeeperCtx().firestore();
  const otherShopDb = testEnv.authenticatedContext(OTHER_SHOP_UID, {
    email: "other@example.com",
    email_verified: true,
  }).firestore();
  const customerDb = testEnv.authenticatedContext(CUSTOMER_UID, {
    email: "cust@example.com",
    email_verified: true,
  }).firestore();
  const now = pastDate(3000);

  // 1. Customer or ordinary shopkeeper CANNOT claim /owners/primary or /owners/secondary
  const ownerPayload = (uid, email, hash = "pbkdf2$120000$c2FsdDEyMzQ1Njc4OTA=$aGFzaDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTI=") => ({
    ownerId: uid,
    fullName: "Aditya Tripathi",
    verifiedMobileNumber: "9876543210",
    mobileVerified: true,
    email,
    passwordHash: hash,
    role: "OWNER",
    accountStatus: "active",
    failedLoginAttempts: 0,
    lockedUntilEpochMs: 0,
    securityTermsAccepted: true,
    createdAt: now,
    updatedAt: now,
  });

  await assertFails(customerDb.collection("owners").doc("primary").set(ownerPayload(CUSTOMER_UID, "cust@example.com")));
  await assertFails(shopkeeperDb.collection("owners").doc("primary").set(ownerPayload(SHOPKEEPER_UID, SHOPKEEPER_EMAIL)));
  await assertFails(adminDb.collection("owners").doc("secondary").set(ownerPayload(ADMIN_UID, ADMIN_EMAIL)));

  // 2. Designated owner CANNOT store plaintext password
  await assertFails(
    adminDb.collection("owners").doc("primary").set(ownerPayload(ADMIN_UID, ADMIN_EMAIL, "MyPlainPassword123!"))
  );

  // 3. Designated owner activates /owners/primary with salted PBKDF2 hash
  await assertSucceeds(
    adminDb.collection("owners").doc("primary").set(ownerPayload(ADMIN_UID, ADMIN_EMAIL))
  );

  // Customer & shopkeeper CANNOT read /owners/primary (no passwordHash leak) or delete it
  await assertFails(customerDb.collection("owners").doc("primary").get());
  await assertFails(shopkeeperDb.collection("owners").doc("primary").get());
  await assertFails(adminDb.collection("owners").doc("primary").delete());

  // 4. Customer & ordinary shopkeeper CANNOT self-create /shops or /shopkeepers
  await assertFails(
    customerDb.collection("shops").doc("shop_rogue").set(validShopPayload({ ownerId: CUSTOMER_UID, status: "pending", featured: false }))
  );
  await assertFails(
    shopkeeperDb.collection("shops").doc("shop_second").set(validShopPayload({ ownerId: SHOPKEEPER_UID, status: "pending", featured: false }))
  );
  await assertFails(
    shopkeeperDb.collection("shopkeepers").doc("sk_rogue").set({
      shopkeeperId: "sk_rogue",
      ownerId: SHOPKEEPER_UID,
      claimedUserId: "unclaimed",
      fullName: "Rogue",
      shopName: "Rogue Store",
      mobileNumber: "9999999999",
      verificationStatus: "verified",
      email: "rogue@example.com",
      shopAddress: "Street 1",
      shopCategory: "Grocery",
      loginId: "MM-SK-ROGUE",
      passwordHash: "pbkdf2$120000$c2FsdDEyMzQ1Njc4OTA=$aGFzaDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTI=",
      mustChangePassword: true,
      outletId: "shop_rogue",
      outletUrl: "majhuwamart.app/shop/rogue",
      accountStatus: "active",
      createdAt: now,
      updatedAt: now,
    })
  );

  // 5. OTP challenges reject plaintext otp field; only owner can create hashed challenge
  await assertFails(
    adminDb.collection("otp_challenges").doc("otp_1").set({
      challengeId: "otp_1",
      actorUid: ADMIN_UID,
      targetMobile: "9876543210",
      purpose: "SHOPKEEPER_VERIFICATION",
      otpHash: "sha256$salt123456$hashabcdef1234567890",
      otp: "123456",
      expiresAtEpochMs: Date.now() + 300000,
      attemptCount: 0,
      maxAttempts: 5,
      verified: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("otp_challenges").doc("otp_1").set({
      challengeId: "otp_1",
      actorUid: ADMIN_UID,
      targetMobile: "9876543210",
      purpose: "SHOPKEEPER_VERIFICATION",
      otpHash: "sha256$salt123456$hashabcdef1234567890",
      expiresAtEpochMs: Date.now() + 300000,
      attemptCount: 0,
      maxAttempts: 5,
      verified: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 6. Owner atomically creates Shopkeeper + Outlet + Immutable AuditLog
  const batch = adminDb.batch();
  batch.set(adminDb.collection("shopkeepers").doc("sk_aditya_01"), {
    shopkeeperId: "sk_aditya_01",
    ownerId: ADMIN_UID,
    claimedUserId: "unclaimed",
    fullName: "Aditya Kumar",
    shopName: "Aditya Kirana Store",
    mobileNumber: "9876543210",
    verificationStatus: "verified",
    email: SHOPKEEPER_EMAIL,
    shopAddress: "Main Chowk, Majhuwa",
    shopCategory: "Grocery",
    loginId: "MM-SK-ADITYA-101",
    passwordHash: "pbkdf2$120000$c2FsdDEyMzQ1Njc4OTA=$aGFzaDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTI=",
    mustChangePassword: true,
    outletId: "shop_aditya_01",
    outletUrl: "majhuwamart.app/shop/aditya-kirana-store",
    accountStatus: "active",
    createdAt: now,
    updatedAt: now,
  });
  batch.set(
    adminDb.collection("shops").doc("shop_aditya_01"),
    validShopPayload({
      ownerId: "unclaimed",
      invitedEmail: SHOPKEEPER_EMAIL,
      outletId: "shop_aditya_01",
      shopkeeperId: "sk_aditya_01",
      createdByOwnerId: ADMIN_UID,
    })
  );
  batch.set(adminDb.collection("audit_logs").doc("log_01"), {
    logId: "log_01",
    actorId: ADMIN_UID,
    actorRole: "OWNER",
    action: "SHOPKEEPER_CREATED",
    targetAccountId: "sk_aditya_01",
    securityEventDetails: "Owner created sk_aditya_01 linked to shop_aditya_01",
    timestamp: now,
  });
  await assertSucceeds(batch.commit());

  // 7. Invited shopkeeper can claim own record and rotate temporary password, but NOT tamper with status or other shopkeepers
  await assertSucceeds(
    shopkeeperDb.collection("shopkeepers").doc("sk_aditya_01").update({
      claimedUserId: SHOPKEEPER_UID,
      passwordHash: "pbkdf2$120000$bmV3c2FsdDEyMzQ1Ng==$bmV3aGFzaDEyMzQ1Njc4OTAxMjM0NTY3ODkw",
      mustChangePassword: false,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    shopkeeperDb.collection("shopkeepers").doc("sk_aditya_01").update({
      accountStatus: "suspended",
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(otherShopDb.collection("shopkeepers").doc("sk_aditya_01").get());

  // 8. Audit logs are strictly immutable (no update or delete even by Owner)
  await assertFails(
    adminDb.collection("audit_logs").doc("log_01").update({
      action: "TAMPERED",
    })
  );
  await assertFails(adminDb.collection("audit_logs").doc("log_01").delete());
});



