package {{PACKAGE_NAME}}.utils

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.util.concurrent.TimeUnit

data class RssFeedItem(
    val id: String,
    val title: String,
    val summary: String,
    val link: String,
    val category: String,
    val pubDate: String,
    val imageUrl: String
)

object RemoteDataHelper {

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun sanitizeRemoteDataUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank() || trimmed.contains("{{") || trimmed.contains("}}")) {
            return null
        }
        return trimmed.takeIf {
            it.startsWith("https://", ignoreCase = true) ||
                it.startsWith("http://", ignoreCase = true)
        }
    }

    suspend fun fetchText(url: String): String? = withContext(Dispatchers.IO) {
        val cleanUrl = sanitizeRemoteDataUrl(url) ?: return@withContext null
        runCatching {
            val request = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", "Mozilla/5.0 (Android) OkHttp/4")
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                response.body?.string()
            }
        }.getOrNull()
    }

    suspend fun fetchBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        val cleanUrl = sanitizeRemoteDataUrl(url) ?: return@withContext null
        runCatching {
            val request = Request.Builder().url(cleanUrl).get().build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                response.body?.bytes()
            }
        }.getOrNull()
    }

    fun extractJsonArray(rawJson: String, vararg wrapperKeys: String): JSONArray? {
        val trimmed = rawJson.trim()
        if (trimmed.startsWith("[")) {
            return runCatching { JSONArray(trimmed) }.getOrNull()
        }
        val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
        for (key in wrapperKeys) {
            obj.optJSONArray(key)?.let { return it }
        }
        return null
    }

    fun parseRssItems(xml: String): List<RssFeedItem> {
        val items = mutableListOf<RssFeedItem>()
        runCatching {
            val factory = XmlPullParserFactory.newInstance().apply {
                isNamespaceAware = false
            }
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xml))

            var eventType = parser.eventType
            var inItem = false
            var currentTag = ""
            var title = ""
            var description = ""
            var link = ""
            var category = ""
            var pubDate = ""
            var imageUrl = ""

            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name.orEmpty().lowercase()
                        currentTag = name
                        if (name == "item" || name == "entry") {
                            inItem = true
                            title = ""
                            description = ""
                            link = ""
                            category = ""
                            pubDate = ""
                            imageUrl = ""
                        } else if (inItem) {
                            when (name) {
                                "enclosure", "media:content", "media:thumbnail" -> {
                                    val urlAttr = parser.getAttributeValue(null, "url").orEmpty()
                                    if (imageUrl.isBlank() && urlAttr.startsWith("http", ignoreCase = true)) {
                                        imageUrl = urlAttr
                                    }
                                }
                                "link" -> {
                                    val href = parser.getAttributeValue(null, "href").orEmpty()
                                    if (link.isBlank() && href.startsWith("http", ignoreCase = true)) {
                                        link = href
                                    }
                                }
                            }
                        }
                    }

                    XmlPullParser.TEXT -> {
                        if (inItem) {
                            val text = parser.text.orEmpty()
                            when (currentTag) {
                                "title" -> title += text
                                "description", "summary", "content:encoded", "content" -> description += text
                                "link" -> if (text.isNotBlank()) link += text.trim()
                                "category" -> if (category.isBlank()) category = text.trim()
                                "pubdate", "published", "updated" -> if (pubDate.isBlank()) pubDate = text.trim()
                            }
                        }
                    }

                    XmlPullParser.END_TAG -> {
                        val name = parser.name.orEmpty().lowercase()
                        if ((name == "item" || name == "entry") && inItem) {
                            val cleanTitle = stripHtml(title).trim()
                            if (cleanTitle.isNotEmpty()) {
                                val cleanSummary = stripHtml(description).trim()
                                val extractedImg = if (imageUrl.isBlank()) {
                                    Regex("src=[\"'](https?://[^\"']+)[\"']", RegexOption.IGNORE_CASE)
                                        .find(description)
                                        ?.groupValues
                                        ?.getOrNull(1)
                                        .orEmpty()
                                } else {
                                    imageUrl
                                }
                                items.add(
                                    RssFeedItem(
                                        id = "rss_${items.size}_${cleanTitle.hashCode()}",
                                        title = cleanTitle,
                                        summary = cleanSummary,
                                        link = link.trim(),
                                        category = category.ifBlank { "News" },
                                        pubDate = pubDate,
                                        imageUrl = extractedImg
                                    )
                                )
                            }
                            inItem = false
                        }
                        currentTag = ""
                    }
                }
                eventType = parser.next()
            }
        }
        return items
    }

    fun stripHtml(raw: String): String {
        return raw
            .replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

fun loadStringSet(context: Context, key: String): Set<String> {
    val array = LocalStore.getJsonArray(context, key)
    val result = linkedSetOf<String>()
    for (i in 0 until array.length()) {
        val value = array.optString(i)
        if (value.isNotBlank()) result.add(value)
    }
    return result
}

fun saveStringSet(context: Context, key: String, values: Set<String>) {
    val array = JSONArray()
    values.forEach { array.put(it) }
    LocalStore.putJsonArray(context, key, array)
}

fun formatDurationMs(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L)) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

fun Context.shareToWhatsAppOrSheet(text: String, phoneDigits: String = "") {
    val cleanPhone = phoneDigits.filter { it.isDigit() }
    if (cleanPhone.isNotBlank()) {
        val waUrl = "https://wa.me/$cleanPhone?text=${android.net.Uri.encode(text)}"
        if (openExternalUriSafely(waUrl)) return
    }
    val sentWhatsApp = runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            `package` = "com.whatsapp"
            putExtra(Intent.EXTRA_TEXT, text)
            if (this@shareToWhatsAppOrSheet !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        startActivity(intent)
        true
    }.getOrDefault(false)

    if (!sentWhatsApp) {
        shareText(text = text, title = "Share")
    }
}

fun Context.shareFileViaProvider(
    file: File,
    mimeType: String,
    title: String = "Share File"
): Boolean {
    return runCatching {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, title).apply {
            if (this@shareFileViaProvider !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        startActivity(chooser)
        true
    }.getOrElse {
        Toast.makeText(this, "Unable to share file.", Toast.LENGTH_SHORT).show()
        false
    }
}

fun Context.openFileViaProvider(file: File, mimeType: String): Boolean {
    return runCatching {
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (this@openFileViaProvider !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        startActivity(viewIntent)
        true
    }.getOrElse {
        Toast.makeText(this, "No app found to open this file.", Toast.LENGTH_SHORT).show()
        false
    }
}

suspend fun saveBytesToPictures(
    context: Context,
    bytes: ByteArray,
    baseName: String,
    mimeType: String = "image/jpeg",
    extension: String = "jpg"
): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val safeName = baseName
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "image" }
        val fileName = "${safeName}_${System.currentTimeMillis()}.$extension"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val folderName = "{{APP_NAME}}"
                .replace(Regex("[^a-zA-Z0-9 _-]"), "")
                .trim()
                .ifBlank { "App" }
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$folderName")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext false
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return@withContext false
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: return@withContext false
            if (!dir.exists()) dir.mkdirs()
            FileOutputStream(File(dir, fileName)).use { it.write(bytes) }
            true
        }
    }.getOrDefault(false)
}

suspend fun saveBitmapToPictures(
    context: Context,
    bitmap: Bitmap,
    baseName: String
): Boolean = withContext(Dispatchers.IO) {
    val stream = java.io.ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
    saveBytesToPictures(
        context = context,
        bytes = stream.toByteArray(),
        baseName = baseName,
        mimeType = "image/png",
        extension = "png"
    )
}
