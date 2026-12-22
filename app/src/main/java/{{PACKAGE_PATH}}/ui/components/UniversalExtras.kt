package {{PACKAGE_NAME}}.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.utils.copyToClipboard
import {{PACKAGE_NAME}}.utils.shareToWhatsAppOrSheet
import java.util.Locale

/**
 * Localized UI string table driven by `app_language` inside MODE_EXTRAS_JSON
 * ("EN", "UR", "AR", "HI").
 */
data class AppStrings(
    val home: String = "Home",
    val explore: String = "Explore",
    val settings: String = "Settings",
    val search: String = "Search",
    val share: String = "Share",
    val copy: String = "Copy",
    val favorites: String = "Favorites",
    val save: String = "Save",
    val cancel: String = "Cancel",
    val orderNow: String = "Order Now",
    val close: String = "Close",
    val submit: String = "Submit",
    val copied: String = "Copied"
)

val LocalAppStrings = compositionLocalOf { AppStrings() }

fun localizedStrings(languageCode: String): AppStrings = when (languageCode.trim().uppercase(Locale.ROOT)) {
    "UR" -> AppStrings(
        home = "ہوم",
        explore = "دریافت کریں",
        settings = "ترتیبات",
        search = "تلاش",
        share = "شیئر",
        copy = "کاپی",
        favorites = "پسندیدہ",
        save = "محفوظ کریں",
        cancel = "منسوخ",
        orderNow = "آرڈر کریں",
        close = "بند کریں",
        submit = "جمع کریں",
        copied = "کاپی ہو گیا"
    )
    "AR" -> AppStrings(
        home = "الرئيسية",
        explore = "استكشاف",
        settings = "الإعدادات",
        search = "بحث",
        share = "مشاركة",
        copy = "نسخ",
        favorites = "المفضلة",
        save = "حفظ",
        cancel = "إلغاء",
        orderNow = "اطلب الآن",
        close = "إغلاق",
        submit = "إرسال",
        copied = "تم النسخ"
    )
    "HI" -> AppStrings(
        home = "होम",
        explore = "एक्सप्लोर",
        settings = "सेटिंग्स",
        search = "खोजें",
        share = "शेयर",
        copy = "कॉपी",
        favorites = "पसंदीदा",
        save = "सहेजें",
        cancel = "रद्द करें",
        orderNow = "ऑर्डर करें",
        close = "बंद करें",
        submit = "जमा करें",
        copied = "कॉपी हो गया"
    )
    else -> AppStrings()
}

fun isRtlLanguage(languageCode: String): Boolean {
    val norm = languageCode.trim().uppercase(Locale.ROOT)
    return norm == "UR" || norm == "AR"
}

fun layoutDirectionForLanguage(languageCode: String): LayoutDirection =
    if (isRtlLanguage(languageCode)) LayoutDirection.Rtl else LayoutDirection.Ltr

private object WelcomePopupSessionState {
    var shownThisSession: Boolean = false
}

/**
 * Dismissible Welcome / Promo Popup shown once per app session when
 * `welcome_popup_title` is provided in MODE_EXTRAS_JSON.
 */
@Composable
fun WelcomePromoPopup() {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val strings = LocalAppStrings.current

    val title = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("welcome_popup_title", "")
    }
    val body = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("welcome_popup_body", "")
    }
    val coupon = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("welcome_popup_coupon", "")
    }
    val ctaLabel = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("welcome_popup_button", "Got It")
    }

    var visible by remember(title) {
        mutableStateOf(title.isNotBlank() && !WelcomePopupSessionState.shownThisSession)
    }

    if (!visible || title.isBlank()) return

    AlertDialog(
        onDismissRequest = {
            WelcomePopupSessionState.shownThisSession = true
            visible = false
        },
        icon = {
            Icon(
                imageVector = Icons.Rounded.CardGiftcard,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (body.isNotBlank()) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (coupon.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = coupon,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            TextButton(
                                onClick = {
                                    context.copyToClipboard("Coupon Code", coupon)
                                    Toast.makeText(context, "${strings.copied}: $coupon", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = strings.copy,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(4.dp))
                                Text(text = strings.copy)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    WelcomePopupSessionState.shownThisSession = true
                    visible = false
                }
            ) {
                Text(text = ctaLabel.ifBlank { strings.close })
            }
        }
    )
}

/**
 * Reusable dynamic form sheet driven by `custom_form_fields` (CSV such as "Name,Phone,City,Details").
 * Sends the formatted submission directly to WhatsApp (`wa.me`) or Email (`mailto:`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomActionFormSheet(
    fieldsCsv: String,
    whatsappNumber: String = "",
    contactEmail: String = "",
    title: String = "Quick Request",
    summaryPrefix: String = "",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val fields = remember(fieldsCsv) {
        fieldsCsv.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf("Name", "Phone", "City", "Details") }
    }
    val values = remember(fields) { mutableStateMapOf<String, String>() }

    fun buildFormattedSubmission(): String = buildString {
        if (summaryPrefix.isNotBlank()) {
            appendLine(summaryPrefix)
            appendLine()
        } else {
            appendLine("New Request from {{APP_NAME}}:")
            appendLine()
        }
        fields.forEach { field ->
            val v = values[field].orEmpty().trim()
            if (v.isNotEmpty()) {
                appendLine("• $field: $v")
            }
        }
    }.trim()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
            fields.forEach { field ->
                OutlinedTextField(
                    value = values[field].orEmpty(),
                    onValueChange = { values[field] = it },
                    label = { Text(text = field) },
                    singleLine = !field.contains("Detail", ignoreCase = true) &&
                        !field.contains("Address", ignoreCase = true) &&
                        !field.contains("Note", ignoreCase = true) &&
                        !field.contains("Message", ignoreCase = true),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        val filled = fields.any { values[it].orEmpty().isNotBlank() }
                        if (!filled) {
                            Toast.makeText(context, "Please fill in at least one field.", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val cleanPhone = if (whatsappNumber.contains("{{") || whatsappNumber.contains("}}")) "" else whatsappNumber
                        context.shareToWhatsAppOrSheet(text = buildFormattedSubmission(), phoneDigits = cleanPhone)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Send,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(16.dp)
                    )
                    Text(text = "WhatsApp")
                }

                if (contactEmail.isNotBlank() && contactEmail.contains('@')) {
                    OutlinedButton(
                        onClick = {
                            val body = buildFormattedSubmission()
                            val mailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:")
                                putExtra(Intent.EXTRA_EMAIL, arrayOf(contactEmail))
                                putExtra(Intent.EXTRA_SUBJECT, title)
                                putExtra(Intent.EXTRA_TEXT, body)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(mailIntent, "Send Email"))
                            }.onFailure {
                                Toast.makeText(context, "No email app found.", Toast.LENGTH_SHORT).show()
                            }
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Email,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(16.dp)
                        )
                        Text(text = "Email")
                    }
                }
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(text = strings.cancel)
            }
        }
    }
}
