package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CartItem
import com.example.data.model.CategoryItem
import com.example.data.model.Product
import com.example.data.model.Shop
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ProductCard
import com.example.ui.components.ShopCard
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.OnGoldContainer
import com.example.ui.viewmodel.UiState

@Composable
fun CustomerHomeScreen(
    categoriesState: UiState<List<CategoryItem>>,
    shopsState: UiState<List<Shop>>,
    productsState: UiState<List<Product>>,
    cartItems: List<CartItem>,
    favoriteIds: Set<String>,
    favoritesOnly: Boolean,
    searchQuery: String,
    selectedCategory: String?,
    isAdmin: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onCategorySelect: (String?) -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onToggleFavorite: (Product) -> Unit,
    onOpenShop: (Shop) -> Unit,
    onOpenProductDetail: (Product, Shop?) -> Unit,
    onAddToCart: (Product) -> Unit,
    onUpdateCartQty: (String, Long) -> Unit,
    onSeedCatalog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shops = (shopsState as? UiState.Success)?.data.orEmpty()
    val products = (productsState as? UiState.Success)?.data.orEmpty()
    val categories = (categoriesState as? UiState.Success)?.data.orEmpty()

    val cartQtyByProduct by remember(cartItems) {
        derivedStateOf {
            cartItems.associate { it.productId to it }
        }
    }

    val filteredShops by remember(shops, searchQuery, selectedCategory) {
        derivedStateOf {
            shops.filter { shop ->
                val matchesCat = selectedCategory == null || shop.category.equals(selectedCategory, ignoreCase = true)
                val q = searchQuery.trim()
                val matchesQuery = q.isEmpty() ||
                    shop.shopName.contains(q, ignoreCase = true) ||
                    shop.category.contains(q, ignoreCase = true) ||
                    shop.locationArea.contains(q, ignoreCase = true) ||
                    shop.shopkeeperName.contains(q, ignoreCase = true)
                matchesCat && matchesQuery
            }
        }
    }

    val filteredProducts by remember(products, searchQuery, selectedCategory, favoritesOnly, favoriteIds) {
        derivedStateOf {
            products.filter { prod ->
                val matchesCat = selectedCategory == null || prod.category.equals(selectedCategory, ignoreCase = true)
                val matchesFav = !favoritesOnly || favoriteIds.contains(prod.id)
                val q = searchQuery.trim()
                val matchesQuery = q.isEmpty() ||
                    prod.name.contains(q, ignoreCase = true) ||
                    prod.shopName.contains(q, ignoreCase = true) ||
                    prod.category.contains(q, ignoreCase = true) ||
                    prod.brand.contains(q, ignoreCase = true)
                matchesCat && matchesFav && matchesQuery
            }
        }
    }

    val popularShops = remember(shops) { shops.filter { it.featured }.ifEmpty { shops.take(4) } }
    val offerProducts = remember(filteredProducts) {
        filteredProducts.filter { it.discountPercent > 0 }.sortedByDescending { it.discountPercent }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Search Bar
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text(stringResource(R.string.search_placeholder)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("home_search_input")
            )
        }

        // Promotional Hero Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(158.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable {
                        onCategorySelect(null)
                    }
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_marketplace),
                    contentDescription = "Majhuwa Mart Festival & Daily Deals",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xDD08422F),
                                    Color(0x990B5D42),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(18.dp)
                        .fillMaxWidth(0.75f)
                ) {
                    Surface(color = GoldContainer, shape = RoundedCornerShape(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                Icons.Filled.LocalOffer,
                                contentDescription = null,
                                tint = OnGoldContainer,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "MAJHUWA SAVER DEALS",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = OnGoldContainer
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Your Neighborhood Stores, Delivered Fast",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Up to 25% OFF across kirana, dairy & fresh mart outlets",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }
        }

        // Categories Strip
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Shop by Category",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    if (selectedCategory != null) {
                        TextButton(onClick = { onCategorySelect(null) }) {
                            Text("Show All")
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null && !favoritesOnly,
                        onClick = {
                            onCategorySelect(null)
                            if (favoritesOnly) onToggleFavoritesOnly()
                        },
                        label = { Text("All") }
                    )
                    FilterChip(
                        selected = favoritesOnly,
                        onClick = onToggleFavoritesOnly,
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Favorite,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Favorites (${favoriteIds.size})") },
                        modifier = Modifier.testTag("favorites_filter_chip")
                    )
                    categories.filter { it.active }.forEach { category ->
                        FilterChip(
                            selected = selectedCategory == category.name,
                            onClick = {
                                onCategorySelect(if (selectedCategory == category.name) null else category.name)
                            },
                            label = { Text(category.name) }
                        )
                    }
                }
            }
        }

        // Loading / Empty Catalog Handling
        if (shopsState is UiState.Loading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        } else if (shops.isEmpty()) {
            item {
                EmptyStateView(
                    title = "Welcome to Majhuwa Mart",
                    subtitle = if (isAdmin) {
                        "Initialize the marketplace with 4 local storefronts and 10 categories in one tap."
                    } else {
                        "Local outlets are onboarding right now. Check back shortly or register a shop in Profile!"
                    },
                    actionLabel = if (isAdmin) "Initialize Marketplace Catalog" else null,
                    onAction = if (isAdmin) onSeedCatalog else null
                )
            }
        } else {
            // Popular Shops Horizontal Carousel (when no search filter active)
            if (searchQuery.isBlank() && selectedCategory == null && popularShops.isNotEmpty()) {
                item {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Popular Local Outlets",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "${shops.size} active",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(popularShops, key = { "pop_${it.id}" }) { shop ->
                                ShopCard(
                                    shop = shop,
                                    onClick = { onOpenShop(shop) },
                                    modifier = Modifier.width(286.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Offers & Discounts Strip
            if (offerProducts.isNotEmpty()) {
                item {
                    Column {
                        Text(
                            text = "Offers & Fresh Picks",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(offerProducts.take(10), key = { "offer_${it.id}" }) { product ->
                                val cartItem = cartQtyByProduct[product.id]
                                val parentShop = shops.firstOrNull { it.id == product.shopId }
                                ProductCard(
                                    product = product,
                                    cartQuantity = cartItem?.quantity ?: 0L,
                                    isFavorite = favoriteIds.contains(product.id),
                                    onToggleFavorite = { onToggleFavorite(product) },
                                    onAddClick = { onAddToCart(product) },
                                    onDecrementClick = {
                                        if (cartItem != null) {
                                            onUpdateCartQty(cartItem.id, cartItem.quantity - 1)
                                        }
                                    },
                                    onCardClick = { onOpenProductDetail(product, parentShop) },
                                    modifier = Modifier.width(172.dp)
                                )
                            }
                        }
                    }
                }
            }

            // All Matching Storefronts Section (ONLINE OUTLETS)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Storefront,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (selectedCategory != null) {
                            "ONLINE OUTLETS • $selectedCategory (${filteredShops.size})"
                        } else {
                            "ONLINE OUTLETS (${filteredShops.size})"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            if (filteredShops.isEmpty() && filteredProducts.isEmpty()) {
                item {
                    EmptyStateView(
                        title = "No matching shops or items",
                        subtitle = "Try clearing your search or category filter."
                    )
                }
            } else {
                items(filteredShops, key = { "all_${it.id}" }) { shop ->
                    ShopCard(
                        shop = shop,
                        onClick = { onOpenShop(shop) },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                // Matching products list (especially useful when searching a product/brand)
                if (filteredProducts.isNotEmpty()) {
                    item {
                        Text(
                            text = if (favoritesOnly) {
                                "Saved Favorite Products (${filteredProducts.size})"
                            } else {
                                "Featured & Recommended Products (${filteredProducts.size})"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                    items(filteredProducts.chunked(2), key = { row -> row.joinToString("_") { it.id } }) { pair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { product ->
                                val cartItem = cartQtyByProduct[product.id]
                                val parentShop = shops.firstOrNull { it.id == product.shopId }
                                ProductCard(
                                    product = product,
                                    cartQuantity = cartItem?.quantity ?: 0L,
                                    isFavorite = favoriteIds.contains(product.id),
                                    onToggleFavorite = { onToggleFavorite(product) },
                                    onAddClick = { onAddToCart(product) },
                                    onDecrementClick = {
                                        if (cartItem != null) {
                                            onUpdateCartQty(cartItem.id, cartItem.quantity - 1)
                                        }
                                    },
                                    onCardClick = { onOpenProductDetail(product, parentShop) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
