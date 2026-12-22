package {{PACKAGE_NAME}}.ui.modes

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.ui.components.BespokeEmptyState
import {{PACKAGE_NAME}}.utils.LocalStore

private const val KEY_COUNTDOWN_EVENTS = "event_countdown_items"

data class CountdownEvent(
    val id: String,
    val title: String,
    val targetMillis: Long,
    val colorHex: Long
)

private val EVENT_PALETTE = listOf(0xFF6750A4L, 0xFF00796BL, 0xFFC62828L, 0xFF1565C0L, 0xFFEF6C00L)

/**
 * Mode 18: EVENT_COUNTDOWN (V4.5)
 * Extras:
 * - `countdown_style`: "FLIP_BLOCKS" | "CIRCULAR_RINGS" | "MINIMAL_BANNER"
 * - `countdown_show_seconds`: Boolean (default true)
 */
@Composable
fun EventCountdownMode(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val countdownStyle = remember(blueprint.modeExtrasJson) {
        when (blueprint.extraString("countdown_style", "FLIP_BLOCKS").uppercase(Locale.ROOT)) {
            "CIRCULAR_RINGS" -> "CIRCULAR_RINGS"
            "MINIMAL_BANNER" -> "MINIMAL_BANNER"
            else -> "FLIP_BLOCKS"
        }
    }
    val showSeconds = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("countdown_show_seconds", true)
    }

    var events by remember { mutableStateOf(loadEvents(context)) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(showSeconds) {
        while (true) {
            delay(if (showSeconds) 1000L else 15_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    fun persist(updated: List<CountdownEvent>) {
        events = updated
        saveEvents(context, updated)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            if (blueprint.showFabAddButton && blueprint.allowUserAddItems) {
                FloatingActionButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add event")
                }
            }
        }
    ) { innerPadding ->
        if (events.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.Center
            ) {
                BespokeEmptyState(
                    icon = Icons.Rounded.Event,
                    onPrimaryAction = if (blueprint.showFabAddButton && blueprint.allowUserAddItems) {
                        { showAddDialog = true }
                    } else null
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 84.dp)
            ) {
                items(events, key = { it.id }) { event ->
                    val diffMs = (event.targetMillis - nowMillis).coerceAtLeast(0L)
                    val totalSeconds = diffMs / 1000L
                    val days = totalSeconds / 86400L
                    val hours = (totalSeconds % 86400L) / 3600L
                    val minutes = (totalSeconds % 3600L) / 60L
                    val seconds = totalSeconds % 60L
                    val cardColor = Color(event.colorHex)
                    val dateLabel = remember(event.targetMillis) {
                        SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()).format(Date(event.targetMillis))
                    }

                    AdaptiveCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = if (countdownStyle == "MINIMAL_BANNER") MaterialTheme.colorScheme.surface else cardColor
                    ) {
                        val textPrimary = if (countdownStyle == "MINIMAL_BANNER") MaterialTheme.colorScheme.onSurface else Color.White
                        val textSecondary = if (countdownStyle == "MINIMAL_BANNER") MaterialTheme.colorScheme.onSurfaceVariant else Color.White.copy(alpha = 0.85f)

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = event.title,
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = textPrimary
                                    )
                                    Text(
                                        text = if (diffMs == 0L) "Event arrived!" else dateLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = textSecondary
                                    )
                                }
                                IconButton(onClick = { persist(events.filterNot { it.id == event.id }) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete event", tint = textSecondary)
                                }
                            }

                            when (countdownStyle) {
                                "CIRCULAR_RINGS" -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        RingUnit(value = "$days", label = "DAYS", fraction = (days.coerceAtMost(90) / 90f), tint = Color.White)
                                        RingUnit(value = "%02d".format(hours), label = "HRS", fraction = (hours / 24f), tint = Color.White)
                                        RingUnit(value = "%02d".format(minutes), label = "MIN", fraction = (minutes / 60f), tint = Color.White)
                                        if (showSeconds) {
                                            RingUnit(value = "%02d".format(seconds), label = "SEC", fraction = (seconds / 60f), tint = Color.White)
                                        }
                                    }
                                }
                                "MINIMAL_BANNER" -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(cardColor.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val summary = buildString {
                                            append("${days}d · ${"%02d".format(hours)}h · ${"%02d".format(minutes)}m")
                                            if (showSeconds) append(" · ${"%02d".format(seconds)}s")
                                        }
                                        Text(
                                            text = summary,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = cardColor
                                        )
                                        Text(
                                            text = if (diffMs == 0L) "Done" else "Left",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = textSecondary
                                        )
                                    }
                                }
                                else -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        FlipTimeUnitBox(value = "$days", label = "DAYS", modifier = Modifier.weight(1f))
                                        FlipTimeUnitBox(value = "%02d".format(hours), label = "HRS", modifier = Modifier.weight(1f))
                                        FlipTimeUnitBox(value = "%02d".format(minutes), label = "MIN", modifier = Modifier.weight(1f))
                                        if (showSeconds) {
                                            FlipTimeUnitBox(value = "%02d".format(seconds), label = "SEC", modifier = Modifier.weight(1f))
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

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var selectedColor by remember { mutableStateOf(EVENT_PALETTE.first()) }
        var targetCal by remember {
            mutableStateOf(
                Calendar.getInstance().apply {
                    add(Calendar.DAY_OF_YEAR, 30)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                }
            )
        }
        val dateText = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(targetCal.time)

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(text = "New Countdown") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(text = "Event Name (Exam, Eid, Birthday...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            DatePickerDialog(
                                context,
                                { _, year, month, day ->
                                    targetCal = Calendar.getInstance().apply {
                                        set(year, month, day, 0, 0, 0)
                                    }
                                },
                                targetCal.get(Calendar.YEAR),
                                targetCal.get(Calendar.MONTH),
                                targetCal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(text = "Target Date: $dateText")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EVENT_PALETTE.forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(if (selectedColor == hex) 34.dp else 28.dp)
                                    .background(Color(hex), CircleShape)
                                    .clickable { selectedColor = hex }
                            )
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text(text = "Cancel") }
            },
            confirmButton = {
                Button(onClick = {
                    if (title.isBlank()) return@Button
                    val item = CountdownEvent(
                        id = UUID.randomUUID().toString(),
                        title = title.trim(),
                        targetMillis = targetCal.timeInMillis,
                        colorHex = selectedColor
                    )
                    persist(listOf(item) + events)
                    showAddDialog = false
                }) {
                    Text(text = "Save")
                }
            }
        )
    }
}

