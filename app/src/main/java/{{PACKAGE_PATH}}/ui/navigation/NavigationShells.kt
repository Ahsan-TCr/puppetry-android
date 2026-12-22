package {{PACKAGE_NAME}}.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.CloudAnnouncementBanner
import {{PACKAGE_NAME}}.ui.components.AppIconBadge
import {{PACKAGE_NAME}}.ui.components.AppTopBar
import {{PACKAGE_NAME}}.ui.components.OfflineBanner
import kotlinx.coroutines.launch
import java.util.Locale

data class ShellTab(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val isSettings: Boolean = false
)

/**
 * Unified adaptive navigation shell supporting all 4 [BlueprintState.navStyle] modes
 * ("FLOATING_PILL", "BOTTOM_BAR", "SIDE_DRAWER", "SINGLE_SCREEN") and 3
 * [BlueprintState.pageTransition] animations ("SLIDE_HORIZONTAL", "FADE_SCALE", "INSTANT").
 */
@Composable
fun AdaptiveNavigationScaffold(
    tabs: List<ShellTab>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    appName: String,
    isOnline: Boolean,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onBack: (() -> Unit)? = null,
    canNavigateBack: Boolean = false,
    onTitleLongClick: (() -> Unit)? = null,
    onOpenSearch: (() -> Unit)? = null,
    unreadNotificationsCount: Int = 0,
    onOpenNotifications: (() -> Unit)? = null,
    content: @Composable (Int, Modifier) -> Unit
) {
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val safeIndex = if (tabs.isEmpty()) 0 else selectedIndex.coerceIn(0, tabs.lastIndex)
    val currentTab = tabs.getOrNull(safeIndex)
    val isHome = safeIndex == 0
    val topTitle = if (isHome) appName else (currentTab?.title ?: appName)
    val navStyle = blueprint.navStyle.uppercase(Locale.ROOT)
    val transitionMode = blueprint.pageTransition.uppercase(Locale.ROOT)

    val topBarActions: @Composable RowScope.() -> Unit = {
        if (onOpenSearch != null) {
            IconButton(onClick = onOpenSearch) {
                Icon(Icons.Rounded.Search, contentDescription = "Global Search")
            }
        }
        if (onOpenNotifications != null) {
            IconButton(onClick = onOpenNotifications) {
                if (unreadNotificationsCount > 0) {
                    BadgedBox(
                        badge = {
                            Badge {
                                Text(
                                    text = if (unreadNotificationsCount > 9) "9+" else unreadNotificationsCount.toString()
                                )
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Notifications, contentDescription = "Notifications")
                    }
                } else {
                    Icon(Icons.Rounded.Notifications, contentDescription = "Notifications")
                }
            }
        }
    }

    val pageContent: @Composable (Modifier) -> Unit = { contentModifier ->
        AnimatedContent(
            targetState = safeIndex,
            transitionSpec = { resolvePageTransition(transitionMode, targetState >= initialState) },
            modifier = contentModifier,
            label = "adaptive_page_transition"
        ) { tabIndex ->
            content(tabIndex, Modifier.fillMaxSize())
        }
    }

    when (navStyle) {
        "FLOATING_PILL" -> {
            var pillVisible by remember { mutableStateOf(true) }
            val scrollConnection = remember {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (available.y < -12f) pillVisible = false
                        else if (available.y > 12f) pillVisible = true
                        return Offset.Zero
                    }
                }
            }

            Scaffold(
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    Column {
                        AppTopBar(
                            title = topTitle,
                            isBrandHome = isHome && !canNavigateBack,
                            onTitleLongClick = onTitleLongClick,
                            navigationIcon = {
                                if (canNavigateBack && onBack != null) {
                                    IconButton(onClick = onBack) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                                    }
                                }
                            },
                            actions = topBarActions
                        )
                        OfflineBanner(isOnline = isOnline)
                        CloudAnnouncementBanner()
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .nestedScroll(scrollConnection)
                ) {
                    pageContent(Modifier.fillMaxSize())

                    if (tabs.size > 1) {
                        AnimatedVisibility(
                            visible = pillVisible,
                            enter = slideInVertically(initialOffsetY = { it * 2 }) + fadeIn(),
                            exit = slideOutVertically(targetOffsetY = { it * 2 }) + fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 16.dp)
                        ) {
                            FloatingPillNavBar(
                                tabs = tabs,
                                selectedIndex = safeIndex,
                                onSelectIndex = {
                                    pillVisible = true
                                    onSelectIndex(it)
                                }
                            )
                        }
                    }
                }
            }
        }

        "SIDE_DRAWER" -> {
            val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
            val scope = rememberCoroutineScope()

            BackHandler(enabled = drawerState.isOpen) {
                scope.launch { drawerState.close() }
            }

            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primaryContainer,
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        )
                                    )
                                )
                                .padding(horizontal = 20.dp, vertical = 26.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AppIconBadge(size = 54.dp)
                            Text(
                                text = appName,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (blueprint.brandTagline.isNotBlank()) {
                                Text(
                                    text = blueprint.brandTagline,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(10.dp))
                        tabs.forEachIndexed { idx, tab ->
                            NavigationDrawerItem(
                                label = {
                                    Text(
                                        text = tab.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                selected = idx == safeIndex,
                                onClick = {
                                    onSelectIndex(idx)
                                    scope.launch { drawerState.close() }
                                },
                                icon = {
                                    Icon(imageVector = tab.icon, contentDescription = tab.title)
                                },
                                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                            )
                        }
                    }
                }
            ) {
                Scaffold(
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        Column {
                            AppTopBar(
                                title = topTitle,
                                isBrandHome = isHome && !canNavigateBack,
                                onTitleLongClick = onTitleLongClick,
                                navigationIcon = {
                                    if (canNavigateBack && onBack != null) {
                                        IconButton(onClick = onBack) {
                                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                                        }
                                    } else {
                                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                            Icon(Icons.Rounded.Menu, contentDescription = "Open menu")
                                        }
                                    }
                                },
                                actions = topBarActions
                            )
                            OfflineBanner(isOnline = isOnline)
                            CloudAnnouncementBanner()
                        }
                    }
                ) { innerPadding ->
                    pageContent(
                        Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    )
                }
            }
        }

        "SINGLE_SCREEN" -> {
            val settingsIndex = tabs.indexOfFirst { it.isSettings }
            val nonSettingsTabs = tabs.mapIndexed { idx, tab -> idx to tab }.filterNot { it.second.isSettings }

            Scaffold(
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    Column {
                        AppTopBar(
                            title = topTitle,
                            isBrandHome = isHome && !canNavigateBack,
                            onTitleLongClick = onTitleLongClick,
                            navigationIcon = {
                                if (canNavigateBack && onBack != null) {
                                    IconButton(onClick = onBack) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                                    }
                                }
                            },
                            actions = {
                                topBarActions()
                                if (settingsIndex >= 0 && safeIndex != settingsIndex) {
                                    IconButton(onClick = { onSelectIndex(settingsIndex) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Settings,
                                            contentDescription = tabs[settingsIndex].title
                                        )
                                    }
                                }
                            }
                        )
                        if (nonSettingsTabs.size > 1 && safeIndex != settingsIndex) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                nonSettingsTabs.forEach { (idx, tab) ->
                                    FilterChip(
                                        selected = idx == safeIndex,
                                        onClick = { onSelectIndex(idx) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = tab.icon,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text(text = tab.title) }
                                    )
                                }
                            }
                        }
                        OfflineBanner(isOnline = isOnline)
                        CloudAnnouncementBanner()
                    }
                }
            ) { innerPadding ->
                pageContent(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }

        else -> {
            // Classic full-width BOTTOM_BAR
            Scaffold(
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    Column {
                        AppTopBar(
                            title = topTitle,
                            isBrandHome = isHome && !canNavigateBack,
                            onTitleLongClick = onTitleLongClick,
                            navigationIcon = {
                                if (canNavigateBack && onBack != null) {
                                    IconButton(onClick = onBack) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                                    }
                                }
                            },
                            actions = topBarActions
                        )
                        OfflineBanner(isOnline = isOnline)
                        CloudAnnouncementBanner()
                    }
                },
                bottomBar = {
                    if (tabs.size > 1) {
                        NavigationBar {
                            tabs.forEachIndexed { idx, tab ->
                                NavigationBarItem(
                                    selected = idx == safeIndex,
                                    onClick = { onSelectIndex(idx) },
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = tab.title
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                pageContent(
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }
    }
}

@Composable
private fun FloatingPillNavBar(
    tabs: List<ShellTab>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(
                listOf(
                    primary.copy(alpha = 0.35f),
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )
            )
        ),
        tonalElevation = 6.dp,
        shadowElevation = 10.dp
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            tabs.forEachIndexed { idx, tab ->
                val selected = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                        )
                        .clickable { onSelectIndex(idx) }
                        .padding(horizontal = if (selected) 16.dp else 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.title,
                            tint = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp)
                        )
                        if (selected) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tab.title,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun resolvePageTransition(mode: String, forward: Boolean): ContentTransform = when (mode) {
    "SLIDE_HORIZONTAL" -> {
        val dir = if (forward) 1 else -1
        (slideInHorizontally(animationSpec = tween(260)) { it * dir / 2 } + fadeIn(tween(220)))
            .togetherWith(slideOutHorizontally(animationSpec = tween(240)) { -it * dir / 2 } + fadeOut(tween(180)))
    }
    "INSTANT" -> fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
    else -> {
        // FADE_SCALE
        (fadeIn(tween(240)) + scaleIn(initialScale = 0.96f, animationSpec = tween(240)))
            .togetherWith(fadeOut(tween(180)))
    }
}
