package {{PACKAGE_NAME}}.ui.modes

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.AutomationEngine
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.engine.StreakMilestoneDialog
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.utils.LocalStore

private const val KEY_HABITS = "fitness_daily_habits"
private const val KEY_WATER_ML = "fitness_water_ml"
private const val KEY_WEEKLY_HISTORY = "fitness_weekly_history"

data class HabitItem(
    val id: String,
    val title: String,
    val doneToday: Boolean = false,
    val streak: Int = 0
)

private data class WorkoutStep(val name: String, val durationSec: Int, val isRest: Boolean = false)

/**
 * Mode 17: HABIT_FITNESS (V4.5 + V5.0)
 * Extras:
 * - `habit_glass_size_ml`: Int (default 250)
 * - `workout_exercise_sec`: Int (default 40)
 * - `workout_rest_sec`: Int (default 15)
 * - `habit_weekly_chart`: Boolean (default true — 7-day completion bar chart)
 * - V5.0 `streak_celebration_days`: triggers celebration dialog on streak milestones
 */
@Composable
fun HabitFitnessMode(
    modifier: Modifier = Modifier
) {
    val tabs = listOf("Habits", "Water", "Workout")
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(text = label) }
                )
            }
        }
        when (selectedTab) {
            0 -> HabitsTab(modifier = Modifier.weight(1f))
            1 -> WaterTrackerTab(modifier = Modifier.weight(1f))
            else -> WorkoutTimerTab(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun HabitsTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val showWeeklyChart = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("habit_weekly_chart", true)
    }

    var habits by remember { mutableStateOf(loadHabits(context)) }
    var draftHabit by remember { mutableStateOf("") }
    var weeklyHistory by remember { mutableStateOf(loadWeeklyHistory(context)) }
    var milestoneDialogState by remember { mutableStateOf<Pair<Int, String>?>(null) }

    fun save(updated: List<HabitItem>) {
        habits = updated
        saveHabits(context, updated)
        val pct = if (updated.isEmpty()) 0 else ((updated.count { it.doneToday } * 100) / updated.size)
        weeklyHistory = recordTodayCompletion(context, weeklyHistory, pct)
    }

    val doneCount = habits.count { it.doneToday }
    val progress = if (habits.isEmpty()) 0f else doneCount.toFloat() / habits.size.toFloat()

    if (milestoneDialogState != null) {
        val (days, title) = milestoneDialogState!!
        StreakMilestoneDialog(
            streakDays = days,
            subtitle = "You reached a $days-day streak on \"$title\"!",
            onDismiss = { milestoneDialogState = null }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Today's Progress: $doneCount / ${habits.size}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }
        }

        if (showWeeklyChart) {
            WeeklyHabitBarChartCard(weeklyHistory = weeklyHistory)
        }

        if (blueprint.showFabAddButton && blueprint.allowUserAddItems) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draftHabit,
                    onValueChange = { draftHabit = it },
                    placeholder = { Text(text = "New daily habit...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val text = draftHabit.trim()
                        if (text.isEmpty()) return@Button
                        save(listOf(HabitItem(UUID.randomUUID().toString(), text, false, 0)) + habits)
                        InsightsTracker.recordItemClick("Habits")
                        draftHabit = ""
                    }
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add habit")
                }
            }
        }

        habits.forEach { habit ->
            AdaptiveCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = habit.doneToday,
                        onCheckedChange = { checked ->
                            var celebrated: Pair<Int, String>? = null
                            val nextList = habits.map {
                                if (it.id == habit.id) {
                                    val nextStreak = if (checked) it.streak + 1 else (it.streak - 1).coerceAtLeast(0)
                                    if (checked && AutomationEngine.isStreakMilestone(nextStreak, blueprint)) {
                                        celebrated = nextStreak to it.title
                                    }
                                    it.copy(doneToday = checked, streak = nextStreak)
                                } else it
                            }
                            save(nextList)
                            if (celebrated != null) {
                                milestoneDialogState = celebrated
                            }
                        }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = habit.title,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = if (habit.doneToday) TextDecoration.LineThrough else TextDecoration.None
                            )
                        )
                        Text(
                            text = "Streak: ${habit.streak} days",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { save(habits.filterNot { it.id == habit.id }) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                    }
                }
            }
        }

        OutlinedButton(
            onClick = { save(habits.map { it.copy(doneToday = false) }) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = "Start New Day (Keep Streaks)")
        }
    }
}

