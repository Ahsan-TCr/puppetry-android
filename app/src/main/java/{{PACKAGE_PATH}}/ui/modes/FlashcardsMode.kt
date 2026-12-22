package {{PACKAGE_NAME}}.ui.modes

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.engine.UniversalItem
import {{PACKAGE_NAME}}.engine.UserContentRepository
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.utils.LocalStore
import {{PACKAGE_NAME}}.utils.RemoteDataHelper
import {{PACKAGE_NAME}}.utils.loadStringSet
import {{PACKAGE_NAME}}.utils.saveStringSet
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

private const val KEY_CUSTOM_CARDS = "flashcards_custom_items"
private const val KEY_MASTERED_CARDS = "flashcards_mastered_ids"

data class FlashcardItem(
    val id: String,
    val deck: String,
    val front: String,
    val back: String
)

/**
 * Mode 14: FLASHCARDS_STUDY (V4.5)
 * Extras:
 * - `flashcard_tts_pronounce`: Boolean (TextToSpeech speak front/back button)
 * - `flashcard_auto_flip_sec`: Int (0 = manual, > 0 auto-flips after N seconds)
 * - `flashcard_show_hints`: Boolean (hint preview chip on front side)
 */
@Composable
fun FlashcardsMode(
    dataUrl: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val customItems by UserContentRepository.itemsFlow.collectAsState()
    val density = LocalDensity.current.density

    val ttsPronounce = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("flashcard_tts_pronounce", true)
    }
    val autoFlipSec = remember(blueprint.modeExtrasJson) {
        blueprint.extraInt("flashcard_auto_flip_sec", 0).coerceIn(0, 60)
    }
    val showHints = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("flashcard_show_hints", true)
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

    var remoteCards by remember { mutableStateOf<List<FlashcardItem>>(emptyList()) }
    var masteredIds by remember { mutableStateOf(loadStringSet(context, KEY_MASTERED_CARDS)) }
    var selectedDeck by remember { mutableStateOf("All") }
    var currentIndex by remember { mutableIntStateOf(0) }
    var isFlipped by remember { mutableStateOf(false) }
    var hintRevealed by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(dataUrl) {
        if (RemoteDataHelper.sanitizeRemoteDataUrl(dataUrl) == null) return@LaunchedEffect
        val fetched = fetchRemoteFlashcards(dataUrl)
        if (fetched.isNotEmpty()) remoteCards = fetched
    }

    val allCards = remember(remoteCards, customItems) {
        val fallback = (if (remoteCards.isNotEmpty()) remoteCards else starterFlashcards()).map {
            UniversalItem(id = it.id, title = it.front, subtitle = it.back, category = it.deck, mode = "FLASHCARDS")
        }
        UserContentRepository.getItemsForMode("FLASHCARDS", fallback).map { u ->
            FlashcardItem(
                id = u.id,
                deck = u.category.ifBlank { "Study" },
                front = u.title,
                back = u.subtitle.ifBlank { u.body }
            )
        }
    }

    val decks = remember(allCards) {
        listOf("All") + allCards.map { it.deck }.distinct().sorted()
    }

    val deckCards = remember(allCards, selectedDeck) {
        if (selectedDeck == "All") allCards
        else allCards.filter { it.deck.equals(selectedDeck, ignoreCase = true) }
    }

    val safeIndex = if (deckCards.isEmpty()) 0 else currentIndex.coerceIn(0, deckCards.lastIndex)
    val currentCard = deckCards.getOrNull(safeIndex)
    val masteredInDeck = remember(deckCards, masteredIds) { deckCards.count { it.id in masteredIds } }
    val progress = if (deckCards.isEmpty()) 0f else masteredInDeck.toFloat() / deckCards.size.toFloat()

    LaunchedEffect(safeIndex, selectedDeck, isFlipped, autoFlipSec) {
        if (autoFlipSec <= 0 || isFlipped || currentCard == null) return@LaunchedEffect
        delay(autoFlipSec * 1000L)
        isFlipped = true
    }

    val rotation by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = 400),
        label = "flashcard_flip"
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            if (blueprint.showFabAddButton && blueprint.allowUserAddItems) {
                FloatingActionButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Create flashcard")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (blueprint.showCategoryChips) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    decks.forEach { deck ->
                        FilterChip(
                            selected = selectedDeck == deck,
                            onClick = {
                                selectedDeck = deck
                                currentIndex = 0
                                isFlipped = false
                                hintRevealed = false
                                InsightsTracker.recordCategoryView(deck)
                            },
                            label = { Text(text = deck) }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Mastered: $masteredInDeck / ${deckCards.size}",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = if (autoFlipSec > 0) "Auto-flip ${autoFlipSec}s · ${(progress * 100).toInt()}%" else "${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }

            if (currentCard != null) {
                val isMastered = currentCard.id in masteredIds
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    AdaptiveCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                            .graphicsLayer {
                                rotationY = rotation
                                cameraDistance = 12f * density
                            }
                            .clickable {
                                isFlipped = !isFlipped
                                InsightsTracker.recordItemClick(currentCard.deck)
                                triggerFlashcardHaptic(context, isStrong = false, enabled = blueprint.enableHapticsSound)
                            },
                        containerColor = if (rotation <= 90f) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    rotationY = if (rotation > 90f) 180f else 0f
                                }
                        ) {
                            if (ttsPronounce) {
                                IconButton(
                                    onClick = {
                                        val text = if (rotation <= 90f) currentCard.front else currentCard.back
                                        if (tts != null && ttsReady) {
                                            runCatching { tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, currentCard.id) }
                                        } else {
                                            Toast.makeText(context, "Voice reader initializing...", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.TopEnd)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VolumeUp,
                                        contentDescription = "Pronounce card",
                                        tint = if (rotation <= 90f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (rotation <= 90f) "${currentCard.deck} · QUESTION" else "ANSWER",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (rotation <= 90f) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                                    }
                                )
                                Text(
                                    text = if (rotation <= 90f) currentCard.front else currentCard.back,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                                    textAlign = TextAlign.Center,
                                    color = if (rotation <= 90f) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    }
                                )
                                if (showHints && rotation <= 90f) {
                                    AssistChip(
                                        onClick = { hintRevealed = !hintRevealed },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = {
                                            val cleanBack = currentCard.back.trim()
                                            val hintText = if (hintRevealed && cleanBack.isNotEmpty()) {
                                                val preview = cleanBack.split(" ").firstOrNull().orEmpty().take(5)
                                                "Hint: \"$preview…\" (${cleanBack.length} chars)"
                                            } else {
                                                "Tap for Hint"
                                            }
                                            Text(text = hintText, style = MaterialTheme.typography.labelSmall)
                                        }
                                    )
                                }
                                Text(
                                    text = if (isMastered) "✓ Mastered · Tap to flip" else "Tap card to flip",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 64.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val updated = masteredIds - currentCard.id
                            masteredIds = updated
                            saveStringSet(context, KEY_MASTERED_CARDS, updated)
                            isFlipped = false
                            hintRevealed = false
                            currentIndex = (safeIndex + 1) % deckCards.size
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(18.dp)
                        )
                        Text(text = "Practice Again")
                    }
                    Button(
                        onClick = {
                            val updated = masteredIds + currentCard.id
                            masteredIds = updated
                            saveStringSet(context, KEY_MASTERED_CARDS, updated)
                            triggerFlashcardHaptic(context, isStrong = true, enabled = blueprint.enableHapticsSound)
                            isFlipped = false
                            hintRevealed = false
                            currentIndex = (safeIndex + 1) % deckCards.size
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(18.dp)
                        )
                        Text(text = "Mastered")
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var deck by remember { mutableStateOf("Custom") }
        var front by remember { mutableStateOf("") }
        var back by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(text = "Create Flashcard") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = deck,
                        onValueChange = { deck = it },
                        label = { Text(text = "Deck Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = front,
                        onValueChange = { front = it },
                        label = { Text(text = "Front (Question / Word)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = back,
                        onValueChange = { back = it },
                        label = { Text(text = "Back (Answer / Meaning)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text(text = "Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (front.isBlank() || back.isBlank()) return@Button
                        UserContentRepository.addItem(
                            UniversalItem(
                                id = UUID.randomUUID().toString(),
                                title = front.trim(),
                                subtitle = back.trim(),
                                category = deck.trim().ifBlank { "Custom" },
                                mode = "FLASHCARDS"
                            )
                        )
                        selectedDeck = "All"
                        currentIndex = 0
                        isFlipped = false
                        hintRevealed = false
                        showAddDialog = false
                    }
                ) {
                    Text(text = "Save")
                }
            }
        )
    }
}

private suspend fun fetchRemoteFlashcards(url: String): List<FlashcardItem> {
    val body = RemoteDataHelper.fetchText(url) ?: return emptyList()
    val array = RemoteDataHelper.extractJsonArray(body, "flashcards", "cards", "items", "data") ?: return emptyList()
    val result = mutableListOf<FlashcardItem>()
    for (i in 0 until array.length()) {
        val o = array.optJSONObject(i) ?: continue
        val front = o.optString("front").ifBlank { o.optString("question") }.trim()
        val back = o.optString("back").ifBlank { o.optString("answer") }.trim()
        if (front.isEmpty() || back.isEmpty()) continue
        result.add(
            FlashcardItem(
                id = o.optString("id").ifBlank { "fc_$i" },
                deck = o.optString("deck").ifBlank { o.optString("category") }.trim().ifBlank { "Study" },
                front = front,
                back = back
            )
        )
    }
    return result
}

@Suppress("unused")
private fun loadCustomFlashcards(context: Context): List<FlashcardItem> {
    val array = LocalStore.getJsonArray(context, KEY_CUSTOM_CARDS)
    val items = mutableListOf<FlashcardItem>()
    for (i in 0 until array.length()) {
        val o = array.optJSONObject(i) ?: continue
        items.add(
            FlashcardItem(
                id = o.optString("id").ifBlank { "custom_$i" },
                deck = o.optString("deck").ifBlank { "Custom" },
                front = o.optString("front"),
                back = o.optString("back")
            )
        )
    }
    return items
}

@Suppress("unused")
private fun saveCustomFlashcards(context: Context, cards: List<FlashcardItem>) {
    val array = JSONArray()
    cards.forEach { c ->
        array.put(
            JSONObject().apply {
                put("id", c.id)
                put("deck", c.deck)
                put("front", c.front)
                put("back", c.back)
            }
        )
    }
    LocalStore.putJsonArray(context, KEY_CUSTOM_CARDS, array)
}

@Suppress("DEPRECATION")
private fun triggerFlashcardHaptic(context: Context, isStrong: Boolean, enabled: Boolean) {
    if (!enabled) return
    val durationMs = if (isStrong) 65L else 20L
    runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator?.hasVibrator() == true) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                vibrator.vibrate(durationMs)
            }
        }
    }
}

private fun starterFlashcards(): List<FlashcardItem> = listOf(
    FlashcardItem("f1", "Vocabulary", "Resilient", "Able to recover quickly from difficulties."),
    FlashcardItem("f2", "Vocabulary", "Pragmatic", "Dealing with problems sensibly and realistically."),
    FlashcardItem("f3", "Science", "What is the powerhouse of the cell?", "Mitochondria — produces ATP energy."),
    FlashcardItem("f4", "Science", "Formula for speed?", "Speed = Distance ÷ Time"),
    FlashcardItem("f5", "Tech", "What does API stand for?", "Application Programming Interface")
)
