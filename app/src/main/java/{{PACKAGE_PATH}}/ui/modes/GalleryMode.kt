package {{PACKAGE_NAME}}.ui.modes

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color as AndroidColor
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.engine.UniversalItem
import {{PACKAGE_NAME}}.engine.UserContentRepository
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.ui.components.BespokeEmptyState
import {{PACKAGE_NAME}}.ui.composer.DynamicPageComposer
import {{PACKAGE_NAME}}.utils.AppFeatureConfig
import {{PACKAGE_NAME}}.utils.LocalStore
import {{PACKAGE_NAME}}.utils.RemoteDataHelper
import {{PACKAGE_NAME}}.utils.loadStringSet
import {{PACKAGE_NAME}}.utils.saveBytesToPictures
import {{PACKAGE_NAME}}.utils.saveStringSet
import {{PACKAGE_NAME}}.utils.shareFileViaProvider
import {{PACKAGE_NAME}}.utils.shareText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

private const val KEY_FAVORITE_GALLERY = "favorite_gallery_ids"
private const val KEY_CUSTOM_GALLERY = "user_custom_gallery"

data class WallpaperItem(
    val id: String,
    val title: String,
    val category: String,
    val imageUrl: String
)

/**
 * Mode 4: GALLERY
 * Driven by AppFeatureConfig: INITIAL_ITEMS_JSON seeding, GRID_COLUMNS,
 * CARD_CORNER_DP + UI_SKIN, SHOW_SEARCH_BAR, and ALLOW_USER_ADD_ITEMS.
 */
