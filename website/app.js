const PRESET_IMAGES = {
  "preset:hero_marketplace": "assets/img_hero_marketplace.jpg",
  "preset:kirana_banner": "assets/img_store_kirana.jpg",
  "preset:kirana_logo": "assets/img_store_kirana.jpg",
  "preset:fresh_banner": "assets/img_store_fresh.jpg",
  "preset:fresh_logo": "assets/img_store_fresh.jpg",
  "preset:welcome_mart": "assets/img_welcome_mart.jpg",
};

const state = {
  location: "Majhuwa Chowk",
  categories: [],
  shops: [],
  products: [],
  cartItems: [],
  selectedCategory: null,
  globalSearch: "",
  activeShopSlug: null,
  sfSearch: "",
  isBridgeMode: Boolean(window.MajhuwaBridge),
};

function resolveImg(keyOrUrl, fallback = "assets/img_store_kirana.jpg") {
  if (!keyOrUrl || typeof keyOrUrl !== "string") return fallback;
  if (PRESET_IMAGES[keyOrUrl]) return PRESET_IMAGES[keyOrUrl];
  if (keyOrUrl.startsWith("https://") || keyOrUrl.startsWith("http://")) return keyOrUrl;
  return fallback;
}

function formatInr(val) {
  const num = Number(val) || 0;
  return Number.isInteger(num) ? `₹${num}` : `₹${num.toFixed(2)}`;
}

function showToast(msg) {
  const el = document.getElementById("toastBar");
  if (!el) return;
  el.textContent = msg;
  el.hidden = false;
  clearTimeout(window.__toastTimer);
  window.__toastTimer = setTimeout(() => {
    el.hidden = true;
  }, 2600);
}

function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined && text !== null) node.textContent = String(text);
  return node;
}

function renderAll() {
  renderStatsAndLocation();
  renderCategories();
  renderShopsAndHomeProducts();
  renderCartDrawer();
  renderRouteView();
}

function renderStatsAndLocation() {
  document.getElementById("locationBadge").textContent = `${state.location} • Multi-Vendor Web Mall`;
  document.getElementById("statShops").textContent = String(state.shops.length);
  document.getElementById("statProducts").textContent = String(state.products.length);
  document.getElementById("statCategories").textContent = String(state.categories.length);
  const totalQty = state.cartItems.reduce((sum, item) => sum + (Number(item.quantity) || 0), 0);
  document.getElementById("cartCountBadge").textContent = String(totalQty);
}

function renderCategories() {
  const row = document.getElementById("categoryChips");
  row.textContent = "";

  const allBtn = el("button", `chip ${state.selectedCategory === null ? "active" : ""}`, "All");
  allBtn.type = "button";
  allBtn.addEventListener("click", () => {
    state.selectedCategory = null;
    renderAll();
  });
  row.appendChild(allBtn);

  state.categories
    .filter((c) => c.active !== false)
    .forEach((cat) => {
      const btn = el("button", `chip ${state.selectedCategory === cat.name ? "active" : ""}`, cat.name);
      btn.type = "button";
      btn.addEventListener("click", () => {
        state.selectedCategory = state.selectedCategory === cat.name ? null : cat.name;
        renderAll();
      });
      row.appendChild(btn);
    });

  document.getElementById("clearFiltersBtn").hidden = state.selectedCategory === null && state.globalSearch.trim() === "";
}

function buildProductCard(product) {
  const card = el("article", "product-card");
  const imgWrap = el("div", "product-img-wrap");
  const img = document.createElement("img");
  img.src = resolveImg(product.imageUrls && product.imageUrls[0], "assets/img_store_fresh.jpg");
  img.alt = product.name || "Product";
  imgWrap.appendChild(img);

  if ((Number(product.discountPercent) || 0) > 0) {
    imgWrap.appendChild(el("span", "discount-tag", `${product.discountPercent}% OFF`));
  }
  card.appendChild(imgWrap);

  card.appendChild(el("div", "product-shop-label", product.shopName || "Local Shop"));
  card.appendChild(el("div", "product-title", product.name || "Item"));
  card.appendChild(el("div", "muted-meta", product.unitQuantityLabel || product.unit || "1 piece"));

  const priceRow = el("div", "product-price-row");
  const priceGroup = el("div");
  priceGroup.appendChild(el("span", "price-now", formatInr(product.sellingPrice)));
  if ((Number(product.originalPrice) || 0) > (Number(product.sellingPrice) || 0)) {
    priceGroup.appendChild(el("span", "price-mrp", formatInr(product.originalPrice)));
  }
  priceRow.appendChild(priceGroup);

  const addBtn = el("button", "btn btn-primary", "+ Add");
  addBtn.type = "button";
  addBtn.disabled = (Number(product.stock) || 0) <= 0 || product.available === false;
  addBtn.addEventListener("click", () => handleAddToCart(product));
  priceRow.appendChild(addBtn);

  card.appendChild(priceRow);
  return card;
}

