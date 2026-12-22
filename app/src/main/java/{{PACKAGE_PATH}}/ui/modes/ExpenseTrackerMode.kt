package {{PACKAGE_NAME}}.ui.modes

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.AutomationEngine
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.ui.components.BespokeEmptyState
import {{PACKAGE_NAME}}.utils.LocalStore
import {{PACKAGE_NAME}}.utils.shareFileViaProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private const val KEY_EXPENSES = "expense_tracker_entries"
private val EXPENSE_CATEGORIES = listOf("Food", "Travel", "Bills", "Shopping", "Salary", "Other")
private val CHART_PALETTE = listOf(
    Color(0xFF5C6BC0),
    Color(0xFF26A69A),
    Color(0xFFEF5350),
    Color(0xFFFFA726),
    Color(0xFFAB47BC),
    Color(0xFF42A5F5)
)

data class ExpenseEntry(
    val id: String,
    val title: String,
    val amount: Double,
    val category: String,
    val isIncome: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Mode 9: EXPENSE_TRACKER (V4.0)
 * Daily Budget & Hisab-Kitab manager with live AppBlueprint currency & toggles.
 * Extras:
 * - `budget_monthly_limit`: Int (shows warning-red progress bar when exceeded)
 * - `budget_chart_style`: "BAR_BREAKDOWN" | "DONUT_RING" | "SUMMARY_ONLY"
 * - `budget_allow_csv_export`: Boolean (exports CSV via FileProvider)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseTrackerMode(
    showHistoryOnly: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val blueprint by AppBlueprint.stateFlow.collectAsState()

    val monthlyLimit = remember(blueprint.modeExtrasJson) {
        blueprint.extraInt("budget_monthly_limit", 0).coerceAtLeast(0)
    }
    val chartStyle = remember(blueprint.modeExtrasJson) {
        when (blueprint.extraString("budget_chart_style", "BAR_BREAKDOWN").uppercase(Locale.ROOT)) {
            "DONUT_RING" -> "DONUT_RING"
            "SUMMARY_ONLY" -> "SUMMARY_ONLY"
            else -> "BAR_BREAKDOWN"
        }
    }
    val allowCsvExport = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("budget_allow_csv_export", true)
    }

    var entries by remember { mutableStateOf(loadExpenses(context)) }
    var selectedCategory by remember { mutableStateOf("All") }
    var showAddDialog by remember { mutableStateOf(false) }

    val totalIncome = remember(entries) { entries.filter { it.isIncome }.sumOf { it.amount } }
    val totalExpense = remember(entries) { entries.filterNot { it.isIncome }.sumOf { it.amount } }
    val balance = totalIncome - totalExpense
    val budgetStatus = remember(totalExpense, blueprint.modeExtrasJson) {
        AutomationEngine.evaluateBudgetStatus(
            context = context,
            blueprint = blueprint,
            totalExpense = totalExpense,
            pushNotificationIfTriggered = false
        )
    }

    LaunchedEffect(totalExpense, blueprint.modeExtrasJson) {
        AutomationEngine.evaluateBudgetStatus(
            context = context,
            blueprint = blueprint,
            totalExpense = totalExpense,
            pushNotificationIfTriggered = true
        )
    }

    val expenseByCategory = remember(entries) {
        entries.filterNot { it.isIncome }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
    }

    val visibleEntries = remember(entries, selectedCategory, blueprint.showCategoryChips) {
        val cat = if (blueprint.showCategoryChips) selectedCategory else "All"
        if (cat == "All") entries
        else entries.filter { it.category.equals(cat, ignoreCase = true) }
    }

    fun formatMoney(value: Double): String {
        val sym = blueprint.currencySymbol.ifBlank { "Rs" }
        return if (value % 1.0 == 0.0) "$sym ${value.toLong()}"
        else "$sym ${String.format(Locale.getDefault(), "%.2f", value)}"
    }

    fun updateEntries(updated: List<ExpenseEntry>) {
        entries = updated
        saveExpenses(context, updated)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            if (!showHistoryOnly && blueprint.showFabAddButton && blueprint.allowUserAddItems) {
                FloatingActionButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add transaction")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!showHistoryOnly) {
                // Balance hero card
                AdaptiveCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Total Balance",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = formatMoney(balance),
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            if (allowCsvExport && entries.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val csvFile = exportExpensesCsv(context, entries)
                                            if (csvFile != null) {
                                                InsightsTracker.recordShare()
                                                context.shareFileViaProvider(csvFile, "text/csv", "Export Expenses CSV")
                                            } else {
                                                Toast.makeText(context, "Could not export CSV.", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp).padding(end = 4.dp))
                                    Text(text = "CSV")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SummaryPill(
                                label = "Income",
                                value = formatMoney(totalIncome),
                                icon = Icons.Rounded.ArrowDownward,
                                accentColor = Color(0xFF2E7D32),
                                modifier = Modifier.weight(1f)
                            )
                            SummaryPill(
                                label = "Expense",
                                value = formatMoney(totalExpense),
                                icon = Icons.Rounded.ArrowUpward,
                                accentColor = Color(0xFFC62828),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (monthlyLimit > 0) {
                            val ratio = (totalExpense / monthlyLimit.toDouble()).toFloat()
                            val exceeded = totalExpense > monthlyLimit
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (exceeded) "Budget Exceeded!" else "Monthly Budget",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (exceeded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "${formatMoney(totalExpense)} / ${formatMoney(monthlyLimit.toDouble())}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (exceeded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { ratio.coerceIn(0f, 1f) },
                                    color = if (exceeded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }
                    }
                }

                if (budgetStatus != null && budgetStatus.isWarning) {
                    AdaptiveCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = if (budgetStatus.isExceeded) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            Color(0xFFFFF3E0)
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = if (budgetStatus.isExceeded) MaterialTheme.colorScheme.error else Color(0xFFEF6C00),
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = budgetStatus.message,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (budgetStatus.isExceeded) MaterialTheme.colorScheme.onErrorContainer else Color(0xFFE65100),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Optional spending breakdown chart
                if (expenseByCategory.isNotEmpty() && chartStyle != "SUMMARY_ONLY") {
                    AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Spending Breakdown",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            if (chartStyle == "DONUT_RING") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.size(104.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            val stroke = Stroke(width = 22f, cap = StrokeCap.Butt)
                                            var startAngle = -90f
                                            expenseByCategory.forEachIndexed { idx, (_, amount) ->
                                                val sweep = ((amount / totalExpense.coerceAtLeast(1.0)) * 360.0).toFloat()
                                                drawArc(
                                                    color = CHART_PALETTE[idx % CHART_PALETTE.size],
                                                    startAngle = startAngle,
                                                    sweepAngle = sweep.coerceAtLeast(1f),
                                                    useCenter = false,
                                                    style = stroke
                                                )
                                                startAngle += sweep
                                            }
                                        }
                                        Text(
                                            text = "${expenseByCategory.size} cats",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        expenseByCategory.take(5).forEachIndexed { idx, (cat, amount) ->
                                            val pct = ((amount / totalExpense.coerceAtLeast(1.0)) * 100).toInt()
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(10.dp)
                                                            .background(CHART_PALETTE[idx % CHART_PALETTE.size], CircleShape)
                                                    )
                                                    Text(text = cat, style = MaterialTheme.typography.labelMedium)
                                                }
                                                Text(text = "$pct%", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                            }
                                        }
                                    }
                                }
                            } else {
                                expenseByCategory.take(5).forEachIndexed { idx, (cat, amount) ->
                                    val frac = (amount / totalExpense.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(text = cat, style = MaterialTheme.typography.labelMedium)
                                            Text(
                                                text = "${formatMoney(amount)} (${(frac * 100).toInt()}%)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { frac },
                                            color = CHART_PALETTE[idx % CHART_PALETTE.size],
                                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(CircleShape)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (blueprint.showCategoryChips) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (listOf("All") + EXPENSE_CATEGORIES).forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(text = cat) }
                        )
                    }
                }
            }

            if (visibleEntries.isEmpty()) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    BespokeEmptyState(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        titleOverride = "No Transactions Yet",
                        subtitleOverride = if (blueprint.showFabAddButton && blueprint.allowUserAddItems) {
                            "Tap + to record income or expenses."
                        } else {
                            "No recorded transactions to display."
                        }
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(visibleEntries, key = { it.id }) { entry ->
                        val dateText = remember(entry.timestamp) {
                            SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(entry.timestamp))
                        }
                        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (entry.isIncome) {
                                        Color(0xFF2E7D32).copy(alpha = 0.14f)
                                    } else {
                                        Color(0xFFC62828).copy(alpha = 0.14f)
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (entry.isIncome) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                                        contentDescription = null,
                                        tint = if (entry.isIncome) Color(0xFF2E7D32) else Color(0xFFC62828),
                                        modifier = Modifier.padding(8.dp).size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = "${entry.category} · $dateText",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${if (entry.isIncome) "+" else "-"}${formatMoney(entry.amount)}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (entry.isIncome) Color(0xFF2E7D32) else Color(0xFFC62828)
                                )
                                IconButton(
                                    onClick = { updateEntries(entries.filterNot { it.id == entry.id }) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = "Delete",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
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

    if (showAddDialog) {
        var isIncome by remember { mutableStateOf(false) }
        var title by remember { mutableStateOf("") }
        var amountStr by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(EXPENSE_CATEGORIES.first()) }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(text = "Add Transaction") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            selected = !isIncome,
                            onClick = { isIncome = false },
                            label = { Text(text = "Expense") }
                        )
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            selected = isIncome,
                            onClick = {
                                isIncome = true
                                category = "Salary"
                            },
                            label = { Text(text = "Income") }
                        )
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; error = null },
                        label = { Text(text = "Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it; error = null },
                        label = { Text(text = "Amount (${blueprint.currencySymbol})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EXPENSE_CATEGORIES.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(text = cat) }
                            )
                        }
                    }
                    if (error != null) {
                        Text(
                            text = error.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text(text = "Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amount = amountStr.trim().toDoubleOrNull()
                        if (title.isBlank()) {
                            error = "Please enter a title."
                            return@Button
                        }
                        if (amount == null || amount <= 0.0) {
                            error = "Enter a valid positive amount."
                            return@Button
                        }
                        val newEntry = ExpenseEntry(
                            id = UUID.randomUUID().toString(),
                            title = title.trim(),
                            amount = amount,
                            category = category,
                            isIncome = isIncome
                        )
                        updateEntries(listOf(newEntry) + entries)
                        InsightsTracker.recordItemClick("ExpenseTracker")
                        showAddDialog = false
                    }
                ) {
                    Text(text = "Save")
                }
            }
        )
    }
}

