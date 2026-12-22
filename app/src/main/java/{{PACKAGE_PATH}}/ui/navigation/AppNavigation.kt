package {{PACKAGE_NAME}}.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Web
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.ScreenTabConfig
import {{PACKAGE_NAME}}.ui.components.GlobalCommandSearchDialog
import {{PACKAGE_NAME}}.ui.components.NotificationInboxSheet
import {{PACKAGE_NAME}}.ui.components.QuickAssistFab
import {{PACKAGE_NAME}}.ui.studio.OwnerStudioScreen
import {{PACKAGE_NAME}}.utils.InboxNotification
import {{PACKAGE_NAME}}.utils.NotificationInbox
import {{PACKAGE_NAME}}.utils.ProfileManager
import {{PACKAGE_NAME}}.ui.modes.AudioPlayerMode
import {{PACKAGE_NAME}}.ui.modes.CalculatorSuiteMode
import {{PACKAGE_NAME}}.ui.modes.CatalogStoreMode
import {{PACKAGE_NAME}}.ui.modes.DashboardMode
import {{PACKAGE_NAME}}.ui.modes.DocumentScannerMode
import {{PACKAGE_NAME}}.ui.modes.EventCountdownMode
import {{PACKAGE_NAME}}.ui.modes.ExpenseTrackerMode
import {{PACKAGE_NAME}}.ui.modes.FlashcardsMode
import {{PACKAGE_NAME}}.ui.modes.GalleryMode
import {{PACKAGE_NAME}}.ui.modes.HabitFitnessMode
import {{PACKAGE_NAME}}.ui.modes.IslamicToolkitMode
import {{PACKAGE_NAME}}.ui.modes.NewsBlogMode
import {{PACKAGE_NAME}}.ui.modes.PasswordVaultMode
import {{PACKAGE_NAME}}.ui.modes.PdfReaderMode
import {{PACKAGE_NAME}}.ui.modes.QrToolsMode
import {{PACKAGE_NAME}}.ui.modes.QuizMode
import {{PACKAGE_NAME}}.ui.modes.QuotesMode
import {{PACKAGE_NAME}}.ui.modes.RecipeBookMode
import {{PACKAGE_NAME}}.ui.modes.VideoPlayerMode
import {{PACKAGE_NAME}}.ui.modes.WebViewMode
import {{PACKAGE_NAME}}.ui.screens.NotesListScreen
import {{PACKAGE_NAME}}.ui.screens.ScreenType
import {{PACKAGE_NAME}}.ui.screens.SettingsScreen
import {{PACKAGE_NAME}}.utils.rememberIsOnline
import java.util.Locale

private const val RAW_APP_MODE = "{{APP_MODE}}"
private const val APP_DATA_URL = "{{APP_DATA_URL}}"
private const val WHATSAPP_NUMBER = "{{WHATSAPP_NUMBER}}"
private val ENABLE_UPDATER: Boolean = "{{ENABLE_UPDATER}}".trim().equals("true", ignoreCase = true)
private val ENABLE_WEBVIEW: Boolean = "{{ENABLE_WEBVIEW}}".trim().equals("true", ignoreCase = true)
private const val APP_URL: String = "{{APP_URL}}"

private val SUPPORTED_MODES = setOf(
    "WEBVIEW",
    "QUOTES",
    "QUIZ",
    "GALLERY",
    "PDF_READER",
    "VIDEO_PLAYER",
    "AUDIO_PLAYER",
    "DOCUMENT_SCANNER",
    "EXPENSE_TRACKER",
    "QR_SCANNER",
    "CALCULATOR_SUITE",
    "PASSWORD_VAULT",
    "NEWS_BLOG",
    "FLASHCARDS_STUDY",
    "ISLAMIC_TOOLKIT",
    "RECIPE_BOOK",
    "HABIT_FITNESS",
    "EVENT_COUNTDOWN",
    "CATALOG_STORE",
    "DASHBOARD",
    "SETTINGS",
    "NOTES",
    "FAVORITES",
    "STATS",
    "HISTORY",
    "BOOKMARKS",
    "CART"
)

private fun resolvedAppMode(): String {
    val cleaned = RAW_APP_MODE.trim().uppercase(Locale.ROOT)
    return when {
        cleaned in SUPPORTED_MODES -> cleaned
        ENABLE_WEBVIEW -> "WEBVIEW"
        else -> "DASHBOARD"
    }
}