@Composable
fun GalleryMode(
    dataUrl: String = "",
    showFavoritesOnly: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val customItems by UserContentRepository.itemsFlow.collectAsState()
    val scope = rememberCoroutineScope()
    var remoteItems by remember { mutableStateOf<List<WallpaperItem>>(emptyList()) }
    var isLoadingRemote by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var favoriteIds by remember { mutableStateOf(loadStringSet(context, KEY_FAVORITE_GALLERY)) }
    var previewItem by remember { mutableStateOf<WallpaperItem?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var showWallpaperDialog by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }

    val galleryLayout = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("gallery_layout", "STANDARD_GRID").uppercase(Locale.ROOT)
    }
    val allowWallpaper = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("gallery_allow_wallpaper", true)
    }
    val allowDownload = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("gallery_allow_download", true)
    }
    val pinchZoomEnabled = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("gallery_pinch_zoom", true)
    }
    val watermarkText = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("gallery_watermark_text", "")
    }

    LaunchedEffect(dataUrl) {
        if (RemoteDataHelper.sanitizeRemoteDataUrl(dataUrl) == null) return@LaunchedEffect
        isLoadingRemote = true
        val remote = fetchRemoteWallpapers(dataUrl)
        if (remote.isNotEmpty()) remoteItems = remote
        isLoadingRemote = false
    }

    val items = remember(customItems, remoteItems) {
        val fallback = (if (remoteItems.isNotEmpty()) remoteItems else starterWallpapers()).map {
            UniversalItem(id = it.id, title = it.title, category = it.category, imageUrl = it.imageUrl, mode = "GALLERY")
        }
        UserContentRepository.getItemsForMode("GALLERY", fallback).mapNotNull { u ->
            val url = u.imageUrl.ifBlank { u.body }.trim()
            if (url.isEmpty()) null else WallpaperItem(id = u.id, title = u.title, category = u.category.ifBlank { "Featured" }, imageUrl = url)
        }
    }

    val categories = remember(items) {
        listOf("All") + items.map { it.category }.distinct().sorted()
    }

    val visibleItems = remember(items, selectedCategory, searchQuery, favoriteIds, showFavoritesOnly, blueprint.showSearchBar) {
        val needle = if (blueprint.showSearchBar) searchQuery.trim() else ""
        items.filter { item ->
            val matchesFav = !showFavoritesOnly || item.id in favoriteIds
            val matchesCat = selectedCategory == "All" || item.category.equals(selectedCategory, ignoreCase = true)
            val matchesSearch = needle.isEmpty() ||
                item.title.contains(needle, ignoreCase = true) ||
                item.category.contains(needle, ignoreCase = true)
            matchesFav && matchesCat && matchesSearch
        }
    }

    fun toggleFavorite(id: String) {
        val updated = if (id in favoriteIds) favoriteIds - id else favoriteIds + id
        favoriteIds = updated
        saveStringSet(context, KEY_FAVORITE_GALLERY, updated)
        InsightsTracker.recordFavorite()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            if (!showFavoritesOnly && blueprint.showFabAddButton) {
                FloatingActionButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add wallpaper")
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (isLoadingRemote) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            DynamicPageComposer(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                searchPlaceholder = "Search gallery...",
                categories = if (showFavoritesOnly) emptyList() else categories,
                selectedCategory = selectedCategory,
                onCategorySelect = { cat ->
                    selectedCategory = cat
                    InsightsTracker.recordCategoryView(cat)
                },
                featuredItems = if (showFavoritesOnly) emptyList() else items.take(5).map {
                    UniversalItem(id = it.id, title = it.title, category = it.category, imageUrl = it.imageUrl, mode = "GALLERY")
                },
                modifier = Modifier.fillMaxSize()
            ) {
                if (visibleItems.isEmpty()) {
                    BespokeEmptyState(
                        titleOverride = if (showFavoritesOnly) "No Saved Favorites" else blueprint.emptyStateTitle,
                        subtitleOverride = if (showFavoritesOnly) "Tap the heart on any image to save it here." else blueprint.emptyStateSubtitle,
                        icon = if (showFavoritesOnly) Icons.Rounded.FavoriteBorder else Icons.Rounded.Image
                    )
                } else {
                    when {
                        galleryLayout == "FULL_STORY_CARDS" -> {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                visibleItems.forEach { wallpaper ->
                                    GalleryTileCard(
                                        wallpaper = wallpaper,
                                        isFav = wallpaper.id in favoriteIds,
                                        showFav = blueprint.showFavoriteButton,
                                        aspectRatio = 0.72f,
                                        onOpen = {
                                            InsightsTracker.recordItemClick(wallpaper.category)
                                            previewItem = wallpaper
                                        },
                                        onToggleFav = { toggleFavorite(wallpaper.id) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        galleryLayout == "STAGGERED_MASONRY" -> {
                            val leftCol = visibleItems.filterIndexed { i, _ -> i % 2 == 0 }
                            val rightCol = visibleItems.filterIndexed { i, _ -> i % 2 == 1 }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    leftCol.forEachIndexed { idx, wallpaper ->
                                        GalleryTileCard(
                                            wallpaper = wallpaper,
                                            isFav = wallpaper.id in favoriteIds,
                                            showFav = blueprint.showFavoriteButton,
                                            aspectRatio = if (idx % 2 == 0) 0.68f else 0.96f,
                                            onOpen = {
                                                InsightsTracker.recordItemClick(wallpaper.category)
                                                previewItem = wallpaper
                                            },
                                            onToggleFav = { toggleFavorite(wallpaper.id) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    rightCol.forEachIndexed { idx, wallpaper ->
                                        GalleryTileCard(
                                            wallpaper = wallpaper,
                                            isFav = wallpaper.id in favoriteIds,
                                            showFav = blueprint.showFavoriteButton,
                                            aspectRatio = if (idx % 2 == 0) 0.98f else 0.66f,
                                            onOpen = {
                                                InsightsTracker.recordItemClick(wallpaper.category)
                                                previewItem = wallpaper
                                            },
                                            onToggleFav = { toggleFavorite(wallpaper.id) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                        blueprint.listLayoutMode.equals("CAROUSEL", true) -> {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(visibleItems, key = { it.id }) { wallpaper ->
                                    GalleryTileCard(
                                        wallpaper = wallpaper,
                                        isFav = wallpaper.id in favoriteIds,
                                        showFav = blueprint.showFavoriteButton,
                                        onOpen = {
                                            InsightsTracker.recordItemClick(wallpaper.category)
                                            previewItem = wallpaper
                                        },
                                        onToggleFav = { toggleFavorite(wallpaper.id) },
                                        modifier = Modifier.width(210.dp)
                                    )
                                }
                            }
                        }
                        blueprint.listLayoutMode.equals("LIST", true) -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                visibleItems.forEach { wallpaper ->
                                    GalleryTileCard(
                                        wallpaper = wallpaper,
                                        isFav = wallpaper.id in favoriteIds,
                                        showFav = blueprint.showFavoriteButton,
                                        aspectRatio = 1.4f,
                                        onOpen = {
                                            InsightsTracker.recordItemClick(wallpaper.category)
                                            previewItem = wallpaper
                                        },
                                        onToggleFav = { toggleFavorite(wallpaper.id) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        else -> {
                            val cols = if (blueprint.listLayoutMode.equals("GRID_3", true)) 3 else 2
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                visibleItems.chunked(cols).forEach { rowItems ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        rowItems.forEach { wallpaper ->
                                            GalleryTileCard(
                                                wallpaper = wallpaper,
                                                isFav = wallpaper.id in favoriteIds,
                                                showFav = blueprint.showFavoriteButton,
                                                onOpen = {
                                                    InsightsTracker.recordItemClick(wallpaper.category)
                                                    previewItem = wallpaper
                                                },
                                                onToggleFav = { toggleFavorite(wallpaper.id) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        repeat(cols - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Featured") }
        var imageUrl by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(text = "Add Wallpaper URL") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(text = "Title") },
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
                        label = { Text(text = "Image URL (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text(text = "Cancel") }
            },
            confirmButton = {
                Button(onClick = {
                    val cleanUrl = imageUrl.trim()
                    if (title.isBlank() || !cleanUrl.startsWith("http", ignoreCase = true)) return@Button
                    UserContentRepository.addItem(
                        UniversalItem(
                            id = "user_wp_${UUID.randomUUID()}",
                            title = title.trim(),
                            category = category.trim().ifBlank { "Featured" },
                            imageUrl = cleanUrl,
                            mode = "GALLERY"
                        )
                    )
                    showAddDialog = false
                }) {
                    Text(text = "Save")
                }
            }
        )
    }

    val activePreview = previewItem
    if (activePreview != null) {
        val isFav = activePreview.id in favoriteIds
        var zoomScale by remember(activePreview.id) { mutableFloatStateOf(1f) }
        Dialog(
            onDismissRequest = { previewItem = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .pointerInput(pinchZoomEnabled, activePreview.id) {
                        if (!pinchZoomEnabled) return@pointerInput
                        detectTransformGestures { _, _, zoom, _ ->
                            zoomScale = (zoomScale * zoom).coerceIn(1f, 4f)
                        }
                    }
            ) {
                AsyncImage(
                    model = activePreview.imageUrl,
                    contentDescription = activePreview.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                        }
                )

                IconButton(
                    onClick = { previewItem = null },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close preview", tint = Color.White)
                }

                IconButton(
                    onClick = { toggleFavorite(activePreview.id) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (isFav) Color(0xFFFF5252) else Color.White
                    )
                }

                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column {
                            Text(
                                text = activePreview.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = activePreview.category,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }

                        if (isBusy) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (blueprint.showShareButton) {
                                OutlinedButton(
                                    onClick = {
                                        if (isBusy) return@OutlinedButton
                                        isBusy = true
                                        scope.launch {
                                            InsightsTracker.recordShare()
                                            val shared = shareRemoteImage(context, activePreview, watermarkText)
                                            isBusy = false
                                            if (!shared) {
                                                context.shareText(
                                                    text = "${activePreview.title}\n${activePreview.imageUrl}",
                                                    title = "Share Image"
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }

                            if (allowDownload) {
                                OutlinedButton(
                                    onClick = {
                                        if (isBusy) return@OutlinedButton
                                        isBusy = true
                                        scope.launch {
                                            val bytes = RemoteDataHelper.fetchBytes(activePreview.imageUrl)
                                            val ok = bytes != null && saveBytesToPictures(
                                                context = context,
                                                bytes = bytes,
                                                baseName = activePreview.title
                                            )
                                            isBusy = false
                                            Toast.makeText(
                                                context,
                                                if (ok) "Saved to Pictures" else "Could not save image.",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }

                            if (allowWallpaper) {
                                Button(
                                    onClick = { showWallpaperDialog = true },
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(2f)
                                ) {
                                    if (isBusy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.padding(end = 6.dp).size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = Color.White
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Wallpaper,
                                            contentDescription = null,
                                            modifier = Modifier.padding(end = 6.dp).size(18.dp)
                                        )
                                    }
                                    Text(text = "Set Wallpaper")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWallpaperDialog && activePreview != null) {
        AlertDialog(
            onDismissRequest = { showWallpaperDialog = false },
            title = { Text(text = "Set Wallpaper") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "Choose where to apply \"${activePreview.title}\":")
                    Button(
                        onClick = {
                            showWallpaperDialog = false
                            isBusy = true
                            scope.launch {
                                val ok = applyWallpaper(context, activePreview.imageUrl, WallpaperTarget.HOME)
                                isBusy = false
                                Toast.makeText(
                                    context,
                                    if (ok) "Home screen wallpaper updated!" else "Failed to set wallpaper.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(text = "Home Screen") }
                    OutlinedButton(
                        onClick = {
                            showWallpaperDialog = false
                            isBusy = true
                            scope.launch {
                                val ok = applyWallpaper(context, activePreview.imageUrl, WallpaperTarget.LOCK)
                                isBusy = false
                                Toast.makeText(
                                    context,
                                    if (ok) "Lock screen wallpaper updated!" else "Failed to set lock wallpaper.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(text = "Lock Screen") }
                    OutlinedButton(
                        onClick = {
                            showWallpaperDialog = false
                            isBusy = true
                            scope.launch {
                                val ok = applyWallpaper(context, activePreview.imageUrl, WallpaperTarget.BOTH)
                                isBusy = false
                                Toast.makeText(
                                    context,
                                    if (ok) "Wallpaper applied to both screens!" else "Failed to set wallpaper.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(text = "Home & Lock Screens") }
                }
            },
            confirmButton = {
                TextButton(onClick = { showWallpaperDialog = false }) { Text(text = "Cancel") }
            }
        )
    }
}

@Composable
private fun GalleryTileCard(
    wallpaper: WallpaperItem,
    isFav: Boolean,
    showFav: Boolean,
    aspectRatio: Float = 0.78f,
    onOpen: () -> Unit,
    onToggleFav: () -> Unit,
    modifier: Modifier = Modifier
) {
    AdaptiveCard(
        onClick = onOpen,
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(aspectRatio)) {
            AsyncImage(
                model = wallpaper.imageUrl,
                contentDescription = wallpaper.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (showFav) {
                IconButton(
                    onClick = onToggleFav,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(32.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (isFav) Color(0xFFFF5252) else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.52f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = wallpaper.title,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = wallpaper.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1
                )
            }
        }
    }
}

private enum class WallpaperTarget { HOME, LOCK, BOTH }

private suspend fun shareRemoteImage(context: Context, item: WallpaperItem, watermarkText: String = ""): Boolean {
    val bytes = RemoteDataHelper.fetchBytes(item.imageUrl) ?: return false
    val cachedFile = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(context.cacheDir, "shared_wallpaper_${item.id.hashCode()}.jpg")
            if (watermarkText.isNotBlank()) {
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (decoded != null) {
                    val mutable = decoded.copy(Bitmap.Config.ARGB_8888, true)
                    val canvas = Canvas(mutable)
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = AndroidColor.argb(170, 255, 255, 255)
                        textSize = (mutable.width * 0.036f).coerceIn(20f, 64f)
                        setShadowLayer(4f, 2f, 2f, AndroidColor.argb(160, 0, 0, 0))
                    }
                    val textWidth = paint.measureText(watermarkText)
                    val x = (mutable.width - textWidth - 28f).coerceAtLeast(16f)
                    val y = (mutable.height - 28f).coerceAtLeast(36f)
                    canvas.drawText(watermarkText, x, y, paint)
                    FileOutputStream(file).use { mutable.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    return@runCatching file
                }
            }
            FileOutputStream(file).use { it.write(bytes) }
            file
        }.getOrNull()
    } ?: return false
    return context.shareFileViaProvider(cachedFile, "image/jpeg", "Share Wallpaper")
}

private suspend fun applyWallpaper(
    context: Context,
    imageUrl: String,
    target: WallpaperTarget
): Boolean = withContext(Dispatchers.IO) {
    val bytes = RemoteDataHelper.fetchBytes(imageUrl) ?: return@withContext false
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext false
    runCatching {
        val manager = WallpaperManager.getInstance(context.applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            when (target) {
                WallpaperTarget.HOME -> manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
                WallpaperTarget.LOCK -> manager.setBitmap(bitmap, null, true, WallpaperManager.FLAG_LOCK)
                WallpaperTarget.BOTH -> manager.setBitmap(
                    bitmap,
                    null,
                    true,
                    WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                )
            }
        } else {
            manager.setBitmap(bitmap)
        }
        true
    }.getOrDefault(false)
}

private fun parseInitialWallpapers(): List<WallpaperItem>? {
    val array = AppFeatureConfig.parseInitialJsonArray("wallpapers", "gallery", "items", "data") ?: return null
    return parseWallpaperJsonArray(array, "seed_wp").takeIf { it.isNotEmpty() }
}

private suspend fun fetchRemoteWallpapers(url: String): List<WallpaperItem> {
    val body = RemoteDataHelper.fetchText(url) ?: return emptyList()
    val array = RemoteDataHelper.extractJsonArray(body, "wallpapers", "gallery", "items", "data") ?: return emptyList()
    return parseWallpaperJsonArray(array, "remote_wp")
}

private fun parseWallpaperJsonArray(array: JSONArray, prefix: String): List<WallpaperItem> {
    val result = mutableListOf<WallpaperItem>()
    for (i in 0 until array.length()) {
        val o = array.optJSONObject(i) ?: continue
        val imageUrl = o.optString("imageUrl").ifBlank { o.optString("url") }.trim()
        if (imageUrl.isEmpty()) continue
        result.add(
            WallpaperItem(
                id = o.optString("id").ifBlank { "${prefix}_$i" },
                title = o.optString("title").trim().ifBlank { "Photo ${i + 1}" },
                category = o.optString("category").trim().ifBlank { "Featured" },
                imageUrl = imageUrl
            )
        )
    }
    return result
}

private fun loadUserWallpapers(context: Context): List<WallpaperItem> =
    parseWallpaperJsonArray(LocalStore.getJsonArray(context, KEY_CUSTOM_GALLERY), "user_wp")

private fun saveUserWallpapers(context: Context, items: List<WallpaperItem>) {
    val array = JSONArray()
    items.forEach { w ->
        array.put(
            JSONObject().apply {
                put("id", w.id)
                put("title", w.title)
                put("category", w.category)
                put("imageUrl", w.imageUrl)
            }
        )
    }
    LocalStore.putJsonArray(context, KEY_CUSTOM_GALLERY, array)
}

private fun starterWallpapers(): List<WallpaperItem> = listOf(
    WallpaperItem("w1", "Mountain Dusk", "Nature", "https://picsum.photos/id/1018/800/1200"),
    WallpaperItem("w2", "Calm Coastline", "Ocean", "https://picsum.photos/id/1015/800/1200"),
    WallpaperItem("w3", "Pine Valley", "Nature", "https://picsum.photos/id/1016/800/1200"),
    WallpaperItem("w4", "Forest Mist", "Nature", "https://picsum.photos/id/1043/800/1200"),
    WallpaperItem("w5", "Ocean Horizon", "Ocean", "https://picsum.photos/id/1053/800/1200"),
    WallpaperItem("w6", "Desert Horizon", "Minimal", "https://picsum.photos/id/1002/800/1200")
)
