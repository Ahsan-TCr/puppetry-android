package {{PACKAGE_NAME}}.ui.modes

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.engine.UniversalItem
import {{PACKAGE_NAME}}.engine.UserContentRepository
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.ui.components.cardShape
import {{PACKAGE_NAME}}.utils.AppFeatureConfig
import {{PACKAGE_NAME}}.utils.LocalStore
import {{PACKAGE_NAME}}.utils.RemoteDataHelper
import {{PACKAGE_NAME}}.utils.shareText
import kotlinx.coroutines.delay
import org.json.JSONArray

private const val KEY_QUIZ_BEST_SCORE = "quiz_best_score"
private const val KEY_QUIZ_GAMES_PLAYED = "quiz_games_played"

data class QuizQuestion(
    val id: String,
    val category: String,
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String = ""
)

/**
 * Mode 3: QUIZ (V4.5)
 * Extras:
 * - `quiz_lives_count`: Int (0 = unlimited, 3, or 5 hearts; ends round if 0 reached)
 * - `quiz_shuffle_options`: Boolean (shuffles answer options per question cleanly)
 * - `quiz_passing_percent`: Int (default 60 — trophy pass vs retry feedback on scorecard)
 */
@Composable
fun QuizMode(
    dataUrl: String = "",
    showStatsTab: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val customItems by UserContentRepository.itemsFlow.collectAsState()
    val timerSeconds = blueprint.quizTimerSeconds
    val timerEnabled = timerSeconds > 0

    val configuredLives = remember(blueprint.modeExtrasJson) {
        blueprint.extraInt("quiz_lives_count", 0).coerceAtLeast(0)
    }
    val shuffleOptions = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("quiz_shuffle_options", true)
    }
    val passingPercent = remember(blueprint.modeExtrasJson) {
        blueprint.extraInt("quiz_passing_percent", 60).coerceIn(10, 100)
    }

    var remoteQuestions by remember { mutableStateOf<List<QuizQuestion>>(emptyList()) }
    var isLoadingRemote by remember { mutableStateOf(false) }
    var bestScore by remember { mutableIntStateOf(LocalStore.getInt(context, KEY_QUIZ_BEST_SCORE, 0)) }
    var gamesPlayed by remember { mutableIntStateOf(LocalStore.getInt(context, KEY_QUIZ_GAMES_PLAYED, 0)) }

    var activeCategory by remember { mutableStateOf<String?>(null) }
    var quizQuestions by remember { mutableStateOf<List<QuizQuestion>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    var livesLeft by remember { mutableIntStateOf(configuredLives) }
    var selectedOption by remember { mutableStateOf<Int?>(null) }
    var timeUp by remember { mutableStateOf(false) }
    var timeLeft by remember { mutableIntStateOf(timerSeconds) }
    var showSummary by remember { mutableStateOf(false) }

    val allQuestions = remember(customItems, remoteQuestions) {
        val fallback = (if (remoteQuestions.isNotEmpty()) remoteQuestions else starterQuestions()).map {
            UniversalItem(
                id = it.id,
                title = it.question,
                category = it.category,
                options = it.options,
                correctIndex = it.correctIndex,
                explanation = it.explanation,
                mode = "QUIZ"
            )
        }
        UserContentRepository.getItemsForMode("QUIZ", fallback).mapNotNull { u ->
            if (u.options.size < 2) null else QuizQuestion(
                id = u.id,
                category = u.category.ifBlank { "General" },
                question = u.title,
                options = u.options,
                correctIndex = u.correctIndex.coerceIn(0, u.options.lastIndex),
                explanation = u.explanation
            )
        }
    }

    BackHandler(enabled = activeCategory != null && !showStatsTab) {
        activeCategory = null
    }

    LaunchedEffect(dataUrl) {
        if (RemoteDataHelper.sanitizeRemoteDataUrl(dataUrl) == null) return@LaunchedEffect
        isLoadingRemote = true
        val remote = fetchRemoteQuestions(dataUrl)
        if (remote.isNotEmpty()) remoteQuestions = remote
        isLoadingRemote = false
    }

    val answered = selectedOption != null || timeUp

    LaunchedEffect(activeCategory, currentIndex, answered, showSummary, showStatsTab, timerEnabled) {
        if (!timerEnabled || showStatsTab || activeCategory == null || showSummary || answered) return@LaunchedEffect
        timeLeft = timerSeconds
        while (timeLeft > 0) {
            delay(1000L)
            timeLeft -= 1
        }
        if (selectedOption == null) {
            timeUp = true
            streak = 0
            if (configuredLives > 0) {
                livesLeft = (livesLeft - 1).coerceAtLeast(0)
            }
        }
    }

    if (showStatsTab) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AdaptiveCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Your Quiz Stats",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Track your trivia progress offline.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AdaptiveCard(modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "$bestScore",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Best Score",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                AdaptiveCard(modifier = Modifier.weight(1f)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "$gamesPlayed",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Quizzes Played",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Question Bank",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    val timerNote = if (timerEnabled) "${timerSeconds}s per question" else "Untimed mode"
                    val livesNote = if (configuredLives > 0) "$configuredLives lives" else "Unlimited lives"
                    Text(
                        text = "${allQuestions.size} questions · $timerNote · $livesNote · Pass at $passingPercent%.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = {
                            bestScore = 0
                            gamesPlayed = 0
                            LocalStore.putInt(context, KEY_QUIZ_BEST_SCORE, 0)
                            LocalStore.putInt(context, KEY_QUIZ_GAMES_PLAYED, 0)
                        }
                    ) { Text(text = "Reset Stats") }
                }
            }
        }
        return
    }

    val categories = remember(allQuestions) {
        listOf("All Topics") + allQuestions.map { it.category }.distinct().sorted()
    }

    fun startQuiz(category: String) {
        val basePool = if (category == "All Topics") {
            allQuestions
        } else {
            allQuestions.filter { it.category.equals(category, ignoreCase = true) }
        }
        val orderedPool = if (blueprint.shuffleQuestions) basePool.shuffled() else basePool
        val preparedPool = if (shuffleOptions) {
            orderedPool.map { q ->
                val tagged = q.options.mapIndexed { idx, txt -> txt to (idx == q.correctIndex) }.shuffled()
                q.copy(
                    options = tagged.map { it.first },
                    correctIndex = tagged.indexOfFirst { it.second }.coerceAtLeast(0)
                )
            }
        } else {
            orderedPool
        }
        activeCategory = category
        quizQuestions = preparedPool
        currentIndex = 0
        score = 0
        streak = 0
        livesLeft = configuredLives
        selectedOption = null
        timeUp = false
        timeLeft = timerSeconds
        showSummary = false
        InsightsTracker.recordCategoryView(category)
    }

    if (activeCategory == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AdaptiveCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Quiz Challenge",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        val modeLabel = if (timerEnabled) "${timerSeconds}s Timer" else "Untimed"
                        val livesText = if (configuredLives > 0) " · $configuredLives Hearts" else ""
                        Text(
                            text = "Best Score: $bestScore · $modeLabel$livesText",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            if (isLoadingRemote) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            Text(
                text = "Choose a Category",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground
            )

            categories.forEach { category ->
                val count = if (category == "All Topics") {
                    allQuestions.size
                } else {
                    allQuestions.count { it.category.equals(category, ignoreCase = true) }
                }
                AdaptiveCard(
                    onClick = { startQuiz(category) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Rounded.Quiz, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(text = category, style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "$count Qs",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        return
    }

    if (showSummary || quizQuestions.isEmpty()) {
        val total = quizQuestions.size.coerceAtLeast(1)
        val pct = (score * 100) / total
        val outOfLives = configuredLives > 0 && livesLeft <= 0
        val passed = !outOfLives && pct >= passingPercent
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = if (passed) Icons.Rounded.EmojiEvents else Icons.Rounded.Refresh,
                contentDescription = null,
                tint = if (passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(64.dp)
            )
            Text(
                text = when {
                    outOfLives -> "Out of Lives!"
                    passed -> "Quiz Passed!"
                    else -> "Keep Practicing"
                },
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = "$score / $total ($pct%)",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                color = if (passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
            Text(
                text = when {
                    outOfLives -> "You ran out of hearts. Try again and protect your streak!"
                    passed -> "Great job! You cleared the $passingPercent% passing goal."
                    else -> "Score at least $passingPercent% to earn the trophy badge."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Best Score: $bestScore",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { activeCategory = null }) { Text(text = "Categories") }
                if (blueprint.showShareButton) {
                    OutlinedButton(onClick = {
                        InsightsTracker.recordShare()
                        context.shareText("I scored $score/$total ($pct%) in the ${activeCategory ?: "Quiz"} challenge!", "Share Score")
                    }) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.padding(end = 4.dp).size(16.dp))
                        Text(text = "Share")
                    }
                }
                Button(onClick = { startQuiz(activeCategory ?: "All Topics") }) { Text(text = "Retry") }
            }
        }
        return
    }

    val question = quizQuestions[currentIndex]
    val progress = (currentIndex + 1).toFloat() / quizQuestions.size.toFloat()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Q ${currentIndex + 1} / ${quizQuestions.size}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (configuredLives > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(configuredLives) { heartIdx ->
                        val alive = heartIdx < livesLeft
                        Icon(
                            imageVector = if (alive) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = null,
                            tint = if (alive) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            if (timerEnabled) {
                Surface(
                    shape = CircleShape,
                    color = if (timeLeft <= 5 && !answered) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (timeLeft <= 5 && !answered) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            }
                        )
                        Text(
                            text = if (timeUp) "Time's up" else "${timeLeft}s",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (timeLeft <= 5 && !answered) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            }
                        )
                    }
                }
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = if (streak > 1) "Score: $score · 🔥$streak" else "Score: $score",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }

        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())

        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = question.category,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = question.question,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        question.options.forEachIndexed { idx, optionText ->
            val isCorrectOption = idx == question.correctIndex
            val isSelected = idx == selectedOption

            val targetBg = when {
                !answered -> MaterialTheme.colorScheme.surfaceContainerLow
                isCorrectOption -> Color(0xFF2E7D32).copy(alpha = 0.2f)
                isSelected -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            }
            val bgColor by animateColorAsState(
                targetValue = targetBg,
                animationSpec = tween(250),
                label = "quiz_option_bg"
            )

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(blueprint.cardShape())
                    .clickable(enabled = !answered) {
                        selectedOption = idx
                        val correct = idx == question.correctIndex
                        triggerQuizHaptic(context, correct, blueprint.enableHapticsSound)
                        InsightsTracker.recordItemClick(question.category)
                        if (correct) {
                            score += 1
                            streak += 1
                            if (score > bestScore) {
                                bestScore = score
                                LocalStore.putInt(context, KEY_QUIZ_BEST_SCORE, score)
                            }
                        } else {
                            streak = 0
                            if (configuredLives > 0) {
                                livesLeft = (livesLeft - 1).coerceAtLeast(0)
                            }
                        }
                    },
                color = bgColor,
                shape = blueprint.cardShape(),
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = optionText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (answered && isCorrectOption) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Correct", tint = Color(0xFF2E7D32))
                    } else if (answered && isSelected && !isCorrectOption) {
                        Icon(Icons.Rounded.Cancel, contentDescription = "Incorrect", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        if (answered && blueprint.showExplanationAfterAnswer && question.explanation.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = question.explanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        val outOfLivesNow = configuredLives > 0 && livesLeft <= 0 && answered

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = { activeCategory = null }) { Text(text = "Exit") }
            Button(
                onClick = {
                    if (outOfLivesNow || currentIndex + 1 >= quizQuestions.size) {
                        gamesPlayed += 1
                        LocalStore.putInt(context, KEY_QUIZ_GAMES_PLAYED, gamesPlayed)
                        showSummary = true
                    } else {
                        currentIndex += 1
                        selectedOption = null
                        timeUp = false
                        timeLeft = timerSeconds
                    }
                },
                enabled = answered
            ) {
                Text(
                    text = when {
                        outOfLivesNow -> "See Results"
                        currentIndex + 1 < quizQuestions.size -> "Next Question"
                        else -> "See Results"
                    }
                )
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun triggerQuizHaptic(context: Context, correct: Boolean, enabled: Boolean) {
    if (!enabled) return
    val durationMs = if (correct) 30L else 95L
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

@Suppress("unused")
private fun parseInitialQuestions(): List<QuizQuestion>? {
    val array = AppFeatureConfig.parseInitialJsonArray("questions", "quiz", "items", "data") ?: return null
    return parseQuestionJsonArray(array, "seed_quiz").takeIf { it.isNotEmpty() }
}

private suspend fun fetchRemoteQuestions(url: String): List<QuizQuestion> {
    val body = RemoteDataHelper.fetchText(url) ?: return emptyList()
    val array = RemoteDataHelper.extractJsonArray(body, "questions", "items", "data") ?: return emptyList()
    return parseQuestionJsonArray(array, "remote_quiz")
}

private fun parseQuestionJsonArray(array: JSONArray, prefix: String): List<QuizQuestion> {
    val result = mutableListOf<QuizQuestion>()
    for (i in 0 until array.length()) {
        val o = array.optJSONObject(i) ?: continue
        val prompt = o.optString("question").trim()
        val optsArr = o.optJSONArray("options") ?: continue
        val options = (0 until optsArr.length()).mapNotNull { optsArr.optString(it).takeIf(String::isNotBlank) }
        val correctIndex = o.optInt("correctIndex", -1)
        if (prompt.isEmpty() || options.size < 2 || correctIndex !in options.indices) continue
        result.add(
            QuizQuestion(
                id = o.optString("id").ifBlank { "${prefix}_$i" },
                category = o.optString("category").trim().ifBlank { "General" },
                question = prompt,
                options = options,
                correctIndex = correctIndex,
                explanation = o.optString("explanation").trim()
            )
        )
    }
    return result
}

private fun starterQuestions(): List<QuizQuestion> = listOf(
    QuizQuestion("z1", "Science", "Which planet is known as the Red Planet?", listOf("Venus", "Mars", "Jupiter", "Mercury"), 1, "Iron oxide on Mars's surface gives it its reddish appearance."),
    QuizQuestion("z2", "Tech", "Which language is officially preferred for modern Android development?", listOf("Swift", "Kotlin", "Ruby", "PHP"), 1, "Kotlin is Google's preferred language for Android with Jetpack Compose."),
    QuizQuestion("z3", "Geography", "Which ocean is the largest on Earth?", listOf("Atlantic Ocean", "Indian Ocean", "Pacific Ocean", "Arctic Ocean"), 2, "The Pacific Ocean covers more area than all landmasses combined."),
    QuizQuestion("z4", "General", "How many degrees are in the interior angles of a triangle?", listOf("90°", "180°", "270°", "360°"), 1, "The interior angles of any Euclidean triangle always sum to 180°."),
    QuizQuestion("z5", "Tech", "What does HTTP stand for?", listOf("HyperText Transfer Protocol", "High Throughput Text Process", "Host Transfer Terminal Path", "Hyperlink Transmission Program"), 0, "HTTP is the foundation of data communication on the World Wide Web."),
    QuizQuestion("z6", "Science", "What is the chemical symbol for gold?", listOf("Ag", "Gd", "Au", "Go"), 2, "Au comes from the Latin word 'aurum', meaning shining dawn."),
    QuizQuestion("z7", "Geography", "Which desert is the largest hot desert in the world?", listOf("Gobi", "Kalahari", "Sahara", "Arabian"), 2, "The Sahara Desert spans across much of North Africa."),
    QuizQuestion("z8", "General", "Which gas do plants absorb from the atmosphere during photosynthesis?", listOf("Oxygen", "Nitrogen", "Carbon Dioxide", "Hydrogen"), 2, "Plants take in CO₂ and release oxygen using sunlight.")
)
