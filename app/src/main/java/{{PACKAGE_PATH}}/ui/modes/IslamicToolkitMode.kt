package {{PACKAGE_NAME}}.ui.modes

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.AutomationEngine
import {{PACKAGE_NAME}}.engine.StreakMilestoneDialog
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.utils.LocalStore
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private const val KEY_TASBEEH_COUNT = "islamic_tasbeeh_count"
private const val KEY_TASBEEH_TOTAL = "islamic_tasbeeh_total"
private const val KEY_TASBEEH_TARGET = "islamic_tasbeeh_target"
private const val KEY_TASBEEH_ROUNDS = "islamic_tasbeeh_rounds"

private data class DuaItem(
    val id: String,
    val period: String,
    val title: String,
    val arabic: String,
    val transliteration: String,
    val english: String,
    val urdu: String
)

/**
 * Mode 15: ISLAMIC_TOOLKIT (V4.5 + V5.0)
 * Extras:
 * - `islamic_tasbeeh_sound`: Boolean (soft ToneGenerator click on count)
 * - `islamic_show_qibla`: Boolean (shows/hides Qibla tab)
 * - `islamic_show_azkar`: Boolean (shows/hides Azkar tab)
 * - `islamic_hijri_banner`: Boolean (displays Hijri calendar date header)
 */
@Composable
fun IslamicToolkitMode(
    modifier: Modifier = Modifier
) {
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val showAzkar = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("islamic_show_azkar", true)
    }
    val showQibla = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("islamic_show_qibla", true)
    }
    val showHijriBanner = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("islamic_hijri_banner", true)
    }
    val hijriLabel = remember { AutomationEngine.currentHijriDateLabel() }

    val tabs = remember(showAzkar, showQibla) {
        buildList {
            add("Tasbeeh")
            if (showAzkar) add("Azkar")
            if (showQibla) add("Qibla")
        }
    }
    var selectedTab by remember { mutableIntStateOf(0) }
    val safeTabIndex = selectedTab.coerceIn(0, tabs.lastIndex.coerceAtLeast(0))
    val activeTab = tabs.getOrNull(safeTabIndex) ?: "Tasbeeh"

    Column(modifier = modifier.fillMaxSize()) {
        if (showHijriBanner) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = hijriLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        if (tabs.size > 1) {
            TabRow(selectedTabIndex = safeTabIndex) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = safeTabIndex == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(text = label) }
                    )
                }
            }
        }

        when (activeTab) {
            "Tasbeeh" -> DigitalTasbeehTab(modifier = Modifier.weight(1f))
            "Azkar" -> MasnoonAzkarTab(modifier = Modifier.weight(1f))
            else -> QiblaCompassTab(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun DigitalTasbeehTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val tasbeehSound = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("islamic_tasbeeh_sound", true)
    }

    val toneGen = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 65) }.getOrNull()
    }
    DisposableEffect(toneGen) {
        onDispose { runCatching { toneGen?.release() } }
    }

    var count by remember { mutableIntStateOf(LocalStore.getInt(context, KEY_TASBEEH_COUNT, 0)) }
    var total by remember { mutableIntStateOf(LocalStore.getInt(context, KEY_TASBEEH_TOTAL, 0)) }
    var roundsCompleted by remember { mutableIntStateOf(LocalStore.getInt(context, KEY_TASBEEH_ROUNDS, 0)) }
    var target by remember(blueprint.defaultTasbeehTarget) {
        mutableIntStateOf(LocalStore.getInt(context, KEY_TASBEEH_TARGET, blueprint.defaultTasbeehTarget))
    }
    var showCustomTarget by remember { mutableStateOf(false) }
    var milestoneToCelebrate by remember { mutableStateOf<Int?>(null) }

    fun increment() {
        val next = count + 1
        val completedRound = target > 0 && next == target
        count = if (target > 0 && next > target) 1 else next
        total += 1
        LocalStore.putInt(context, KEY_TASBEEH_COUNT, count)
        LocalStore.putInt(context, KEY_TASBEEH_TOTAL, total)

        if (completedRound) {
            roundsCompleted += 1
            LocalStore.putInt(context, KEY_TASBEEH_ROUNDS, roundsCompleted)
            if (AutomationEngine.isStreakMilestone(roundsCompleted, blueprint)) {
                milestoneToCelebrate = roundsCompleted
            }
        }

        if (blueprint.enableHapticsSound) {
            triggerHaptic(context, reachedTarget = completedRound)
            if (tasbeehSound) {
                runCatching {
                    toneGen?.startTone(
                        if (completedRound) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP,
                        if (completedRound) 90 else 32
                    )
                }
            }
        }
    }

    if (milestoneToCelebrate != null) {
        StreakMilestoneDialog(
            streakDays = milestoneToCelebrate ?: 7,
            subtitle = "You completed $milestoneToCelebrate Tasbeeh rounds! May your dhikr be blessed.",
            onDismiss = { milestoneToCelebrate = null }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            listOf(33, 99, 100).forEach { preset ->
                FilterChip(
                    selected = target == preset,
                    onClick = {
                        target = preset
                        LocalStore.putInt(context, KEY_TASBEEH_TARGET, preset)
                    },
                    label = { Text(text = "Target $preset") }
                )
            }
            FilterChip(
                selected = target !in listOf(33, 99, 100),
                onClick = { showCustomTarget = true },
                label = { Text(text = "Custom ($target)") }
            )
        }

        Surface(
            modifier = Modifier
                .size(230.dp)
                .clickable { increment() },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "/ $target",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                )
                Text(
                    text = "Tap to count",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Lifetime Total · $roundsCompleted rounds",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$total",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
                OutlinedButton(
                    onClick = {
                        count = 0
                        LocalStore.putInt(context, KEY_TASBEEH_COUNT, 0)
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(16.dp)
                    )
                    Text(text = "Reset Round")
                }
            }
        }
    }

    if (showCustomTarget) {
        var input by remember { mutableStateOf(target.toString()) }
        AlertDialog(
            onDismissRequest = { showCustomTarget = false },
            title = { Text(text = "Custom Target") },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { if (it.all(Char::isDigit)) input = it },
                    label = { Text(text = "Count Target") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            },
            dismissButton = {
                TextButton(onClick = { showCustomTarget = false }) { Text(text = "Cancel") }
            },
            confirmButton = {
                Button(onClick = {
                    val v = input.toIntOrNull()
                    if (v != null && v > 0) {
                        target = v
                        LocalStore.putInt(context, KEY_TASBEEH_TARGET, v)
                    }
                    showCustomTarget = false
                }) {
                    Text(text = "Set")
                }
            }
        )
    }
}

