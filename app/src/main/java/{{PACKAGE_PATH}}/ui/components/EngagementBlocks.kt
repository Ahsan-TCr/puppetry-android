package {{PACKAGE_NAME}}.ui.components

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HowToVote
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import {{PACKAGE_NAME}}.utils.LocalStore
import org.json.JSONObject

/**
 * Interactive User Poll & 5-Star Quick Feedback block inside [DynamicPageComposer].
 * Driven by `poll_question` and `poll_options_csv` inside `MODE_EXTRAS_JSON`.
 */
@Composable
fun PollAndFeedbackBlock(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()

    val question = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("poll_question", "")
    }
    if (question.isBlank()) return

    val options = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("poll_options_csv", "Yes,Maybe,No")
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf("Love it", "Good", "Needs Work") }
    }

    val storageKey = remember(question) { "poll_state_${question.hashCode()}" }
    val ratingKey = remember(question) { "poll_rating_${question.hashCode()}" }

    var selectedOption by remember(storageKey) {
        mutableStateOf(loadSelectedOption(context, storageKey))
    }
    var counts by remember(storageKey, options) {
        mutableStateOf(loadOptionCounts(context, storageKey, options))
    }
    var starRating by remember(ratingKey) {
        mutableIntStateOf(LocalStore.getInt(context, ratingKey, 0))
    }

    val totalVotes = remember(counts) { counts.values.sum() }

    AdaptiveCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.HowToVote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = question,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                if (totalVotes > 0) {
                    Text(
                        text = "$totalVotes vote${if (totalVotes == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            options.forEach { option ->
                val isSelected = selectedOption == option
                val optionVotes = counts[option] ?: 0
                val rawPct = if (totalVotes > 0) optionVotes.toFloat() / totalVotes.toFloat() else 0f
                val animatedFraction by animateFloatAsState(
                    targetValue = if (selectedOption != null) rawPct else 0f,
                    animationSpec = tween(durationMillis = 450),
                    label = "poll_bar"
                )
                val pctLabel = if (totalVotes > 0) "${(rawPct * 100).toInt()}%" else "0%"

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            val updatedCounts = counts.toMutableMap()
                            selectedOption?.let { prev ->
                                updatedCounts[prev] = ((updatedCounts[prev] ?: 1) - 1).coerceAtLeast(0)
                            }
                            updatedCounts[option] = (updatedCounts[option] ?: 0) + 1
                            selectedOption = option
                            counts = updatedCounts
                            savePollState(context, storageKey, option, updatedCounts)
                            InsightsTracker.recordItemClick("PollVote")
                        }
                ) {
                    if (selectedOption != null && animatedFraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedFraction)
                                .matchParentSize()
                                .background(
                                    MaterialTheme.colorScheme.primaryContainer.copy(
                                        alpha = if (isSelected) 0.72f else 0.35f
                                    )
                                )
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = option,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            )
                        }
                        if (selectedOption != null) {
                            Text(
                                text = pctLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (starRating > 0) "Rated $starRating/5" else "Quick 5-Star Rating",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row {
                    for (star in 1..5) {
                        IconButton(
                            onClick = {
                                starRating = star
                                LocalStore.putInt(context, ratingKey, star)
                                InsightsTracker.recordItemClick("PollRating")
                                Toast.makeText(context, "Thanks for rating $star/5!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (star <= starRating) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = "$star stars",
                                tint = if (star <= starRating) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun loadSelectedOption(context: android.content.Context, key: String): String? {
    val obj = LocalStore.getJsonObject(context, key) ?: return null
    return obj.optString("selected").takeIf { it.isNotBlank() }
}

private fun loadOptionCounts(
    context: android.content.Context,
    key: String,
    options: List<String>
): Map<String, Int> {
    val obj = LocalStore.getJsonObject(context, key)?.optJSONObject("counts")
    val map = mutableMapOf<String, Int>()
    options.forEach { opt ->
        map[opt] = obj?.optInt(opt, 0)?.coerceAtLeast(0) ?: 0
    }
    return map
}

private fun savePollState(
    context: android.content.Context,
    key: String,
    selected: String,
    counts: Map<String, Int>
) {
    val countsObj = JSONObject()
    counts.forEach { (k, v) -> countsObj.put(k, v) }
    val root = JSONObject().apply {
        put("selected", selected)
        put("counts", countsObj)
    }
    LocalStore.putJsonObject(context, key, root)
}
