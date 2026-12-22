package {{PACKAGE_NAME}}.utils

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast

/**
 * Safely opens an HTTP/HTTPS URL in an external browser via [Intent.ACTION_VIEW].
 * Returns true if the browser intent was launched successfully.
 */
fun Context.openUrlSafely(url: String): Boolean {
    val safeUrl = sanitizeWebUrl(url) ?: run {
        Toast.makeText(this, "Invalid link.", Toast.LENGTH_SHORT).show()
        return false
    }
    return try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            if (this@openUrlSafely !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        startActivity(intent)
        true
    } catch (_: Exception) {
        Toast.makeText(this, "No app found to open this link.", Toast.LENGTH_SHORT).show()
        false
    }
}

/**
 * Copies [text] to the system clipboard and avoids duplicate toast notifications
 * on Android 13+ (API 33+), where the system displays its own clipboard confirmation.
 */
fun Context.copyToClipboard(
    label: String,
    text: String,
    toastMessage: String = "Copied to clipboard"
): Boolean {
    return try {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
            Toast.makeText(this, toastMessage, Toast.LENGTH_SHORT).show()
        }
        true
    } catch (_: Exception) {
        Toast.makeText(this, "Unable to copy to clipboard.", Toast.LENGTH_SHORT).show()
        false
    }
}

/**
 * Safely opens an external app/scheme URI (e.g. tel:, mailto:, whatsapp:, tg:, intent:)
 * via [Intent.ACTION_VIEW] or intent URI parsing without crashing on unknown schemes.
 */
fun Context.openExternalUriSafely(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (trimmed.isBlank()) return false
    return try {
        val intent = if (trimmed.startsWith("intent:", ignoreCase = true)) {
            val parsed = Intent.parseUri(trimmed, Intent.URI_INTENT_SCHEME)
            parsed.addCategory(Intent.CATEGORY_BROWSABLE)
            parsed.component = null
            parsed.selector = null
            val resolved = packageManager.resolveActivity(parsed, 0)
            if (resolved != null) {
                parsed
            } else {
                val fallback = parsed.getStringExtra("browser_fallback_url")
                if (!fallback.isNullOrBlank()) {
                    Intent(Intent.ACTION_VIEW, Uri.parse(fallback)).apply {
                        addCategory(Intent.CATEGORY_BROWSABLE)
                    }
                } else {
                    return false
                }
            }
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
        }
        if (this !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
        true
    } catch (_: Exception) {
        Toast.makeText(this, "No app found to handle this link.", Toast.LENGTH_SHORT).show()
        false
    }
}

/**
 * Opens the Android system share sheet with [text].
 */
fun Context.shareText(
    text: String,
    title: String = "Share"
): Boolean {
    if (text.isBlank()) return false
    return try {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, title).apply {
            if (this@shareText !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        startActivity(chooser)
        true
    } catch (_: Exception) {
        Toast.makeText(this, "Unable to open share sheet.", Toast.LENGTH_SHORT).show()
        false
    }
}

private fun sanitizeWebUrl(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    if (trimmed.isBlank()) return null

    val hasScheme = trimmed.substringBefore('/').contains(':')
    val candidate = if (hasScheme) trimmed else "https://$trimmed"
    return candidate.takeIf {
        it.startsWith("https://", ignoreCase = true) ||
            it.startsWith("http://", ignoreCase = true)
    }
}