@Composable
private fun MasnoonAzkarTab(modifier: Modifier = Modifier) {
    var period by remember { mutableStateOf("All") }
    val duas = remember { starterAzkar() }
    val filtered = remember(duas, period) {
        if (period == "All") duas else duas.filter { it.period == period }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All", "Morning", "Evening").forEach { item ->
                FilterChip(
                    selected = period == item,
                    onClick = { period = item },
                    label = { Text(text = item) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(filtered, key = { it.id }) { dua ->
                AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = dua.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = dua.period,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = dua.arabic,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 22.sp,
                                lineHeight = 36.sp
                            ),
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = dua.transliteration,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "EN: ${dua.english}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "UR: ${dua.urdu}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QiblaCompassTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var azimuthDeg by remember { mutableFloatStateOf(0f) }
    var sensorAvailable by remember { mutableStateOf(true) }

    val makkahLat = 21.4225
    val makkahLon = 39.8262
    val userLat = 24.8607
    val userLon = 67.0011
    val qiblaBearing = remember { computeQiblaBearing(userLat, userLon, makkahLat, makkahLon).toFloat() }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnet = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        if (sensorManager == null || accel == null || magnet == null) {
            sensorAvailable = false
            return@DisposableEffect onDispose {}
        }

        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        val rMatrix = FloatArray(9)
        val orientation = FloatArray(3)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    System.arraycopy(event.values, 0, gravity, 0, 3)
                } else if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
                    System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                }
                if (SensorManager.getRotationMatrix(rMatrix, null, gravity, geomagnetic)) {
                    SensorManager.getOrientation(rMatrix, orientation)
                    val deg = Math.toDegrees(orientation[0].toDouble()).toFloat()
                    azimuthDeg = (deg + 360f) % 360f
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        sensorManager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
        sensorManager.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_UI)

        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    val needleRotation = (qiblaBearing - azimuthDeg + 360f) % 360f
    val dialColor = MaterialTheme.colorScheme.outlineVariant
    val primaryColor = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Qibla Compass",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
        )
        Text(
            text = if (sensorAvailable) {
                "Heading: ${azimuthDeg.toInt()}°  ·  Qibla: ${qiblaBearing.toInt()}°"
            } else {
                "Compass sensor not available on this device. Reference bearing: ${qiblaBearing.toInt()}° from North."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Box(
            modifier = Modifier.size(250.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)

                drawCircle(color = dialColor, radius = radius - 6f, style = Stroke(width = 8f))
                drawCircle(color = primaryColor.copy(alpha = 0.08f), radius = radius - 14f)

                rotate(degrees = needleRotation, pivot = center) {
                    val arrow = Path().apply {
                        moveTo(center.x, center.y - radius + 28f)
                        lineTo(center.x - 18f, center.y + 16f)
                        lineTo(center.x, center.y)
                        lineTo(center.x + 18f, center.y + 16f)
                        close()
                    }
                    drawPath(path = arrow, color = primaryColor)
                    drawCircle(color = onSurface, radius = 10f, center = center)
                }
            }
            Text(
                text = "N",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 18.dp)
            )
        }

        Text(
            text = "Align the arrow to face Makkah (21.4225° N, 39.8262° E).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private fun computeQiblaBearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val phi1 = Math.toRadians(lat1)
    val phi2 = Math.toRadians(lat2)
    val dLon = Math.toRadians(lon2 - lon1)
    val y = sin(dLon) * cos(phi2)
    val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLon)
    return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
}

