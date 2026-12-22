package {{PACKAGE_NAME}}.ui.widgets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.AutomationEngine
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.ui.components.buttonShape
import {{PACKAGE_NAME}}.utils.LocalStore
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val KEY_WATER_ML = "fitness_water_ml"
private const val KEY_MINI_SCRATCHPAD = "mini_widget_scratchpad_text"

private val DAILY_AFFIRMATIONS = listOf(
    "Small consistent steps build extraordinary results.",
    "Stay calm, stay focused, and trust your preparation.",
    "Progress over perfection — one task at a time.",
    "Gratitude turns what we have into more than enough.",
    "Your energy is precious; invest it in what matters today.",
    "Every new morning brings a fresh start and clear focus.",
    "Discipline today creates freedom tomorrow."
)

/**
 * V5.0 Pinnable Live Mini-Widget Strip rendered at the top of [DynamicPageComposer]
 * when `pinned_mini_widget` != "NONE". Dismissible and collapsible per session.
 */
@Composable
fun PinnedMiniWidgetStrip(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val widgetType = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("pinned_mini_widget", "NONE").trim().uppercase(Locale.ROOT)
    }

    var dismissed by remember(widgetType) { mutableStateOf(false) }
    var collapsed by remember(widgetType) { mutableStateOf(false) }

    val enabled = widgetType != "NONE" &&
        widgetType in setOf("LIVE_CLOCK_HIJRI", "QUICK_SCRATCHPAD", "MINI_WATER_TAP", "DAILY_AFFIRMATION")

    AnimatedVisibility(
        visible = enabled && !dismissed,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier.fillMaxWidth()
    ) {
        val headerTitle = when (widgetType) {
            "LIVE_CLOCK_HIJRI" -> "Live Clock & Hijri Date"
            "QUICK_SCRATCHPAD" -> "Quick Scratchpad"
            "MINI_WATER_TAP" -> "Hydration Mini-Tracker"
            else -> "Daily Affirmation"
        }
        val headerIcon = when (widgetType) {
            "LIVE_CLOCK_HIJRI" -> Icons.Rounded.Schedule
            "QUICK_SCRATCHPAD" -> Icons.Rounded.EditNote
            "MINI_WATER_TAP" -> Icons.Rounded.WaterDrop
            else -> Icons.Rounded.AutoAwesome
        }

        AdaptiveCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = headerIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { collapsed = !collapsed },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = if (collapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                                contentDescription = if (collapsed) "Expand" else "Collapse",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { dismissed = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss widget",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                if (!collapsed) {
                    when (widgetType) {
                        "LIVE_CLOCK_HIJRI" -> LiveClockHijriBody()
                        "QUICK_SCRATCHPAD" -> QuickScratchpadBody(
                            initial = remember { LocalStore.getString(context, KEY_MINI_SCRATCHPAD, "") },
                            onSave = { text -> LocalStore.putString(context, KEY_MINI_SCRATCHPAD, text) }
                        )
                        "MINI_WATER_TAP" -> {
                            val glassSizeMl = remember(blueprint.modeExtrasJson) {
                                blueprint.extraInt("habit_glass_size_ml", 250).coerceIn(50, 1000)
                            }
                            val goalMl = blueprint.dailyWaterGoalMl.coerceAtLeast(250)
                            var currentMl by remember { mutableIntStateOf(LocalStore.getInt(context, KEY_WATER_ML, 0)) }
                            MiniWaterTapBody(
                                currentMl = currentMl,
                                goalMl = goalMl,
                                stepMl = glassSizeMl,
                                buttonShape = blueprint.buttonShape(),
                                onAdd = {
                                    val next = (currentMl + glassSizeMl).coerceAtMost(10000)
                                    currentMl = next
                                    LocalStore.putInt(context, KEY_WATER_ML, next)
                                    InsightsTracker.recordItemClick("MiniWaterWidget")
                                }
                            )
                        }
                        "DAILY_AFFIRMATION" -> DailyAffirmationBody()
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveClockHijriBody() {
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val timeText = remember(nowMs / 1000L) {
        SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).format(Date(nowMs))
    }
    val gregorianText = remember(nowMs / 60000L) {
        SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()).format(Date(nowMs))
    }
    val hijriText = remember(nowMs / 3600000L) {
        AutomationEngine.currentHijriDateLabel()
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = timeText,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = gregorianText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
            )
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Text(
                text = hijriText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun QuickScratchpadBody(
    initial: String,
    onSave: (String) -> Unit
) {
    var text by remember(initial) { mutableStateOf(initial) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                onSave(it)
            },
            placeholder = { Text("Jot down a quick thought...") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        if (text.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = {
                        text = ""
                        onSave("")
                    }
                ) {
                    Text("Clear")
                }
            }
        }
    }
}

@Composable
private fun MiniWaterTapBody(
    currentMl: Int,
    goalMl: Int,
    stepMl: Int,
    buttonShape: androidx.compose.ui.graphics.Shape,
    onAdd: () -> Unit
) {
    val progress = (currentMl.toFloat() / goalMl.toFloat()).coerceIn(0f, 1f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$currentMl / $goalMl ml",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
            )
        }
        Button(
            onClick = onAdd,
            shape = buttonShape
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("${stepMl}ml")
        }
    }
}

@Composable
private fun DailyAffirmationBody() {
    val dayOfYear = remember { Calendar.getInstance().get(Calendar.DAY_OF_YEAR) }
    var offset by remember { mutableIntStateOf(0) }
    val affirmation = DAILY_AFFIRMATIONS[(dayOfYear + offset).mod(DAILY_AFFIRMATIONS.size)]

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "\"$affirmation\"",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Medium
            ),
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { offset++ }) {
            Text("Next")
        }
    }
}
