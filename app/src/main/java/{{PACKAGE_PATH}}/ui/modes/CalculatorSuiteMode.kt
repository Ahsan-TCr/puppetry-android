package {{PACKAGE_NAME}}.ui.modes

import android.app.DatePickerDialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import java.util.Calendar
import java.util.Locale
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private enum class CalcTabKey(val label: String) {
    STANDARD("Calc"),
    BMI("BMI"),
    AGE("Age"),
    LOAN("EMI / %")
}

/**
 * Mode 11: CALCULATOR_SUITE (V4.5)
 * Extras:
 * - `calc_enabled_tabs`: CSV of "STANDARD,BMI,AGE,LOAN" (dynamically filters visible calculator tabs)
 * - `calc_decimal_places`: Int (default 2, controls numeric formatting precision)
 */
@Composable
fun CalculatorSuiteMode(
    modifier: Modifier = Modifier
) {
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val decimalPlaces = remember(blueprint.modeExtrasJson) {
        blueprint.extraInt("calc_decimal_places", 2).coerceIn(0, 6)
    }
    val enabledTabs = remember(blueprint.modeExtrasJson) {
        val raw = blueprint.extraString("calc_enabled_tabs", "STANDARD,BMI,AGE,LOAN")
        val parsed = raw.split(",").mapNotNull { token ->
            when (token.trim().uppercase(Locale.ROOT)) {
                "STANDARD", "CALC", "SCIENTIFIC" -> CalcTabKey.STANDARD
                "BMI", "HEALTH" -> CalcTabKey.BMI
                "AGE", "BIRTHDAY" -> CalcTabKey.AGE
                "LOAN", "EMI", "DISCOUNT" -> CalcTabKey.LOAN
                else -> null
            }
        }.distinct()
        parsed.ifEmpty { CalcTabKey.entries }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    val safeTabIdx = selectedTab.coerceIn(0, enabledTabs.lastIndex.coerceAtLeast(0))
    val activeTab = enabledTabs[safeTabIdx]

    Column(modifier = modifier.fillMaxSize()) {
        if (enabledTabs.size > 1) {
            ScrollableTabRow(selectedTabIndex = safeTabIdx, edgePadding = 12.dp) {
                enabledTabs.forEachIndexed { idx, tab ->
                    Tab(
                        selected = safeTabIdx == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(text = tab.label) }
                    )
                }
            }
        }

        when (activeTab) {
            CalcTabKey.STANDARD -> ScientificCalculatorTab(decimalPlaces = decimalPlaces, modifier = Modifier.weight(1f))
            CalcTabKey.BMI -> BmiCalculatorTab(decimalPlaces = decimalPlaces, modifier = Modifier.weight(1f))
            CalcTabKey.AGE -> AgeCalculatorTab(modifier = Modifier.weight(1f))
            CalcTabKey.LOAN -> DiscountEmiTab(decimalPlaces = decimalPlaces, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ScientificCalculatorTab(decimalPlaces: Int, modifier: Modifier = Modifier) {
    var expression by remember { mutableStateOf("") }
    var resultText by remember { mutableStateOf("0") }
    var history by remember { mutableStateOf<List<String>>(emptyList()) }

    fun evaluateNow() {
        if (expression.isBlank()) return
        val value = evaluateMathExpression(expression)
        if (value == null || value.isNaN() || value.isInfinite()) {
            resultText = "Error"
        } else {
            val formatted = if (value % 1.0 == 0.0 && kotlin.math.abs(value) < 1e12) {
                value.toLong().toString()
            } else {
                val pattern = "%.${decimalPlaces}f"
                val raw = String.format(Locale.US, pattern, value)
                if (decimalPlaces == 0) raw else raw.trimEnd('0').trimEnd('.')
            }
            history = (listOf("$expression = $formatted") + history).take(10)
            resultText = formatted
        }
    }

    val sciRow = listOf("sin(", "cos(", "tan(", "√(", "ln(", "log(", "^", "(", ")")
    val numRows = listOf(
        listOf("C", "⌫", "%", "÷"),
        listOf("7", "8", "9", "×"),
        listOf("4", "5", "6", "−"),
        listOf("1", "2", "3", "+"),
        listOf("0", ".", "Ans", "=")
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AdaptiveCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = expression.ifBlank { " " },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End
                )
                Text(
                    text = resultText,
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            sciRow.forEach { token ->
                FilledTonalButton(onClick = { expression += token }) {
                    Text(text = token)
                }
            }
        }

        numRows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { key ->
                    val onClick: () -> Unit = {
                        when (key) {
                            "C" -> {
                                expression = ""
                                resultText = "0"
                            }
                            "⌫" -> {
                                if (expression.isNotEmpty()) expression = expression.dropLast(1)
                            }
                            "Ans" -> {
                                if (resultText != "Error") expression += resultText
                            }
                            "=" -> evaluateNow()
                            else -> expression += key
                        }
                    }
                    if (key == "=") {
                        Button(onClick = onClick, modifier = Modifier.weight(1f).height(52.dp)) {
                            Text(text = key, style = MaterialTheme.typography.titleMedium)
                        }
                    } else {
                        FilledTonalButton(onClick = onClick, modifier = Modifier.weight(1f).height(52.dp)) {
                            Text(text = key, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }

        if (history.isNotEmpty()) {
            Text(
                text = "History",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
            history.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun BmiCalculatorTab(decimalPlaces: Int, modifier: Modifier = Modifier) {
    var weightKg by remember { mutableStateOf("70") }
    var heightCm by remember { mutableStateOf("175") }

    val w = weightKg.toDoubleOrNull() ?: 0.0
    val hMeters = (heightCm.toDoubleOrNull() ?: 0.0) / 100.0
    val bmi = if (w > 0 && hMeters > 0) w / (hMeters * hMeters) else 0.0
    val idealMin = if (hMeters > 0) 18.5 * hMeters * hMeters else 0.0
    val idealMax = if (hMeters > 0) 24.9 * hMeters * hMeters else 0.0

    val (statusLabel, statusColor) = when {
        bmi <= 0 -> "Enter values" to Color.Gray
        bmi < 18.5 -> "Underweight" to Color(0xFF1E88E5)
        bmi < 25.0 -> "Healthy Weight" to Color(0xFF2E7D32)
        bmi < 30.0 -> "Overweight" to Color(0xFFEF6C00)
        else -> "Obese" to Color(0xFFC62828)
    }

    val fmt = "%.${decimalPlaces.coerceIn(0, 4)}f"

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        OutlinedTextField(
            value = weightKg,
            onValueChange = { weightKg = it },
            label = { Text(text = "Weight (kg)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = heightCm,
            onValueChange = { heightCm = it },
            label = { Text(text = "Height (cm)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (bmi > 0) String.format(Locale.US, fmt, bmi) else "--",
                    style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                    color = statusColor
                )
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = statusColor
                )

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                ) {
                    val segs = listOf(
                        Color(0xFF1E88E5) to 0.14f,
                        Color(0xFF2E7D32) to 0.26f,
                        Color(0xFFEF6C00) to 0.20f,
                        Color(0xFFC62828) to 0.40f
                    )
                    var x = 0f
                    segs.forEach { (c, frac) ->
                        val width = size.width * frac
                        drawRect(color = c, topLeft = Offset(x, 4f), size = Size(width, size.height - 8f))
                        x += width
                    }
                    if (bmi > 0) {
                        val norm = ((bmi - 15.0) / 25.0).coerceIn(0.0, 1.0).toFloat()
                        val markerX = norm * size.width
                        drawLine(
                            color = Color.Black,
                            start = Offset(markerX, 0f),
                            end = Offset(markerX, size.height),
                            strokeWidth = 6f
                        )
                    }
                }

                if (idealMin > 0 && idealMax > 0) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "Ideal Weight Range: $fmt kg – $fmt kg",
                            idealMin,
                            idealMax
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun AgeCalculatorTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var birthCal by remember {
        mutableStateOf(
            Calendar.getInstance().apply {
                set(2000, Calendar.JANUARY, 1)
            }
        )
    }

    val ageSummary = remember(birthCal.timeInMillis) {
        val now = Calendar.getInstance()
        var years = now.get(Calendar.YEAR) - birthCal.get(Calendar.YEAR)
        var months = now.get(Calendar.MONTH) - birthCal.get(Calendar.MONTH)
        var days = now.get(Calendar.DAY_OF_MONTH) - birthCal.get(Calendar.DAY_OF_MONTH)
        if (days < 0) {
            months -= 1
            val prev = (now.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
            days += prev.getActualMaximum(Calendar.DAY_OF_MONTH)
        }
        if (months < 0) {
            years -= 1
            months += 12
        }

        val nextBirthday = Calendar.getInstance().apply {
            set(now.get(Calendar.YEAR), birthCal.get(Calendar.MONTH), birthCal.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
            if (before(now)) add(Calendar.YEAR, 1)
        }
        val daysToBirthday = ((nextBirthday.timeInMillis - now.timeInMillis) / (1000L * 60 * 60 * 24)).coerceAtLeast(0L)
        Triple(Triple(years.coerceAtLeast(0), months.coerceAtLeast(0), days.coerceAtLeast(0)), daysToBirthday, birthCal.timeInMillis)
    }

    val (ymd, daysToBirthday, _) = ageSummary
    val birthLabel = "${birthCal.get(Calendar.DAY_OF_MONTH)}/${birthCal.get(Calendar.MONTH) + 1}/${birthCal.get(Calendar.YEAR)}"

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        OutlinedButton(
            onClick = {
                DatePickerDialog(
                    context,
                    { _, year, month, dayOfMonth ->
                        birthCal = Calendar.getInstance().apply {
                            set(year, month, dayOfMonth, 0, 0, 0)
                        }
                    },
                    birthCal.get(Calendar.YEAR),
                    birthCal.get(Calendar.MONTH),
                    birthCal.get(Calendar.DAY_OF_MONTH)
                ).show()
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = "Select Birth Date: $birthLabel")
        }

        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Exact Age",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${ymd.first} Years · ${ymd.second} Months · ${ymd.third} Days",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Next Birthday in $daysToBirthday days",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DiscountEmiTab(decimalPlaces: Int, modifier: Modifier = Modifier) {
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    var priceStr by remember { mutableStateOf("1000") }
    var discountStr by remember { mutableStateOf("20") }

    var principalStr by remember { mutableStateOf("100000") }
    var rateStr by remember { mutableStateOf("10") }
    var monthsStr by remember { mutableStateOf("12") }

    val price = priceStr.toDoubleOrNull() ?: 0.0
    val discPct = (discountStr.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100.0)
    val savings = price * (discPct / 100.0)
    val finalPrice = price - savings

    val p = principalStr.toDoubleOrNull() ?: 0.0
    val monthlyRate = (rateStr.toDoubleOrNull() ?: 0.0) / 12.0 / 100.0
    val n = (monthsStr.toIntOrNull() ?: 0).coerceAtLeast(1)
    val emi = if (p > 0) {
        if (monthlyRate == 0.0) p / n
        else (p * monthlyRate * (1 + monthlyRate).pow(n)) / ((1 + monthlyRate).pow(n) - 1)
    } else 0.0
    val totalPayable = emi * n
    val totalInterest = (totalPayable - p).coerceAtLeast(0.0)

    fun fmtMoney(amount: Double): String {
        val sym = blueprint.currencySymbol.ifBlank { "Rs" }
        val pattern = "%.${decimalPlaces.coerceIn(0, 4)}f"
        return "$sym ${String.format(Locale.US, pattern, amount)}"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = "Discount Calculator", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceStr,
                        onValueChange = { priceStr = it },
                        label = { Text(text = "Price (${blueprint.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = discountStr,
                        onValueChange = { discountStr = it },
                        label = { Text(text = "Off %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Final: ${fmtMoney(finalPrice)}  (Save ${fmtMoney(savings)})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = "Loan EMI Calculator", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                OutlinedTextField(
                    value = principalStr,
                    onValueChange = { principalStr = it },
                    label = { Text(text = "Loan Amount (${blueprint.currencySymbol})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rateStr,
                        onValueChange = { rateStr = it },
                        label = { Text(text = "Rate % / yr") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = monthsStr,
                        onValueChange = { monthsStr = it },
                        label = { Text(text = "Months") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Monthly EMI: ${fmtMoney(emi)}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Total Interest: ${fmtMoney(totalInterest)}  ·  Total: ${fmtMoney(totalPayable)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun evaluateMathExpression(raw: String): Double? {
    val expr = raw
        .replace("×", "*")
        .replace("÷", "/")
        .replace("−", "-")
        .replace(" ", "")
    if (expr.isEmpty()) return null
    return runCatching {
        object {
            var pos = -1
            var ch = 0

            fun nextChar() {
                ch = if (++pos < expr.length) expr[pos].code else -1
            }

            fun eat(charToEat: Int): Boolean {
                while (ch == ' '.code) nextChar()
                if (ch == charToEat) {
                    nextChar()
                    return true
                }
                return false
            }

            fun parse(): Double {
                nextChar()
                val x = parseExpression()
                if (pos < expr.length) error("Unexpected character")
                return x
            }

            fun parseExpression(): Double {
                var x = parseTerm()
                while (true) {
                    x = when {
                        eat('+'.code) -> x + parseTerm()
                        eat('-'.code) -> x - parseTerm()
                        else -> return x
                    }
                }
            }

            fun parseTerm(): Double {
                var x = parseFactor()
                while (true) {
                    x = when {
                        eat('*'.code) -> x * parseFactor()
                        eat('/'.code) -> x / parseFactor()
                        eat('%'.code) -> x / 100.0
                        else -> return x
                    }
                }
            }

            fun parseFactor(): Double {
                if (eat('+'.code)) return parseFactor()
                if (eat('-'.code)) return -parseFactor()
                var x: Double
                val startPos = pos
                if (eat('('.code)) {
                    x = parseExpression()
                    eat(')'.code)
                } else if (ch == '√'.code) {
                    nextChar()
                    x = sqrt(parseFactor())
                } else if (ch in '0'.code..'9'.code || ch == '.'.code) {
                    while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
                    x = expr.substring(startPos, pos).toDouble()
                } else if (ch in 'a'.code..'z'.code) {
                    while (ch in 'a'.code..'z'.code) nextChar()
                    val func = expr.substring(startPos, pos)
                    x = parseFactor()
                    x = when (func) {
                        "sin" -> sin(Math.toRadians(x))
                        "cos" -> cos(Math.toRadians(x))
                        "tan" -> kotlin.math.tan(Math.toRadians(x))
                        "sqrt" -> sqrt(x)
                        "ln" -> ln(x)
                        "log" -> log10(x)
                        else -> error("Unknown function: $func")
                    }
                } else {
                    error("Unexpected token")
                }
                if (eat('^'.code)) x = x.pow(parseFactor())
                return x
            }
        }.parse()
    }.getOrNull()
}