@Suppress("DEPRECATION")
private fun triggerHaptic(context: Context, reachedTarget: Boolean) {
    val durationMs = if (reachedTarget) 140L else 28L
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

private fun starterAzkar(): List<DuaItem> = listOf(
    DuaItem(
        id = "d1",
        period = "Morning",
        title = "Morning Gratitude",
        arabic = "الْحَمْدُ لِلَّهِ الَّذِي أَحْيَانَا بَعْدَ مَا أَمَاتَنَا وَإِلَيْهِ النُّشُورُ",
        transliteration = "Alhamdulillahil-ladhi ahyana ba'da ma amatana wa ilayhin-nushur.",
        english = "All praise is for Allah who gave us life after death, and to Him is the return.",
        urdu = "تمام تعریفیں اللہ کے لیے ہیں جس نے ہمیں موت کے بعد زندگی عطا فرمائی اور اسی کی طرف لوٹنا ہے۔"
    ),
    DuaItem(
        id = "d2",
        period = "Morning",
        title = "Seeking Beneficial Knowledge",
        arabic = "اللَّهُمَّ إِنِّي أَسْأَلُكَ عِلْمًا نَافِعًا وَرِزْقًا طَيِّبًا وَعَمَلًا مُتَقَبَّلًا",
        transliteration = "Allahumma inni as'aluka 'ilman nafi'an, wa rizqan tayyiban, wa 'amalan mutaqabbalan.",
        english = "O Allah, I ask You for beneficial knowledge, pure provision, and accepted deeds.",
        urdu = "اے اللہ! میں تجھ سے نفع بخش علم، پاکیزہ رزق اور قبول ہونے والے عمل کا سوال کرتا ہوں۔"
    ),
    DuaItem(
        id = "d3",
        period = "Evening",
        title = "Evening Protection",
        arabic = "بِسْمِ اللَّهِ الَّذِي لَا يَضُرُّ مَعَ اسْمِهِ شَيْءٌ فِي الْأَرْضِ وَلَا فِي السَّمَاءِ",
        transliteration = "Bismillahil-ladhi la yadurru ma'asmihi shay'un fil-ardi wa la fis-sama'.",
        english = "In the name of Allah, with whose name nothing on earth or in heaven can cause harm.",
        urdu = "اللہ کے نام سے جس کے نام کے ساتھ زمین و آسمان میں کوئی چیز نقصان نہیں پہنچا سکتی۔"
    ),
    DuaItem(
        id = "d4",
        period = "Evening",
        title = "Contentment & Peace",
        arabic = "رَضِيتُ بِاللَّهِ رَبًّا، وَبِالْإِسْلَامِ دِينًا، وَبِمُحَمَّدٍ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ نَبِيًّا",
        transliteration = "Raditu billahi Rabban, wa bil-Islami dinan, wa bi-Muhammadin nabiyya.",
        english = "I am pleased with Allah as my Lord, Islam as my religion, and Muhammad ﷺ as my Prophet.",
        urdu = "میں اللہ کے رب ہونے، اسلام کے دین ہونے اور محمد ﷺ کے نبی ہونے پر راضی ہوں۔"
    )
)