@Composable
private fun FlipTimeUnitBox(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .padding(horizontal = 3.dp)
            .background(Color.Black.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
            HorizontalDivider(
                color = Color.White.copy(alpha = 0.24f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.85f)
        )
    }
}

@Composable
private fun RingUnit(value: String, label: String, fraction: Float, tint: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(62.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 7f
                drawArc(
                    color = tint.copy(alpha = 0.22f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = tint,
                    startAngle = -90f,
                    sweepAngle = (fraction.coerceIn(0f, 1f)) * 360f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = tint
            )
        }
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = tint.copy(alpha = 0.85f))
    }
}

private fun loadEvents(context: Context): List<CountdownEvent> {
    val array = LocalStore.getJsonArray(context, KEY_COUNTDOWN_EVENTS)
    if (array.length() == 0) {
        val now = System.currentTimeMillis()
        return listOf(
            CountdownEvent("e1", "Final Exams", now + 45L * 86400_000L, 0xFF6750A4L),
            CountdownEvent("e2", "Family Celebration", now + 18L * 86400_000L, 0xFF00796BL),
            CountdownEvent("e3", "Birthday", now + 90L * 86400_000L, 0xFF1565C0L)
        )
    }
    val list = mutableListOf<CountdownEvent>()
    for (i in 0 until array.length()) {
        val o = array.optJSONObject(i) ?: continue
        list.add(
            CountdownEvent(
                id = o.optString("id").ifBlank { "ev_$i" },
                title = o.optString("title"),
                targetMillis = o.optLong("targetMillis", System.currentTimeMillis()),
                colorHex = o.optLong("colorHex", EVENT_PALETTE.first())
            )
        )
    }
    return list
}

private fun saveEvents(context: Context, events: List<CountdownEvent>) {
    val array = JSONArray()
    events.forEach { e ->
        array.put(
            JSONObject().apply {
                put("id", e.id)
                put("title", e.title)
                put("targetMillis", e.targetMillis)
                put("colorHex", e.colorHex)
            }
        )
    }
    LocalStore.putJsonArray(context, KEY_COUNTDOWN_EVENTS, array)
}