function renderShopsAndHomeProducts() {
  const q = state.globalSearch.trim().toLowerCase();
  const filteredShops = state.shops.filter((s) => {
    const catOk = !state.selectedCategory || (s.category || "").toLowerCase() === state.selectedCategory.toLowerCase();
    const qOk =
      !q ||
      (s.shopName || "").toLowerCase().includes(q) ||
      (s.category || "").toLowerCase().includes(q) ||
      (s.locationArea || "").toLowerCase().includes(q);
    return catOk && qOk;
  });

  const shopsGrid = document.getElementById("shopsGrid");
  const shopsEmpty = document.getElementById("shopsEmpty");
  shopsGrid.textContent = "";
  document.getElementById("shopCountLabel").textContent = `${filteredShops.length} active storefront(s)`;

  if (filteredShops.length === 0) {
    shopsEmpty.hidden = false;
  } else {
    shopsEmpty.hidden = true;
    filteredShops.forEach((shop) => {
      const card = el("article", "shop-card");
      const bannerWrap = el("div", "shop-banner-wrap");
      const banner = document.createElement("img");
      banner.className = "shop-banner-img";
      banner.src = resolveImg(shop.bannerUrl || shop.logoUrl, "assets/img_store_kirana.jpg");
      banner.alt = shop.shopName || "Shop";
      bannerWrap.appendChild(banner);

      const catTag = el("span", "shop-cat-tag", shop.category || "Store");
      if (shop.themeColorHex) catTag.style.background = shop.themeColorHex;
      bannerWrap.appendChild(catTag);

      bannerWrap.appendChild(el("span", "shop-rating-tag", `★ ${(Number(shop.ratingAverage) || 4.6).toFixed(1)}`));

      const logo = document.createElement("img");
      logo.className = "shop-logo-avatar";
      logo.src = resolveImg(shop.logoUrl || shop.bannerUrl, "assets/img_store_kirana.jpg");
      logo.alt = `${shop.shopName} logo`;
      bannerWrap.appendChild(logo);

      card.appendChild(bannerWrap);

      const body = el("div", "shop-card-body");
      body.appendChild(el("h3", "", shop.shopName || "Local Shop"));
      body.appendChild(el("div", "shop-outlet-slug", shop.outletUrl || `majhuwamart.app/shop/${shop.slug || shop.id}`));
      body.appendChild(el("div", "muted-meta", `${shop.address || ""} • ${shop.locationArea || "Majhuwa"}`));

      const footer = el("div", "shop-card-footer");
      footer.appendChild(
        el(
          "span",
          "muted-meta",
          shop.deliveryAvailable === false
            ? "Store Pickup Only"
            : `${shop.estimatedDeliveryMins || 30} mins • Free > ${formatInr(shop.freeDeliveryAbove || 299)}`
        )
      );
      const visitBtn = el("button", "btn btn-secondary", "Visit Outlet →");
      visitBtn.type = "button";
      visitBtn.addEventListener("click", () => openStorefront(shop.slug || shop.id));
      footer.appendChild(visitBtn);

      body.appendChild(footer);
      card.appendChild(body);
      shopsGrid.appendChild(card);
    });
  }

  const filteredProducts = state.products.filter((p) => {
    const catOk = !state.selectedCategory || (p.category || "").toLowerCase() === state.selectedCategory.toLowerCase();
    const qOk =
      !q ||
      (p.name || "").toLowerCase().includes(q) ||
      (p.shopName || "").toLowerCase().includes(q) ||
      (p.brand || "").toLowerCase().includes(q);
    return catOk && qOk;
  });

  const prodGrid = document.getElementById("homeProductsGrid");
  prodGrid.textContent = "";
  document.getElementById("productCountLabel").textContent = `${filteredProducts.length} item(s)`;
  filteredProducts.slice(0, 16).forEach((p) => prodGrid.appendChild(buildProductCard(p)));
}

