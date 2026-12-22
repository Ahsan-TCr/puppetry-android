package {{PACKAGE_NAME}}.engine

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * Unified content model shared across the dynamic composer, featured carousel,
 * Owner Studio CRUD editor, and all 20 modes.
 */
data class UniversalItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val subtitle: String = "",
    val category: String = "General",
    val body: String = "",
    val imageUrl: String = "",
    val badge: String = "",
    val price: Double = 0.0,
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val explanation: String = "",
    val mode: String = ""
)

/**
 * Universal User-Content Hydrator.
 * Merges build-time {{INITIAL_ITEMS_JSON}} with runtime items managed in SharedPreferences.
 *
 * Bespoke rule: when the user/owner has supplied ANY custom items for the requested mode
 * (or globally untagged custom items), ONLY those custom items are returned so generic
 * starter demo content stays completely hidden.
 */
object UserContentRepository {

    private const val PREFS_NAME = "supino_universal_content_prefs"
    private const val KEY_ADMIN_ITEMS = "admin_universal_items_json"
    private const val KEY_HIDDEN_BUILD_IDS = "hidden_build_item_ids_json"

    // Raw triple-quoted string safely holds injected inline JSON without breaking Kotlin syntax.
    private val RAW_INITIAL_ITEMS_JSON: String = """{{INITIAL_ITEMS_JSON}}"""

    private val _items = MutableStateFlow<List<UniversalItem>>(emptyList())
    val itemsFlow: StateFlow<List<UniversalItem>> = _items.asStateFlow()

    val allCustomItems: List<UniversalItem>
        get() = _items.value