@Composable
private fun WeeklyHabitBarChartCard(weeklyHistory: List<Pair<String, Int>>) {
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "7-Day Consistency",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                val avg = weeklyHistory.map { it.second }.average().takeIf { !it.isNaN() }?.toInt() ?: 0
                Text(
                    text = "Avg $avg%",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
            ) {
                val count = weeklyHistory.size.coerceAtLeast(1)
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.45f).coerceAtMost(32f)
                val maxHeight = size.height - 6f

                weeklyHistory.forEachIndexed { idx, (_, pct) ->
                    val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(left, 0f),
                        size = Size(barWidth, maxHeight),
                        cornerRadius = CornerRadius(10f, 10f)
                    )
                    val filledHeight = (maxHeight * (pct.coerceIn(0, 100) / 100f)).coerceAtLeast(if (pct > 0) 6f else 0f)
                    if (filledHeight > 0f) {
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, maxHeight - filledHeight),
                            size = Size(barWidth, filledHeight),
                            cornerRadius = CornerRadius(10f, 10f)
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                weeklyHistory.forEach { (dayLabel, _) ->
                    Text(
                        text = dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun WaterTrackerTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val waterGoal = blueprint.dailyWaterGoalMl.coerceAtLeast(250)
    val glassSizeMl = remember(blueprint.modeExtrasJson) {
        blueprint.extraInt("habit_glass_size_ml", 250).coerceIn(50, 1000)
    }

    var waterMl by remember { mutableIntStateOf(LocalStore.getInt(context, KEY_WATER_ML, 500)) }
    val progress = (waterMl.toFloat() / waterGoal.toFloat()).coerceIn(0f, 1f)
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val ringColor = Color(0xFF0288D1)

    fun updateWater(amount: Int) {
        val next = amount.coerceAtLeast(0)
        waterMl = next
        LocalStore.putInt(context, KEY_WATER_ML, next)
        InsightsTracker.recordItemClick("Water")
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(210.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 22f
                drawArc(
                    color = trackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = ringColor, modifier = Modifier.size(32.dp))
                Text(
                    text = "$waterMl ml",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "of $waterGoal ml (${(progress * 100).toInt()}%)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { updateWater(waterMl + glassSizeMl) }) {
                Text(text = "+$glassSizeMl ml Glass")
            }
            OutlinedButton(onClick = { updateWater(waterMl + (glassSizeMl * 2)) }) {
                Text(text = "+${glassSizeMl * 2} ml Bottle")
            }
        }
        OutlinedButton(onClick = { updateWater(0) }) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(16.dp)
            )
            Text(text = "Reset Today")
        }
    }
}