function renderStorefrontView(shop) {
  const sfHero = document.getElementById("sfHero");
  const sfOverlay = sfHero.querySelector(".sf-overlay");
  if (shop.themeColorHex) {
    sfOverlay.style.background = `linear-gradient(180deg, rgba(0,0,0,0.35) 0%, ${shop.themeColorHex}ee 100%)`;
  }

  document.getElementById("sfBannerImg").src = resolveImg(shop.bannerUrl || shop.logoUrl);
  document.getElementById("sfLogoImg").src = resolveImg(shop.logoUrl || shop.bannerUrl);
  document.getElementById("sfCategoryBadge").textContent = shop.category || "Outlet";
  document.getElementById("sfShopName").textContent = shop.shopName || "Local Outlet";
  document.getElementById("sfOutletUrl").textContent = `https://${shop.outletUrl || `majhuwamart.app/shop/${shop.slug}`}`;
  document.getElementById("sfDescription").textContent = shop.description || "Trusted local outlet on Majhuwa Mart.";
  document.getElementById("sfMetaLine").textContent = `Owner: ${shop.shopkeeperName || "Verified Partner"} • ${shop.address || ""}, ${shop.locationArea || ""} • Hours: ${shop.operatingHours || "7 AM - 10 PM"}`;
  document.getElementById("sfDeliveryLine").textContent =
    shop.deliveryAvailable === false
      ? "Store Pickup Available"
      : `Delivery in ${shop.estimatedDeliveryMins || 30} mins • Fee ${formatInr(shop.deliveryFee || 20)} (Free above ${formatInr(shop.freeDeliveryAbove || 299)})`;

  const waBtn = document.getElementById("sfWhatsAppBtn");
  const digits = (shop.whatsappNumber || shop.mobile || "").replace(/\D/g, "");
  if (digits) {
    waBtn.hidden = false;
    waBtn.href = `https://wa.me/${digits}?text=${encodeURIComponent(`Hello ${shop.shopName}, browsing your Majhuwa Mart web storefront!`)}`;
  } else {
    waBtn.hidden = true;
  }

  document.getElementById("sfShareBtn").onclick = async () => {
    const shareUrl = `https://${shop.outletUrl || `majhuwamart.app/shop/${shop.slug}`}`;
    if (navigator.clipboard) {
      await navigator.clipboard.writeText(shareUrl).catch(() => {});
    }
    showToast(`Copied storefront link: ${shareUrl}`);
  };

  const sfQ = state.sfSearch.trim().toLowerCase();
  const shopProds = state.products.filter(
    (p) =>
      p.shopId === shop.id &&
      (!sfQ || (p.name || "").toLowerCase().includes(sfQ) || (p.brand || "").toLowerCase().includes(sfQ))
  );

  document.getElementById("sfCatalogHeading").textContent = `Store Catalog (${shopProds.length})`;
  const grid = document.getElementById("sfProductsGrid");
  const empty = document.getElementById("sfProductsEmpty");
  grid.textContent = "";
  if (shopProds.length === 0) {
    empty.hidden = false;
  } else {
    empty.hidden = true;
    shopProds.forEach((p) => grid.appendChild(buildProductCard(p)));
  }
}

function renderCartDrawer() {
  const body = document.getElementById("cartDrawerBody");
  body.textContent = "";
  if (state.cartItems.length === 0) {
    body.appendChild(el("p", "muted-meta", "Your cart is empty. Add items from any local outlet!"));
    document.getElementById("cartGrandTotal").textContent = "₹0";
    return;
  }

  const shopsById = Object.fromEntries(state.shops.map((s) => [s.id, s]));
  const grouped = {};
  state.cartItems.forEach((item) => {
    const key = item.shopId || "shop";
    if (!grouped[key]) grouped[key] = [];
    grouped[key].push(item);
  });

  let grandTotal = 0;
  Object.entries(grouped).forEach(([shopId, items]) => {
    const shop = shopsById[shopId];
    const subtotal = items.reduce((s, i) => s + (Number(i.sellingPrice) || 0) * (Number(i.quantity) || 1), 0);
    const fee = !shop || shop.deliveryAvailable === false || subtotal >= (Number(shop.freeDeliveryAbove) || 299)
      ? 0
      : Number(shop.deliveryFee) || 20;
    const tax = Math.round(subtotal * 0.05 * 100) / 100;
    const shopTotal = subtotal + fee + tax;
    grandTotal += shopTotal;

    const groupEl = el("div", "cart-shop-group");
    groupEl.appendChild(el("strong", "", shop ? shop.shopName : items[0].shopName || "Local Shop"));
    items.forEach((i) => {
      const row = el("div", "cart-item-row");
      row.appendChild(el("span", "", `${i.productName} x${i.quantity}`));
      row.appendChild(el("strong", "", formatInr((Number(i.sellingPrice) || 0) * (Number(i.quantity) || 1))));
      groupEl.appendChild(row);
    });
    const meta = el("div", "muted-meta", `Delivery: ${fee === 0 ? "FREE" : formatInr(fee)} • GST: ${formatInr(tax)} • Subtotal: ${formatInr(shopTotal)}`);
    groupEl.appendChild(meta);
    body.appendChild(groupEl);
  });

  document.getElementById("cartGrandTotal").textContent = formatInr(grandTotal);
}

