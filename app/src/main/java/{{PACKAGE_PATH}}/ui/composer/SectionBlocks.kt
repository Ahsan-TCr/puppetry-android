package {{PACKAGE_NAME}}.ui.composer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.engine.QuickActionConfig
import {{PACKAGE_NAME}}.engine.UniversalItem
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.ui.components.AppIconBadge
import {{PACKAGE_NAME}}.ui.components.PollAndFeedbackBlock
import {{PACKAGE_NAME}}.ui.components.buttonShape
import {{PACKAGE_NAME}}.ui.components.cardShape
import {{PACKAGE_NAME}}.ui.widgets.PinnedMiniWidgetStrip
import {{PACKAGE_NAME}}.utils.copyToClipboard
import {{PACKAGE_NAME}}.utils.openExternalUriSafely
import {{PACKAGE_NAME}}.utils.openUrlSafely
import {{PACKAGE_NAME}}.utils.shareText
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

// -----------------------------------------------------------------------------
// 1. HeroBannerBlock
// -----------------------------------------------------------------------------
@Composable
fun HeroBannerBlock(
    appName: String,
    tagline: String = "",
    iconResId: Int = 0,
    statsText: String? = null,
    modifier: Modifier = Modifier
) {
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    if (!blueprint.showHeaderBanner) return

    val resolvedTagline = tagline.ifBlank { blueprint.brandTagline }
        .ifBlank { "Everything you need, ready offline." }
    val headerStyle = blueprint.headerStyle.uppercase(Locale.ROOT)
    val greeting = remember { resolveGreeting() }

    AdaptiveCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.primaryContainer
    ) {
        when (headerStyle) {
            "CENTER_MINIMAL" -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HeroIconSlot(iconResId = iconResId, sizeDp = 50)
                    Text(
                        text = appName,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = resolvedTagline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center
                    )
                    if (!statsText.isNullOrBlank()) {
                        HeroStatsPill(text = statsText)
                    }
                }
            }
            "HERO_GREETING" -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = greeting,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = appName,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        HeroIconSlot(iconResId = iconResId, sizeDp = 48)
                    }
                    Text(
                        text = resolvedTagline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                    if (!statsText.isNullOrBlank()) {
                        HeroStatsPill(text = statsText)
                    }
                }
            }
            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    HeroIconSlot(iconResId = iconResId, sizeDp = 48)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = appName,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = resolvedTagline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!statsText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            HeroStatsPill(text = statsText)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroIconSlot(iconResId: Int, sizeDp: Int) {
    if (iconResId != 0) {
        Image(
            painter = painterResource(id = iconResId),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
        )
    } else {
        AppIconBadge(size = sizeDp.dp)
    }
}

