package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.firebase.MarketplaceImage
import com.example.data.model.BillingCalculator
import com.example.data.model.CartItem
import com.example.data.model.Product
import com.example.data.model.Review
import com.example.data.model.Shop
import com.example.data.model.ShopLayoutStyle
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ProductCard
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.parseHexColor
import java.net.URLEncoder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorefrontScreen(
    shop: Shop,
    products: List<Product>,
    reviews: List<Review>,
    cartItems: List<CartItem>,
    favoriteIds: Set<String> = emptySet(),
    initialSelectedProduct: Product? = null,
    onBack: () -> Unit,
    onAddToCart: (Product, Long) -> Unit,
    onReplaceCartWithProduct: (Product, Long) -> Unit = { _, _ -> },
    onUpdateCartQty: (String, Long) -> Unit,
    onBuyNow: (Product, Long) -> Unit,
    onToggleFavorite: (Product) -> Unit = {},
    onGoToCart: () -> Unit,
    onSubmitReview: (Long, String) -> Unit,
    onOpenWebOutlet: () -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val brandColor = parseHexColor(shop.themeColorHex, MaterialTheme.colorScheme.primary)
    val layoutStyle = ShopLayoutStyle.fromWire(shop.layoutStyle)

    var storeSearch by remember { mutableStateOf("") }
    var selectedStoreCat by remember { mutableStateOf<String?>(null) }
    var activeProductDetail by remember(initialSelectedProduct) { mutableStateOf(initialSelectedProduct) }
    var showReviewDialog by remember { mutableStateOf(false) }
    var pendingConflictProduct by remember { mutableStateOf<Pair<Product, Long>?>(null) }

    val tryAddToCart: (Product, Long) -> Unit = { product, qty ->
        val hasOtherOutletItems = cartItems.any { it.shopId != shop.id }
        if (hasOtherOutletItems) {
            pendingConflictProduct = product to qty
        } else {
            onAddToCart(product, qty)
        }
    }

    val shopProducts = remember(products, shop.id) {
        products.filter { it.shopId == shop.id }
    }
    val storeCategories = remember(shopProducts) {
        shopProducts.map { it.category }.distinct().sorted()
    }
    val filteredProducts by remember(shopProducts, storeSearch, selectedStoreCat) {
        derivedStateOf {
            shopProducts.filter { p ->
                val catOk = selectedStoreCat == null || p.category == selectedStoreCat
                val q = storeSearch.trim()
                val qOk = q.isEmpty() ||
                    p.name.contains(q, ignoreCase = true) ||
                    p.brand.contains(q, ignoreCase = true) ||
                    p.description.contains(q, ignoreCase = true)
                catOk && qOk
            }
        }
    }
    val featuredProducts = remember(shopProducts) { shopProducts.filter { it.featured } }
    val cartMap = remember(cartItems) { cartItems.associateBy { it.productId } }
    val shopCartCount = remember(cartItems, shop.id) {
        cartItems.filter { it.shopId == shop.id }.sumOf { it.quantity }
    }

    Scaffold(
        floatingActionButton = {
            if (shopCartCount > 0) {
                Button(
                    onClick = onGoToCart,
                    colors = ButtonDefaults.buttonColors(containerColor = brandColor),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("storefront_view_cart_fab")
                ) {
                    Icon(Icons.Filled.ShoppingBag, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("View Cart ($shopCartCount)")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Storefront Cover Banner & Branded Header
            item {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    ) {
                        MarketplaceImage(
                            imageKeyOrUrl = shop.bannerUrl.ifBlank { shop.logoUrl },
                            contentDescription = "${shop.shopName} cover banner",
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0.4f),
                                            Color.Transparent,
                                            brandColor.copy(alpha = 0.85f)
                                        )
                                    )
                                )
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.45f)
                            ) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("storefront_back")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back to Marketplace",
                                        tint = Color.White
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.45f)
                                ) {
                                    IconButton(
                                        onClick = onOpenWebOutlet,
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("storefront_web_button")
                                    ) {
                                        Icon(
                                            Icons.Filled.Language,
                                            contentDescription = "Open Web Storefront",
                                            tint = Color.White
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.45f)
                                ) {
                                    IconButton(
                                        onClick = {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(
                                                    Intent.EXTRA_TEXT,
                                                    "Shop online at ${shop.shopName} on Majhuwa Mart: https://${shop.outletUrl}"
                                                )
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, "Share Outlet"))
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Filled.Share,
                                            contentDescription = "Share Outlet Link",
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(2.dp, Color.White),
                                shadowElevation = 6.dp,
                                modifier = Modifier.size(64.dp)
                            ) {
                                MarketplaceImage(
                                    imageKeyOrUrl = shop.logoUrl.ifBlank { shop.bannerUrl },
                                    contentDescription = "${shop.shopName} logo",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = shop.shopName,
                                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        Icons.Filled.Verified,
                                        contentDescription = "Verified Shop",
                                        tint = Color(0xFFFDE68A),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = "${shop.category} • ${shop.outletUrl}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.9f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Store Metadata & Quick Contact Card
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, brandColor.copy(alpha = 0.25f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (shop.description.isNotBlank()) {
                                Text(
                                    text = shop.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Person, contentDescription = null, tint = brandColor, modifier = Modifier.size(16.dp))
                                Text("Owner: ${shop.shopkeeperName}", style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.weight(1f))
                                Icon(Icons.Filled.Star, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "${String.format("%.1f", shop.ratingAverage)} (${reviews.size + shop.ratingCount})",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.LocationOn, contentDescription = null, tint = brandColor, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "${shop.address}, ${shop.locationArea}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Schedule, contentDescription = null, tint = brandColor, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "${shop.operatingHours} • ${if (shop.deliveryAvailable) "Delivery ${BillingCalculator.formatInr(shop.deliveryFee)} (Free > ${BillingCalculator.formatInr(shop.freeDeliveryAbove)})" else "Pickup Only"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = brandColor
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${shop.mobile}"))
                                        context.startActivity(dial)
                                    },
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Call Shop")
                                }
                                Button(
                                    onClick = {
                                        val msg = URLEncoder.encode("Hello ${shop.shopName}, I found your outlet on Majhuwa Mart!", "UTF-8")
                                        val waUri = Uri.parse("https://wa.me/${shop.whatsappNumber.filter { it.isDigit() }}?text=$msg")
                                        context.startActivity(Intent(Intent.ACTION_VIEW, waUri))
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = brandColor),
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("WhatsApp")
                                }
                            }
                        }
                    }
                }
            }

            // In-Store Search & Categories
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = storeSearch,
                        onValueChange = { storeSearch = it },
                        placeholder = { Text("Search inside ${shop.shopName}…") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("storefront_search")
                    )
                    if (storeCategories.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedStoreCat == null,
                                onClick = { selectedStoreCat = null },
                                label = { Text("All (${shopProducts.size})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = brandColor,
                                    selectedLabelColor = Color.White
                                )
                            )
                            storeCategories.forEach { cat ->
                                FilterChip(
                                    selected = selectedStoreCat == cat,
                                    onClick = {
                                        selectedStoreCat = if (selectedStoreCat == cat) null else cat
                                    },
                                    label = { Text(cat) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = brandColor,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Featured Showcase Section (if layoutStyle == FEATURED_SHOWCASE)
            if (layoutStyle == ShopLayoutStyle.FEATURED_SHOWCASE && featuredProducts.isNotEmpty() && storeSearch.isBlank() && selectedStoreCat == null) {
                item {
                    Column {
                        Text(
                            text = "Shopkeeper Specials",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(featuredProducts, key = { "feat_${it.id}" }) { product ->
                                val cItem = cartMap[product.id]
                                ProductCard(
                                    product = product,
                                    cartQuantity = cItem?.quantity ?: 0L,
                                    accentColor = brandColor,
                                    isFavorite = favoriteIds.contains(product.id),
                                    onToggleFavorite = { onToggleFavorite(product) },
                                    onAddClick = { tryAddToCart(product, 1L) },
                                    onDecrementClick = {
                                        if (cItem != null) onUpdateCartQty(cItem.id, cItem.quantity - 1)
                                    },
                                    onCardClick = { activeProductDetail = product },
                                    modifier = Modifier.width(172.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Full Store Catalog (adapts layout based on ShopLayoutStyle!)
            item {
                Text(
                    text = "Store Catalog (${filteredProducts.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            if (filteredProducts.isEmpty()) {
                item {
                    EmptyStateView(
                        title = "No products match",
                        subtitle = "Try another keyword or clear your category filter."
                    )
                }
            } else if (layoutStyle == ShopLayoutStyle.COMPACT_EXPRESS) {
                items(filteredProducts, key = { "exp_${it.id}" }) { product ->
                    val cItem = cartMap[product.id]
                    ExpressProductRow(
                        product = product,
                        cartQuantity = cItem?.quantity ?: 0L,
                        accentColor = brandColor,
                        onClick = { activeProductDetail = product },
                        onAdd = { tryAddToCart(product, 1L) },
                        onDecrement = { if (cItem != null) onUpdateCartQty(cItem.id, cItem.quantity - 1) },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            } else {
                items(filteredProducts.chunked(2), key = { row -> row.joinToString("_") { it.id } }) { pair ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { product ->
                            val cItem = cartMap[product.id]
                            ProductCard(
                                product = product,
                                cartQuantity = cItem?.quantity ?: 0L,
                                accentColor = brandColor,
                                isFavorite = favoriteIds.contains(product.id),
                                onToggleFavorite = { onToggleFavorite(product) },
                                onAddClick = { tryAddToCart(product, 1L) },
                                onDecrementClick = {
                                    if (cItem != null) onUpdateCartQty(cItem.id, cItem.quantity - 1)
                                },
                                onCardClick = { activeProductDetail = product },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            // Customer Reviews Section
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Customer Reviews (${reviews.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        TextButton(onClick = { showReviewDialog = true }) {
                            Icon(Icons.Filled.RateReview, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Write Review")
                        }
                    }
                    if (reviews.isEmpty()) {
                        Text(
                            text = "No customer reviews yet. Be the first to rate ${shop.shopName}!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        reviews.take(5).forEach { review ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(review.customerName, style = MaterialTheme.typography.labelLarge)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.Star, contentDescription = null, tint = GoldAccent, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(2.dp))
                                            Text("${review.rating}/5", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(review.comment, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Product Detail Sheet with Multi-Image Gallery, Quantity Picker, Add to Cart & Buy Now
    val detailProduct = activeProductDetail
    if (detailProduct != null) {
        var selectedQty by remember(detailProduct.id) { mutableLongStateOf(1L) }
        val images = detailProduct.imageUrls.ifEmpty { listOf(shop.bannerUrl) }
        val pagerState = rememberPagerState(pageCount = { images.size })

        ModalBottomSheet(onDismissRequest = { activeProductDetail = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(18.dp))
                ) {
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                        MarketplaceImage(
                            imageKeyOrUrl = images[page],
                            contentDescription = "${detailProduct.name} image ${page + 1}",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (images.size > 1) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "${pagerState.currentPage + 1}/${images.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "${detailProduct.shopName} • ${detailProduct.category}",
                    style = MaterialTheme.typography.labelMedium,
                    color = brandColor
                )
                Text(
                    text = detailProduct.name,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "${detailProduct.unitQuantityLabel} • ${detailProduct.stock} in stock",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (detailProduct.description.isNotBlank()) {
                    Text(
                        text = detailProduct.description,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = BillingCalculator.formatInr(detailProduct.sellingPrice),
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = brandColor
                        )
                        if (detailProduct.originalPrice > detailProduct.sellingPrice) {
                            Text(
                                text = BillingCalculator.formatInr(detailProduct.originalPrice),
                                style = MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.LineThrough),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { if (selectedQty > 1) selectedQty-- },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "Decrease")
                        }
                        Text(
                            text = selectedQty.toString(),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        IconButton(
                            onClick = { if (selectedQty < detailProduct.stock.coerceAtLeast(1L)) selectedQty++ },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Increase")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            tryAddToCart(detailProduct, selectedQty)
                            activeProductDetail = null
                        },
                        enabled = detailProduct.stock > 0 && detailProduct.available,
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        Text("Add to Cart")
                    }
                    Button(
                        onClick = {
                            onBuyNow(detailProduct, selectedQty)
                            activeProductDetail = null
                        },
                        enabled = detailProduct.stock > 0 && detailProduct.available,
                        colors = ButtonDefaults.buttonColors(containerColor = brandColor),
                        modifier = Modifier.weight(1f).height(50.dp).testTag("buy_now_button")
                    ) {
                        Text("Buy Now")
                    }
                }
            }
        }
    }

    if (showReviewDialog) {
        var rating by remember { mutableLongStateOf(5L) }
        var comment by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReviewDialog = false },
            title = { Text("Rate ${shop.shopName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1L..5L).forEach { star ->
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "$star stars",
                                tint = if (star <= rating) GoldAccent else MaterialTheme.colorScheme.outline,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clickable { rating = star }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text("Share your experience") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (comment.isNotBlank()) {
                            onSubmitReview(rating, comment)
                            showReviewDialog = false
                        }
                    }
                ) {
                    Text("Post Review")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReviewDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val conflict = pendingConflictProduct
    if (conflict != null) {
        AlertDialog(
            onDismissRequest = { pendingConflictProduct = null },
            title = { Text("Single-Outlet Checkout Option") },
            text = {
                Text(
                    "Your cart already contains items from another shop. Replace your cart to order solely from ${shop.shopName}, or keep both in your multi-shop cart (split cleanly by outlet at checkout)."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReplaceCartWithProduct(conflict.first, conflict.second)
                        pendingConflictProduct = null
                    },
                    modifier = Modifier.testTag("replace_cart_outlet_button")
                ) {
                    Text("Replace Cart")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onAddToCart(conflict.first, conflict.second)
                        pendingConflictProduct = null
                    },
                    modifier = Modifier.testTag("keep_both_outlets_button")
                ) {
                    Text("Keep Both")
                }
            }
        )
    }
}

@Composable
private fun ExpressProductRow(
    product: Product,
    cartQuantity: Long,
    accentColor: Color,
    onClick: () -> Unit,
    onAdd: () -> Unit,
    onDecrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MarketplaceImage(
                imageKeyOrUrl = product.imageUrls.firstOrNull(),
                contentDescription = product.name,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(product.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(product.unitQuantityLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        BillingCalculator.formatInr(product.sellingPrice),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    if (product.originalPrice > product.sellingPrice) {
                        Text(
                            BillingCalculator.formatInr(product.originalPrice),
                            style = MaterialTheme.typography.labelSmall.copy(textDecoration = TextDecoration.LineThrough),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (cartQuantity <= 0L) {
                Button(
                    onClick = onAdd,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Add")
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDecrement) { Icon(Icons.Filled.Remove, contentDescription = "Remove") }
                    Text(cartQuantity.toString(), style = MaterialTheme.typography.titleSmall)
                    IconButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = "Add") }
                }
            }
        }
    }
}
