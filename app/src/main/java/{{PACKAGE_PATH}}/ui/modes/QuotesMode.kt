package {{PACKAGE_NAME}}.ui.modes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.speech.tts.TextToSpeech
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.engine.UniversalItem
import {{PACKAGE_NAME}}.engine.UserContentRepository
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.ui.components.BespokeEmptyState
import {{PACKAGE_NAME}}.ui.composer.DynamicPageComposer
import {{PACKAGE_NAME}}.utils.RemoteDataHelper
import {{PACKAGE_NAME}}.utils.copyToClipboard
import {{PACKAGE_NAME}}.utils.loadStringSet
import {{PACKAGE_NAME}}.utils.saveBitmapToPictures
import {{PACKAGE_NAME}}.utils.saveStringSet
import {{PACKAGE_NAME}}.utils.shareFileViaProvider
import {{PACKAGE_NAME}}.utils.shareText
import {{PACKAGE_NAME}}.utils.shareToWhatsAppOrSheet

private const val KEY_FAVORITE_QUOTES = "favorite_quote_ids"

data class QuoteItem(
    val id: String,
    val text: String,
    val author: String = "",
    val category: String = "Motivational"
)

/**
 * Mode 2: QUOTES (V4.5)
 * Extras:
 * - `quote_card_style`: "GRADIENT_POSTER" | "MINIMAL_TYPOGRAPHY" | "GLASS_CARD"
 * - `quote_save_as_image`: Boolean (renders gradient PNG via Canvas for Save/Share)
 * - `quote_tts_enabled`: Boolean (native TextToSpeech read-aloud button)
 */
