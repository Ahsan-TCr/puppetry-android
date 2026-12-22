package {{PACKAGE_NAME}}.ui.modes

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import java.util.Locale
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.engine.UniversalItem
import {{PACKAGE_NAME}}.engine.UserContentRepository
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.ui.components.BespokeEmptyState
import {{PACKAGE_NAME}}.ui.components.cardShape
import {{PACKAGE_NAME}}.ui.composer.DynamicPageComposer
import {{PACKAGE_NAME}}.utils.RemoteDataHelper
import {{PACKAGE_NAME}}.utils.loadStringSet
import {{PACKAGE_NAME}}.utils.openUrlSafely
import {{PACKAGE_NAME}}.utils.saveStringSet
import {{PACKAGE_NAME}}.utils.shareText

private const val KEY_NEWS_BOOKMARKS = "news_blog_bookmarks"

data class ArticleItem(
    val id: String,
    val title: String,
    val summary: String,
    val content: String,
    val category: String,
    val date: String,
    val imageUrl: String = "",
    val link: String = ""
) {
    fun readingTimeMinutes(): Int {
        val words = (content.ifBlank { summary }).split(Regex("\\s+")).count { it.isNotBlank() }
        return maxOf(1, (words + 179) / 180)
    }
}

/**
 * Mode 13: NEWS_BLOG
 * Merges remote JSON/RSS feeds with UserContentRepository, renders inside DynamicPageComposer
 * obeying listLayoutMode, includes reading-time badge, font-size slider, bookmarks, and insights.
 */
