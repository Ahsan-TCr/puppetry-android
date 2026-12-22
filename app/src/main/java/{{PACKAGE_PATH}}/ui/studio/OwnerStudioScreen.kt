package {{PACKAGE_NAME}}.ui.studio

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.BlueprintState
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.engine.RemoteCloudSync
import {{PACKAGE_NAME}}.engine.UniversalItem
import {{PACKAGE_NAME}}.engine.UserContentRepository
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.ui.theme.ThemePresets
import {{PACKAGE_NAME}}.utils.AppFeatureConfig
import {{PACKAGE_NAME}}.utils.QrEncoder
import {{PACKAGE_NAME}}.utils.saveBitmapToPictures
import {{PACKAGE_NAME}}.utils.shareFileViaProvider

private val ALL_HOME_BLOCKS = listOf(
    "BANNER" to "Hero Brand Banner",
    "QUICK_ACTIONS" to "Quick Actions Row",
    "SEARCH" to "Search Input Bar",
    "CATEGORIES" to "Category Chips",
    "FEATURED_CAROUSEL" to "Featured Carousel",
    "MAIN_CONTENT" to "Main Content Feed",
    "PROMO_BANNER" to "Promo / Sponsor Slot"
)

private val PRESET_SWATCHES = listOf(
    "#6750A4", "#2563EB", "#0F766E", "#059669",
    "#D97706", "#DC2626", "#DB2777", "#7C3AED",
    "#0284C7", "#111827", "#475569", "#B45309"
)

private val STUDIO_MODE_OPTIONS = listOf(
    "", "QUOTES", "GALLERY", "NEWS_BLOG", "RECIPE_BOOK",
    "CATALOG_STORE", "QUIZ", "FLASHCARDS_STUDY", "VIDEO_PLAYER", "AUDIO_PLAYER"
)

private val ACTIVE_MODE_STUDIO_LIST = listOf(
    "QUOTES", "QUIZ", "FLASHCARDS_STUDY", "ISLAMIC_TOOLKIT",
    "CALCULATOR_SUITE", "RECIPE_BOOK", "HABIT_FITNESS", "EVENT_COUNTDOWN",
    "DASHBOARD", "CATALOG_STORE", "EXPENSE_TRACKER", "GALLERY",
    "NEWS_BLOG", "VIDEO_PLAYER", "AUDIO_PLAYER", "WEBVIEW"
)

