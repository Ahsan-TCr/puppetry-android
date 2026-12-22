package {{PACKAGE_NAME}}.ui.modes

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.AutomationEngine
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.engine.UniversalItem
import {{PACKAGE_NAME}}.engine.UserContentRepository
import {{PACKAGE_NAME}}.ui.components.AdaptiveButton
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.ui.components.BespokeEmptyState
import {{PACKAGE_NAME}}.ui.components.CustomActionFormSheet
import {{PACKAGE_NAME}}.ui.components.LocalAppStrings
import {{PACKAGE_NAME}}.ui.components.cardShape
import {{PACKAGE_NAME}}.ui.composer.DynamicPageComposer
import {{PACKAGE_NAME}}.utils.LocalStore
import {{PACKAGE_NAME}}.utils.RemoteDataHelper
import {{PACKAGE_NAME}}.utils.openExternalUriSafely
import {{PACKAGE_NAME}}.utils.shareToWhatsAppOrSheet
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

private const val KEY_STORE_CART = "catalog_store_cart"
private const val KEY_CUSTOM_PRODUCTS = "user_custom_products"

data class ProductItem(
    val id: String,
    val name: String,
    val price: Double,
    val category: String,
    val imageUrl: String,
    val badge: String = ""
)

/**
 * Mode 19: CATALOG_STORE (V4.0)
 * Wrapped in DynamicPageComposer with UserContentRepository hydration.
 * Extras:
 * - `store_layout`: "MODERN_GRID" | "RESTAURANT_MENU" | "LOOKBOOK_LARGE"
 * - `store_delivery_fee`: Int (added & itemized when > 0)
 * - `store_min_order`: Int (enforced before checkout)
 * - `store_show_discount`: Boolean (shows promo badge & compare-at price)
 * - `store_checkout_mode`: "WHATSAPP" | "CALL" | "CUSTOM_FORM"
 */