function renderRouteView() {
  const mallEl = document.getElementById("marketplaceView");
  const sfEl = document.getElementById("storefrontView");
  const shop = state.activeShopSlug
    ? state.shops.find((s) => s.slug === state.activeShopSlug || s.id === state.activeShopSlug)
    : null;

  if (shop) {
    mallEl.hidden = true;
    sfEl.hidden = false;
    renderStorefrontView(shop);
  } else {
    mallEl.hidden = false;
    sfEl.hidden = true;
  }
}

function openStorefront(slugOrId) {
  state.activeShopSlug = slugOrId;
  state.sfSearch = "";
  document.getElementById("sfSearchInput").value = "";
  window.location.hash = `shop/${slugOrId}`;
  renderRouteView();
  window.scrollTo({ top: 0, behavior: "smooth" });
}

function handleAddToCart(product) {
  if (window.MajhuwaBridge && typeof window.MajhuwaBridge.onAddToCart === "function") {
    window.MajhuwaBridge.onAddToCart(product.id);
    showToast(`Added ${product.name} to your Majhuwa Mart cart`);
    return;
  }
  const existing = state.cartItems.find((c) => c.productId === product.id);
  if (existing) {
    existing.quantity = (Number(existing.quantity) || 1) + 1;
  } else {
    state.cartItems.push({
      shopId: product.shopId,
      shopName: product.shopName,
      productId: product.id,
      productName: product.name,
      sellingPrice: product.sellingPrice,
      quantity: 1,
    });
  }
  renderStatsAndLocation();
  renderCartDrawer();
  showToast(`Added ${product.name} to web cart`);
}

function setCartDrawerOpen(open) {
  const drawer = document.getElementById("cartDrawer");
  const backdrop = document.getElementById("cartBackdrop");
  drawer.classList.toggle("open", open);
  drawer.setAttribute("aria-hidden", open ? "false" : "true");
  backdrop.hidden = !open;
}

// Exposed bridge called from Android WebView with real-time Firestore state
window.updateMajhuwaData = function (jsonStr) {
  try {
    const payload = typeof jsonStr === "string" ? JSON.parse(jsonStr) : jsonStr;
    if (payload.location) state.location = payload.location;
    if (Array.isArray(payload.categories)) state.categories = payload.categories;
    if (Array.isArray(payload.shops)) state.shops = payload.shops;
    if (Array.isArray(payload.products)) state.products = payload.products;
    if (Array.isArray(payload.cartItems)) state.cartItems = payload.cartItems;
    if (payload.initialShopSlug && !state.activeShopSlug) {
      state.activeShopSlug = payload.initialShopSlug;
    }
    document.getElementById("statusBanner").hidden = true;
    renderAll();
  } catch (err) {
    console.error("Failed to parse Majhuwa bridge payload:", err);
  }
};

function syncHashRoute() {
  const h = window.location.hash || "";
  if (h.startsWith("#shop/")) {
    state.activeShopSlug = decodeURIComponent(h.slice(6));
  } else {
    state.activeShopSlug = null;
  }
  renderRouteView();
}

