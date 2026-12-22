package {{PACKAGE_NAME}}.ui.modes

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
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
import {{PACKAGE_NAME}}.utils.formatDurationMs
import {{PACKAGE_NAME}}.utils.loadStringSet
import {{PACKAGE_NAME}}.utils.saveStringSet
import kotlinx.coroutines.delay
import java.util.Locale

private const val KEY_RECIPE_CHECKS = "recipe_checked_ingredients"

data class RecipeItem(
    val id: String,
    val title: String,
    val category: String,
    val prepMinutes: Int,
    val calories: Int,
    val imageUrl: String,
    val ingredients: List<String>,
    val steps: List<String>
)

/**
 * Mode 16: RECIPE_BOOK (V4.5)
 * Extras:
 * - `recipe_servings_scaler`: Boolean (1x / 2x / 4x multiplier pill scaling numeric ingredient amounts)
 * - `recipe_voice_steps`: Boolean (TextToSpeech step-by-step & full preparation voice reader)
 */
@Composable
fun RecipeBookMode(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val customItems by UserContentRepository.itemsFlow.collectAsState()

    val servingsScalerEnabled = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("recipe_servings_scaler", true)
    }
    val voiceStepsEnabled = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("recipe_voice_steps", true)
    }

    val fallbackUniversal = remember {
        starterRecipes().map { r ->
            UniversalItem(
                id = r.id,
                title = r.title,
                subtitle = "${r.prepMinutes} min · ${r.calories} kcal",
                category = r.category,
                body = r.steps.joinToString("\n"),
                imageUrl = r.imageUrl,
                badge = "${r.prepMinutes}m",
                options = r.ingredients,
                mode = "RECIPE_BOOK"
            )
        }
    }

    val recipes = remember(customItems) {
        val hydrated = UserContentRepository.getItemsForMode("RECIPE_BOOK", fallbackUniversal)
        hydrated.map { item ->
            val fallback = starterRecipes().firstOrNull { it.id == item.id }
            val stepLines = item.body.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val prepMin = fallback?.prepMinutes ?: Regex("(\\d+)").find(item.subtitle)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 20
            val cals = fallback?.calories ?: 320
            RecipeItem(
                id = item.id,
                title = item.title,
                category = item.category.ifBlank { "Recipe" },
                prepMinutes = prepMin,
                calories = cals,
                imageUrl = item.imageUrl.ifBlank { fallback?.imageUrl.orEmpty() },
                ingredients = item.options.ifEmpty { fallback?.ingredients ?: listOf("Salt & pepper to taste") },
                steps = stepLines.ifEmpty { fallback?.steps ?: listOf("Prepare ingredients and cook until done.") }
            )
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var checkedIngredients by remember { mutableStateOf(loadStringSet(context, KEY_RECIPE_CHECKS)) }
    var activeRecipe by remember { mutableStateOf<RecipeItem?>(null) }

    val categories = remember(recipes) {
        listOf("All") + recipes.map { it.category }.distinct().sorted()
    }

    val visibleRecipes = remember(recipes, selectedCategory, searchQuery, blueprint.showSearchBar) {
        val needle = if (blueprint.showSearchBar) searchQuery.trim() else ""
        recipes.filter { r ->
            val matchesCat = selectedCategory == "All" || r.category.equals(selectedCategory, ignoreCase = true)
            val matchesQuery = needle.isEmpty() ||
                r.title.contains(needle, ignoreCase = true) ||
                r.category.contains(needle, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    val featuredUniversal = remember(visibleRecipes) {
        visibleRecipes.take(5).map { r ->
            UniversalItem(
                id = r.id,
                title = r.title,
                subtitle = "${r.prepMinutes} min",
                category = r.category,
                imageUrl = r.imageUrl,
                badge = "${r.calories} kcal"
            )
        }
    }

    fun toggleIngredient(recipeId: String, ingredient: String) {
        val key = "$recipeId::$ingredient"
        val updated = if (key in checkedIngredients) checkedIngredients - key else checkedIngredients + key
        checkedIngredients = updated
        saveStringSet(context, KEY_RECIPE_CHECKS, updated)
    }

    DynamicPageComposer(
        appName = "{{APP_NAME}}",
        tagline = blueprint.brandTagline.ifBlank { "Fresh recipes & built-in cooking timer." },
        statsText = "${recipes.size} recipes",
        featuredItems = featuredUniversal,
        onFeaturedItemClick = { u ->
            visibleRecipes.firstOrNull { it.id == u.id }?.let {
                InsightsTracker.recordItemClick(it.category)
                activeRecipe = it
            }
        },
        query = searchQuery,
        onQueryChange = { searchQuery = it },
        searchPlaceholder = "Search recipes...",
        categories = categories,
        selectedCategory = selectedCategory,
        onCategorySelect = { selectedCategory = it },
        bottomPadding = PaddingValues(16.dp),
        modifier = modifier
    ) {
        if (visibleRecipes.isEmpty()) {
            BespokeEmptyState(icon = Icons.Rounded.Restaurant)
        } else {
            val layout = blueprint.listLayoutMode.uppercase(Locale.ROOT)
            when (layout) {
                "CAROUSEL" -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        visibleRecipes.forEach { recipe ->
                            RecipeCardItem(
                                recipe = recipe,
                                showImages = blueprint.showItemImages,
                                compact = true,
                                onClick = {
                                    InsightsTracker.recordItemClick(recipe.category)
                                    activeRecipe = recipe
                                },
                                modifier = Modifier.width(240.dp)
                            )
                        }
                    }
                }
                "GRID_2", "GRID_3" -> {
                    val cols = if (layout == "GRID_3") 3 else 2
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        visibleRecipes.chunked(cols).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { recipe ->
                                    RecipeCardItem(
                                        recipe = recipe,
                                        showImages = blueprint.showItemImages,
                                        compact = true,
                                        onClick = {
                                            InsightsTracker.recordItemClick(recipe.category)
                                            activeRecipe = recipe
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(cols - rowItems.size) {
                                    Column(modifier = Modifier.weight(1f)) {}
                                }
                            }
                        }
                    }
                }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        visibleRecipes.forEach { recipe ->
                            RecipeCardItem(
                                recipe = recipe,
                                showImages = blueprint.showItemImages,
                                compact = false,
                                onClick = {
                                    InsightsTracker.recordItemClick(recipe.category)
                                    activeRecipe = recipe
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    val openRecipe = activeRecipe
    if (openRecipe != null) {
        var timerSeconds by remember(openRecipe.id) { mutableIntStateOf(openRecipe.prepMinutes * 60) }
        var timerRunning by remember(openRecipe.id) { mutableStateOf(false) }
        var servingsMultiplier by remember(openRecipe.id) { mutableIntStateOf(1) }

        var ttsReady by remember { mutableStateOf(false) }
        val tts = remember(openRecipe.id, voiceStepsEnabled) {
            if (!voiceStepsEnabled) null
            else {
                var engine: TextToSpeech? = null
                runCatching {
                    engine = TextToSpeech(context.applicationContext) { status ->
                        if (status == TextToSpeech.SUCCESS) {
                            runCatching { engine?.language = Locale.getDefault() }
                            ttsReady = true
                        }
                    }
                }
                engine
            }
        }
        DisposableEffect(tts) {
            onDispose {
                runCatching {
                    tts?.stop()
                    tts?.shutdown()
                }
            }
        }

        fun speakStep(text: String) {
            if (tts != null && ttsReady) {
                runCatching { tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, openRecipe.id) }
            } else {
                Toast.makeText(context, "Voice reader initializing...", Toast.LENGTH_SHORT).show()
            }
        }

        LaunchedEffect(timerRunning, openRecipe.id) {
            while (timerRunning && timerSeconds > 0) {
                delay(1000L)
                timerSeconds -= 1
                if (timerSeconds == 0) {
                    timerRunning = false
                    if (blueprint.enableHapticsSound) {
                        vibrateTimerComplete(context)
                    }
                }
            }
        }

        Dialog(
            onDismissRequest = { activeRecipe = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { activeRecipe = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                        Text(
                            text = openRecipe.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(text = "Cooking Timer", style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        text = formatDurationMs(timerSeconds * 1000L),
                                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        timerRunning = false
                                        timerSeconds = openRecipe.prepMinutes * 60
                                    }) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Reset", modifier = Modifier.size(18.dp))
                                    }
                                    Button(onClick = { timerRunning = !timerRunning }) {
                                        Icon(
                                            imageVector = if (timerRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .padding(end = 6.dp)
                                                .size(18.dp)
                                        )
                                        Text(text = if (timerRunning) "Pause" else "Start")
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Ingredients",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            if (servingsScalerEnabled) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(1, 2, 4).forEach { mult ->
                                        FilterChip(
                                            selected = servingsMultiplier == mult,
                                            onClick = { servingsMultiplier = mult },
                                            label = { Text(text = "${mult}x") }
                                        )
                                    }
                                }
                            }
                        }

                        openRecipe.ingredients.forEach { rawIng ->
                            val scaled = if (servingsMultiplier == 1) rawIng else scaleIngredientQuantity(rawIng, servingsMultiplier)
                            val isChecked = "${openRecipe.id}::$rawIng" in checkedIngredients
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { toggleIngredient(openRecipe.id, rawIng) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { toggleIngredient(openRecipe.id, rawIng) }
                                )
                                Text(
                                    text = scaled,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Preparation Steps",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            if (voiceStepsEnabled) {
                                TextButton(onClick = {
                                    val fullScript = openRecipe.steps.mapIndexed { i, s -> "Step ${i + 1}. $s" }.joinToString(" ")
                                    speakStep(fullScript)
                                }) {
                                    Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp).padding(end = 4.dp))
                                    Text(text = "Read All")
                                }
                            }
                        }

                        openRecipe.steps.forEachIndexed { idx, step ->
                            AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${idx + 1}. $step",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (voiceStepsEnabled) {
                                        IconButton(
                                            onClick = { speakStep("Step ${idx + 1}. $step") },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.VolumeUp,
                                                contentDescription = "Speak step ${idx + 1}",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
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
}

private fun scaleIngredientQuantity(ingredient: String, multiplier: Int): String {
    if (multiplier <= 1) return ingredient
    val regex = Regex("""^(\d+(?:\.\d+)?|\d+/\d+)(\s+.*)$""")
    val match = regex.find(ingredient.trim()) ?: return ingredient
    val numToken = match.groupValues[1]
    val rest = match.groupValues[2]
    val base = if ("/" in numToken) {
        val parts = numToken.split("/")
        val a = parts.getOrNull(0)?.toDoubleOrNull() ?: return ingredient
        val b = parts.getOrNull(1)?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return ingredient
        a / b
    } else {
        numToken.toDoubleOrNull() ?: return ingredient
    }
    val scaled = base * multiplier
    val formatted = if (scaled % 1.0 == 0.0) {
        scaled.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", scaled).trimEnd('0').trimEnd('.')
    }
    return "$formatted$rest"
}

@Composable
private fun RecipeCardItem(
    recipe: RecipeItem,
    showImages: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AdaptiveCard(
        modifier = modifier,
        onClick = onClick,
        applyDefaultPadding = false
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (showImages && recipe.imageUrl.isNotBlank()) {
                AsyncImage(
                    model = recipe.imageUrl,
                    contentDescription = recipe.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (compact) 115.dp else 155.dp)
                )
            }
            Column(
                modifier = Modifier.padding(if (compact) 10.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = recipe.title,
                    style = if (compact) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    else MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = if (compact) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BadgeChip(icon = Icons.Rounded.Schedule, text = "${recipe.prepMinutes} min")
                    if (!compact) {
                        BadgeChip(icon = Icons.Rounded.LocalFireDepartment, text = "${recipe.calories} kcal")
                    }
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun vibrateTimerComplete(context: Context) {
    runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator?.hasVibrator() == true) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(450L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                vibrator.vibrate(450L)
            }
        }
    }
}

@Composable
private fun BadgeChip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
        Text(text = text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun starterRecipes(): List<RecipeItem> = listOf(
    RecipeItem(
        id = "r1",
        title = "Garlic Herb Grilled Chicken",
        category = "Dinner",
        prepMinutes = 25,
        calories = 420,
        imageUrl = "https://picsum.photos/id/1080/800/500",
        ingredients = listOf("2 Chicken breasts", "2 tbsp olive oil", "3 garlic cloves, minced", "1 tsp paprika", "Salt & black pepper"),
        steps = listOf(
            "Pat chicken dry and brush evenly with olive oil, garlic, paprika, salt, and pepper.",
            "Preheat grill pan over medium-high heat for 3 minutes.",
            "Cook chicken 6–7 minutes per side until golden and cooked through.",
            "Rest for 5 minutes before slicing and serving."
        )
    ),
    RecipeItem(
        id = "r2",
        title = "Fresh Berry Oat Bowl",
        category = "Breakfast",
        prepMinutes = 10,
        calories = 310,
        imageUrl = "https://picsum.photos/id/429/800/500",
        ingredients = listOf("1/2 cup rolled oats", "1 cup milk or water", "1/2 cup mixed berries", "1 tbsp honey", "Handful of almonds"),
        steps = listOf(
            "Simmer oats in milk over medium heat for 5–6 minutes until creamy.",
            "Transfer to a bowl and top with fresh berries and toasted almonds.",
            "Drizzle honey on top and enjoy warm."
        )
    ),
    RecipeItem(
        id = "r3",
        title = "Mediterranean Chickpea Salad",
        category = "Healthy",
        prepMinutes = 12,
        calories = 280,
        imageUrl = "https://picsum.photos/id/292/800/500",
        ingredients = listOf("1 cup cooked chickpeas", "1 cucumber, diced", "10 cherry tomatoes", "2 tbsp lemon juice", "Fresh parsley"),
        steps = listOf(
            "Combine rinsed chickpeas, diced cucumber, halved tomatoes, and chopped parsley.",
            "Whisk lemon juice, olive oil, salt, and pepper together.",
            "Toss dressing over salad and chill for 5 minutes before serving."
        )
    )
)