@Composable
fun NewsBlogMode(
    dataUrl: String = "",
    showBookmarksOnly: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val customItems by UserContentRepository.itemsFlow.collectAsState()

    var remoteArticles by remember { mutableStateOf<List<ArticleItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var bookmarkedIds by remember { mutableStateOf(loadStringSet(context, KEY_NEWS_BOOKMARKS)) }
    var activeArticle by remember { mutableStateOf<ArticleItem?>(null) }
    var readerFontSize by remember { mutableFloatStateOf(16f) }

    val newsLayout = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("news_layout", "CARD_STREAM").uppercase(Locale.ROOT)
    }
    val ttsEnabled = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("news_tts_enabled", true)
    }
    val fontSliderEnabled = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("news_font_slider", true)
    }
    val showReadTime = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("news_show_read_time", true)
    }

    LaunchedEffect(dataUrl) {
        if (RemoteDataHelper.sanitizeRemoteDataUrl(dataUrl) == null) return@LaunchedEffect
        isLoading = true
        val remote = fetchRemoteArticles(dataUrl)
        if (remote.isNotEmpty()) remoteArticles = remote
        isLoading = false
    }

    val articles = remember(customItems, remoteArticles) {
        val fallback = (if (remoteArticles.isNotEmpty()) remoteArticles else starterArticles()).map {
            UniversalItem(
                id = it.id,
                title = it.title,
                subtitle = it.summary,
                category = it.category,
                body = it.content,
                imageUrl = it.imageUrl,
                badge = it.date,
                mode = "NEWS_BLOG"
            )
        }
        UserContentRepository.getItemsForMode("NEWS_BLOG", fallback).map { u ->
            ArticleItem(
                id = u.id,
                title = u.title,
                summary = u.subtitle.ifBlank { u.body.take(120) },
                content = u.body.ifBlank { u.subtitle },
                category = u.category.ifBlank { "News" },
                date = u.badge.ifBlank { "Featured" },
                imageUrl = u.imageUrl,
                link = remoteArticles.firstOrNull { it.id == u.id }?.link.orEmpty()
            )
        }
    }

    val categories = remember(articles) {
        listOf("All") + articles.map { it.category }.distinct().sorted()
    }

    val visibleArticles = remember(articles, selectedCategory, searchQuery, bookmarkedIds, showBookmarksOnly, blueprint.showSearchBar) {
        val needle = if (blueprint.showSearchBar) searchQuery.trim() else ""
        articles.filter { item ->
            val matchesBookmark = !showBookmarksOnly || item.id in bookmarkedIds
            val matchesCat = selectedCategory == "All" || item.category.equals(selectedCategory, ignoreCase = true)
            val matchesSearch = needle.isEmpty() ||
                item.title.contains(needle, ignoreCase = true) ||
                item.summary.contains(needle, ignoreCase = true)
            matchesBookmark && matchesCat && matchesSearch
        }
    }

    fun toggleBookmark(id: String) {
        val updated = if (id in bookmarkedIds) bookmarkedIds - id else bookmarkedIds + id
        bookmarkedIds = updated
        saveStringSet(context, KEY_NEWS_BOOKMARKS, updated)
        InsightsTracker.recordFavorite()
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        DynamicPageComposer(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            searchPlaceholder = if (showBookmarksOnly) "Search bookmarks..." else "Search articles...",
            categories = if (showBookmarksOnly) emptyList() else categories,
            selectedCategory = selectedCategory,
            onCategorySelect = { cat ->
                selectedCategory = cat
                InsightsTracker.recordCategoryView(cat)
            },
            featuredItems = if (showBookmarksOnly) emptyList() else articles.take(4).map {
                UniversalItem(id = it.id, title = it.title, subtitle = it.summary, category = it.category, imageUrl = it.imageUrl, badge = "${it.readingTimeMinutes()} min", mode = "NEWS_BLOG")
            },
            modifier = Modifier.fillMaxSize()
        ) {
            if (visibleArticles.isEmpty()) {
                BespokeEmptyState(
                    titleOverride = if (showBookmarksOnly) "No Bookmarks Yet" else blueprint.emptyStateTitle,
                    subtitleOverride = if (showBookmarksOnly) "Bookmark articles to read them offline anytime." else blueprint.emptyStateSubtitle,
                    icon = Icons.Rounded.BookmarkBorder
                )
            } else {
                when {
                    newsLayout == "MAGAZINE_HERO" -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val hero = visibleArticles.first()
                            ArticleCardView(
                                article = hero,
                                isBookmarked = hero.id in bookmarkedIds,
                                showImages = blueprint.showItemImages,
                                showFav = blueprint.showFavoriteButton,
                                showReadTime = showReadTime,
                                onOpen = {
                                    InsightsTracker.recordItemClick(hero.category)
                                    activeArticle = hero
                                },
                                onToggleBookmark = { toggleBookmark(hero.id) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            visibleArticles.drop(1).forEach { article ->
                                ArticleCompactRow(
                                    article = article,
                                    showImages = blueprint.showItemImages,
                                    showReadTime = showReadTime,
                                    onOpen = {
                                        InsightsTracker.recordItemClick(article.category)
                                        activeArticle = article
                                    }
                                )
                            }
                        }
                    }
                    newsLayout == "COMPACT_LIST" -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            visibleArticles.forEach { article ->
                                ArticleCompactRow(
                                    article = article,
                                    showImages = blueprint.showItemImages,
                                    showReadTime = showReadTime,
                                    onOpen = {
                                        InsightsTracker.recordItemClick(article.category)
                                        activeArticle = article
                                    }
                                )
                            }
                        }
                    }
                    blueprint.listLayoutMode.equals("CAROUSEL", true) -> {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(visibleArticles, key = { it.id }) { article ->
                                ArticleCardView(
                                    article = article,
                                    isBookmarked = article.id in bookmarkedIds,
                                    showImages = blueprint.showItemImages,
                                    showFav = blueprint.showFavoriteButton,
                                    showReadTime = showReadTime,
                                    onOpen = {
                                        InsightsTracker.recordItemClick(article.category)
                                        activeArticle = article
                                    },
                                    onToggleBookmark = { toggleBookmark(article.id) },
                                    modifier = Modifier.width(290.dp)
                                )
                            }
                        }
                    }
                    blueprint.listLayoutMode.equals("GRID_2", true) || blueprint.listLayoutMode.equals("GRID_3", true) -> {
                        val cols = if (blueprint.listLayoutMode.equals("GRID_3", true)) 3 else 2
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            visibleArticles.chunked(cols).forEach { rowItems ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    rowItems.forEach { article ->
                                        ArticleCardView(
                                            article = article,
                                            isBookmarked = article.id in bookmarkedIds,
                                            showImages = blueprint.showItemImages,
                                            showFav = blueprint.showFavoriteButton,
                                            showReadTime = showReadTime,
                                            compact = true,
                                            onOpen = {
                                                InsightsTracker.recordItemClick(article.category)
                                                activeArticle = article
                                            },
                                            onToggleBookmark = { toggleBookmark(article.id) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(cols - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            visibleArticles.forEach { article ->
                                ArticleCardView(
                                    article = article,
                                    isBookmarked = article.id in bookmarkedIds,
                                    showImages = blueprint.showItemImages,
                                    showFav = blueprint.showFavoriteButton,
                                    showReadTime = showReadTime,
                                    onOpen = {
                                        InsightsTracker.recordItemClick(article.category)
                                        activeArticle = article
                                    },
                                    onToggleBookmark = { toggleBookmark(article.id) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val openArticle = activeArticle
    if (openArticle != null) {
        val isBookmarked = openArticle.id in bookmarkedIds
        var isSpeaking by remember(openArticle.id) { mutableStateOf(false) }
        var ttsRef by remember(openArticle.id) { mutableStateOf<TextToSpeech?>(null) }

        DisposableEffect(openArticle.id, ttsEnabled) {
            if (ttsEnabled) {
                val tts = TextToSpeech(context) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        ttsRef?.language = Locale.getDefault()
                    }
                }
                ttsRef = tts
            }
            onDispose {
                runCatching {
                    ttsRef?.stop()
                    ttsRef?.shutdown()
                }
                ttsRef = null
            }
        }

        Dialog(
            onDismissRequest = { activeArticle = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { activeArticle = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                        Text(openArticle.category, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                        Row {
                            if (ttsEnabled) {
                                IconButton(onClick = {
                                    val tts = ttsRef ?: return@IconButton
                                    if (isSpeaking) {
                                        tts.stop()
                                        isSpeaking = false
                                    } else {
                                        val speechText = "${openArticle.title}. ${openArticle.content.ifBlank { openArticle.summary }}"
                                        tts.speak(speechText, TextToSpeech.QUEUE_FLUSH, null, "article_${openArticle.id}")
                                        isSpeaking = true
                                    }
                                }) {
                                    Icon(
                                        imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                        contentDescription = if (isSpeaking) "Stop reading" else "Read aloud",
                                        tint = if (isSpeaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            if (blueprint.showFavoriteButton) {
                                IconButton(onClick = { toggleBookmark(openArticle.id) }) {
                                    Icon(
                                        imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        contentDescription = "Bookmark"
                                    )
                                }
                            }
                            if (blueprint.showShareButton) {
                                IconButton(onClick = {
                                    val text = if (openArticle.link.isNotBlank()) {
                                        "${openArticle.title}\n${openArticle.link}"
                                    } else {
                                        "${openArticle.title}\n\n${openArticle.summary}"
                                    }
                                    InsightsTracker.recordShare()
                                    context.shareText(text = text, title = "Share Article")
                                }) {
                                    Icon(Icons.Rounded.Share, contentDescription = "Share")
                                }
                            }
                        }
                    }

                    if (fontSliderEnabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("A−", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = readerFontSize,
                                onValueChange = { readerFontSize = it },
                                valueRange = 14f..24f,
                                modifier = Modifier.weight(1f)
                            )
                            Text("A+", style = MaterialTheme.typography.titleMedium)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (blueprint.showItemImages && openArticle.imageUrl.isNotBlank()) {
                            AsyncImage(
                                model = openArticle.imageUrl,
                                contentDescription = openArticle.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .clip(blueprint.cardShape())
                            )
                        }
                        Text(
                            text = openArticle.title,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(openArticle.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (showReadTime) {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("${openArticle.readingTimeMinutes()} min read", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Text(
                            text = openArticle.content.ifBlank { openArticle.summary },
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = readerFontSize.sp,
                                lineHeight = (readerFontSize * 1.5f).sp
                            )
                        )
                        if (openArticle.link.startsWith("http", ignoreCase = true)) {
                            Button(
                                onClick = { context.openUrlSafely(openArticle.link) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
                                Text("Read Full Article Online")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArticleCardView(
    article: ArticleItem,
    isBookmarked: Boolean,
    showImages: Boolean,
    showFav: Boolean,
    showReadTime: Boolean = true,
    compact: Boolean = false,
    onOpen: () -> Unit,
    onToggleBookmark: () -> Unit,
    modifier: Modifier = Modifier
) {
    AdaptiveCard(
        modifier = modifier.clickable { onOpen() },
        contentPadding = PaddingValues(0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (showImages && article.imageUrl.isNotBlank()) {
                AsyncImage(
                    model = article.imageUrl,
                    contentDescription = article.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (compact) 110.dp else 155.dp)
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (compact) 10.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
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
                            text = if (showReadTime) "${article.category} · ${article.readingTimeMinutes()}m" else article.category,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                    if (showFav) {
                        IconButton(onClick = onToggleBookmark, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = "Bookmark",
                                tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Text(
                    text = article.title,
                    style = (if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium).copy(fontWeight = FontWeight.Bold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!compact) {
                    Text(
                        text = article.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = article.date,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                )
            }
        }
    }
}

@Composable
private fun ArticleCompactRow(
    article: ArticleItem,
    showImages: Boolean,
    showReadTime: Boolean,
    onOpen: () -> Unit
) {
    AdaptiveCard(
        onClick = onOpen,
        contentPadding = PaddingValues(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showImages && article.imageUrl.isNotBlank()) {
                AsyncImage(
                    model = article.imageUrl,
                    contentDescription = article.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = article.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (showReadTime) "${article.category} · ${article.readingTimeMinutes()}m · ${article.date}" else "${article.category} · ${article.date}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

private suspend fun fetchRemoteArticles(url: String): List<ArticleItem> {
    val body = RemoteDataHelper.fetchText(url)?.trim() ?: return emptyList()
    if (body.startsWith("<")) {
        return RemoteDataHelper.parseRssItems(body).map { rss ->
            ArticleItem(
                id = rss.id,
                title = rss.title,
                summary = rss.summary,
                content = rss.summary,
                category = rss.category,
                date = rss.pubDate,
                imageUrl = rss.imageUrl,
                link = rss.link
            )
        }
    }
    val array = RemoteDataHelper.extractJsonArray(body, "articles", "news", "items", "data") ?: return emptyList()
    val result = mutableListOf<ArticleItem>()
    for (i in 0 until array.length()) {
        val o = array.optJSONObject(i) ?: continue
        val title = o.optString("title").trim()
        if (title.isEmpty()) continue
        val summary = o.optString("summary").ifBlank { o.optString("description") }.trim()
        result.add(
            ArticleItem(
                id = o.optString("id").ifBlank { "art_$i" },
                title = title,
                summary = summary,
                content = o.optString("content").ifBlank { summary }.trim(),
                category = o.optString("category").trim().ifBlank { "News" },
                date = o.optString("date").ifBlank { o.optString("pubDate") }.trim(),
                imageUrl = o.optString("imageUrl").ifBlank { o.optString("image") }.trim(),
                link = o.optString("link").ifBlank { o.optString("url") }.trim()
            )
        )
    }
    return result
}

private fun starterArticles(): List<ArticleItem> = listOf(
    ArticleItem(
        id = "n1",
        title = "How Modern Mobile Apps Stay Fast Offline",
        summary = "Caching feeds, local storage, and lightweight native views keep apps responsive anywhere.",
        content = "Fast mobile experiences start by assuming the network can disappear at any second. By pairing compact local storage with graceful background refreshes, apps feel instantaneous on both flagship phones and budget devices.\n\nUsers appreciate readable typography, clean spacing, and zero blocking spinners when catching up on daily reading.",
        category = "Tech",
        date = "Today",
        imageUrl = "https://picsum.photos/id/180/900/500"
    ),
    ArticleItem(
        id = "n2",
        title = "Simple Morning Habits That Boost Daily Focus",
        summary = "Three practical steps to reclaim calm attention before checking notifications.",
        content = "Starting your day with ten quiet minutes, a glass of water, and one clear priority helps reduce digital overwhelm. Rather than reacting to every alert immediately, batching messages lets you complete deep work before noon.",
        category = "Lifestyle",
        date = "Yesterday",
        imageUrl = "https://picsum.photos/id/1062/900/500"
    ),
    ArticleItem(
        id = "n3",
        title = "Clean Renewable Energy Milestones Around the World",
        summary = "Solar and wind installations continue reaching record efficiency and lower costs.",
        content = "Communities worldwide are adopting decentralized solar microgrids paired with improved battery storage. Lower manufacturing costs and smarter distribution networks make clean power more accessible than ever before.",
        category = "World",
        date = "2 days ago",
        imageUrl = "https://picsum.photos/id/1018/900/500"
    )
)
