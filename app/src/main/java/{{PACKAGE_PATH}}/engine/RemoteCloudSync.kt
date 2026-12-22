package {{PACKAGE_NAME}}.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import {{PACKAGE_NAME}}.utils.NotificationInbox

data class CloudSyncState(
    val isSyncing: Boolean = false,
    val lastSyncEpochMs: Long = 0L,
    val lastMessage: String = "",
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "",
    val bannerTitle: String = "",
    val bannerActionUrl: String = "",
    val bannerDismissed: Boolean = false
)

/**
 * Live Cloud Remote Config & Maintenance Sync engine.
 * Fetches an optional JSON document from [BlueprintState.remoteConfigUrl] using
 * standard HttpURLConnection (zero extra dependencies). Fails silently offline.
 */
object RemoteCloudSync {

    private const val PREFS_NAME = "supino_cloud_sync_prefs"
    private const val KEY_MAINTENANCE = "maintenance_mode"
    private const val KEY_MAINTENANCE_MSG = "maintenance_msg"
    private const val KEY_BANNER_TITLE = "banner_title"
    private const val KEY_BANNER_URL = "banner_url"
    private const val KEY_LAST_SYNC = "last_sync_ms"

    private val _state = MutableStateFlow(CloudSyncState())
    val stateFlow: StateFlow<CloudSyncState> = _state.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        appContext = context.applicationContext
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _state.value = CloudSyncState(
                lastSyncEpochMs = prefs.getLong(KEY_LAST_SYNC, 0L),
                maintenanceMode = prefs.getBoolean(KEY_MAINTENANCE, false),
                maintenanceMessage = prefs.getString(KEY_MAINTENANCE_MSG, "").orEmpty(),
                bannerTitle = prefs.getString(KEY_BANNER_TITLE, "").orEmpty(),
                bannerActionUrl = prefs.getString(KEY_BANNER_URL, "").orEmpty()
            )
            initialized = true
        }
    }

    fun dismissBanner() {
        _state.value = _state.value.copy(bannerDismissed = true)
    }

    suspend fun syncFromCloud(context: Context, overrideUrl: String = ""): Result<String> =
        withContext(Dispatchers.IO) {
            init(context)
            val targetUrl = overrideUrl.ifBlank { AppBlueprint.state.remoteConfigUrl }.trim()
            if (targetUrl.isEmpty() || isUnreplacedToken(targetUrl)) {
                return@withContext Result.failure(IllegalStateException("Remote config URL is not configured."))
            }
            if (!targetUrl.startsWith("https://", ignoreCase = true) &&
                !targetUrl.startsWith("http://", ignoreCase = true)
            ) {
                return@withContext Result.failure(IllegalArgumentException("Remote config URL must use http or https."))
            }

            _state.value = _state.value.copy(isSyncing = true, lastMessage = "Syncing...")
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    useCaches = false
                    setRequestProperty("Accept", "application/json")
                }
                val code = connection.responseCode
                if (code !in 200..299) {
                    val msg = "Cloud sync failed (HTTP $code)"
                    _state.value = _state.value.copy(isSyncing = false, lastMessage = msg)
                    return@withContext Result.failure(IllegalStateException(msg))
                }
                val body = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
                val root = JSONObject(body)

                val maintMode = root.optBoolean("maintenanceMode", false)
                val maintMsg = root.optString("maintenanceMessage", "").trim()
                val bannerTitle = root.optString("bannerTitle", "").trim()
                val bannerUrl = root.optString("bannerActionUrl", "").trim().let { u ->
                    if (u.startsWith("https://", true) || u.startsWith("http://", true)) u else ""
                }

                // Merge blueprint overrides without wiping unspecified local preferences
                root.optJSONObject("blueprintOverrides")?.let { overrides ->
                    val currentJson = runCatching { JSONObject(AppBlueprint.exportBlueprintJson()) }
                        .getOrDefault(JSONObject())
                    val keys = overrides.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        currentJson.put(k, overrides.opt(k))
                    }
                    AppBlueprint.importBlueprintJson(currentJson.toString())
                }

                // Upsert optional remote items into UserContentRepository
                var importedItems = 0
                root.optJSONArray("remoteItems")?.let { arr ->
                    importedItems = applyRemoteItems(arr)
                }

                val now = System.currentTimeMillis()
                context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_MAINTENANCE, maintMode)
                    .putString(KEY_MAINTENANCE_MSG, maintMsg)
                    .putString(KEY_BANNER_TITLE, bannerTitle)
                    .putString(KEY_BANNER_URL, bannerUrl)
                    .putLong(KEY_LAST_SYNC, now)
                    .apply()

                val summary = if (importedItems > 0) {
                    "Synced live config & $importedItems remote items"
                } else {
                    "Synced live config successfully"
                }
                if (bannerTitle.isNotBlank()) {
                    NotificationInbox.push(
                        context = context,
                        title = bannerTitle,
                        body = if (bannerUrl.isNotBlank()) "Tap link: $bannerUrl" else "Cloud announcement",
                        type = "ANNOUNCEMENT",
                        dedupeKey = "cloud_banner_${bannerTitle.hashCode()}"
                    )
                }

                _state.value = CloudSyncState(
                    isSyncing = false,
                    lastSyncEpochMs = now,
                    lastMessage = summary,
                    maintenanceMode = maintMode,
                    maintenanceMessage = maintMsg,
                    bannerTitle = bannerTitle,
                    bannerActionUrl = bannerUrl,
                    bannerDismissed = false
                )
                Result.success(summary)
            } catch (e: Exception) {
                val msg = e.localizedMessage?.take(80) ?: "Unable to reach cloud config"
                _state.value = _state.value.copy(isSyncing = false, lastMessage = msg)
                Result.failure(e)
            } finally {
                connection?.disconnect()
            }
        }

    private fun applyRemoteItems(array: JSONArray): Int {
        var count = 0
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val title = o.optString("title").ifBlank { o.optString("name") }.trim()
            if (title.isEmpty()) continue
            val id = o.optString("id").trim().ifBlank { "remote_${title.lowercase(Locale.ROOT).hashCode()}" }
            val opts = mutableListOf<String>()
            o.optJSONArray("options")?.let { oa ->
                for (j in 0 until oa.length()) {
                    val v = oa.optString(j).trim()
                    if (v.isNotEmpty()) opts.add(v)
                }
            }
            val item = UniversalItem(
                id = id,
                title = title,
                subtitle = o.optString("subtitle").ifBlank { o.optString("author") }.trim(),
                category = o.optString("category").trim().ifBlank { "General" },
                body = o.optString("body").ifBlank { o.optString("content") }.trim(),
                imageUrl = o.optString("imageUrl").ifBlank { o.optString("image") }.trim(),
                badge = o.optString("badge").trim(),
                price = o.optDouble("price", 0.0).let { if (it.isNaN()) 0.0 else it },
                options = opts,
                correctIndex = o.optInt("correctIndex", 0),
                explanation = o.optString("explanation").trim(),
                mode = o.optString("mode").trim().uppercase(Locale.ROOT)
            )
            if (UserContentRepository.allCustomItems.any { it.id == id }) {
                UserContentRepository.updateItem(item)
            } else {
                UserContentRepository.addItem(item)
            }
            count++
        }
        return count
    }
}