@Composable
private fun SummaryPill(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
            Column {
                Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(text = value, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}

private suspend fun exportExpensesCsv(context: Context, entries: List<ExpenseEntry>): File? =
    withContext(Dispatchers.IO) {
        runCatching {
            val file = File(context.cacheDir, "expenses_export.csv")
            val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            val csv = buildString {
                appendLine("Date,Type,Category,Title,Amount")
                entries.forEach { e ->
                    val safeTitle = e.title.replace("\"", "\"\"")
                    val type = if (e.isIncome) "Income" else "Expense"
                    appendLine("${df.format(Date(e.timestamp))},$type,${e.category},\"$safeTitle\",${e.amount}")
                }
            }
            file.writeText(csv)
            file
        }.getOrNull()
    }

private fun loadExpenses(context: Context): List<ExpenseEntry> {
    val array = LocalStore.getJsonArray(context, KEY_EXPENSES)
    val items = mutableListOf<ExpenseEntry>()
    for (i in 0 until array.length()) {
        val o = array.optJSONObject(i) ?: continue
        items.add(
            ExpenseEntry(
                id = o.optString("id").ifBlank { "exp_$i" },
                title = o.optString("title"),
                amount = o.optDouble("amount", 0.0),
                category = o.optString("category").ifBlank { "Other" },
                isIncome = o.optBoolean("isIncome", false),
                timestamp = o.optLong("timestamp", System.currentTimeMillis())
            )
        )
    }
    return items
}

private fun saveExpenses(context: Context, entries: List<ExpenseEntry>) {
    val array = JSONArray()
    entries.forEach { e ->
        array.put(
            JSONObject().apply {
                put("id", e.id)
                put("title", e.title)
                put("amount", e.amount)
                put("category", e.category)
                put("isIncome", e.isIncome)
                put("timestamp", e.timestamp)
            }
        )
    }
    LocalStore.putJsonArray(context, KEY_EXPENSES, array)
}