@Composable
fun CatalogStoreMode(
    dataUrl: String = "",
    whatsappNumber: String = "{{WHATSAPP_NUMBER}}",
    showCartOnly: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val strings = LocalAppStrings.current
    val customItems by UserContentRepository.itemsFlow.collectAsState()

    val storeLayout = remember(blueprint.modeExtrasJson) {
        when (blueprint.extraString("store_layout", "MODERN_GRID").uppercase(Locale.ROOT)) {
            "RESTAURANT_MENU" -> "RESTAURANT_MENU"
            "LOOKBOOK_LARGE" -> "LOOKBOOK_LARGE"
            else -> "MODERN_GRID"
        }
    }
    val deliveryFee = remember(blueprint.modeExtrasJson) {
        blueprint.extraInt("store_delivery_fee", 0).coerceAtLeast(0)
    }
    val minOrder = remember(blueprint.modeExtrasJson) {
        blueprint.extraInt("store_min_order", 0).coerceAtLeast(0)
    }
    val showDiscount = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("store_show_discount", false)
    }
    val checkoutMode = remember(blueprint.modeExtrasJson) {
        when (blueprint.extraString("store_checkout_mode", "WHATSAPP").uppercase(Locale.ROOT)) {
            "CALL" -> "CALL"
            "CUSTOM_FORM" -> "CUSTOM_FORM"
            else -> "WHATSAPP"
        }
    }
    val customFormFields = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("custom_form_fields", "Name,Phone,Address,Notes")
    }

    val resolvedPhone = remember(blueprint.whatsappNumber, whatsappNumber) {
        val fromBlueprint = blueprint.whatsappNumber.trim()
        if (fromBlueprint.isNotEmpty() && !fromBlueprint.contains("{{")) fromBlueprint
        else if (!whatsappNumber.contains("{{") && !whatsappNumber.contains("}}")) whatsappNumber.trim()
        else ""
    }

    val fallbackUniversal = remember {
        starterProducts().map { p ->
            UniversalItem(
                id = p.id,
                title = p.name,
                category = p.category,
                imageUrl = p.imageUrl,
                price = p.price,
                badge = p.badge,
                mode = "CATALOG_STORE"
            )
        }
    }

    var userProducts by remember { mutableStateOf(loadUserProducts(context)) }
    var remoteProducts by remember { mutableStateOf<List<ProductItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var cart by remember { mutableStateOf(loadCart(context)) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showOrderFormSheet by remember { mutableStateOf(false) }

    LaunchedEffect(dataUrl) {
        if (RemoteDataHelper.sanitizeRemoteDataUrl(dataUrl) == null) return@LaunchedEffect
        isLoading = true
        val remote = fetchRemoteProducts(dataUrl)
        if (remote.isNotEmpty()) remoteProducts = remote
        isLoading = false
    }

    val hydratedCatalog = remember(customItems, fallbackUniversal) {
        UserContentRepository.getItemsForMode("CATALOG_STORE", fallbackUniversal).map { item ->
            ProductItem(
                id = item.id,
                name = item.title,
                price = if (item.price > 0.0) item.price else 999.0,
                category = item.category.ifBlank { "Shop" },
                imageUrl = item.imageUrl.ifBlank { "https://picsum.photos/id/30/600/450" },
                badge = item.badge
            )
        }
    }

    val products = remember(userProducts, remoteProducts, hydratedCatalog) {
        userProducts + (if (remoteProducts.isNotEmpty()) remoteProducts else hydratedCatalog)
    }

    val categories = remember(products) {
        listOf("All") + products.map { it.category }.filter { it.isNotBlank() }.distinct()
    }

    fun formatCurrency(amount: Double): String = formatStoreMoney(blueprint.currencySymbol, amount)

    fun setQuantity(productId: String, qty: Int) {
        val next = cart.toMutableMap()
        if (qty <= 0) next.remove(productId) else next[productId] = qty
        cart = next
        saveCart(context, next)
        if (qty > 0) InsightsTracker.recordItemClick("CatalogStore")
    }

    val cartItems = remember(products, cart) {
        products.mapNotNull { p ->
            val q = cart[p.id] ?: 0
            if (q > 0) p to q else null
        }
    }
    val cartSubtotal = remember(cartItems) { cartItems.sumOf { (p, q) -> p.price * q } }
    val freeDeliveryThreshold = remember(blueprint.modeExtrasJson) {
        AutomationEngine.freeDeliveryThreshold(blueprint)
    }
    val freeDeliveryUnlocked = remember(blueprint.modeExtrasJson, cartSubtotal) {
        AutomationEngine.isFreeDeliveryUnlocked(blueprint, cartSubtotal)
    }
    val effectiveDeliveryFee = remember(blueprint.modeExtrasJson, deliveryFee, cartSubtotal) {
        AutomationEngine.effectiveDeliveryFee(blueprint, deliveryFee, cartSubtotal)
    }
    val grandTotal = if (cartItems.isNotEmpty()) cartSubtotal + effectiveDeliveryFee else 0.0
    val totalQty = remember(cartItems) { cartItems.sumOf { it.second } }
    val meetsMinOrder = minOrder <= 0 || cartSubtotal >= minOrder

    fun buildOrderSummaryText(): String = buildString {
        appendLine(blueprint.orderMessageTemplate.ifBlank { "Hello! I would like to place an order from {{APP_NAME}}:" })
        appendLine()
        cartItems.forEach { (item, qty) ->
            appendLine("• ${item.name} × $qty = ${formatCurrency(item.price * qty)}")
        }
        appendLine()
        appendLine("Subtotal: ${formatCurrency(cartSubtotal)}")
        if (deliveryFee > 0) {
            if (freeDeliveryUnlocked) {
                appendLine("Delivery Fee: FREE (Unlocked over ${formatCurrency(freeDeliveryThreshold.toDouble())})")
            } else {
                appendLine("Delivery Fee: ${formatCurrency(effectiveDeliveryFee.toDouble())}")
            }
        }
        append("Total: ${formatCurrency(grandTotal)}")
    }

    fun performCheckout() {
        if (cartItems.isEmpty()) return
        if (!meetsMinOrder) {
            Toast.makeText(
                context,
                "Minimum order is ${formatCurrency(minOrder.toDouble())}.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        InsightsTracker.recordCheckoutClick()
        when (checkoutMode) {
            "CALL" -> {
                val digits = resolvedPhone.filter { it.isDigit() || it == '+' }
                if (digits.isBlank()) {
                    Toast.makeText(context, "Phone number is not configured.", Toast.LENGTH_SHORT).show()
                } else {
                    context.openExternalUriSafely("tel:$digits")
                }
            }
            "CUSTOM_FORM" -> {
                showOrderFormSheet = true
            }
            else -> {
                context.shareToWhatsAppOrSheet(text = buildOrderSummaryText(), phoneDigits = resolvedPhone)
            }
        }
    }

    val checkoutLabel = when (checkoutMode) {
        "CALL" -> "Call to Order"
        "CUSTOM_FORM" -> strings.orderNow
        else -> "Order on WhatsApp"
    }

    if (showOrderFormSheet) {
        CustomActionFormSheet(
            fieldsCsv = customFormFields,
            whatsappNumber = resolvedPhone,
            contactEmail = blueprint.contactEmail,
            title = "Complete Order",
            summaryPrefix = buildOrderSummaryText(),
            onDismiss = { showOrderFormSheet = false }
        )
    }

    if (showCartOnly) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (cartItems.isEmpty()) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    BespokeEmptyState(
                        icon = Icons.Rounded.ShoppingCart,
                        titleOverride = "Your Cart Is Empty",
                        subtitleOverride = "Browse products and tap Add to build your order."
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(cartItems, key = { it.first.id }) { (product, qty) ->
                        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (blueprint.showItemImages) {
                                    AsyncImage(
                                        model = product.imageUrl,
                                        contentDescription = product.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = product.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = formatCurrency(product.price * qty),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { setQuantity(product.id, qty - 1) }) {
                                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease")
                                    }
                                    Text(text = "$qty", style = MaterialTheme.typography.titleSmall)
                                    IconButton(onClick = { setQuantity(product.id, qty + 1) }) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Increase")
                                    }
                                }
                            }
                        }
                    }
                }

                AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = "Subtotal ($totalQty items)", style = MaterialTheme.typography.bodyMedium)
                            Text(text = formatCurrency(cartSubtotal), style = MaterialTheme.typography.bodyMedium)
                        }
                        if (deliveryFee > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(text = "Delivery Fee", style = MaterialTheme.typography.bodyMedium)
                                if (freeDeliveryUnlocked) {
                                    Text(
                                        text = "Free Delivery Unlocked!",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = Color(0xFF2E7D32)
                                    )
                                } else {
                                    Text(text = formatCurrency(effectiveDeliveryFee.toDouble()), style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        } else if (freeDeliveryUnlocked) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF2E7D32).copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "Free Delivery Unlocked!",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFF2E7D32),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = "Grand Total", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Text(
                                text = formatCurrency(grandTotal),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (!meetsMinOrder) {
                            Text(
                                text = "Minimum order required: ${formatCurrency(minOrder.toDouble())} (add ${formatCurrency(minOrder - cartSubtotal)} more)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        AdaptiveButton(
                            text = checkoutLabel,
                            icon = if (checkoutMode == "CALL") Icons.Rounded.Call else Icons.Rounded.ShoppingCart,
                            onClick = { performCheckout() },
                            enabled = meetsMinOrder,
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(
                            onClick = {
                                cart = emptyMap()
                                saveCart(context, emptyMap())
                            },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text(text = "Clear Cart")
                        }
                    }
                }
            }
        }
        return
    }

    val filtered = remember(products, query, selectedCategory, blueprint.showSearchBar, blueprint.showCategoryChips) {
        val needle = if (blueprint.showSearchBar) query.trim() else ""
        val cat = if (blueprint.showCategoryChips) selectedCategory else "All"
        products.filter { p ->
            val matchesCat = cat == "All" || p.category.equals(cat, ignoreCase = true)
            val matchesQuery = needle.isEmpty() ||
                p.name.contains(needle, ignoreCase = true) ||
                p.category.contains(needle, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    val featured = remember(products) {
        products.take(5).map { p ->
            UniversalItem(
                id = p.id,
                title = p.name,
                subtitle = formatCurrency(p.price),
                category = p.category,
                imageUrl = p.imageUrl,
                badge = p.badge,
                price = p.price,
                mode = "CATALOG_STORE"
            )
        }
    }

    @Composable
    fun DiscountBadge(text: String) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color(0xFFD32F2F)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }

    @Composable
    fun ProductCard(product: ProductItem, isLookbook: Boolean = false, isMenuRow: Boolean = false, modifier: Modifier = Modifier) {
        val qty = cart[product.id] ?: 0
        val comparePrice = if (showDiscount) (product.price * 1.18) else 0.0
        val discountLabel = product.badge.ifBlank { if (showDiscount) "-15%" else "" }

        if (isMenuRow) {
            AdaptiveCard(modifier = modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (blueprint.showItemImages) {
                        AsyncImage(
                            model = product.imageUrl,
                            contentDescription = product.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(74.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (discountLabel.isNotBlank()) DiscountBadge(discountLabel)
                        Text(
                            text = product.name,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = formatCurrency(product.price),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (showDiscount) {
                                Text(
                                    text = formatCurrency(comparePrice),
                                    style = MaterialTheme.typography.labelSmall.copy(textDecoration = TextDecoration.LineThrough),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (qty == 0) {
                        AdaptiveButton(
                            text = "+",
                            onClick = { setQuantity(product.id, 1) }
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { setQuantity(product.id, qty - 1) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Remove")
                            }
                            Text(text = "$qty", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            IconButton(onClick = { setQuantity(product.id, qty + 1) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add")
                            }
                        }
                    }
                }
            }
        } else {
            AdaptiveCard(
                modifier = modifier.fillMaxWidth(),
                applyDefaultPadding = false
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (blueprint.showItemImages) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            AsyncImage(
                                model = product.imageUrl,
                                contentDescription = product.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (isLookbook) 210.dp else 128.dp)
                            )
                            if (discountLabel.isNotBlank()) {
                                Box(modifier = Modifier.padding(8.dp)) {
                                    DiscountBadge(discountLabel)
                                }
                            }
                        }
                    }
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = product.name,
                            style = if (isLookbook) {
                                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            } else {
                                MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                            },
                            maxLines = if (isLookbook) 2 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = formatCurrency(product.price),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (showDiscount) {
                                Text(
                                    text = formatCurrency(comparePrice),
                                    style = MaterialTheme.typography.labelSmall.copy(textDecoration = TextDecoration.LineThrough),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (qty == 0) {
                            AdaptiveButton(
                                text = "Add",
                                onClick = { setQuantity(product.id, 1) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { setQuantity(product.id, qty - 1) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Remove")
                                }
                                Text(text = "$qty", style = MaterialTheme.typography.titleSmall)
                                IconButton(onClick = { setQuantity(product.id, qty + 1) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Add")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            if (blueprint.showFabAddButton && blueprint.allowUserAddItems) {
                FloatingActionButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add product")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            DynamicPageComposer(
                featuredItems = featured,
                onFeaturedItemClick = { item -> setQuantity(item.id, (cart[item.id] ?: 0) + 1) },
                query = query,
                onQueryChange = { query = it },
                categories = categories,
                selectedCategory = selectedCategory,
                onCategorySelect = { selectedCategory = it },
                statsText = "${products.size} items available",
                bottomPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = if (totalQty > 0) 96.dp else 84.dp),
                modifier = Modifier.weight(1f)
            ) {
                when {
                    filtered.isEmpty() -> BespokeEmptyState(
                        icon = Icons.Rounded.ShoppingBag,
                        titleOverride = "No Matching Products",
                        subtitleOverride = "Try a different search or category filter."
                    )
                    storeLayout == "RESTAURANT_MENU" -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            filtered.forEach { product ->
                                ProductCard(product = product, isMenuRow = true)
                            }
                        }
                    }
                    storeLayout == "LOOKBOOK_LARGE" -> {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            filtered.forEach { product ->
                                ProductCard(product = product, isLookbook = true)
                            }
                        }
                    }
                    blueprint.listLayoutMode.equals("CAROUSEL", ignoreCase = true) -> {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp)
                        ) {
                            items(filtered, key = { it.id }) { product ->
                                ProductCard(product = product, modifier = Modifier.width(200.dp))
                            }
                        }
                    }
                    blueprint.listLayoutMode.equals("LIST", ignoreCase = true) -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            filtered.forEach { product ->
                                ProductCard(product = product, isMenuRow = true)
                            }
                        }
                    }
                    else -> {
                        val cols = blueprint.effectiveGridColumns().coerceIn(2, 3)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            filtered.chunked(cols).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowItems.forEach { product ->
                                        ProductCard(product = product, modifier = Modifier.weight(1f))
                                    }
                                    repeat(cols - rowItems.size) {
                                        Box(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (totalQty > 0) {
                Surface(
                    shape = blueprint.cardShape(),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val deliveryText = when {
                                freeDeliveryUnlocked -> "Free Delivery Unlocked!"
                                effectiveDeliveryFee > 0 -> "+${formatCurrency(effectiveDeliveryFee.toDouble())} delivery"
                                else -> ""
                            }
                            Text(
                                text = if (deliveryText.isNotEmpty()) "$totalQty item(s) · $deliveryText" else "$totalQty item(s)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (freeDeliveryUnlocked) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = formatCurrency(grandTotal),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            if (!meetsMinOrder) {
                                Text(
                                    text = "Min order: ${formatCurrency(minOrder.toDouble())}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        AdaptiveButton(
                            text = checkoutLabel,
                            onClick = { performCheckout() },
                            enabled = meetsMinOrder
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var priceStr by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Shop") }
        var imageUrl by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(text = "Add Product") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(text = "Product Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = priceStr,
                        onValueChange = { priceStr = it },
                        label = { Text(text = "Price (${blueprint.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text(text = "Category") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = imageUrl,
                        onValueChange = { imageUrl = it },
                        label = { Text(text = "Image URL (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text(text = strings.cancel) }
            },
            confirmButton = {
                Button(onClick = {
                    val price = priceStr.trim().toDoubleOrNull() ?: 0.0
                    if (name.isBlank() || price <= 0.0) return@Button
                    val product = ProductItem(
                        id = "user_prod_${UUID.randomUUID()}",
                        name = name.trim(),
                        price = price,
                        category = category.trim().ifBlank { "Shop" },
                        imageUrl = imageUrl.trim().ifBlank { "https://picsum.photos/id/30/600/450" }
                    )
                    val updated = listOf(product) + userProducts
                    userProducts = updated
                    saveUserProducts(context, updated)
                    showAddDialog = false
                }) {
                    Text(text = strings.save)
                }
            }
        )
    }
}

private fun formatStoreMoney(symbol: String, amount: Double): String {
    val cleanSym = symbol.ifBlank { "Rs" }
    return if (amount % 1.0 == 0.0) {
        "$cleanSym ${amount.toLong()}"
    } else {
        "$cleanSym ${String.format(Locale.getDefault(), "%.2f", amount)}"
    }
}

private suspend fun fetchRemoteProducts(url: String): List<ProductItem> {
    val body = RemoteDataHelper.fetchText(url) ?: return emptyList()
    val array = RemoteDataHelper.extractJsonArray(body, "products", "catalog", "items", "data") ?: return emptyList()
    return parseProductJsonArray(array, "remote_p")
}

private fun parseProductJsonArray(array: JSONArray, prefix: String): List<ProductItem> {
    val list = mutableListOf<ProductItem>()
    for (i in 0 until array.length()) {
        val o = array.optJSONObject(i) ?: continue
        val name = o.optString("name").ifBlank { o.optString("title") }.trim()
        if (name.isEmpty()) continue
        list.add(
            ProductItem(
                id = o.optString("id").ifBlank { "${prefix}_$i" },
                name = name,
                price = o.optDouble("price", 0.0),
                category = o.optString("category").trim().ifBlank { "Shop" },
                imageUrl = o.optString("imageUrl").ifBlank { o.optString("image") }.trim()
                    .ifBlank { "https://picsum.photos/id/30/600/450" },
                badge = o.optString("badge").trim()
            )
        )
    }
    return list
}

private fun loadUserProducts(context: Context): List<ProductItem> =
    parseProductJsonArray(LocalStore.getJsonArray(context, KEY_CUSTOM_PRODUCTS), "user_p")

private fun saveUserProducts(context: Context, products: List<ProductItem>) {
    val array = JSONArray()
    products.forEach { p ->
        array.put(
            JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("price", p.price)
                put("category", p.category)
                put("imageUrl", p.imageUrl)
                put("badge", p.badge)
            }
        )
    }
    LocalStore.putJsonArray(context, KEY_CUSTOM_PRODUCTS, array)
}

private fun loadCart(context: Context): Map<String, Int> {
    val obj = LocalStore.getJsonObject(context, KEY_STORE_CART) ?: return emptyMap()
    val map = mutableMapOf<String, Int>()
    val keys = obj.keys()
    while (keys.hasNext()) {
        val k = keys.next()
        val q = obj.optInt(k, 0)
        if (q > 0) map[k] = q
    }
    return map
}

private fun saveCart(context: Context, cart: Map<String, Int>) {
    val obj = JSONObject()
    cart.forEach { (k, v) -> obj.put(k, v) }
    LocalStore.putJsonObject(context, KEY_STORE_CART, obj)
}

private fun starterProducts(): List<ProductItem> = listOf(
    ProductItem("p1", "Classic Sneakers", 4999.0, "Footwear", "https://picsum.photos/id/103/600/450"),
    ProductItem("p2", "Leather Backpack", 6450.0, "Bags", "https://picsum.photos/id/1060/600/450"),
    ProductItem("p3", "Minimal Watch", 8900.0, "Accessories", "https://picsum.photos/id/175/600/450"),
    ProductItem("p4", "Ceramic Coffee Mug", 1499.0, "Home", "https://picsum.photos/id/30/600/450")
)