@Composable
private fun WorkoutTimerTab(modifier: Modifier = Modifier) {
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val exerciseSec = remember(blueprint.modeExtrasJson) {
        blueprint.extraInt("workout_exercise_sec", 40).coerceIn(10, 180)
    }
    val restSec = remember(blueprint.modeExtrasJson) {
        blueprint.extraInt("workout_rest_sec", 15).coerceIn(5, 90)
    }

    val steps = remember(exerciseSec, restSec) {
        listOf(
            WorkoutStep("Jumping Jacks", exerciseSec),
            WorkoutStep("Rest", restSec, true),
            WorkoutStep("Wall Sit", exerciseSec),
            WorkoutStep("Rest", restSec, true),
            WorkoutStep("Push-Ups", exerciseSec),
            WorkoutStep("Rest", restSec, true),
            WorkoutStep("Abdominal Crunches", exerciseSec),
            WorkoutStep("Rest", restSec, true),
            WorkoutStep("Squats", exerciseSec),
            WorkoutStep("Rest", restSec, true),
            WorkoutStep("Plank Hold", exerciseSec),
            WorkoutStep("Rest", restSec, true),
            WorkoutStep("High Knees", exerciseSec)
        )
    }

    var stepIndex by remember { mutableIntStateOf(0) }
    var secondsLeft by remember(steps) { mutableIntStateOf(steps.first().durationSec) }
    var isRunning by remember { mutableStateOf(false) }

    val safeIdx = stepIndex.coerceIn(0, steps.lastIndex)
    val currentStep = steps[safeIdx]

    LaunchedEffect(isRunning, safeIdx, steps) {
        while (isRunning) {
            delay(1000L)
            if (secondsLeft > 1) {
                secondsLeft -= 1
            } else {
                if (safeIdx + 1 < steps.size) {
                    stepIndex = safeIdx + 1
                    secondsLeft = steps[stepIndex].durationSec
                } else {
                    isRunning = false
                    secondsLeft = 0
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.FitnessCenter,
            contentDescription = null,
            tint = if (currentStep.isRest) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp)
        )
        Text(
            text = currentStep.name,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
        )
        Text(
            text = "Step ${safeIdx + 1} of ${steps.size}" + if (currentStep.isRest) " · Recover (${restSec}s)" else " · Go! (${exerciseSec}s)",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "${secondsLeft}s",
            style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
            color = if (currentStep.isRest) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
        )
        LinearProgressIndicator(
            progress = { (safeIdx + 1).toFloat() / steps.size.toFloat() },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = {
                isRunning = false
                stepIndex = 0
                secondsLeft = steps.first().durationSec
            }) {
                Text(text = "Reset")
            }
            Button(onClick = {
                if (secondsLeft == 0) {
                    stepIndex = 0
                    secondsLeft = steps.first().durationSec
                }
                isRunning = !isRunning
            }) {
                Icon(
                    imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(18.dp)
                )
                Text(text = if (isRunning) "Pause" else "Start")
            }
        }
    }
}

private fun loadHabits(context: Context): List<HabitItem> {
    val array = LocalStore.getJsonArray(context, KEY_HABITS)
    if (array.length() == 0) {
        return listOf(
            HabitItem("h1", "Morning Walk (20 min)", false, 3),
            HabitItem("h2", "Read 10 Pages", false, 5),
            HabitItem("h3", "Sleep Before 11 PM", false, 2)
        )
    }
    val list = mutableListOf<HabitItem>()
    for (i in 0 until array.length()) {
        val o = array.optJSONObject(i) ?: continue
        list.add(
            HabitItem(
                id = o.optString("id").ifBlank { "h_$i" },
                title = o.optString("title"),
                doneToday = o.optBoolean("doneToday", false),
                streak = o.optInt("streak", 0)
            )
        )
    }
    return list
}

private fun saveHabits(context: Context, habits: List<HabitItem>) {
    val array = JSONArray()
    habits.forEach { h ->
        array.put(
            JSONObject().apply {
                put("id", h.id)
                put("title", h.title)
                put("doneToday", h.doneToday)
                put("streak", h.streak)
            }
        )
    }
    LocalStore.putJsonArray(context, KEY_HABITS, array)
}

private fun loadWeeklyHistory(context: Context): List<Pair<String, Int>> {
    val obj = LocalStore.getJsonObject(context, KEY_WEEKLY_HISTORY) ?: JSONObject()
    val dfKey = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val dfLabel = SimpleDateFormat("EEE", Locale.US)
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, -6)
    val out = mutableListOf<Pair<String, Int>>()
    for (i in 0 until 7) {
        val key = dfKey.format(cal.time)
        val label = if (i == 6) "Today" else dfLabel.format(cal.time)
        val pct = obj.optInt(key, if (i < 6) ((i * 15 + 40) % 95) else 0)
        out.add(label to pct)
        cal.add(Calendar.DAY_OF_YEAR, 1)
    }
    return out
}

private fun recordTodayCompletion(
    context: Context,
    current: List<Pair<String, Int>>,
    todayPct: Int
): List<Pair<String, Int>> {
    val obj = LocalStore.getJsonObject(context, KEY_WEEKLY_HISTORY) ?: JSONObject()
    val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    obj.put(todayKey, todayPct.coerceIn(0, 100))
    LocalStore.putJsonObject(context, KEY_WEEKLY_HISTORY, obj)
    return if (current.isEmpty()) loadWeeklyHistory(context)
    else current.dropLast(1) + ("Today" to todayPct.coerceIn(0, 100))
}