/**
 * PIN-protected in-app Owner Live Customizer Studio with 5 live-editing tabs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerStudioScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var unlocked by remember { mutableStateOf(false) }
    var enteredPin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) }

    if (!unlocked) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Owner Studio Lock") },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close")
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "Enter Owner 4-Digit PIN",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Unlock live theme, layout, content, and cloud controls.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(24.dp))
                OutlinedTextField(
                    value = enteredPin,
                    onValueChange = { raw ->
                        enteredPin = raw.filter(Char::isDigit).take(4)
                        pinError = ""
                    },
                    label = { Text("Admin PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = pinError.isNotEmpty(),
                    supportingText = if (pinError.isNotEmpty()) {
                        { Text(pinError) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        if (enteredPin == blueprint.validOwnerAdminPin()) {
                            unlocked = true
                            pinError = ""
                        } else {
                            pinError = "Incorrect PIN. Please try again."
                            enteredPin = ""
                        }
                    },
                    enabled = enteredPin.length == 4,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Unlock Owner Studio")
                }
            }
        }
        return
    }

    val tabs = listOf(
        "Design",
        "Layout",
        "Content",
        "Behavior",
        "Cloud"
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Owner Studio", fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 12.dp
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title, fontWeight = if (selectedTab == index) FontWeight.SemiBold else FontWeight.Normal) }
                    )
                }
            }

            when (selectedTab) {
                0 -> DesignThemeTab(blueprint = blueprint)
                1 -> LayoutBlocksTab(blueprint = blueprint)
                2 -> ContentManagerTab(
                    onToast = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                )
                3 -> BehaviorWidgetsTab(blueprint = blueprint)
                4 -> CloudInsightsExportTab(
                    context = context,
                    blueprint = blueprint,
                    onToast = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesignThemeTab(blueprint: BlueprintState) {
    var primaryHex by remember(blueprint.primaryColorHex) { mutableStateOf(blueprint.primaryColorHex) }
    var accentHex by remember(blueprint.accentColorHex) { mutableStateOf(blueprint.accentColorHex) }
    val activePreset = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("theme_preset", "CUSTOM")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Curated Theme Presets", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Apply an instant 8-palette Material theme or keep CUSTOM for manual hex control.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ThemePresets.ALL_PRESETS.forEach { spec ->
                        val selected = activePreset.equals(spec.id, ignoreCase = true)
                        FilterChip(
                            selected = selected,
                            onClick = {
                                AppBlueprint.updateBlueprint { it.withExtra("theme_preset", spec.id) }
                            },
                            leadingIcon = {
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(spec.lightPrimary)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(spec.lightAccent)
                                    )
                                }
                            },
                            label = { Text(spec.label) }
                        )
                    }
                }
            }
        }

        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Brand Colors (Custom Mode)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Primary Color", style = MaterialTheme.typography.labelLarge)
                ColorSwatchRow(
                    selectedHex = blueprint.primaryColorHex,
                    onPick = { hex ->
                        primaryHex = hex
                        AppBlueprint.updateBlueprint {
                            it.copy(primaryColorHex = hex).withExtra("theme_preset", "CUSTOM")
                        }
                    }
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = primaryHex,
                        onValueChange = { primaryHex = it.take(9) },
                        label = { Text("Primary Hex") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        if (primaryHex.startsWith("#") && (primaryHex.length == 7 || primaryHex.length == 9)) {
                            AppBlueprint.updateBlueprint {
                                it.copy(primaryColorHex = primaryHex.uppercase(Locale.ROOT)).withExtra("theme_preset", "CUSTOM")
                            }
                        }
                    }) { Text("Apply") }
                }

                HorizontalDivider()
                Text("Accent Color", style = MaterialTheme.typography.labelLarge)
                ColorSwatchRow(
                    selectedHex = blueprint.accentColorHex,
                    onPick = { hex ->
                        accentHex = hex
                        AppBlueprint.updateBlueprint {
                            it.copy(accentColorHex = hex).withExtra("theme_preset", "CUSTOM")
                        }
                    }
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = accentHex,
                        onValueChange = { accentHex = it.take(9) },
                        label = { Text("Accent Hex") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        if (accentHex.startsWith("#") && (accentHex.length == 7 || accentHex.length == 9)) {
                            AppBlueprint.updateBlueprint {
                                it.copy(accentColorHex = accentHex.uppercase(Locale.ROOT)).withExtra("theme_preset", "CUSTOM")
                            }
                        }
                    }) { Text("Apply") }
                }
            }
        }

        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Visual Skin", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("SOFT_ELEVATED", "CLEAN_FLAT", "GLASS_MODERN", "BOLD_CONTRAST").forEach { skin ->
                        FilterChip(
                            selected = blueprint.uiSkin == skin,
                            onClick = { AppBlueprint.updateBlueprint { it.copy(uiSkin = skin) } },
                            label = { Text(skin.replace('_', ' ')) }
                        )
                    }
                }
                Text("Typography", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("MODERN_SANS" to "Sans", "EDITORIAL_SERIF" to "Serif", "TECH_MONO" to "Mono").forEach { (key, label) ->
                        FilterChip(
                            selected = blueprint.fontStyle == key,
                            onClick = { AppBlueprint.updateBlueprint { it.copy(fontStyle = key) } },
                            label = { Text(label) }
                        )
                    }
                }
                Text("Button Shape", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("PILL", "ROUNDED", "SHARP").forEach { style ->
                        FilterChip(
                            selected = blueprint.buttonStyle == style,
                            onClick = { AppBlueprint.updateBlueprint { it.copy(buttonStyle = style) } },
                            label = { Text(style) }
                        )
                    }
                }
                Text("Content Density", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("COMPACT", "COMFORTABLE", "SPACIOUS").forEach { density ->
                        FilterChip(
                            selected = blueprint.contentDensity == density,
                            onClick = { AppBlueprint.updateBlueprint { it.copy(contentDensity = density) } },
                            label = { Text(density) }
                        )
                    }
                }
            }
        }

        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Card Geometry", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Corner Radius: ${blueprint.cardCornerDp} dp", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = blueprint.cardCornerDp.toFloat(),
                    onValueChange = { v -> AppBlueprint.updateBlueprint { it.copy(cardCornerDp = v.toInt()) } },
                    valueRange = 0f..32f,
                    steps = 31
                )
                Text("Elevation: ${blueprint.cardElevationDp} dp", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = blueprint.cardElevationDp.toFloat(),
                    onValueChange = { v -> AppBlueprint.updateBlueprint { it.copy(cardElevationDp = v.toInt()) } },
                    valueRange = 0f..12f,
                    steps = 11
                )
            }
        }
    }
}

@Composable
private fun ColorSwatchRow(
    selectedHex: String,
    onPick: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PRESET_SWATCHES.forEach { hex ->
            val color = AppFeatureConfig.parseHexColor(hex, Color(0xFF6750A4))
            val isSelected = selectedHex.equals(hex, ignoreCase = true)
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(
                        width = if (isSelected) 3.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.onBackground else Color.White.copy(alpha = 0.4f),
                        shape = CircleShape
                    )
                    .clickable { onPick(hex) },
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayoutBlocksTab(blueprint: BlueprintState) {
    var homeTab by remember(blueprint.customHomeTab) { mutableStateOf(blueprint.customHomeTab) }
    var extraTab by remember(blueprint.customExtraTab) { mutableStateOf(blueprint.customExtraTab) }
    var settingsTab by remember(blueprint.customSettingsTab) { mutableStateOf(blueprint.customSettingsTab) }
    var tagline by remember(blueprint.appTagline) { mutableStateOf(blueprint.appTagline) }
    var emptyTitle by remember(blueprint.emptyStateTitle) { mutableStateOf(blueprint.emptyStateTitle) }
    var emptySubtitle by remember(blueprint.emptyStateSubtitle) { mutableStateOf(blueprint.emptyStateSubtitle) }

    val enabledBlocks = remember(blueprint.homeBlocksOrder) { blueprint.parsedHomeBlocks() }
    val orderedBlocks = remember(enabledBlocks) {
        val allIds = ALL_HOME_BLOCKS.map { it.first }
        enabledBlocks.filter { it in allIds } + allIds.filterNot { it in enabledBlocks }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Navigation Shell", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("FLOATING_PILL", "BOTTOM_BAR", "SIDE_DRAWER", "SINGLE_SCREEN").forEach { nav ->
                        FilterChip(
                            selected = blueprint.navStyle == nav,
                            onClick = { AppBlueprint.updateBlueprint { it.copy(navStyle = nav) } },
                            label = { Text(nav.replace('_', ' ')) }
                        )
                    }
                }
                Text("Feed / List Layout", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("LIST", "GRID_2", "GRID_3", "CAROUSEL").forEach { layout ->
                        FilterChip(
                            selected = blueprint.listLayoutMode == layout,
                            onClick = { AppBlueprint.updateBlueprint { it.copy(listLayoutMode = layout) } },
                            label = { Text(layout.replace('_', ' ')) }
                        )
                    }
                }
                Text("Page Transition", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("SLIDE_HORIZONTAL" to "Slide", "FADE_SCALE" to "Fade", "INSTANT" to "Instant").forEach { (key, label) ->
                        FilterChip(
                            selected = blueprint.pageTransition == key,
                            onClick = { AppBlueprint.updateBlueprint { it.copy(pageTransition = key) } },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Home Section Block Reorderer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Enable/disable and reorder dynamic homepage blocks in real time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                orderedBlocks.forEachIndexed { idx, blockId ->
                    val label = ALL_HOME_BLOCKS.firstOrNull { it.first == blockId }?.second ?: blockId
                    val isEnabled = blockId in enabledBlocks
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(blockId, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(
                            onClick = {
                                if (idx > 0 && isEnabled) {
                                    val mutable = enabledBlocks.toMutableList()
                                    val pos = mutable.indexOf(blockId)
                                    if (pos > 0) {
                                        val tmp = mutable[pos - 1]
                                        mutable[pos - 1] = mutable[pos]
                                        mutable[pos] = tmp
                                        AppBlueprint.updateBlueprint { it.copy(homeBlocksOrder = mutable.joinToString(",")) }
                                    }
                                }
                            },
                            enabled = isEnabled && enabledBlocks.indexOf(blockId) > 0
                        ) { Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp)) }
                        IconButton(
                            onClick = {
                                if (isEnabled) {
                                    val mutable = enabledBlocks.toMutableList()
                                    val pos = mutable.indexOf(blockId)
                                    if (pos in 0 until mutable.lastIndex) {
                                        val tmp = mutable[pos + 1]
                                        mutable[pos + 1] = mutable[pos]
                                        mutable[pos] = tmp
                                        AppBlueprint.updateBlueprint { it.copy(homeBlocksOrder = mutable.joinToString(",")) }
                                    }
                                }
                            },
                            enabled = isEnabled && enabledBlocks.indexOf(blockId) < enabledBlocks.lastIndex
                        ) { Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp)) }
                        Switch(
                            checked = isEnabled,
                            onCheckedChange = { checked ->
                                val mutable = enabledBlocks.toMutableList()
                                if (checked && blockId !in mutable) {
                                    mutable.add(blockId)
                                } else if (!checked && mutable.size > 1) {
                                    mutable.remove(blockId)
                                }
                                AppBlueprint.updateBlueprint { it.copy(homeBlocksOrder = mutable.joinToString(",")) }
                            }
                        )
                    }
                }
            }
        }

        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Labels & Empty State Copy", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = homeTab, onValueChange = { homeTab = it }, label = { Text("Home Tab Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = extraTab, onValueChange = { extraTab = it }, label = { Text("Extra Tab Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = settingsTab, onValueChange = { settingsTab = it }, label = { Text("Settings Tab Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = tagline, onValueChange = { tagline = it }, label = { Text("Brand Tagline") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = emptyTitle, onValueChange = { emptyTitle = it }, label = { Text("Empty State Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = emptySubtitle, onValueChange = { emptySubtitle = it }, label = { Text("Empty State Subtitle") }, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        AppBlueprint.updateBlueprint {
                            it.copy(
                                customHomeTab = homeTab.ifBlank { "Home" },
                                customExtraTab = extraTab,
                                customSettingsTab = settingsTab.ifBlank { "Settings" },
                                appTagline = tagline,
                                brandTagline = tagline,
                                emptyStateTitle = emptyTitle.ifBlank { "Nothing Here Yet" },
                                emptyStateSubtitle = emptySubtitle
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Labels") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContentManagerTab(onToast: (String) -> Unit) {
    val items by UserContentRepository.itemsFlow.collectAsState()
    var editingItem by remember { mutableStateOf<UniversalItem?>(null) }
    var showEditorDialog by remember { mutableStateOf(false) }
    var showBulkImportDialog by remember { mutableStateOf(false) }
    var bulkText by remember { mutableStateOf("") }
    var bulkMode by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Custom Content (${items.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Overrides built-in demo items immediately.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    bulkText = ""
                    showBulkImportDialog = true
                }) {
                    Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Bulk")
                }
                Button(onClick = {
                    editingItem = null
                    showEditorDialog = true
                }) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }

        if (items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "No custom items yet. Tap Add or Bulk to publish items across modes.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val meta = buildString {
                                    append(item.category)
                                    if (item.mode.isNotBlank()) append(" • ${item.mode}")
                                    if (item.price > 0.0) append(" • ${AppBlueprint.state.currencySymbol} ${item.price}")
                                }
                                Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                if (item.subtitle.isNotBlank()) {
                                    Text(item.subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            IconButton(onClick = {
                                editingItem = item
                                showEditorDialog = true
                            }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit")
                            }
                            IconButton(onClick = {
                                UserContentRepository.deleteItem(item.id)
                                onToast("Item deleted")
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditorDialog) {
        ItemEditorDialog(
            initial = editingItem,
            onDismiss = { showEditorDialog = false },
            onSave = { item ->
                if (editingItem == null) {
                    UserContentRepository.addItem(item)
                    onToast("Item added")
                } else {
                    UserContentRepository.updateItem(item)
                    onToast("Item updated")
                }
                showEditorDialog = false
            }
        )
    }

    if (showBulkImportDialog) {
        val parsedPreview = remember(bulkText, bulkMode) {
            parseBulkImportLines(bulkText, bulkMode)
        }
        AlertDialog(
            onDismissRequest = { showBulkImportDialog = false },
            title = { Text("Bulk Content Importer") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "One item per line:\nTitle | Subtitle or Price | Category | Body or URL",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Target Mode", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        STUDIO_MODE_OPTIONS.forEach { m ->
                            FilterChip(
                                selected = bulkMode == m,
                                onClick = { bulkMode = m },
                                label = { Text(m.ifBlank { "GLOBAL" }, maxLines = 1) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = bulkText,
                        onValueChange = { bulkText = it },
                        label = { Text("Paste lines here") },
                        placeholder = { Text("Sabr | Patience brings peace | Wisdom | Stay strong") },
                        minLines = 5,
                        maxLines = 9,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "${parsedPreview.size} valid item(s) ready to import",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        parsedPreview.forEach { UserContentRepository.addItem(it) }
                        onToast("Imported ${parsedPreview.size} item(s)")
                        showBulkImportDialog = false
                    },
                    enabled = parsedPreview.isNotEmpty()
                ) {
                    Text("Import (${parsedPreview.size})")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkImportDialog = false }) { Text("Cancel") }
            }
        )
    }
}

private fun parseBulkImportLines(raw: String, mode: String): List<UniversalItem> {
    return raw.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { line ->
            val parts = line.split('|').map { it.trim() }
            val title = parts.getOrNull(0).orEmpty()
            if (title.isEmpty()) return@mapNotNull null
            val col2 = parts.getOrNull(1).orEmpty()
            val numericPrice = col2.replace(Regex("[^0-9.]"), "").toDoubleOrNull()?.takeIf {
                col2.all { ch -> ch.isDigit() || ch == '.' || ch == '$' || ch == 'R' || ch == 's' || ch == ' ' || ch == ',' }
            } ?: 0.0
            val subtitle = if (numericPrice > 0.0) "" else col2
            val category = parts.getOrNull(2).orEmpty().ifBlank { "General" }
            val body = parts.getOrNull(3).orEmpty()
            UniversalItem(
                id = "",
                title = title,
                subtitle = subtitle,
                category = category,
                body = body,
                price = numericPrice,
                mode = mode
            )
        }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemEditorDialog(
    initial: UniversalItem?,
    onDismiss: () -> Unit,
    onSave: (UniversalItem) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var subtitle by remember { mutableStateOf(initial?.subtitle.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category.orEmpty().ifBlank { "General" }) }
    var body by remember { mutableStateOf(initial?.body.orEmpty()) }
    var imageUrl by remember { mutableStateOf(initial?.imageUrl.orEmpty()) }
    var badge by remember { mutableStateOf(initial?.badge.orEmpty()) }
    var priceText by remember { mutableStateOf(if ((initial?.price ?: 0.0) > 0.0) initial?.price.toString() else "") }
    var mode by remember { mutableStateOf(initial?.mode.orEmpty()) }
    var optA by remember { mutableStateOf(initial?.options?.getOrNull(0).orEmpty()) }
    var optB by remember { mutableStateOf(initial?.options?.getOrNull(1).orEmpty()) }
    var optC by remember { mutableStateOf(initial?.options?.getOrNull(2).orEmpty()) }
    var optD by remember { mutableStateOf(initial?.options?.getOrNull(3).orEmpty()) }
    var correctIndexText by remember { mutableStateOf((initial?.correctIndex ?: 0).toString()) }
    var explanation by remember { mutableStateOf(initial?.explanation.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Universal Item" else "Edit Item") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title / Question *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = subtitle, onValueChange = { subtitle = it }, label = { Text("Subtitle / Author") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = priceText, onValueChange = { priceText = it }, label = { Text("Price") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(0.8f))
                }
                OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Body / URL / Content") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = imageUrl, onValueChange = { imageUrl = it }, label = { Text("Image / Media URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = badge, onValueChange = { badge = it }, label = { Text("Badge (e.g. HOT, NEW)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("Target Mode (blank = global)", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    STUDIO_MODE_OPTIONS.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m.ifBlank { "GLOBAL" }, maxLines = 1) }
                        )
                    }
                }

                if (mode == "QUIZ") {
                    HorizontalDivider()
                    Text("Quiz Options", style = MaterialTheme.typography.labelLarge)
                    OutlinedTextField(value = optA, onValueChange = { optA = it }, label = { Text("Option A (0)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optB, onValueChange = { optB = it }, label = { Text("Option B (1)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optC, onValueChange = { optC = it }, label = { Text("Option C (2)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optD, onValueChange = { optD = it }, label = { Text("Option D (3)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = correctIndexText, onValueChange = { correctIndexText = it.filter(Char::isDigit).take(1) }, label = { Text("Correct Index (0-3)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = explanation, onValueChange = { explanation = it }, label = { Text("Explanation") }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val opts = listOf(optA, optB, optC, optD).map { it.trim() }.filter { it.isNotEmpty() }
                    onSave(
                        UniversalItem(
                            id = initial?.id.orEmpty(),
                            title = title.trim(),
                            subtitle = subtitle.trim(),
                            category = category.trim().ifBlank { "General" },
                            body = body.trim(),
                            imageUrl = imageUrl.trim(),
                            badge = badge.trim(),
                            price = priceText.toDoubleOrNull() ?: 0.0,
                            options = opts,
                            correctIndex = (correctIndexText.toIntOrNull() ?: 0).coerceIn(0, maxOf(0, opts.lastIndex)),
                            explanation = explanation.trim(),
                            mode = mode
                        )
                    )
                },
                enabled = title.trim().isNotEmpty()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BehaviorWidgetsTab(blueprint: BlueprintState) {
    var currency by remember(blueprint.currencySymbol) { mutableStateOf(blueprint.currencySymbol) }
    var whatsapp by remember(blueprint.whatsappNumber) { mutableStateOf(blueprint.whatsappNumber) }
    var tasbeehTarget by remember(blueprint.defaultTasbeehTarget) { mutableStateOf(blueprint.defaultTasbeehTarget.toString()) }
    var waterGoal by remember(blueprint.dailyWaterGoalMl) { mutableStateOf(blueprint.dailyWaterGoalMl.toString()) }

    val defaultMode = remember {
        "{{APP_MODE}}".trim().uppercase(Locale.ROOT).let {
            if (it.isEmpty() || it.contains("{{")) "QUOTES" else it
        }
    }
    var inspectedMode by remember { mutableStateOf(defaultMode) }

    var popupTitle by remember(blueprint.modeExtrasJson) { mutableStateOf(blueprint.extraString("welcome_popup_title", "")) }
    var popupMsg by remember(blueprint.modeExtrasJson) { mutableStateOf(blueprint.extraString("welcome_popup_message", "")) }
    var formFields by remember(blueprint.modeExtrasJson) { mutableStateOf(blueprint.extraString("custom_form_fields", "")) }
    var freeDeliveryText by remember(blueprint.modeExtrasJson) {
        mutableStateOf(blueprint.extraInt("free_delivery_threshold", 0).takeIf { it > 0 }?.toString().orEmpty())
    }
    var budgetLimitText by remember(blueprint.modeExtrasJson) {
        mutableStateOf(blueprint.extraInt("budget_monthly_limit", 0).takeIf { it > 0 }?.toString().orEmpty())
    }
    var pollQuestion by remember(blueprint.modeExtrasJson) { mutableStateOf(blueprint.extraString("poll_question", "")) }
    var pollOptionsCsv by remember(blueprint.modeExtrasJson) { mutableStateOf(blueprint.extraString("poll_options_csv", "Yes,No,Maybe")) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Widget Visibility Matrix", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                StudioSwitchRow("Show Header Banner", blueprint.showHeaderBanner) { v -> AppBlueprint.updateBlueprint { it.copy(showHeaderBanner = v) } }
                StudioSwitchRow("Show Category Chips", blueprint.showCategoryChips) { v -> AppBlueprint.updateBlueprint { it.copy(showCategoryChips = v) } }
                StudioSwitchRow("Show Search Bar", blueprint.showSearchBar) { v -> AppBlueprint.updateBlueprint { it.copy(showSearchBar = v) } }
                StudioSwitchRow("Show Item Images", blueprint.showItemImages) { v -> AppBlueprint.updateBlueprint { it.copy(showItemImages = v) } }
                StudioSwitchRow("Show Share Button", blueprint.showShareButton) { v -> AppBlueprint.updateBlueprint { it.copy(showShareButton = v) } }
                StudioSwitchRow("Show Copy Button", blueprint.showCopyButton) { v -> AppBlueprint.updateBlueprint { it.copy(showCopyButton = v) } }
                StudioSwitchRow("Show Favorite Button", blueprint.showFavoriteButton) { v -> AppBlueprint.updateBlueprint { it.copy(showFavoriteButton = v) } }
                StudioSwitchRow("Show + Add FAB Buttons", blueprint.showFabAddButton) { v -> AppBlueprint.updateBlueprint { it.copy(showFabAddButton = v, allowUserAddItems = v) } }
                StudioSwitchRow("Enable First-Run Onboarding", blueprint.enableOnboarding) { v -> AppBlueprint.updateBlueprint { it.copy(enableOnboarding = v) } }
            }
        }

        // Dynamic Active Mode Studio (V4.5 + V4.0 modeExtrasJson controls)
        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Active Mode Studio ($inspectedMode)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ACTIVE_MODE_STUDIO_LIST.forEach { m ->
                        FilterChip(
                            selected = inspectedMode == m,
                            onClick = { inspectedMode = m },
                            label = { Text(m.replace('_', ' '), maxLines = 1) }
                        )
                    }
                }

                when (inspectedMode) {
                    "QUOTES" -> {
                        val cardStyle = blueprint.extraString("quote_card_style", "GRADIENT_POSTER")
                        Text("Quote Card Style", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("GRADIENT_POSTER", "MINIMAL_TYPOGRAPHY", "GLASS_CARD").forEach { style ->
                                FilterChip(
                                    selected = cardStyle.equals(style, ignoreCase = true),
                                    onClick = { AppBlueprint.updateBlueprint { it.withExtra("quote_card_style", style) } },
                                    label = { Text(style.replace('_', ' ')) }
                                )
                            }
                        }
                        StudioSwitchRow("Save Quote as PNG Image", blueprint.extraBool("quote_save_as_image", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("quote_save_as_image", v) }
                        }
                        StudioSwitchRow("Quote Read-Aloud (TTS)", blueprint.extraBool("quote_tts_enabled", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("quote_tts_enabled", v) }
                        }
                    }
                    "QUIZ" -> {
                        val lives = blueprint.extraInt("quiz_lives_count", 0)
                        val passPct = blueprint.extraInt("quiz_passing_percent", 60)
                        Text("Quiz Lives Count", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0 to "Unlimited", 3 to "3 Hearts", 5 to "5 Hearts").forEach { (cnt, lbl) ->
                                FilterChip(
                                    selected = lives == cnt,
                                    onClick = { AppBlueprint.updateBlueprint { it.withExtra("quiz_lives_count", cnt) } },
                                    label = { Text(lbl) }
                                )
                            }
                        }
                        StudioSwitchRow("Shuffle Answer Options", blueprint.extraBool("quiz_shuffle_options", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("quiz_shuffle_options", v) }
                        }
                        Text("Passing Percentage", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(50, 60, 75, 80).forEach { pct ->
                                FilterChip(
                                    selected = passPct == pct,
                                    onClick = { AppBlueprint.updateBlueprint { it.withExtra("quiz_passing_percent", pct) } },
                                    label = { Text("$pct%") }
                                )
                            }
                        }
                    }
                    "FLASHCARDS_STUDY" -> {
                        val autoFlip = blueprint.extraInt("flashcard_auto_flip_sec", 0)
                        StudioSwitchRow("TTS Pronounce Cards", blueprint.extraBool("flashcard_tts_pronounce", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("flashcard_tts_pronounce", v) }
                        }
                        StudioSwitchRow("Show Category Hints", blueprint.extraBool("flashcard_show_hints", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("flashcard_show_hints", v) }
                        }
                        Text("Auto-Flip Timer", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 5, 10, 15).forEach { sec ->
                                FilterChip(
                                    selected = autoFlip == sec,
                                    onClick = { AppBlueprint.updateBlueprint { it.withExtra("flashcard_auto_flip_sec", sec) } },
                                    label = { Text(if (sec == 0) "Off" else "${sec}s") }
                                )
                            }
                        }
                    }
                    "ISLAMIC_TOOLKIT" -> {
                        StudioSwitchRow("Tasbeeh Bead Sound", blueprint.extraBool("islamic_tasbeeh_sound", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("islamic_tasbeeh_sound", v) }
                        }
                        StudioSwitchRow("Show Qibla Compass Tab", blueprint.extraBool("islamic_show_qibla", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("islamic_show_qibla", v) }
                        }
                        StudioSwitchRow("Show Daily Azkar Tab", blueprint.extraBool("islamic_show_azkar", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("islamic_show_azkar", v) }
                        }
                        StudioSwitchRow("Show Hijri Date Banner", blueprint.extraBool("islamic_hijri_banner", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("islamic_hijri_banner", v) }
                        }
                    }
                    "CALCULATOR_SUITE" -> {
                        val activeTabs = blueprint.extraString("calc_enabled_tabs", "STANDARD,BMI,AGE,LOAN")
                            .split(',').map { it.trim().uppercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSet()
                        val decimals = blueprint.extraInt("calc_decimal_places", 4)
                        Text("Enabled Calculator Tabs", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("STANDARD", "BMI", "AGE", "LOAN").forEach { t ->
                                val selected = t in activeTabs
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        val next = if (selected && activeTabs.size > 1) activeTabs - t else activeTabs + t
                                        AppBlueprint.updateBlueprint { it.withExtra("calc_enabled_tabs", next.joinToString(",")) }
                                    },
                                    label = { Text(t) }
                                )
                            }
                        }
                        Text("Decimal Precision", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 2, 4, 6).forEach { dp ->
                                FilterChip(
                                    selected = decimals == dp,
                                    onClick = { AppBlueprint.updateBlueprint { it.withExtra("calc_decimal_places", dp) } },
                                    label = { Text("$dp dp") }
                                )
                            }
                        }
                    }
                    "RECIPE_BOOK" -> {
                        StudioSwitchRow("Enable Servings Scaler (1x/2x/4x)", blueprint.extraBool("recipe_servings_scaler", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("recipe_servings_scaler", v) }
                        }
                        StudioSwitchRow("Voice Read Cooking Steps", blueprint.extraBool("recipe_voice_steps", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("recipe_voice_steps", v) }
                        }
                    }
                    "HABIT_FITNESS" -> {
                        val glassMl = blueprint.extraInt("habit_glass_size_ml", 250)
                        val exSec = blueprint.extraInt("workout_exercise_sec", 30)
                        val restSec = blueprint.extraInt("workout_rest_sec", 15)
                        Text("Water Glass Increment", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(200, 250, 350, 500).forEach { ml ->
                                FilterChip(
                                    selected = glassMl == ml,
                                    onClick = { AppBlueprint.updateBlueprint { it.withExtra("habit_glass_size_ml", ml) } },
                                    label = { Text("${ml}ml") }
                                )
                            }
                        }
                        Text("Workout Work / Rest (sec)", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(20, 30, 45, 60).forEach { s ->
                                FilterChip(
                                    selected = exSec == s,
                                    onClick = { AppBlueprint.updateBlueprint { it.withExtra("workout_exercise_sec", s) } },
                                    label = { Text("Work ${s}s") }
                                )
                            }
                            listOf(10, 15, 20, 30).forEach { s ->
                                FilterChip(
                                    selected = restSec == s,
                                    onClick = { AppBlueprint.updateBlueprint { it.withExtra("workout_rest_sec", s) } },
                                    label = { Text("Rest ${s}s") }
                                )
                            }
                        }
                        StudioSwitchRow("Show 7-Day Weekly Bar Chart", blueprint.extraBool("habit_weekly_chart", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("habit_weekly_chart", v) }
                        }
                    }
                    "EVENT_COUNTDOWN" -> {
                        val style = blueprint.extraString("countdown_style", "FLIP_BLOCKS")
                        Text("Countdown Display Style", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("FLIP_BLOCKS", "CIRCULAR_RINGS", "MINIMAL_BANNER").forEach { s ->
                                FilterChip(
                                    selected = style.equals(s, ignoreCase = true),
                                    onClick = { AppBlueprint.updateBlueprint { it.withExtra("countdown_style", s) } },
                                    label = { Text(s.replace('_', ' ')) }
                                )
                            }
                        }
                        StudioSwitchRow("Show Seconds Counter", blueprint.extraBool("countdown_show_seconds", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("countdown_show_seconds", v) }
                        }
                    }
                    "DASHBOARD" -> {
                        StudioSwitchRow("Show Quick Stats Strip", blueprint.extraBool("dashboard_show_stats", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("dashboard_show_stats", v) }
                        }
                        StudioSwitchRow("Show Pinned Notes Card", blueprint.extraBool("dashboard_show_notes", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("dashboard_show_notes", v) }
                        }
                        StudioSwitchRow("Show WhatsApp Support Button", blueprint.extraBool("dashboard_contact_fab", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("dashboard_contact_fab", v) }
                        }
                    }
                    "CATALOG_STORE" -> {
                        val storeLayout = blueprint.extraString("store_layout", "GRID")
                        val checkoutMode = blueprint.extraString("store_checkout_mode", "BOTH")
                        Text("Store Layout & Checkout", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("GRID", "LIST").forEach { l ->
                                FilterChip(
                                    selected = storeLayout.equals(l, ignoreCase = true),
                                    onClick = { AppBlueprint.updateBlueprint { it.withExtra("store_layout", l) } },
                                    label = { Text(l) }
                                )
                            }
                            listOf("WHATSAPP", "LOCAL_RECEIPT", "BOTH").forEach { m ->
                                FilterChip(
                                    selected = checkoutMode.equals(m, ignoreCase = true),
                                    onClick = { AppBlueprint.updateBlueprint { it.withExtra("store_checkout_mode", m) } },
                                    label = { Text(m.replace('_', ' ')) }
                                )
                            }
                        }
                        StudioSwitchRow("Show In-Stock Badges", blueprint.extraBool("show_stock_badge", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("show_stock_badge", v) }
                        }
                    }
                    "EXPENSE_TRACKER" -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = budgetLimitText,
                                onValueChange = { budgetLimitText = it.filter(Char::isDigit) },
                                label = { Text("Monthly Budget Limit") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(onClick = {
                                val v = budgetLimitText.toIntOrNull() ?: 0
                                AppBlueprint.updateBlueprint { it.withExtra("budget_monthly_limit", v) }
                            }) { Text("Set") }
                        }
                    }
                    "GALLERY" -> {
                        val ratio = blueprint.extraString("gallery_aspect_ratio", "SQUARE")
                        Text("Gallery Aspect Ratio", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("SQUARE", "PORTRAIT", "LANDSCAPE").forEach { r ->
                                FilterChip(
                                    selected = ratio.equals(r, ignoreCase = true),
                                    onClick = { AppBlueprint.updateBlueprint { it.withExtra("gallery_aspect_ratio", r) } },
                                    label = { Text(r) }
                                )
                            }
                        }
                        StudioSwitchRow("Allow Save to Pictures", blueprint.extraBool("gallery_allow_download", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("gallery_allow_download", v) }
                        }
                    }
                    "NEWS_BLOG" -> {
                        val scale = blueprint.extraString("article_font_scale", "1.0")
                        Text("Reader Font Scale", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("0.9", "1.0", "1.15", "1.3").forEach { s ->
                                FilterChip(
                                    selected = scale == s,
                                    onClick = { AppBlueprint.updateBlueprint { it.withExtra("article_font_scale", s) } },
                                    label = { Text("${s}x") }
                                )
                            }
                        }
                        StudioSwitchRow("Show Reading Time", blueprint.extraBool("article_show_read_time", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("article_show_read_time", v) }
                        }
                    }
                    "AUDIO_PLAYER", "VIDEO_PLAYER" -> {
                        val sleepMin = blueprint.extraInt("audio_sleep_timer_default", 0)
                        Text("Default Audio Sleep Timer", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 15, 30, 60).forEach { m ->
                                FilterChip(
                                    selected = sleepMin == m,
                                    onClick = { AppBlueprint.updateBlueprint { it.withExtra("audio_sleep_timer_default", m) } },
                                    label = { Text(if (m == 0) "Off" else "${m}m") }
                                )
                            }
                        }
                    }
                    else -> {
                        StudioSwitchRow("Block WebView Popups", blueprint.extraBool("webview_block_popups", true)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("webview_block_popups", v) }
                        }
                        StudioSwitchRow("Inject Dark Reader CSS", blueprint.extraBool("webview_custom_css_dark", false)) { v ->
                            AppBlueprint.updateBlueprint { it.withExtra("webview_custom_css_dark", v) }
                        }
                    }
                }
            }
        }

        // Universal Extras: Language/RTL, Awake/Bounce, Welcome Popup, Custom Form
        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            val activeLang = blueprint.extraString("app_language", "EN").uppercase(Locale.ROOT)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Language, UX & Welcome Popup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("EN" to "English", "UR" to "Urdu (RTL)", "AR" to "Arabic (RTL)", "HI" to "Hindi").forEach { (code, lbl) ->
                        FilterChip(
                            selected = activeLang == code,
                            onClick = { AppBlueprint.updateBlueprint { it.withExtra("app_language", code) } },
                            label = { Text(lbl) }
                        )
                    }
                }
                StudioSwitchRow("Keep Screen Awake", blueprint.extraBool("keep_screen_awake", false)) { v ->
                    AppBlueprint.updateBlueprint { it.withExtra("keep_screen_awake", v) }
                }
                StudioSwitchRow("Tap Bounce Animation", blueprint.extraBool("tap_bounce_effect", true)) { v ->
                    AppBlueprint.updateBlueprint { it.withExtra("tap_bounce_effect", v) }
                }
                OutlinedTextField(
                    value = popupTitle,
                    onValueChange = { popupTitle = it },
                    label = { Text("Welcome Popup Title (blank = off)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = popupMsg,
                    onValueChange = { popupMsg = it },
                    label = { Text("Welcome Popup Message") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = formFields,
                    onValueChange = { formFields = it },
                    label = { Text("Custom Order/Booking Fields (comma-separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        AppBlueprint.updateBlueprint {
                            it.withExtra("welcome_popup_title", popupTitle.trim())
                                .withExtra("welcome_popup_message", popupMsg.trim())
                                .withExtra("custom_form_fields", formFields.trim())
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Universal Extras") }
            }
        }

        // V5.0 Automation Rules, Pinned Mini-Widgets, Polls & Quick-Assist FAB
        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            val activeWidget = blueprint.extraString("pinned_mini_widget", "NONE").uppercase(Locale.ROOT)
            val alertPct = blueprint.extraInt("budget_alert_percent", 80)
            val streakMilestone = blueprint.extraInt("streak_celebration_days", 7)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("V5.0 Automation, Widgets & Polls", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                StudioSwitchRow("Auto Night Mode (20:00–06:00)", blueprint.extraBool("auto_night_mode", false)) { v ->
                    AppBlueprint.updateBlueprint { it.withExtra("auto_night_mode", v) }
                }
                StudioSwitchRow("Show Quick-Assist Overlay FAB", blueprint.extraBool("enable_assist_fab", false)) { v ->
                    AppBlueprint.updateBlueprint { it.withExtra("enable_assist_fab", v) }
                }
                Text("Pinned Home Mini-Widget", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("NONE", "LIVE_CLOCK_HIJRI", "QUICK_SCRATCHPAD", "MINI_WATER_TAP", "DAILY_AFFIRMATION").forEach { w ->
                        FilterChip(
                            selected = activeWidget == w,
                            onClick = { AppBlueprint.updateBlueprint { it.withExtra("pinned_mini_widget", w) } },
                            label = { Text(w.replace('_', ' ')) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = freeDeliveryText,
                        onValueChange = { freeDeliveryText = it.filter(Char::isDigit) },
                        label = { Text("Free Delivery Over (0=off)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        val v = freeDeliveryText.toIntOrNull() ?: 0
                        AppBlueprint.updateBlueprint { it.withExtra("free_delivery_threshold", v) }
                    }) { Text("Set") }
                }
                Text("Budget Alert Threshold & Streak Milestone", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(70, 80, 90, 95).forEach { pct ->
                        FilterChip(
                            selected = alertPct == pct,
                            onClick = { AppBlueprint.updateBlueprint { it.withExtra("budget_alert_percent", pct) } },
                            label = { Text("Alert $pct%") }
                        )
                    }
                    listOf(3, 7, 14, 30).forEach { days ->
                        FilterChip(
                            selected = streakMilestone == days,
                            onClick = { AppBlueprint.updateBlueprint { it.withExtra("streak_celebration_days", days) } },
                            label = { Text("${days}d Streak") }
                        )
                    }
                }
                HorizontalDivider()
                OutlinedTextField(
                    value = pollQuestion,
                    onValueChange = { pollQuestion = it },
                    label = { Text("Interactive Home Poll Question (blank = hide)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pollOptionsCsv,
                    onValueChange = { pollOptionsCsv = it },
                    label = { Text("Poll Options (comma-separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        AppBlueprint.updateBlueprint {
                            it.withExtra("poll_question", pollQuestion.trim())
                                .withExtra("poll_options_csv", pollOptionsCsv.trim().ifBlank { "Yes,No,Maybe" })
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Poll & Engagement") }
            }
        }

        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Web, Media & Quiz Controls", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                StudioSwitchRow("Ad Blocker", blueprint.enableAdBlocker) { v -> AppBlueprint.updateBlueprint { it.copy(enableAdBlocker = v) } }
                StudioSwitchRow("Pull-to-Refresh", blueprint.enablePullRefresh) { v -> AppBlueprint.updateBlueprint { it.copy(enablePullRefresh = v) } }
                StudioSwitchRow("Show Web Controls Bar", blueprint.showWebControls) { v -> AppBlueprint.updateBlueprint { it.copy(showWebControls = v) } }
                StudioSwitchRow("Desktop Mode Default", blueprint.enableDesktopMode) { v -> AppBlueprint.updateBlueprint { it.copy(enableDesktopMode = v) } }
                StudioSwitchRow("Speed Control (Video/Audio)", blueprint.enableSpeedControl) { v -> AppBlueprint.updateBlueprint { it.copy(enableSpeedControl = v) } }
                StudioSwitchRow("Auto-Play Next", blueprint.autoPlayNext) { v -> AppBlueprint.updateBlueprint { it.copy(autoPlayNext = v) } }
                StudioSwitchRow("Loop Playback", blueprint.loopPlayback) { v -> AppBlueprint.updateBlueprint { it.copy(loopPlayback = v) } }
                StudioSwitchRow("Shuffle Quiz Questions", blueprint.shuffleQuestions) { v -> AppBlueprint.updateBlueprint { it.copy(shuffleQuestions = v) } }
                StudioSwitchRow("Show Quiz Explanation", blueprint.showExplanationAfterAnswer) { v -> AppBlueprint.updateBlueprint { it.copy(showExplanationAfterAnswer = v) } }
                StudioSwitchRow("Haptics & Sound Feedback", blueprint.enableHapticsSound) { v -> AppBlueprint.updateBlueprint { it.copy(enableHapticsSound = v) } }

                Spacer(modifier = Modifier.height(6.dp))
                Text("Brightness Gesture Side", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("LEFT", "RIGHT", "NONE").forEach { side ->
                        FilterChip(
                            selected = blueprint.brightnessGestureSide == side,
                            onClick = { AppBlueprint.updateBlueprint { it.copy(brightnessGestureSide = side) } },
                            label = { Text(side) }
                        )
                    }
                }
                Text("Volume Gesture Side", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("RIGHT", "LEFT", "NONE").forEach { side ->
                        FilterChip(
                            selected = blueprint.volumeGestureSide == side,
                            onClick = { AppBlueprint.updateBlueprint { it.copy(volumeGestureSide = side) } },
                            label = { Text(side) }
                        )
                    }
                }
                Text("Double-Tap Seek (seconds)", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 5, 10, 15).forEach { sec ->
                        FilterChip(
                            selected = blueprint.doubleTapSeekSec == sec,
                            onClick = { AppBlueprint.updateBlueprint { it.copy(doubleTapSeekSec = sec) } },
                            label = { Text(if (sec == 0) "Off" else "${sec}s") }
                        )
                    }
                }
                Text("Quiz Timer (seconds)", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 15, 30, 60).forEach { sec ->
                        FilterChip(
                            selected = blueprint.quizTimerSeconds == sec,
                            onClick = { AppBlueprint.updateBlueprint { it.copy(quizTimerSeconds = sec) } },
                            label = { Text(if (sec == 0) "Off" else "${sec}s") }
                        )
                    }
                }
            }
        }

        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Store & Lifestyle Parameters", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = currency, onValueChange = { currency = it.take(5) }, label = { Text("Currency") }, singleLine = true, modifier = Modifier.weight(0.6f))
                    OutlinedTextField(value = whatsapp, onValueChange = { whatsapp = it }, label = { Text("WhatsApp Number") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = tasbeehTarget, onValueChange = { tasbeehTarget = it.filter(Char::isDigit) }, label = { Text("Tasbeeh Target") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = waterGoal, onValueChange = { waterGoal = it.filter(Char::isDigit) }, label = { Text("Water Goal (ml)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                Button(
                    onClick = {
                        AppBlueprint.updateBlueprint {
                            it.copy(
                                currencySymbol = currency.ifBlank { "Rs" },
                                whatsappNumber = whatsapp.trim(),
                                defaultTasbeehTarget = (tasbeehTarget.toIntOrNull() ?: 33).coerceIn(1, 10000),
                                dailyWaterGoalMl = (waterGoal.toIntOrNull() ?: 2500).coerceIn(250, 10000)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Apply Parameters") }
            }
        }
    }
}

@Composable
private fun StudioSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun CloudInsightsExportTab(
    context: Context,
    blueprint: BlueprintState,
    onToast: (String) -> Unit
) {
    val insights by InsightsTracker.stateFlow.collectAsState()
    val syncState by RemoteCloudSync.stateFlow.collectAsState()
    val scope = rememberCoroutineScope()

    var remoteUrl by remember(blueprint.remoteConfigUrl) { mutableStateOf(blueprint.remoteConfigUrl) }
    var newAdminPin by remember { mutableStateOf("") }
    var appLockPin by remember(blueprint.appLockPin) { mutableStateOf(blueprint.appLockPin) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }
    var showResetDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Offline Insights Dashboard", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    InsightMetric("Opens", insights.totalAppOpens)
                    InsightMetric("Clicks", insights.totalItemClicks)
                    InsightMetric("Shares", insights.totalShares)
                    InsightMetric("Favs", insights.totalFavorites)
                    InsightMetric("Orders", insights.totalCheckoutClicks)
                }
                OutlinedButton(
                    onClick = {
                        InsightsTracker.resetAll()
                        onToast("Insights counters reset")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Reset Insights") }
            }
        }

        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Live Cloud Config Sync", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = remoteUrl,
                    onValueChange = { remoteUrl = it },
                    label = { Text("Remote Config JSON URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        AppBlueprint.updateBlueprint { it.copy(remoteConfigUrl = remoteUrl.trim()) }
                        scope.launch {
                            val result = RemoteCloudSync.syncFromCloud(context, remoteUrl.trim())
                            onToast(result.fold(onSuccess = { it }, onFailure = { it.localizedMessage ?: "Sync failed" }))
                        }
                    },
                    enabled = !syncState.isSyncing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (syncState.isSyncing) "Syncing..." else "Sync Cloud Config")
                }
                if (syncState.lastMessage.isNotBlank()) {
                    Text(syncState.lastMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Security PINs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newAdminPin,
                        onValueChange = { newAdminPin = it.filter(Char::isDigit).take(4) },
                        label = { Text("New Owner PIN (4 digits)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            AppBlueprint.updateBlueprint { it.copy(customAdminPin = newAdminPin, ownerAdminPin = newAdminPin) }
                            newAdminPin = ""
                            onToast("Owner PIN updated")
                        },
                        enabled = newAdminPin.length == 4
                    ) { Text("Set") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = appLockPin,
                        onValueChange = { appLockPin = it.filter(Char::isDigit).take(4) },
                        label = { Text("App Launch PIN (blank = off)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        val valid = if (appLockPin.length == 4) appLockPin else ""
                        AppBlueprint.updateBlueprint { it.copy(appLockPin = valid) }
                        onToast(if (valid.isEmpty()) "App launch lock disabled" else "App launch PIN enabled")
                    }) { Text("Save") }
                }
            }
        }

        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            val compactQrPayload = remember(blueprint) {
                JSONObject().apply {
                    put("n", "{{APP_NAME}}".take(20))
                    put("p", blueprint.primaryColorHex)
                    put("a", blueprint.accentColorHex)
                    put("s", blueprint.uiSkin)
                    put("f", blueprint.fontStyle)
                    put("nv", blueprint.navStyle)
                    put("l", blueprint.listLayoutMode)
                    put("tp", blueprint.extraString("theme_preset", "CUSTOM"))
                    put("c", blueprint.cardCornerDp)
                    put("b", blueprint.buttonStyle)
                }.toString()
            }
            val qrBitmap = remember(compactQrPayload) {
                val matrix = QrEncoder.encode(compactQrPayload) ?: return@remember null
                QrEncoder.renderBitmap(
                    matrix = matrix,
                    pixelSize = 560,
                    quietZone = 4,
                    foregroundColor = AndroidColor.BLACK,
                    backgroundColor = AndroidColor.WHITE
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.QrCode2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("QR Config Transfer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Scan on another device or share PNG to transfer active colors, skin, font, and layout (${compactQrPayload.length} bytes).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
                if (qrBitmap != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        tonalElevation = 2.dp
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Blueprint Config QR Code",
                            modifier = Modifier
                                .padding(10.dp)
                                .size(200.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val saved = saveBitmapToPictures(context, qrBitmap, "config_qr")
                                    onToast(if (saved) "QR PNG saved to Pictures" else "Unable to save QR image")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save PNG")
                        }
                        Button(
                            onClick = {
                                runCatching {
                                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                    val file = File(dir, "config_qr.png")
                                    FileOutputStream(file).use { out ->
                                        qrBitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                                    }
                                    context.shareFileViaProvider(file, "image/png", "Share Config QR")
                                }.onFailure {
                                    onToast("Unable to share QR PNG")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share QR")
                        }
                    }
                } else {
                    Text(
                        "Config payload too large for offline QR generation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Export & Import Blueprint", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val json = AppBlueprint.exportBlueprintJson()
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("App Blueprint", json))
                            onToast("Config JSON copied")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy JSON")
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                val file = File(dir, "blueprint_config.json")
                                file.writeText(AppBlueprint.exportBlueprintJson())
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Blueprint JSON"))
                            }.onFailure { onToast("Unable to share file") }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share File")
                    }
                }
                OutlinedButton(
                    onClick = {
                        importJsonText = ""
                        showImportDialog = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import Config JSON")
                }
                Button(
                    onClick = { showResetDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reset All to Build Defaults")
                }
            }
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Config JSON") },
            text = {
                OutlinedTextField(
                    value = importJsonText,
                    onValueChange = { importJsonText = it },
                    label = { Text("Paste Blueprint JSON") },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val ok = AppBlueprint.importBlueprintJson(importJsonText)
                    onToast(if (ok) "Blueprint imported!" else "Invalid JSON payload")
                    if (ok) showImportDialog = false
                }) {
                    Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset Blueprint?") },
            text = { Text("This reverts all Owner Studio theme, layout, and widget overrides back to original build defaults.") },
            confirmButton = {
                Button(
                    onClick = {
                        AppBlueprint.resetToBuildDefaults()
                        showResetDialog = false
                        onToast("Reset to build defaults")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun InsightMetric(label: String, value: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