/**
 * Full-screen Material 3 Maintenance Lock shown when cloud config enables maintenanceMode.
 */
@Composable
fun MaintenanceLockScreen(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val syncState by RemoteCloudSync.stateFlow.collectAsState()
    var feedback by remember { mutableStateOf("") }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Build,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(38.dp)
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "Scheduled Maintenance",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = message.ifBlank { "We're updating things behind the scenes. Please check back shortly." },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(28.dp))
            Button(
                onClick = {
                    if (onRetry != null) {
                        onRetry()
                    } else {
                        scope.launch {
                            val res = RemoteCloudSync.syncFromCloud(context)
                            feedback = res.fold(
                                onSuccess = { "Status checked" },
                                onFailure = { "Still offline — try again shortly" }
                            )
                        }
                    }
                },
                enabled = !syncState.isSyncing
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (syncState.isSyncing) "Checking..." else "Retry Connection")
            }
            if (feedback.isNotBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = feedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Dismissible top announcement banner hydrated from remote cloud config.
 */
@Composable
fun CloudAnnouncementBanner(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val syncState by RemoteCloudSync.stateFlow.collectAsState()
    val visible = syncState.bannerTitle.isNotBlank() && !syncState.bannerDismissed

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(),
        exit = shrinkVertically(),
        modifier = modifier
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = syncState.bannerActionUrl.isNotBlank()) {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(syncState.bannerActionUrl))
                            )
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Campaign,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = syncState.bannerTitle,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (syncState.bannerActionUrl.isNotBlank()) {
                    Icon(
                        imageVector = Icons.Filled.OpenInNew,
                        contentDescription = "Open link",
                        modifier = Modifier
                            .padding(horizontal = 6.dp)
                            .size(16.dp)
                    )
                }
                IconButton(
                    onClick = { RemoteCloudSync.dismissBanner() },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Dismiss",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