    private val buildItems: List<UniversalItem> by lazy { parseRawBuildItems(RAW_INITIAL_ITEMS_JSON) }

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        appContext = context.applicationContext
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            reloadLocked(context)
            initialized = true
        }
    }

    /**
     * Returns ONLY custom items (from INITIAL_ITEMS_JSON or Owner Studio) when present
     * for [mode] or globally untagged; otherwise returns [fallbackItems].
     */
    fun getItemsForMode(mode: String, fallbackItems: List<UniversalItem>): List<UniversalItem> {
        val targetMode = mode.trim().uppercase(Locale.ROOT)
        val scoped = _items.value.filter { item ->
            val itemMode = item.mode.trim().uppercase(Locale.ROOT)
            itemMode.isEmpty() || itemMode == targetMode
        }
        return if (scoped.isNotEmpty()) scoped else fallbackItems
    }

    /** Returns raw build-time JSON array parsed cleanly, optionally extracting a wrapper key. */
    fun parseRawBuildArray(vararg wrapperKeys: String): JSONArray? {
        val trimmed = RAW_INITIAL_ITEMS_JSON.trim()
        if (isUnreplacedToken(trimmed)) return null
        if (trimmed.startsWith("[")) {
            return runCatching { JSONArray(trimmed) }.getOrNull()
        }
        if (trimmed.startsWith("{")) {
            val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
            for (key in wrapperKeys) {
                obj.optJSONArray(key)?.let { return it }
            }
        }
        return null
    }

    fun addItem(item: UniversalItem) {
        val ctx = appContext
        val normalized = item.copy(id = item.id.ifBlank { UUID.randomUUID().toString() })
        val admin = if (ctx != null) loadAdminItems(ctx).toMutableList() else mutableListOf()
        admin.add(0, normalized)
        if (ctx != null) {
            saveAdminItems(ctx, admin)
            reloadLocked(ctx)
        } else {
            _items.value = listOf(normalized) + _items.value
        }
    }

    fun updateItem(updated: UniversalItem) {
        val ctx = appContext ?: run {
            _items.value = _items.value.map { if (it.id == updated.id) updated else it }
            return
        }
        val admin = loadAdminItems(ctx).toMutableList()
        val idx = admin.indexOfFirst { it.id == updated.id }
        if (idx >= 0) {
            admin[idx] = updated
        } else {
            // Override a build-time item by hiding its build ID and storing edited copy locally.
            val hidden = loadHiddenBuildIds(ctx).toMutableSet()
            hidden.add(updated.id)
            saveHiddenBuildIds(ctx, hidden)
            admin.add(0, updated)
        }
        saveAdminItems(ctx, admin)
        reloadLocked(ctx)
    }

    fun deleteItem(itemId: String) {
        val ctx = appContext ?: run {
            _items.value = _items.value.filterNot { it.id == itemId }
            return
        }
        val admin = loadAdminItems(ctx).filterNot { it.id == itemId }
        saveAdminItems(ctx, admin)
        if (buildItems.any { it.id == itemId }) {
            val hidden = loadHiddenBuildIds(ctx).toMutableSet()
            hidden.add(itemId)
            saveHiddenBuildIds(ctx, hidden)
        }
        reloadLocked(ctx)
    }

    fun clearAdminOverrides() {
        val ctx = appContext ?: run {
            _items.value = buildItems
            return
        }
        prefs(ctx).edit()
            .remove(KEY_ADMIN_ITEMS)
            .remove(KEY_HIDDEN_BUILD_IDS)
            .apply()
        reloadLocked(ctx)
    }

    private fun reloadLocked(context: Context) {
        val admin = loadAdminItems(context)
        val hiddenBuildIds = loadHiddenBuildIds(context)
        val adminIds = admin.map { it.id }.toSet()
        val visibleBuild = buildItems.filterNot { it.id in hiddenBuildIds || it.id in adminIds }
        _items.value = admin + visibleBuild
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun loadAdminItems(context: Context): List<UniversalItem> {
        val raw = prefs(context).getString(KEY_ADMIN_ITEMS, null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return parseArrayToItems(array)
    }

    private fun saveAdminItems(context: Context, items: List<UniversalItem>) {
        val array = JSONArray()
        items.forEach { array.put(itemToJson(it)) }
        prefs(context).edit().putString(KEY_ADMIN_ITEMS, array.toString()).apply()
    }

    private fun loadHiddenBuildIds(context: Context): Set<String> {
        val raw = prefs(context).getString(KEY_HIDDEN_BUILD_IDS, null) ?: return emptySet()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptySet()
        return buildSet {
            for (i in 0 until array.length()) {
                val id = array.optString(i).trim()
                if (id.isNotEmpty()) add(id)
            }
        }
    }

    private fun saveHiddenBuildIds(context: Context, ids: Set<String>) {
        val array = JSONArray()
        ids.forEach { array.put(it) }
        prefs(context).edit().putString(KEY_HIDDEN_BUILD_IDS, array.toString()).apply()
    }

    private fun parseRawBuildItems(raw: String): List<UniversalItem> {
        val trimmed = raw.trim()
        if (isUnreplacedToken(trimmed)) return emptyList()
        val array = runCatching {
            when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    obj.optJSONArray("items")
                        ?: obj.optJSONArray("data")
                        ?: obj.optJSONArray("quotes")
                        ?: obj.optJSONArray("products")
                        ?: obj.optJSONArray("questions")
                        ?: obj.optJSONArray("articles")
                        ?: obj.optJSONArray("gallery")
                }
                else -> null
            }
        }.getOrNull() ?: return emptyList()
        return parseArrayToItems(array)
    }

    private fun parseArrayToItems(array: JSONArray): List<UniversalItem> {
        val result = mutableListOf<UniversalItem>()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val title = o.optString("title")
                .ifBlank { o.optString("name") }
                .ifBlank { o.optString("question") }
                .ifBlank { o.optString("text") }
                .trim()
            if (title.isEmpty()) continue

            val optionsList = mutableListOf<String>()
            o.optJSONArray("options")?.let { opts ->
                for (j in 0 until opts.length()) {
                    val valStr = opts.optString(j).trim()
                    if (valStr.isNotEmpty()) optionsList.add(valStr)
                }
            }

            result.add(
                UniversalItem(
                    id = o.optString("id").trim().ifBlank { "seed_item_$i" },
                    title = title,
                    subtitle = o.optString("subtitle")
                        .ifBlank { o.optString("author") }
                        .ifBlank { o.optString("summary") }
                        .trim(),
                    category = o.optString("category").trim().ifBlank { "General" },
                    body = o.optString("body")
                        .ifBlank { o.optString("content") }
                        .ifBlank { o.optString("description") }
                        .ifBlank { o.optString("text") }
                        .trim(),
                    imageUrl = o.optString("imageUrl")
                        .ifBlank { o.optString("image") }
                        .ifBlank { o.optString("url") }
                        .trim(),
                    badge = o.optString("badge").trim(),
                    price = o.optDouble("price", 0.0).let { if (it.isNaN()) 0.0 else it },
                    options = optionsList,
                    correctIndex = o.optInt("correctIndex", 0),
                    explanation = o.optString("explanation").trim(),
                    mode = o.optString("mode").trim().uppercase(Locale.ROOT)
                )
            )
        }
        return result
    }

    private fun itemToJson(item: UniversalItem): JSONObject = JSONObject().apply {
        put("id", item.id)
        put("title", item.title)
        put("subtitle", item.subtitle)
        put("category", item.category)
        put("body", item.body)
        put("imageUrl", item.imageUrl)
        put("badge", item.badge)
        put("price", item.price)
        put("options", JSONArray().apply { item.options.forEach { put(it) } })
        put("correctIndex", item.correctIndex)
        put("explanation", item.explanation)
        put("mode", item.mode)
    }
}