private data class ResolvedTabEntry(
    val tab: ShellTab,
    val mode: String,
    val url: String = "",
    val dataUrl: String = "",
    val isExtraSlot: Boolean = false
)

private fun resolveExtraTabInfo(
    appMode: String,
    customExtraLabel: String
): Triple<String, ImageVector, String> {
    fun label(default: String) = customExtraLabel.trim().ifBlank { default }
    return when (appMode) {
        "QUOTES", "GALLERY" -> Triple(label("Favorites"), Icons.Rounded.Favorite, "FAVORITES")
        "QUIZ" -> Triple(label("Stats"), Icons.Rounded.EmojiEvents, "STATS")
        "EXPENSE_TRACKER", "QR_SCANNER" -> Triple(label("History"), Icons.Rounded.History, "HISTORY")
        "NEWS_BLOG" -> Triple(label("Bookmarks"), Icons.Rounded.Bookmark, "BOOKMARKS")
        "CATALOG_STORE" -> Triple(label("Cart"), Icons.Rounded.ShoppingCart, "CART")
        else -> Triple(label("Notes"), Icons.Rounded.Checklist, "NOTES")
    }
}

private fun buildResolvedEntries(
    appMode: String,
    customTabs: List<ScreenTabConfig>,
    customHomeLabel: String,
    customExtraLabel: String,
    customSettingsLabel: String
): List<ResolvedTabEntry> {
    // 1. Dynamic tabs from AppBlueprint.state.screensConfigJson (1–5 mode tabs)
    if (customTabs.isNotEmpty()) {
        return customTabs.mapIndexed { idx: Int, cfg: ScreenTabConfig ->
            val modeUpper = cfg.mode.uppercase(Locale.ROOT).let { rawMode: String ->
                if (rawMode in SUPPORTED_MODES) rawMode else "DASHBOARD"
            }
            val icon = resolveTabIcon(cfg.iconName, modeUpper)
            ResolvedTabEntry(
                tab = ShellTab(
                    id = "cfg_${idx}_$modeUpper",
                    title = cfg.title,
                    icon = icon,
                    isSettings = modeUpper == "SETTINGS"
                ),
                mode = modeUpper,
                url = cfg.url.ifBlank { APP_URL },
                dataUrl = cfg.dataUrl.ifBlank { APP_DATA_URL }
            )
        }
    }

    // 2. Default mode-aware 3-tab setup using customHomeTab / customExtraTab / customSettingsTab
    val (extraTitle, extraIcon, extraMode) = resolveExtraTabInfo(appMode, customExtraLabel)
    return listOf(
        ResolvedTabEntry(
            tab = ShellTab(
                id = "home",
                title = customHomeLabel.trim().ifBlank { "Home" },
                icon = Icons.Rounded.Home
            ),
            mode = appMode,
            url = APP_URL,
            dataUrl = APP_DATA_URL
        ),
        ResolvedTabEntry(
            tab = ShellTab(
                id = "extra",
                title = extraTitle,
                icon = extraIcon
            ),
            mode = extraMode,
            url = APP_URL,
            dataUrl = APP_DATA_URL,
            isExtraSlot = true
        ),
        ResolvedTabEntry(
            tab = ShellTab(
                id = "settings",
                title = customSettingsLabel.trim().ifBlank { "Settings" },
                icon = Icons.Rounded.Settings,
                isSettings = true
            ),
            mode = "SETTINGS"
        )
    )
}