@Composable
fun QuotesMode(
    dataUrl: String = "",
    showFavoritesOnly: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val customItems by UserContentRepository.itemsFlow.collectAsState()

    val quoteCardStyle = remember(blueprint.modeExtrasJson) {
        when (blueprint.extraString("quote_card_style", "GLASS_CARD").uppercase(Locale.ROOT)) {
            "GRADIENT_POSTER" -> "GRADIENT_POSTER"
            "MINIMAL_TYPOGRAPHY" -> "MINIMAL_TYPOGRAPHY"
            else -> "GLASS_CARD"
        }
    }
    val saveAsImageEnabled = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("quote_save_as_image", true)
    }
    val ttsEnabled = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("quote_tts_enabled", true)
    }

    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember(context) {
        var instance: TextToSpeech? = null
        runCatching {
            instance = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    runCatching { instance?.language = Locale.getDefault() }
                    ttsReady = true
                }
            }
        }
        instance
    }
    DisposableEffect(tts) {
        onDispose {
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
        }
    }

    fun speakQuote(quote: QuoteItem) {
        if (tts == null || !ttsReady) {
            Toast.makeText(context, "Voice reader initializing...", Toast.LENGTH_SHORT).show()
            return
        }
        val speech = if (quote.author.isNotBlank()) "${quote.text}. By ${quote.author}" else quote.text
        runCatching {
            tts.speak(speech, TextToSpeech.QUEUE_FLUSH, null, quote.id)
        }
    }

    val primaryColorInt = MaterialTheme.colorScheme.primary.toArgb()
    val secondaryColorInt = MaterialTheme.colorScheme.tertiary.toArgb()

    fun saveOrShareQuotePng(quote: QuoteItem, saveToGallery: Boolean) {
        scope.launch {
            val bitmap = withContext(Dispatchers.Default) {
                renderQuotePosterBitmap(quote, primaryColorInt, secondaryColorInt)
            }
            if (saveToGallery) {
                val uri = saveBitmapToPictures(context, bitmap, "quote_${quote.id}")
                Toast.makeText(
                    context,
                    if (uri != null) "Quote card saved to Pictures!" else "Unable to save image.",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                val cached = withContext(Dispatchers.IO) {
                    runCatching {
                        val f = File(context.cacheDir, "quote_card_${quote.id}.png")
                        FileOutputStream(f).use { out ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 96, out)
                        }
                        f
                    }.getOrNull()
                }
                if (cached != null) {
                    InsightsTracker.recordShare()
                    context.shareFileViaProvider(cached, "image/png", "Share Quote Image")
                } else {
                    Toast.makeText(context, "Could not prepare quote image.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    var remoteQuotes by remember { mutableStateOf<List<QuoteItem>>(emptyList()) }
    var isLoadingRemote by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var favoriteIds by remember { mutableStateOf(loadStringSet(context, KEY_FAVORITE_QUOTES)) }
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(dataUrl) {
        if (RemoteDataHelper.sanitizeRemoteDataUrl(dataUrl) == null) return@LaunchedEffect
        isLoadingRemote = true
        val remote = fetchRemoteQuotes(dataUrl)
        if (remote.isNotEmpty()) remoteQuotes = remote
        isLoadingRemote = false
    }

    val hydratedQuotes = remember(customItems, remoteQuotes) {
        val fallback = (if (remoteQuotes.isNotEmpty()) remoteQuotes else starterQuotes()).map {
            UniversalItem(id = it.id, title = it.text, subtitle = it.author, category = it.category, mode = "QUOTES")
        }
        UserContentRepository.getItemsForMode("QUOTES", fallback).map { u ->
            QuoteItem(
                id = u.id,
                text = u.body.ifBlank { u.title },
                author = u.subtitle,
                category = u.category.ifBlank { "General" }
            )
        }
    }

    val categories = remember(hydratedQuotes) {
        listOf("All") + hydratedQuotes.map { it.category }.distinct().sorted()
    }

    val visibleQuotes = remember(hydratedQuotes, selectedCategory, searchQuery, favoriteIds, showFavoritesOnly, blueprint.showSearchBar) {
        val needle = if (blueprint.showSearchBar) searchQuery.trim() else ""
        hydratedQuotes.filter { item ->
            val matchesFav = !showFavoritesOnly || item.id in favoriteIds
            val matchesCat = selectedCategory == "All" || item.category.equals(selectedCategory, ignoreCase = true)
            val matchesSearch = needle.isEmpty() ||
                item.text.contains(needle, ignoreCase = true) ||
                item.author.contains(needle, ignoreCase = true) ||
                item.category.contains(needle, ignoreCase = true)
            matchesFav && matchesCat && matchesSearch
        }
    }

    fun toggleFavorite(id: String) {
        val updated = if (id in favoriteIds) favoriteIds - id else favoriteIds + id
        favoriteIds = updated
        saveStringSet(context, KEY_FAVORITE_QUOTES, updated)
        InsightsTracker.recordFavorite()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            if (!showFavoritesOnly && blueprint.showFabAddButton && blueprint.allowUserAddItems) {
                FloatingActionButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add quote")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isLoadingRemote) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            DynamicPageComposer(
                appName = "{{APP_NAME}}",
                tagline = blueprint.brandTagline,
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                searchPlaceholder = if (showFavoritesOnly) "Search favorites..." else "Search quotes & wisdom...",
                categories = if (showFavoritesOnly) emptyList() else categories,
                selectedCategory = selectedCategory,
                onCategorySelect = { cat ->
                    selectedCategory = cat
                    InsightsTracker.recordCategoryView(cat)
                },
                featuredItems = if (showFavoritesOnly) emptyList() else hydratedQuotes.take(5).map {
                    UniversalItem(id = it.id, title = it.text, subtitle = it.author, category = it.category, mode = "QUOTES")
                },
                modifier = Modifier.fillMaxSize()
            ) {
                if (visibleQuotes.isEmpty()) {
                    BespokeEmptyState(
                        titleOverride = if (showFavoritesOnly) "No Favorites Yet" else blueprint.emptyStateTitle,
                        subtitleOverride = if (showFavoritesOnly) "Tap the heart icon on any quote to save it here." else blueprint.emptyStateSubtitle,
                        icon = if (showFavoritesOnly) Icons.Rounded.FavoriteBorder else Icons.Rounded.FormatQuote
                    )
                } else {
                    when (blueprint.listLayoutMode.uppercase(Locale.ROOT)) {
                        "CAROUSEL" -> {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                            ) {
                                items(visibleQuotes, key = { it.id }) { quote ->
                                    QuoteCardView(
                                        quote = quote,
                                        cardStyle = quoteCardStyle,
                                        isFav = quote.id in favoriteIds,
                                        showCopy = blueprint.showCopyButton,
                                        showShare = blueprint.showShareButton,
                                        showFav = blueprint.showFavoriteButton,
                                        showTts = ttsEnabled,
                                        showSaveImage = saveAsImageEnabled,
                                        onToggleFav = { toggleFavorite(quote.id) },
                                        onSpeak = { speakQuote(quote) },
                                        onSaveImage = { saveOrShareQuotePng(quote, saveToGallery = true) },
                                        onShareImage = { saveOrShareQuotePng(quote, saveToGallery = false) },
                                        onCopy = { payload ->
                                            InsightsTracker.recordItemClick(quote.category)
                                            context.copyToClipboard("Quote", payload)
                                        },
                                        onShare = { payload ->
                                            InsightsTracker.recordShare()
                                            context.shareText(payload, "Share Quote")
                                        },
                                        onWhatsApp = { payload ->
                                            InsightsTracker.recordShare()
                                            context.shareToWhatsAppOrSheet(payload)
                                        },
                                        modifier = Modifier.width(290.dp)
                                    )
                                }
                            }
                        }
                        "GRID_2", "GRID_3" -> {
                            val cols = if (blueprint.listLayoutMode.equals("GRID_3", true)) 3 else 2
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                visibleQuotes.chunked(cols).forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        rowItems.forEach { quote ->
                                            QuoteCardView(
                                                quote = quote,
                                                cardStyle = quoteCardStyle,
                                                isFav = quote.id in favoriteIds,
                                                showCopy = blueprint.showCopyButton,
                                                showShare = blueprint.showShareButton,
                                                showFav = blueprint.showFavoriteButton,
                                                showTts = ttsEnabled,
                                                showSaveImage = saveAsImageEnabled,
                                                onToggleFav = { toggleFavorite(quote.id) },
                                                onSpeak = { speakQuote(quote) },
                                                onSaveImage = { saveOrShareQuotePng(quote, saveToGallery = true) },
                                                onShareImage = { saveOrShareQuotePng(quote, saveToGallery = false) },
                                                onCopy = { payload ->
                                                    InsightsTracker.recordItemClick(quote.category)
                                                    context.copyToClipboard("Quote", payload)
                                                },
                                                onShare = { payload ->
                                                    InsightsTracker.recordShare()
                                                    context.shareText(payload, "Share Quote")
                                                },
                                                onWhatsApp = { payload ->
                                                    InsightsTracker.recordShare()
                                                    context.shareToWhatsAppOrSheet(payload)
                                                },
                                                compact = cols == 3,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        repeat(cols - rowItems.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                visibleQuotes.forEach { quote ->
                                    QuoteCardView(
                                        quote = quote,
                                        cardStyle = quoteCardStyle,
                                        isFav = quote.id in favoriteIds,
                                        showCopy = blueprint.showCopyButton,
                                        showShare = blueprint.showShareButton,
                                        showFav = blueprint.showFavoriteButton,
                                        showTts = ttsEnabled,
                                        showSaveImage = saveAsImageEnabled,
                                        onToggleFav = { toggleFavorite(quote.id) },
                                        onSpeak = { speakQuote(quote) },
                                        onSaveImage = { saveOrShareQuotePng(quote, saveToGallery = true) },
                                        onShareImage = { saveOrShareQuotePng(quote, saveToGallery = false) },
                                        onCopy = { payload ->
                                            InsightsTracker.recordItemClick(quote.category)
                                            context.copyToClipboard("Quote", payload)
                                        },
                                        onShare = { payload ->
                                            InsightsTracker.recordShare()
                                            context.shareText(payload, "Share Quote")
                                        },
                                        onWhatsApp = { payload ->
                                            InsightsTracker.recordShare()
                                            context.shareToWhatsAppOrSheet(payload)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var text by remember { mutableStateOf("") }
        var author by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Motivational") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Quote") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Quote / Shayari") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = author,
                        onValueChange = { author = it },
                        label = { Text("Author (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Motivational", "Islamic", "Love", "Sad", "Funny").forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            },
            confirmButton = {
                Button(onClick = {
                    val clean = text.trim()
                    if (clean.isEmpty()) return@Button
                    UserContentRepository.addItem(
                        UniversalItem(
                            id = "user_q_${UUID.randomUUID()}",
                            title = clean,
                            subtitle = author.trim(),
                            category = category,
                            body = clean,
                            mode = "QUOTES"
                        )
                    )
                    showAddDialog = false
                }) { Text("Save") }
            }
        )
    }
}

@Composable
private fun QuoteCardView(
    quote: QuoteItem,
    cardStyle: String,
    isFav: Boolean,
    showCopy: Boolean,
    showShare: Boolean,
    showFav: Boolean,
    showTts: Boolean,
    showSaveImage: Boolean,
    onToggleFav: () -> Unit,
    onSpeak: () -> Unit,
    onSaveImage: () -> Unit,
    onShareImage: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onWhatsApp: (String) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val sharePayload = if (quote.author.isNotBlank()) {
        "\"${quote.text}\"\n— ${quote.author}"
    } else {
        quote.text
    }

    when (cardStyle) {
        "GRADIENT_POSTER" -> {
            val gradient = Brush.linearGradient(
                listOf(
                    MaterialTheme.colorScheme.primary,
                    MaterialTheme.colorScheme.tertiary
                )
            )
            AdaptiveCard(
                modifier = modifier,
                applyDefaultPadding = false
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(gradient)
                        .padding(if (compact) 12.dp else 18.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.22f)
                            ) {
                                Text(
                                    text = quote.category,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            if (showFav) {
                                IconButton(onClick = onToggleFav, modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = "Favorite",
                                        tint = if (isFav) Color(0xFFFFCDD2) else Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Icon(
                            imageVector = Icons.Rounded.FormatQuote,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(if (compact) 22.dp else 30.dp)
                        )
                        Text(
                            text = quote.text,
                            style = if (compact) {
                                MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                            } else {
                                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            },
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        if (quote.author.isNotBlank()) {
                            Text(
                                text = "— ${quote.author}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f),
                                textAlign = TextAlign.Center
                            )
                        }
                        QuoteActionsBar(
                            sharePayload = sharePayload,
                            tintColor = Color.White,
                            showCopy = showCopy,
                            showShare = showShare,
                            showTts = showTts,
                            showSaveImage = showSaveImage,
                            compact = compact,
                            onSpeak = onSpeak,
                            onSaveImage = onSaveImage,
                            onShareImage = onShareImage,
                            onCopy = onCopy,
                            onShare = onShare,
                            onWhatsApp = onWhatsApp
                        )
                    }
                }
            }
        }

        "MINIMAL_TYPOGRAPHY" -> {
            AdaptiveCard(
                modifier = modifier,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = quote.category.uppercase(Locale.ROOT),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (showFav) {
                                IconButton(onClick = onToggleFav, modifier = Modifier.size(28.dp)) {
                                    Icon(
                                        imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = "Favorite",
                                        tint = if (isFav) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "“${quote.text}”",
                            style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (quote.author.isNotBlank()) {
                            Text(
                                text = quote.author,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        QuoteActionsBar(
                            sharePayload = sharePayload,
                            tintColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            showCopy = showCopy,
                            showShare = showShare,
                            showTts = showTts,
                            showSaveImage = showSaveImage,
                            compact = compact,
                            onSpeak = onSpeak,
                            onSaveImage = onSaveImage,
                            onShareImage = onShareImage,
                            onCopy = onCopy,
                            onShare = onShare,
                            onWhatsApp = onWhatsApp
                        )
                    }
                }
            }
        }

        else -> {
            AdaptiveCard(modifier = modifier) {
                Column(verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = quote.category,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                        if (showFav) {
                            IconButton(onClick = onToggleFav, modifier = Modifier.size(30.dp)) {
                                Icon(
                                    imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = "Favorite",
                                    tint = if (isFav) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = quote.text,
                        style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (quote.author.isNotBlank()) {
                        Text(
                            text = "— ${quote.author}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    QuoteActionsBar(
                        sharePayload = sharePayload,
                        tintColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        showCopy = showCopy,
                        showShare = showShare,
                        showTts = showTts,
                        showSaveImage = saveAsImageFlag(showSaveImage),
                        compact = compact,
                        onSpeak = onSpeak,
                        onSaveImage = onSaveImage,
                        onShareImage = onShareImage,
                        onCopy = onCopy,
                        onShare = onShare,
                        onWhatsApp = onWhatsApp
                    )
                }
            }
        }
    }
}

private fun saveAsImageFlag(value: Boolean): Boolean = value

@Composable
private fun QuoteActionsBar(
    sharePayload: String,
    tintColor: Color,
    showCopy: Boolean,
    showShare: Boolean,
    showTts: Boolean,
    showSaveImage: Boolean,
    compact: Boolean,
    onSpeak: () -> Unit,
    onSaveImage: () -> Unit,
    onShareImage: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onWhatsApp: (String) -> Unit
) {
    if (!showCopy && !showShare && !showTts && !showSaveImage) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showTts) {
            IconButton(onClick = onSpeak, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.VolumeUp, contentDescription = "Read aloud", tint = tintColor, modifier = Modifier.size(17.dp))
            }
        }
        if (showSaveImage && !compact) {
            IconButton(onClick = onSaveImage, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Download, contentDescription = "Save image", tint = tintColor, modifier = Modifier.size(17.dp))
            }
            IconButton(onClick = onShareImage, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Image, contentDescription = "Share quote card", tint = tintColor, modifier = Modifier.size(17.dp))
            }
        }
        if (showCopy) {
            IconButton(onClick = { onCopy(sharePayload) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = tintColor, modifier = Modifier.size(16.dp))
            }
        }
        if (showShare) {
            TextButton(onClick = { onWhatsApp(sharePayload) }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text("WA", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = tintColor)
            }
            IconButton(onClick = { onShare(sharePayload) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Share, contentDescription = "Share", tint = tintColor, modifier = Modifier.size(16.dp))
            }
        }
    }
}

private fun renderQuotePosterBitmap(quote: QuoteItem, primaryColor: Int, secondaryColor: Int): Bitmap {
    val width = 1080
    val height = 1080
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f,
            0f,
            width.toFloat(),
            height.toFloat(),
            primaryColor,
            secondaryColor,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(65, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }
    canvas.drawRoundRect(52f, 52f, width - 52f, height - 52f, 44f, 44f, borderPaint)

    val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(210, 255, 255, 255)
        textSize = 34f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    canvas.drawText(quote.category.uppercase(Locale.ROOT), width / 2f, 150f, badgePaint)

    val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = if (quote.text.length > 140) 44f else 54f
        isFakeBoldText = true
    }
    val maxTextWidth = width - 192
    val staticLayout = StaticLayout.Builder
        .obtain(quote.text, 0, quote.text.length, textPaint, maxTextWidth)
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setLineSpacing(14f, 1.15f)
        .build()

    canvas.save()
    val startY = ((height - staticLayout.height) / 2f).coerceAtLeast(210f)
    canvas.translate(96f, startY)
    staticLayout.draw(canvas)
    canvas.restore()

    if (quote.author.isNotBlank()) {
        val authorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(230, 255, 255, 255)
            textSize = 38f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("— ${quote.author}", width / 2f, (startY + staticLayout.height + 90f).coerceAtMost(height - 130f), authorPaint)
    }

    return bmp
}

private suspend fun fetchRemoteQuotes(url: String): List<QuoteItem> {
    val body = RemoteDataHelper.fetchText(url) ?: return emptyList()
    val array = RemoteDataHelper.extractJsonArray(body, "quotes", "items", "data") ?: return emptyList()
    val result = mutableListOf<QuoteItem>()
    for (i in 0 until array.length()) {
        val o = array.optJSONObject(i) ?: continue
        val text = o.optString("text").ifBlank { o.optString("title") }.trim()
        if (text.isEmpty()) continue
        result.add(
            QuoteItem(
                id = o.optString("id").ifBlank { "remote_q_$i" },
                text = text,
                author = o.optString("author").ifBlank { o.optString("subtitle") }.trim(),
                category = o.optString("category").trim().ifBlank { "Motivational" }
            )
        )
    }
    return result
}

private fun starterQuotes(): List<QuoteItem> = listOf(
    QuoteItem("q1", "Small steps repeated every day turn into unstoppable momentum.", "Daily Mindset", "Motivational"),
    QuoteItem("q2", "Discipline is choosing between what you want now and what you want most.", "Classic", "Motivational"),
    QuoteItem("q3", "Verily, with every hardship comes ease. (Quran 94:6)", "Surah Ash-Sharh", "Islamic"),
    QuoteItem("q4", "Speak good or remain silent, for kindness leaves a lasting mark.", "Wisdom", "Islamic"),
    QuoteItem("q5", "True love is quiet patience, gentle honesty, and standing together in storms.", "Heart Notes", "Love"),
    QuoteItem("q6", "Some nights teach us more about strength than a hundred easy mornings.", "Reflection", "Sad"),
    QuoteItem("q7", "I put my phone on airplane mode, yet my thoughts still haven't landed.", "Light Humor", "Funny")
)
