package {{PACKAGE_NAME}}.engine

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import {{PACKAGE_NAME}}.utils.NotificationInbox
import {{PACKAGE_NAME}}.utils.ThemeManager
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.util.Calendar
import java.util.Locale
import kotlin.math.floor

data class BudgetAlertStatus(
    val isWarning: Boolean,
    val isExceeded: Boolean,
    val percentUsed: Int,
    val thresholdPercent: Int,
    val message: String
)

/**
 * V5.0 Smart Conditional Automation Engine.
 * Evaluates zero-dependency reactive rules from [BlueprintState]:
 * 1. `auto_night_mode`: auto-switches [ThemeManager] to dark between 20:00 and 06:00.
 * 2. `free_delivery_threshold`: waives delivery fee when cart subtotal >= threshold.
 * 3. `budget_alert_percent`: warns & notifies when monthly expenses cross threshold%.
 * 4. `streak_celebration_days`: triggers milestone celebration on multiples of N days.
 */
object AutomationEngine {

    private const val PREFS_NAME = "supino_automation_prefs"
    private const val KEY_LAST_AUTO_NIGHT = "last_auto_night_applied"

    private val HIJRI_MONTHS = listOf(
        "Muharram", "Safar", "Rabi' al-Awwal", "Rabi' al-Thani",
        "Jumada al-Ula", "Jumada al-Thani", "Rajab", "Sha'ban",
        "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah"
    )

    /** Evaluates `auto_night_mode` and switches ThemeManager between 20:00 and 06:00. */
    fun evaluateAutoNightMode(context: Context, blueprint: BlueprintState) {
        val enabled = blueprint.extraBool("auto_night_mode", false)
        if (!enabled) return
        ThemeManager.init(context)
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val isNight = hour >= 20 || hour < 6
        val targetMode = if (isNight) ThemeManager.MODE_DARK else ThemeManager.MODE_LIGHT
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastApplied = prefs.getString(KEY_LAST_AUTO_NIGHT, null)
        if (lastApplied != targetMode || ThemeManager.getThemeMode(context) != targetMode) {
            ThemeManager.setThemeMode(context, targetMode)
            prefs.edit().putString(KEY_LAST_AUTO_NIGHT, targetMode).apply()
        }
    }

    /** Returns free delivery threshold from MODE_EXTRAS_JSON (`0` = disabled). */
    fun freeDeliveryThreshold(blueprint: BlueprintState): Int =
        blueprint.extraInt("free_delivery_threshold", 0).coerceAtLeast(0)

    /** Returns whether free delivery has been unlocked for the given subtotal. */
    fun isFreeDeliveryUnlocked(blueprint: BlueprintState, subtotal: Double): Boolean {
        val threshold = freeDeliveryThreshold(blueprint)
        return threshold > 0 && subtotal >= threshold
    }

    /** Computes effective delivery fee after applying `free_delivery_threshold`. */
    fun effectiveDeliveryFee(blueprint: BlueprintState, baseFee: Int, subtotal: Double): Int {
        if (baseFee <= 0) return 0
        return if (isFreeDeliveryUnlocked(blueprint, subtotal)) 0 else baseFee
    }

    /** Evaluates monthly spending against `budget_monthly_limit` and `budget_alert_percent`. */
    fun evaluateBudgetStatus(
        context: Context,
        blueprint: BlueprintState,
        totalExpense: Double,
        pushNotificationIfTriggered: Boolean = true
    ): BudgetAlertStatus? {
        val monthlyLimit = blueprint.extraInt("budget_monthly_limit", 0).coerceAtLeast(0)
        if (monthlyLimit <= 0) return null
        val alertPercent = blueprint.extraInt("budget_alert_percent", 80).coerceIn(10, 100)
        val pct = ((totalExpense / monthlyLimit.toDouble()) * 100.0).toInt().coerceAtLeast(0)
        val isExceeded = totalExpense > monthlyLimit
        val isWarning = pct >= alertPercent

        val message = when {
            isExceeded -> "Monthly budget exceeded ($pct% of $monthlyLimit limit used)."
            isWarning -> "Budget alert: $pct% of your $monthlyLimit monthly limit used."
            else -> ""
        }

        if (pushNotificationIfTriggered && isWarning) {
            val cal = Calendar.getInstance()
            val monthStamp = "${cal.get(Calendar.YEAR)}_${cal.get(Calendar.MONTH) + 1}_${if (isExceeded) "over" else "warn"}"
            NotificationInbox.push(
                context = context,
                title = if (isExceeded) "Budget Exceeded" else "Budget Threshold Reached",
                body = message,
                type = "ALERT",
                dedupeKey = "budget_$monthStamp"
            )
        }

        return BudgetAlertStatus(
            isWarning = isWarning,
            isExceeded = isExceeded,
            percentUsed = pct,
            thresholdPercent = alertPercent,
            message = message
        )
    }

    /** Returns true when [streakDays] hits a configured celebration milestone. */
    fun isStreakMilestone(streakDays: Int, blueprint: BlueprintState): Boolean {
        val milestone = blueprint.extraInt("streak_celebration_days", 7).coerceAtLeast(0)
        return milestone > 0 && streakDays > 0 && streakDays % milestone == 0
    }

    /** Formats current Hijri date safely across all Android API levels (minSdk 24+). */
    fun currentHijriDateLabel(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val h = HijrahDate.now()
                val day = h.get(ChronoField.DAY_OF_MONTH)
                val monthIdx = (h.get(ChronoField.MONTH_OF_YEAR) - 1).coerceIn(0, 11)
                val year = h.get(ChronoField.YEAR)
                "$day ${HIJRI_MONTHS[monthIdx]} $year AH"
            }.getOrElse { tabularHijriDateLabel() }
        } else {
            tabularHijriDateLabel()
        }
    }

    private fun tabularHijriDateLabel(): String {
        val cal = Calendar.getInstance()
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        val jd = if (m > 2) {
            floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + (2 - floor(y / 100.0) + floor(floor(y / 100.0) / 4.0)) - 1524.5
        } else {
            floor(365.25 * (y - 1 + 4716)) + floor(30.6001 * (m + 13)) + d + (2 - floor((y - 1) / 100.0) + floor(floor((y - 1) / 100.0) / 4.0)) - 1524.5
        }
        val daysSinceEpoch = jd - 1948439.5
        val hijriYear = floor((30.0 * daysSinceEpoch + 10646.0) / 10631.0).toInt()
        val firstDayOfYear = 354 * (hijriYear - 1) + ((3 + 11 * hijriYear) / 30)
        val dayOfYear = (daysSinceEpoch - firstDayOfYear).toInt().coerceAtLeast(0)
        val hijriMonth = ((dayOfYear * 11 + 330) / 325).coerceIn(1, 12)
        val firstDayOfMonth = ((29.5 * (hijriMonth - 1)) + 0.5).toInt()
        val hijriDay = (dayOfYear - firstDayOfMonth + 1).coerceIn(1, 30)
        val monthName = HIJRI_MONTHS[(hijriMonth - 1).coerceIn(0, 11)]
        return String.format(Locale.US, "%d %s %d AH", hijriDay, monthName, hijriYear)
    }
}

@Composable
fun StreakMilestoneDialog(
    streakDays: Int,
    subtitle: String = "Keep up the amazing consistency!",
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.EmojiEvents,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
        },
        title = {
            Text(
                text = "$streakDays-Day Streak Milestone!",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(text = "Celebrate")
            }
        }
    )
}
