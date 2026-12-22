package {{PACKAGE_NAME}}.ui.modes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import {{PACKAGE_NAME}}.BuildConfig
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.engine.UniversalItem
import {{PACKAGE_NAME}}.engine.UserContentRepository
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.ui.composer.DynamicPageComposer
import {{PACKAGE_NAME}}.ui.screens.CustomFeatureSlot
import {{PACKAGE_NAME}}.ui.screens.ScreenType
import {{PACKAGE_NAME}}.utils.LocalStore
import {{PACKAGE_NAME}}.utils.NoteItem
import {{PACKAGE_NAME}}.utils.ThemeManager
import {{PACKAGE_NAME}}.utils.rememberIsOnline
import {{PACKAGE_NAME}}.utils.shareToWhatsAppOrSheet
import java.util.Locale

/**
 * Mode 20: DASHBOARD (V4.5)
 * Extras:
 * - `dashboard_show_stats`: Boolean (default true)
 * - `dashboard_show_notes`: Boolean (default true)
 * - `dashboard_contact_fab`: Boolean (default true — quick WhatsApp/contact FAB)
 */
@Composable
fun DashboardMode(
    onQuickAction: (ScreenType) -> Unit = {},
    snackbarHostState: SnackbarHostState? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val customItems by UserContentRepository.itemsFlow.collectAsState()
    val isOnline by rememberIsOnline()
    val themeMode by ThemeManager.themeMode.collectAsState()

    val showStats = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("dashboard_show_stats", true)
    }
    val showNotes = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("dashboard_show_notes", true)
    }
    val showContactFab = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("dashboard_contact_fab", true)
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    LaunchedEffect(Unit) {
        if (LocalStore.getNotes(context).isEmpty()) {
            val seedArray = UserContentRepository.parseRawBuildArray("notes", "items", "data")
            if (seedArray != null && seedArray.length() > 0) {
                val seeded = mutableListOf<NoteItem>()
                for (i in 0 until seedArray.length()) {
                    val o = seedArray.optJSONObject(i) ?: continue
                    val text = o.optString("text")
                        .ifBlank { o.optString("title") }
                        .trim()
                    if (text.isEmpty()) continue
                    seeded.add(
                        NoteItem(
                            id = o.optString("id").ifBlank { "seed_note_$i" },
                            text = text,
                            done = o.optBoolean("done", false)
                        )
                    )
                }
                if (seeded.isNotEmpty()) {
                    LocalStore.saveNotes(context, notes = seeded)
                }
            }
        }
    }

    val notesCount = remember(customItems.size) { LocalStore.getNotes(context).size }

    val featuredSource = remember(customItems) {
        UserContentRepository.getItemsForMode(
            mode = "DASHBOARD",
            fallbackItems = starterDashboardHighlights()
        )
    }

    val categories = remember(featuredSource) {
        listOf("All") + featuredSource.map { it.category }.distinct().sorted()
    }

    val filteredHighlights = remember(featuredSource, searchQuery, selectedCategory) {
        val needle = searchQuery.trim()
        featuredSource.filter { item ->
            val matchesCat = selectedCategory == "All" || item.category.equals(selectedCategory, ignoreCase = true)
            val matchesQuery = needle.isEmpty() ||
                item.title.contains(needle, ignoreCase = true) ||
                item.subtitle.contains(needle, ignoreCase = true) ||
                item.body.contains(needle, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    val bottomPadding = if (blueprint.navStyle.equals("FLOATING_PILL", ignoreCase = true)) {
        PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 96.dp)
    } else {
        PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = if (showContactFab) 84.dp else 16.dp)
    }

    Box(modifier = modifier.fillMaxSize()) {
        DynamicPageComposer(
            appName = "{{APP_NAME}}",
            tagline = blueprint.brandTagline.ifBlank { "Your dashboard and local notes are ready." },
            statsText = if (showStats) "$notesCount saved notes · ${if (isOnline) "Online" else "Offline"}" else null,
            featuredItems = filteredHighlights,
            onFeaturedItemClick = { item ->
                InsightsTracker.recordItemClick(item.category)
                onQuickAction(ScreenType.GALLERY_CARDS)
            },
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            categories = categories,
            selectedCategory = selectedCategory,
            onCategorySelect = { selectedCategory = it },
            snackbarHostState = snackbarHostState,
            onInternalAction = { route ->
                when (route.uppercase(Locale.ROOT)) {
                    "FAVORITES" -> onQuickAction(ScreenType.GALLERY_CARDS)
                    "NOTES" -> onQuickAction(ScreenType.NOTES_LIST)
                    "SETTINGS" -> onQuickAction(ScreenType.SETTINGS)
                    "WEBVIEW" -> onQuickAction(ScreenType.WEBVIEW)
                    else -> Unit
                }
            },
            bottomPadding = bottomPadding,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (showStats || showNotes) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (showNotes) {
                            DashboardMetricTile(
                                icon = Icons.Rounded.CheckCircle,
                                label = "Saved Notes",
                                value = "$notesCount items",
                                onClick = { onQuickAction(ScreenType.NOTES_LIST) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (showStats) {
                            DashboardMetricTile(
                                icon = if (isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                                label = "Connection",
                                value = if (isOnline) "Online" else "Offline",
                                onClick = { onQuickAction(ScreenType.WEBVIEW) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                if (showStats) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DashboardMetricTile(
                            icon = Icons.Rounded.Palette,
                            label = "Appearance",
                            value = ThemeManager.labelForMode(themeMode),
                            onClick = { onQuickAction(ScreenType.SETTINGS) },
                            modifier = Modifier.weight(1f)
                        )
                        DashboardMetricTile(
                            icon = Icons.Rounded.Info,
                            label = "Version",
                            value = "v${BuildConfig.VERSION_NAME}",
                            onClick = { onQuickAction(ScreenType.SETTINGS) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                CustomFeatureSlot(modifier = Modifier.fillMaxWidth())
            }
        }

        if (showContactFab) {
            val fabBottomPad = if (blueprint.navStyle.equals("FLOATING_PILL", ignoreCase = true)) 92.dp else 16.dp
            FloatingActionButton(
                onClick = {
                    InsightsTracker.recordShare()
                    val phone = blueprint.whatsappNumber.trim().takeIf { it.isNotEmpty() && !it.contains("{{") }.orEmpty()
                    context.shareToWhatsAppOrSheet(
                        text = "Hello {{APP_NAME}}! I'd like to connect.",
                        phoneDigits = phone
                    )
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = fabBottomPad)
            ) {
                Icon(Icons.Rounded.Chat, contentDescription = "Quick Contact")
            }
        }
    }
}

@Composable
private fun DashboardMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AdaptiveCard(
        modifier = modifier,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun starterDashboardHighlights(): List<UniversalItem> = listOf(
    UniversalItem(
        id = "dh_1",
        title = "Welcome to {{APP_NAME}}",
        subtitle = "Fast, clean, and ready to customize offline.",
        category = "Featured",
        body = "Switch skins, rearrange home sections, and add your own items anytime.",
        badge = "NEW"
    ),
    UniversalItem(
        id = "dh_2",
        title = "Built-In Privacy",
        subtitle = "Zero trackers — all notes and insights stay on your device.",
        category = "Core",
        body = "Enable a 4-digit launch PIN or keep your vault encrypted with Android Keystore.",
        badge = "OFFLINE"
    ),
    UniversalItem(
        id = "dh_3",
        title = "Adaptive Layout",
        subtitle = "4 visual skins, 4 navigation shells, and smooth transitions.",
        category = "Design",
        body = "Every card and button adapts automatically to your chosen style.",
        badge = "THEME"
    )
)
