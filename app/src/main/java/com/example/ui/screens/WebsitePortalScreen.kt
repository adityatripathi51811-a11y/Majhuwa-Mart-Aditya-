package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.CartItem
import com.example.data.model.CategoryItem
import com.example.data.model.Product
import com.example.data.model.Shop
import org.json.JSONArray
import org.json.JSONObject

private class MajhuwaWebBridge(
    private val onReady: () -> Unit,
    private val onAddToCartId: (String) -> Unit,
    private val onOpenCartRequest: () -> Unit
) {
    @JavascriptInterface
    fun onWebReady() {
        onReady()
    }

    @JavascriptInterface
    fun onAddToCart(productId: String) {
        onAddToCartId(productId)
    }

    @JavascriptInterface
    fun onOpenCart() {
        onOpenCartRequest()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebsitePortalScreen(
    initialShopSlug: String,
    location: String,
    categories: List<CategoryItem>,
    shops: List<Shop>,
    products: List<Product>,
    cartItems: List<CartItem>,
    onBack: () -> Unit,
    onAddProductToCart: (Product) -> Unit,
    onOpenCart: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isWebReady by remember { mutableStateOf(false) }

    val latestProducts by rememberUpdatedState(products)
    val latestOnAdd by rememberUpdatedState(onAddProductToCart)
    val latestOnOpenCart by rememberUpdatedState(onOpenCart)

    val displayUrl = if (initialShopSlug.isBlank()) {
        "https://majhuwamart.app"
    } else {
        "https://majhuwamart.app/shop/$initialShopSlug"
    }
    val assetEntryUrl = if (initialShopSlug.isBlank()) {
        "file:///android_asset/website/index.html"
    } else {
        "file:///android_asset/website/index.html#shop/$initialShopSlug"
    }

    fun pushStateToWeb(webView: WebView) {
        val payload = JSONObject().apply {
            put("location", location)
            put("initialShopSlug", initialShopSlug)
            put("categories", JSONArray().apply {
                categories.forEach { cat ->
                    put(JSONObject().apply {
                        put("id", cat.id)
                        put("name", cat.name)
                        put("active", cat.active)
                    })
                }
            })
            put("shops", JSONArray().apply {
                shops.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("shopName", s.shopName)
                        put("slug", s.slug)
                        put("outletUrl", s.outletUrl)
                        put("shopkeeperName", s.shopkeeperName)
                        put("mobile", s.mobile)
                        put("whatsappNumber", s.whatsappNumber)
                        put("address", s.address)
                        put("locationArea", s.locationArea)
                        put("category", s.category)
                        put("description", s.description)
                        put("logoUrl", s.logoUrl)
                        put("bannerUrl", s.bannerUrl)
                        put("operatingHours", s.operatingHours)
                        put("themeColorHex", s.themeColorHex)
                        put("deliveryAvailable", s.deliveryAvailable)
                        put("deliveryFee", s.deliveryFee)
                        put("freeDeliveryAbove", s.freeDeliveryAbove)
                        put("estimatedDeliveryMins", s.estimatedDeliveryMins)
                        put("ratingAverage", s.ratingAverage)
                    })
                }
            })
            put("products", JSONArray().apply {
                products.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("shopId", p.shopId)
                        put("shopName", p.shopName)
                        put("name", p.name)
                        put("category", p.category)
                        put("brand", p.brand)
                        put("sellingPrice", p.sellingPrice)
                        put("originalPrice", p.originalPrice)
                        put("discountPercent", p.discountPercent)
                        put("unit", p.unit)
                        put("unitQuantityLabel", p.unitQuantityLabel)
                        put("stock", p.stock)
                        put("available", p.available)
                        put("imageUrls", JSONArray(p.imageUrls))
                    })
                }
            })
            put("cartItems", JSONArray().apply {
                cartItems.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("shopId", c.shopId)
                        put("shopName", c.shopName)
                        put("productId", c.productId)
                        put("productName", c.productName)
                        put("sellingPrice", c.sellingPrice)
                        put("quantity", c.quantity)
                    })
                }
            })
        }
        val quoted = JSONObject.quote(payload.toString())
        webView.evaluateJavascript("if (window.updateMajhuwaData) { window.updateMajhuwaData($quoted); }", null)
    }

    LaunchedEffect(isWebReady, location, categories, shops, products, cartItems, initialShopSlug) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (isWebReady) {
            pushStateToWeb(wv)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("website_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to App")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Majhuwa Mart Web",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = displayUrl,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Reload Website")
                    }
                    IconButton(onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Visit Majhuwa Mart online: $displayUrl")
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Website URL"))
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = "Share Website URL")
                    }
                }
            )
        }
    ) { padding ->
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("majhuwa_website_webview"),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = true
                    settings.allowContentAccess = false
                    @Suppress("DEPRECATION")
                    settings.allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    settings.allowUniversalAccessFromFileURLs = false

                    addJavascriptInterface(
                        MajhuwaWebBridge(
                            onReady = {
                                post {
                                    isWebReady = true
                                    pushStateToWeb(this)
                                }
                            },
                            onAddToCartId = { productId ->
                                post {
                                    latestProducts.firstOrNull { it.id == productId }?.let { prod ->
                                        latestOnAdd(prod)
                                    }
                                }
                            },
                            onOpenCartRequest = {
                                post { latestOnOpenCart() }
                            }
                        ),
                        "MajhuwaBridge"
                    )

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val uri = request?.url ?: return false
                            val urlStr = uri.toString()
                            if (urlStr.startsWith("file:///android_asset/website/")) {
                                return false
                            }
                            runCatching {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            }
                            return true
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            isWebReady = true
                            view?.let { pushStateToWeb(it) }
                        }
                    }

                    loadUrl(assetEntryUrl)
                    webViewRef = this
                }
            }
        )
    }
}