@Composable
private fun HeroStatsPill(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

// -----------------------------------------------------------------------------
// 2. QuickActionsBlock
// -----------------------------------------------------------------------------
@Composable
fun QuickActionsBlock(
    actionsJson: String,
    modifier: Modifier = Modifier,
    onInternalAction: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val parsedActions = remember(actionsJson) {
        val custom = parseQuickActionsJson(actionsJson)
        if (custom.isNotEmpty()) {
            custom
        } else {
            // Smart internal fallback shortcuts when QUICK_ACTIONS_JSON is blank/unreplaced.
            listOf(
                QuickActionConfig(label = "Share", icon = "Share", internalRoute = "SHARE"),
                QuickActionConfig(label = "Favorites", icon = "Favorite", internalRoute = "FAVORITES"),
                QuickActionConfig(label = "Notes", icon = "Notes", internalRoute = "NOTES"),
                QuickActionConfig(label = "Settings", icon = "Settings", internalRoute = "SETTINGS")
            )
        }
    }

    val columns = parsedActions.size.coerceIn(2, 4)
    val rows = remember(parsedActions, columns) { parsedActions.chunked(columns) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { action ->
                    AdaptiveCard(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 12.dp, horizontal = 8.dp),
                        onClick = {
                            InsightsTracker.recordItemClick("QuickAction")
                            when {
                                action.url.isNotBlank() -> {
                                    if (action.url.startsWith("http", ignoreCase = true)) {
                                        context.openUrlSafely(action.url)
                                    } else {
                                        context.openExternalUriSafely(action.url)
                                    }
                                }
                                action.internalRoute.equals("SHARE", ignoreCase = true) -> {
                                    InsightsTracker.recordShare()
                                    context.shareText(
                                        text = "Check out {{APP_NAME}}!",
                                        title = "Share {{APP_NAME}}"
                                    )
                                }
                                else -> onInternalAction(action.internalRoute)
                            }
                        }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = resolveActionIcon(action.icon),
                                        contentDescription = action.label,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Text(
                                text = action.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// 3. FeaturedCarouselBlock
// -----------------------------------------------------------------------------
@Composable
fun FeaturedCarouselBlock(
    items: List<UniversalItem>,
    onItemClick: (UniversalItem) -> Unit,
    modifier: Modifier = Modifier,
    sectionTitle: String = "Featured Highlights"
) {
    if (items.isEmpty()) return
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    var likedIds by remember { mutableStateOf(setOf<String>()) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = sectionTitle,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(end = 8.dp)
        ) {
            items(items, key = { it.id }) { item ->
                val isLiked = item.id in likedIds
                AdaptiveCard(
                    modifier = Modifier.width(240.dp),
                    contentPadding = PaddingValues(0.dp),
                    onClick = {
                        InsightsTracker.recordItemClick(item.category)
                        onItemClick(item)
                    }
                ) {
                    if (blueprint.showItemImages && item.imageUrl.isNotBlank()) {
                        AsyncImage(
                            model = item.imageUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(126.dp)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val badgeText = item.badge.ifBlank { item.category }
                            Surface(
                                shape = blueprint.buttonShape(),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            if (item.price > 0.0) {
                                Text(
                                    text = "${blueprint.currencySymbol} ${String.format(Locale.US, "%,.0f", item.price)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val desc = item.subtitle.ifBlank { item.body }
                        if (desc.isNotBlank()) {
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (blueprint.showShareButton || blueprint.showCopyButton || blueprint.showFavoriteButton) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                if (blueprint.showFavoriteButton) {
                                    IconButton(
                                        onClick = {
                                            likedIds = if (isLiked) likedIds - item.id else likedIds + item.id
                                            InsightsTracker.recordFavorite()
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            contentDescription = "Favorite",
                                            tint = if (isLiked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (blueprint.showCopyButton) {
                                    IconButton(
                                        onClick = {
                                            val text = listOf(item.title, item.body)
                                                .filter { it.isNotBlank() }
                                                .joinToString("\n")
                                            context.copyToClipboard(item.title, text)
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy",
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                if (blueprint.showShareButton) {
                                    IconButton(
                                        onClick = {
                                            InsightsTracker.recordShare()
                                            val text = listOf(item.title, item.subtitle, item.body)
                                                .filter { it.isNotBlank() }
                                                .joinToString("\n")
                                            context.shareText(text = text, title = item.title)
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Share,
                                            contentDescription = "Share",
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// 4. SearchAndFilterBlock
// -----------------------------------------------------------------------------
@Composable
fun SearchAndFilterBlock(
    query: String,
    onQueryChange: (String) -> Unit,
    categories: List<String>,
    selectedCategory: String,
    onCategorySelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    showSearch: Boolean = true,
    showCategories: Boolean = true,
    searchPlaceholder: String = "Search..."
) {
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val renderSearch = showSearch && blueprint.showSearchBar
    val renderCategories = showCategories && blueprint.showCategoryChips && categories.isNotEmpty()
    if (!renderSearch && !renderCategories) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (renderSearch) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text(text = searchPlaceholder) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear")
                        }
                    }
                },
                shape = blueprint.cardShape(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (renderCategories) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory.equals(cat, ignoreCase = true),
                        onClick = {
                            InsightsTracker.recordCategoryView(cat)
                            onCategorySelect(cat)
                        },
                        label = { Text(text = cat) }
                    )
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// 5. PromoSponsorBlock
// -----------------------------------------------------------------------------
@Composable
fun PromoSponsorBlock(
    imageUrl: String,
    targetUrl: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    var dismissed by remember(imageUrl, targetUrl) { mutableStateOf(false) }
    val hasContent = imageUrl.isNotBlank() || targetUrl.isNotBlank()

    AnimatedVisibility(
        visible = hasContent && !dismissed,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        AdaptiveCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(0.dp),
            onClick = if (targetUrl.isNotBlank()) {
                {
                    InsightsTracker.recordItemClick("PromoBanner")
                    if (targetUrl.startsWith("http", ignoreCase = true)) {
                        context.openUrlSafely(targetUrl)
                    } else {
                        context.openExternalUriSafely(targetUrl)
                    }
                }
            } else null
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                if (imageUrl.isNotBlank()) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = "Sponsored banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(92.dp)
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalOffer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Featured Partner Offer",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = targetUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = "Open",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "SPONSORED",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(26.dp)
                        .clickable { dismissed = true }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss banner",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// 6. CouponNoticeBlock
// -----------------------------------------------------------------------------
@Composable
fun CouponNoticeBlock(
    title: String,
    code: String,
    description: String,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val blueprint by AppBlueprint.stateFlow.collectAsState()

    AdaptiveCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.tertiaryContainer
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.LocalOffer,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(26.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                if (description.isNotBlank()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
            Surface(
                shape = blueprint.buttonShape(),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.clickable {
                    context.copyToClipboard(title, code, "Code copied: $code")
                    scope.launch {
                        snackbarHostState?.showSnackbar("Copied code: $code")
                    }
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = code,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy code",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// 7. DynamicPageComposer
// -----------------------------------------------------------------------------
@Composable
fun DynamicPageComposer(
    appName: String = "{{APP_NAME}}",
    tagline: String = "",
    iconResId: Int = 0,
    statsText: String? = null,
    featuredItems: List<UniversalItem> = emptyList(),
    onFeaturedItemClick: (UniversalItem) -> Unit = {},
    query: String = "",
    onQueryChange: (String) -> Unit = {},
    searchPlaceholder: String = "Search...",
    categories: List<String> = emptyList(),
    selectedCategory: String = "All",
    onCategorySelect: (String) -> Unit = {},
    couponTitle: String = "",
    couponCode: String = "",
    couponDescription: String = "",
    snackbarHostState: SnackbarHostState? = null,
    onInternalAction: (String) -> Unit = {},
    useLazyScroll: Boolean = true,
    bottomPadding: PaddingValues = PaddingValues(16.dp),
    modifier: Modifier = Modifier,
    mainContent: @Composable () -> Unit
) {
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val orderedBlocks = remember(blueprint.homeBlocksOrder) { blueprint.parsedHomeBlocks() }
    val effectiveBlocks = remember(orderedBlocks) {
        val list = orderedBlocks.toMutableList()
        val promoIndex = list.indexOf("PROMO_BANNER")
        if (promoIndex >= 0) {
            list.add(promoIndex, "POLL_FEEDBACK")
        } else {
            list.add("POLL_FEEDBACK")
        }
        list
    }

    val renderBlock: @Composable (String) -> Unit = { blockKey ->
        when (blockKey) {
            "BANNER" -> HeroBannerBlock(
                appName = appName,
                tagline = tagline,
                iconResId = iconResId,
                statsText = statsText
            )
            "QUICK_ACTIONS" -> QuickActionsBlock(
                actionsJson = blueprint.quickActionsJson,
                onInternalAction = onInternalAction
            )
            "SEARCH" -> SearchAndFilterBlock(
                query = query,
                onQueryChange = onQueryChange,
                categories = emptyList(),
                selectedCategory = selectedCategory,
                onCategorySelect = onCategorySelect,
                showSearch = true,
                showCategories = false,
                searchPlaceholder = searchPlaceholder
            )
            "CATEGORIES" -> SearchAndFilterBlock(
                query = query,
                onQueryChange = onQueryChange,
                categories = categories,
                selectedCategory = selectedCategory,
                onCategorySelect = onCategorySelect,
                showSearch = false,
                showCategories = true,
                searchPlaceholder = searchPlaceholder
            )
            "FEATURED_CAROUSEL" -> FeaturedCarouselBlock(
                items = featuredItems,
                onItemClick = onFeaturedItemClick
            )
            "COUPON_NOTICE" -> if (couponCode.isNotBlank()) {
                CouponNoticeBlock(
                    title = couponTitle.ifBlank { "Special Offer" },
                    code = couponCode,
                    description = couponDescription,
                    snackbarHostState = snackbarHostState
                )
            }
            "MAIN_CONTENT" -> mainContent()
            "POLL_FEEDBACK" -> PollAndFeedbackBlock()
            "PROMO_BANNER" -> PromoSponsorBlock(
                imageUrl = blueprint.promoBannerImage,
                targetUrl = blueprint.promoBannerLink
            )
        }
    }

    if (useLazyScroll) {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = bottomPadding,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "mini_widget_strip") {
                PinnedMiniWidgetStrip()
            }
            items(effectiveBlocks, key = { it }) { blockKey ->
                renderBlock(blockKey)
            }
        }
    } else {
        Column(
            modifier = modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PinnedMiniWidgetStrip()
            effectiveBlocks.forEach { blockKey ->
                renderBlock(blockKey)
            }
        }
    }
}

private fun parseQuickActionsJson(rawJson: String): List<QuickActionConfig> {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty() || (trimmed.contains("{{") && trimmed.contains("}}"))) return emptyList()
    val array = runCatching {
        if (trimmed.startsWith("[")) JSONArray(trimmed)
        else JSONObject(trimmed).optJSONArray("actions")
    }.getOrNull() ?: return emptyList()

    val out = mutableListOf<QuickActionConfig>()
    for (i in 0 until array.length()) {
        val o = array.optJSONObject(i) ?: continue
        val label = o.optString("label").ifBlank { o.optString("title") }.trim()
        if (label.isEmpty()) continue
        out.add(
            QuickActionConfig(
                label = label,
                icon = o.optString("icon").trim().ifBlank { "OpenInNew" },
                url = o.optString("url").trim(),
                internalRoute = o.optString("route").ifBlank { o.optString("internalRoute") }.trim()
            )
        )
    }
    return out
}

private fun resolveActionIcon(name: String): ImageVector = when (name.trim().lowercase(Locale.ROOT)) {
    "chat", "whatsapp", "message" -> Icons.Rounded.Chat
    "call", "phone" -> Icons.Rounded.Call
    "share" -> Icons.Rounded.Share
    "favorite", "favorites", "heart" -> Icons.Rounded.Favorite
    "notes", "checklist", "tasks" -> Icons.Rounded.Checklist
    "settings", "gear" -> Icons.Rounded.Settings
    "shop", "store", "cart" -> Icons.Rounded.ShoppingBag
    "video", "play" -> Icons.Rounded.VideoLibrary
    "star", "featured" -> Icons.Rounded.Star
    "explore", "web" -> Icons.Rounded.Explore
    "info", "about" -> Icons.Rounded.Info
    "spark", "ai" -> Icons.Rounded.AutoAwesome
    else -> Icons.Rounded.OpenInNew
}

private fun resolveGreeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }
}