async function initStandaloneFirestoreIfConfigured() {
  if (state.isBridgeMode) return;
  const cfg = window.MAJHUWA_FIREBASE_CONFIG;
  const banner = document.getElementById("statusBanner");
  const bannerText = document.getElementById("statusBannerText");

  if (!cfg || !cfg.apiKey || !cfg.appId) {
    banner.hidden = false;
    bannerText.textContent =
      "Standalone Web Mode: Add your Firebase Web App credentials in website/firebase-config.js and deploy with 'firebase deploy --only hosting' to load live Firestore stores in external browsers.";
    return;
  }

  try {
    const [{ initializeApp }, authMod, fsMod] = await Promise.all([
      import("https://www.gstatic.com/firebasejs/11.4.0/firebase-app.js"),
      import("https://www.gstatic.com/firebasejs/11.4.0/firebase-auth.js"),
      import("https://www.gstatic.com/firebasejs/11.4.0/firebase-firestore.js"),
    ]);

    const app = initializeApp(cfg);
    const auth = authMod.getAuth(app);
    const db = fsMod.getFirestore(app, "ai-studio-android-majhuwam-07b10710-12bd-4801-976e-88566bcef3cc");
    const authBtn = document.getElementById("authActionBtn");
    authBtn.hidden = false;

    const loadPublicCatalog = () => {
      fsMod.onSnapshot(fsMod.collection(db, "categories"), (snap) => {
        state.categories = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
        renderAll();
      });
      fsMod.onSnapshot(
        fsMod.query(fsMod.collection(db, "shops"), fsMod.where("status", "==", "approved")),
        (snap) => {
          state.shops = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
          renderAll();
        }
      );
      fsMod.onSnapshot(
        fsMod.query(fsMod.collection(db, "products"), fsMod.where("available", "==", true)),
        (snap) => {
          state.products = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
          renderAll();
        }
      );
    };

    authMod.onAuthStateChanged(auth, (user) => {
      if (user) {
        banner.hidden = true;
        authBtn.textContent = "Sign Out";
        authBtn.onclick = () => authMod.signOut(auth);
        loadPublicCatalog();
      } else {
        banner.hidden = false;
        bannerText.textContent = "Sign in with your Google account to browse live Majhuwa Mart stores and prices.";
        authBtn.textContent = "Sign in with Google";
        authBtn.onclick = () => authMod.signInWithPopup(auth, new authMod.GoogleAuthProvider());
      }
    });
  } catch (err) {
    banner.hidden = false;
    bannerText.textContent = `Could not initialize Firebase Web SDK: ${err.message}`;
  }
}

document.addEventListener("DOMContentLoaded", () => {
  document.getElementById("globalSearchInput").addEventListener("input", (e) => {
    state.globalSearch = e.target.value || "";
    if (state.activeShopSlug) {
      state.activeShopSlug = null;
      window.location.hash = "#home";
    }
    renderAll();
  });

  document.getElementById("sfSearchInput").addEventListener("input", (e) => {
    state.sfSearch = e.target.value || "";
    renderRouteView();
  });

  document.getElementById("clearFiltersBtn").addEventListener("click", () => {
    state.selectedCategory = null;
    state.globalSearch = "";
    document.getElementById("globalSearchInput").value = "";
    renderAll();
  });

  document.getElementById("backToMallBtn").addEventListener("click", () => {
    state.activeShopSlug = null;
    window.location.hash = "#home";
    renderRouteView();
  });

  document.getElementById("brandHomeLink").addEventListener("click", () => {
    state.activeShopSlug = null;
    renderRouteView();
  });

  document.getElementById("cartDrawerBtn").addEventListener("click", () => setCartDrawerOpen(true));
  document.getElementById("closeCartBtn").addEventListener("click", () => setCartDrawerOpen(false));
  document.getElementById("cartBackdrop").addEventListener("click", () => setCartDrawerOpen(false));

  document.getElementById("proceedCheckoutBtn").addEventListener("click", () => {
    setCartDrawerOpen(false);
    if (window.MajhuwaBridge && typeof window.MajhuwaBridge.onOpenCart === "function") {
      window.MajhuwaBridge.onOpenCart();
    } else {
      showToast("Complete multi-shop checkout inside the Majhuwa Mart Android app.");
    }
  });

  window.addEventListener("hashchange", syncHashRoute);
  syncHashRoute();
  renderAll();
  initStandaloneFirestoreIfConfigured();

  if (window.MajhuwaBridge && typeof window.MajhuwaBridge.onWebReady === "function") {
    window.MajhuwaBridge.onWebReady();
  }
});