@Composable
fun AppNavigation() {
    val isOnline by rememberIsOnline()
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val profileState by ProfileManager.stateFlow.collectAsState()
    val inboxList by NotificationInbox.notificationsFlow.collectAsState()
    val unreadNotificationsCount = remember(inboxList) {
        inboxList.count { item: InboxNotification -> !item.isRead }
    }

    val appMode = remember { resolvedAppMode() }
    val snackbarHostState = remember { SnackbarHostState() }
    var showOwnerStudio by remember { mutableStateOf(false) }
    var showCommandSearch by remember { mutableStateOf(false) }
    var showNotificationInbox by remember { mutableStateOf(false) }

    if (showOwnerStudio) {
        OwnerStudioScreen(onClose = { showOwnerStudio = false })
        return
    }

    val customTabs = remember(blueprint.screensConfigJson) { blueprint.parsedScreenTabs() }
    val entries = remember(
        appMode,
        customTabs,
        blueprint.customHomeTab,
        blueprint.customExtraTab,
        blueprint.customSettingsTab
    ) {
        buildResolvedEntries(
            appMode = appMode,
            customTabs = customTabs,
            customHomeLabel = blueprint.customHomeTab,
            customExtraLabel = blueprint.customExtraTab,
            customSettingsLabel = blueprint.customSettingsTab
        )
    }

    val backStack = remember(entries) { mutableStateListOf(0) }
    val selectedIndex = backStack.lastOrNull()?.coerceIn(0, entries.lastIndex.coerceAtLeast(0)) ?: 0
    val canGoBack = backStack.size > 1

    fun selectTab(index: Int) {
        val target = index.coerceIn(0, entries.lastIndex.coerceAtLeast(0))
        if (target == selectedIndex) return
        if (blueprint.navStyle.equals("SINGLE_SCREEN", ignoreCase = true)) {
            if (target == 0) {
                backStack.clear()
                backStack.add(0)
            } else {
                backStack.add(target)
            }
        } else {
            backStack.clear()
            backStack.add(target)
        }
    }

    fun navigateByQuickAction(targetType: ScreenType) {
        val matchIdx = when (targetType) {
            ScreenType.SETTINGS -> entries.indexOfFirst { entry: ResolvedTabEntry -> entry.tab.isSettings }
            ScreenType.NOTES_LIST -> entries.indexOfFirst { entry: ResolvedTabEntry -> entry.isExtraSlot || entry.mode == "NOTES" }
            ScreenType.GALLERY_CARDS -> entries.indexOfFirst { entry: ResolvedTabEntry -> entry.mode in setOf("FAVORITES", "GALLERY", "QUOTES") }
            ScreenType.WEBVIEW -> entries.indexOfFirst { entry: ResolvedTabEntry -> entry.mode == "WEBVIEW" }
            ScreenType.DASHBOARD -> 0
        }
        if (matchIdx >= 0) selectTab(matchIdx)
    }

    BackHandler(enabled = canGoBack) {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        key(profileState.switchVersion) {
            AdaptiveNavigationScaffold(
                tabs = entries.map { entry: ResolvedTabEntry -> entry.tab },
                selectedIndex = selectedIndex,
                onSelectIndex = ::selectTab,
                appName = "{{APP_NAME}}",
                isOnline = isOnline,
                snackbarHostState = snackbarHostState,
                canNavigateBack = canGoBack && blueprint.navStyle.equals("SINGLE_SCREEN", ignoreCase = true),
                onBack = {
                    if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                },
                onTitleLongClick = { showOwnerStudio = true },
                onOpenSearch = { showCommandSearch = true },
                unreadNotificationsCount = unreadNotificationsCount,
                onOpenNotifications = { showNotificationInbox = true }
            ) { tabIdx: Int, contentModifier: Modifier ->
                val entry = entries.getOrNull(tabIdx) ?: entries.first()
                if (entry.isExtraSlot) {
                    RenderExtraSlot(
                        appMode = appMode,
                        dataUrl = entry.dataUrl,
                        modifier = contentModifier
                    )
                } else {
                    RenderModeByName(
                        mode = entry.mode,
                        url = entry.url.ifBlank { APP_URL },
                        dataUrl = entry.dataUrl.ifBlank { APP_DATA_URL },
                        onQuickAction = ::navigateByQuickAction,
                        onOpenOwnerStudio = { showOwnerStudio = true },
                        onOpenNotifications = { showNotificationInbox = true },
                        snackbarHostState = snackbarHostState,
                        modifier = contentModifier
                    )
                }
            }
        }

        QuickAssistFab(
            onOpenSearch = { showCommandSearch = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(
                    end = 16.dp,
                    bottom = if (blueprint.navStyle.equals("FLOATING_PILL", ignoreCase = true)) 92.dp else 80.dp
                )
        )
    }

    if (showCommandSearch) {
        GlobalCommandSearchDialog(
            tabs = entries.map { entry: ResolvedTabEntry -> entry.tab },
            onSelectTabIndex = ::selectTab,
            onOpenOwnerStudio = { showOwnerStudio = true },
            onDismiss = { showCommandSearch = false }
        )
    }

    if (showNotificationInbox) {
        NotificationInboxSheet(
            onDismiss = { showNotificationInbox = false }
        )
    }
}

@Composable
private fun RenderModeByName(
    mode: String,
    url: String,
    dataUrl: String,
    onQuickAction: (ScreenType) -> Unit,
    onOpenOwnerStudio: () -> Unit,
    onOpenNotifications: (() -> Unit)? = null,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    when (mode.uppercase(Locale.ROOT)) {
        "WEBVIEW" -> WebViewMode(
            url = APP_URL,
            urlOverride = if (url != APP_URL) url else "",
            modifier = modifier
        )
        "QUOTES" -> QuotesMode(dataUrl = dataUrl, showFavoritesOnly = false, modifier = modifier)
        "FAVORITES" -> QuotesMode(dataUrl = dataUrl, showFavoritesOnly = true, modifier = modifier)
        "QUIZ" -> QuizMode(dataUrl = dataUrl, showStatsTab = false, modifier = modifier)
        "STATS" -> QuizMode(dataUrl = dataUrl, showStatsTab = true, modifier = modifier)
        "GALLERY" -> GalleryMode(dataUrl = dataUrl, showFavoritesOnly = false, modifier = modifier)
        "PDF_READER" -> PdfReaderMode(modifier = modifier)
        "VIDEO_PLAYER" -> VideoPlayerMode(dataUrl = dataUrl, modifier = modifier)
        "AUDIO_PLAYER" -> AudioPlayerMode(dataUrl = dataUrl, modifier = modifier)
        "DOCUMENT_SCANNER" -> DocumentScannerMode(modifier = modifier)
        "EXPENSE_TRACKER" -> ExpenseTrackerMode(showHistoryOnly = false, modifier = modifier)
        "HISTORY" -> ExpenseTrackerMode(showHistoryOnly = true, modifier = modifier)
        "QR_SCANNER" -> QrToolsMode(showHistoryOnly = false, modifier = modifier)
        "CALCULATOR_SUITE" -> CalculatorSuiteMode(modifier = modifier)
        "PASSWORD_VAULT" -> PasswordVaultMode(modifier = modifier)
        "NEWS_BLOG" -> NewsBlogMode(dataUrl = dataUrl, showBookmarksOnly = false, modifier = modifier)
        "BOOKMARKS" -> NewsBlogMode(dataUrl = dataUrl, showBookmarksOnly = true, modifier = modifier)
        "FLASHCARDS_STUDY" -> FlashcardsMode(dataUrl = dataUrl, modifier = modifier)
        "ISLAMIC_TOOLKIT" -> IslamicToolkitMode(modifier = modifier)
        "RECIPE_BOOK" -> RecipeBookMode(modifier = modifier)
        "HABIT_FITNESS" -> HabitFitnessMode(modifier = modifier)
        "EVENT_COUNTDOWN" -> EventCountdownMode(modifier = modifier)
        "CATALOG_STORE" -> CatalogStoreMode(
            dataUrl = dataUrl,
            whatsappNumber = WHATSAPP_NUMBER,
            showCartOnly = false,
            modifier = modifier
        )
        "CART" -> CatalogStoreMode(
            dataUrl = dataUrl,
            whatsappNumber = WHATSAPP_NUMBER,
            showCartOnly = true,
            modifier = modifier
        )
        "NOTES" -> NotesListScreen(modifier = modifier)
        "SETTINGS" -> SettingsScreen(
            enableUpdater = ENABLE_UPDATER,
            onOpenOwnerStudio = onOpenOwnerStudio,
            onOpenNotifications = onOpenNotifications,
            modifier = modifier
        )
        else -> {
            val _ignore = blueprint // ensures live recomposition on blueprint updates
            DashboardMode(
                onQuickAction = onQuickAction,
                snackbarHostState = snackbarHostState,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun RenderExtraSlot(
    appMode: String,
    dataUrl: String,
    modifier: Modifier = Modifier
) {
    when (appMode) {
        "QUOTES" -> QuotesMode(dataUrl = dataUrl, showFavoritesOnly = true, modifier = modifier)
        "GALLERY" -> GalleryMode(dataUrl = dataUrl, showFavoritesOnly = true, modifier = modifier)
        "QUIZ" -> QuizMode(dataUrl = dataUrl, showStatsTab = true, modifier = modifier)
        "EXPENSE_TRACKER" -> ExpenseTrackerMode(showHistoryOnly = true, modifier = modifier)
        "QR_SCANNER" -> QrToolsMode(showHistoryOnly = true, modifier = modifier)
        "NEWS_BLOG" -> NewsBlogMode(dataUrl = dataUrl, showBookmarksOnly = true, modifier = modifier)
        "CATALOG_STORE" -> CatalogStoreMode(
            dataUrl = dataUrl,
            whatsappNumber = WHATSAPP_NUMBER,
            showCartOnly = true,
            modifier = modifier
        )
        else -> NotesListScreen(modifier = modifier)
    }
}

@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    RenderModeByName(
        mode = resolvedAppMode(),
        url = APP_URL,
        dataUrl = APP_DATA_URL,
        onQuickAction = {},
        onOpenOwnerStudio = {},
        snackbarHostState = remember { SnackbarHostState() },
        modifier = modifier
    )
}

private fun resolveTabIcon(iconName: String, mode: String): ImageVector {
    val key = iconName.trim().lowercase(Locale.ROOT)
    return when (key) {
        "home" -> Icons.Rounded.Home
        "dashboard" -> Icons.Rounded.Dashboard
        "explore", "browse" -> Icons.Rounded.Explore
        "web", "webview", "browser" -> Icons.Rounded.Web
        "quote", "quotes" -> Icons.Rounded.FormatQuote
        "quiz" -> Icons.Rounded.Quiz
        "gallery", "images", "photos" -> Icons.Rounded.Image
        "pdf", "document", "book" -> Icons.Rounded.PictureAsPdf
        "video", "videos" -> Icons.Rounded.VideoLibrary
        "audio", "music", "podcast" -> Icons.Rounded.MusicNote
        "scanner", "scan" -> Icons.Rounded.DocumentScanner
        "expense", "wallet", "budget" -> Icons.Rounded.AccountBalanceWallet
        "qr" -> Icons.Rounded.QrCode2
        "calculator", "calc" -> Icons.Rounded.Calculate
        "vault", "lock", "password" -> Icons.Rounded.Lock
        "news", "blog", "articles" -> Icons.Rounded.Newspaper
        "flashcards", "study", "cards" -> Icons.Rounded.Style
        "islamic", "tasbeeh", "qibla" -> Icons.Rounded.Mosque
        "recipe", "food", "cooking" -> Icons.Rounded.Restaurant
        "fitness", "habit", "workout" -> Icons.Rounded.FitnessCenter
        "calendar", "countdown", "event" -> Icons.Rounded.CalendarMonth
        "store", "shop", "catalog" -> Icons.Rounded.Storefront
        "cart" -> Icons.Rounded.ShoppingCart
        "favorite", "favorites", "heart" -> Icons.Rounded.Favorite
        "bookmark", "bookmarks" -> Icons.Rounded.Bookmark
        "history" -> Icons.Rounded.History
        "stats", "trophy" -> Icons.Rounded.EmojiEvents
        "notes", "checklist", "tasks" -> Icons.Rounded.Checklist
        "settings", "gear" -> Icons.Rounded.Settings
        else -> when (mode) {
            "WEBVIEW" -> Icons.Rounded.Web
            "QUOTES" -> Icons.Rounded.FormatQuote
            "QUIZ" -> Icons.Rounded.Quiz
            "GALLERY" -> Icons.Rounded.Image
            "PDF_READER" -> Icons.Rounded.PictureAsPdf
            "VIDEO_PLAYER" -> Icons.Rounded.VideoLibrary
            "AUDIO_PLAYER" -> Icons.Rounded.MusicNote
            "DOCUMENT_SCANNER" -> Icons.Rounded.DocumentScanner
            "EXPENSE_TRACKER" -> Icons.Rounded.AccountBalanceWallet
            "QR_SCANNER" -> Icons.Rounded.QrCode2
            "CALCULATOR_SUITE" -> Icons.Rounded.Calculate
            "PASSWORD_VAULT" -> Icons.Rounded.Lock
            "NEWS_BLOG" -> Icons.Rounded.Newspaper
            "FLASHCARDS_STUDY" -> Icons.Rounded.AutoStories
            "ISLAMIC_TOOLKIT" -> Icons.Rounded.Mosque
            "RECIPE_BOOK" -> Icons.Rounded.Restaurant
            "HABIT_FITNESS" -> Icons.Rounded.FitnessCenter
            "EVENT_COUNTDOWN" -> Icons.Rounded.CalendarMonth
            "CATALOG_STORE" -> Icons.Rounded.Storefront
            "SETTINGS" -> Icons.Rounded.Settings
            "NOTES" -> Icons.Rounded.LibraryBooks
            else -> Icons.Rounded.Home
        }
    }
}
