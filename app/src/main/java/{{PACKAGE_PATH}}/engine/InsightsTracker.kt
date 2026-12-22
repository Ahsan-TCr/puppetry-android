package {{PACKAGE_NAME}}.engine

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class InsightsState(
    val totalAppOpens: Int = 0,
    val totalItemClicks: Int = 0,
    val totalShares: Int = 0,
    val totalFavorites: Int = 0,
    val totalCheckoutClicks: Int = 0,
    val categoryViews: Map<String, Int> = emptyMap()
)

/**
 * Privacy-safe, 100% offline analytics tracker stored locally in SharedPreferences.
 * Powers the Owner Studio insights summary with zero network requests.
 */
object InsightsTracker {

    private const val PREFS_NAME = "supino_offline_insights_prefs"
    private const val KEY_APP_OPENS = "total_app_opens"
    private const val KEY_ITEM_CLICKS = "total_item_clicks"
    private const val KEY_SHARES = "total_shares"
    private const val KEY_FAVORITES = "total_favorites"
    private const val KEY_CHECKOUT_CLICKS = "total_checkout_clicks"
    private const val KEY_CATEGORY_VIEWS = "category_views_json"

    private val _state = MutableStateFlow(InsightsState())
    val stateFlow: StateFlow<InsightsState> = _state.asStateFlow()

    val state: InsightsState
        get() = _state.value

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        appContext = context.applicationContext
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val p = prefs(context)
            _state.value = InsightsState(
                totalAppOpens = p.getInt(KEY_APP_OPENS, 0),
                totalItemClicks = p.getInt(KEY_ITEM_CLICKS, 0),
                totalShares = p.getInt(KEY_SHARES, 0),
                totalFavorites = p.getInt(KEY_FAVORITES, 0),
                totalCheckoutClicks = p.getInt(KEY_CHECKOUT_CLICKS, 0),
                categoryViews = loadCategoryViews(p)
            )
            initialized = true
        }
    }

    fun recordAppOpen() {
        update { it.copy(totalAppOpens = it.totalAppOpens + 1) }
    }

    fun recordItemClick(category: String? = null) {
        update { current ->
            val updatedCats = incrementCategory(current.categoryViews, category)
            current.copy(
                totalItemClicks = current.totalItemClicks + 1,
                categoryViews = updatedCats
            )
        }
    }

    fun recordShare() {
        update { it.copy(totalShares = it.totalShares + 1) }
    }

    fun recordFavorite() {
        update { it.copy(totalFavorites = it.totalFavorites + 1) }
    }

    fun recordCheckoutClick() {
        update { it.copy(totalCheckoutClicks = it.totalCheckoutClicks + 1) }
    }

    fun recordCategoryView(category: String) {
        val clean = category.trim()
        if (clean.isEmpty()) return
        update { current ->
            current.copy(categoryViews = incrementCategory(current.categoryViews, clean))
        }
    }

    fun resetAll() {
        val empty = InsightsState()
        _state.value = empty
        appContext?.let { ctx ->
            prefs(ctx).edit().clear().apply()
        }
    }

    fun exportJson(): String {
        val s = _state.value
        val cats = JSONObject().apply {
            s.categoryViews.forEach { (k, v) -> put(k, v) }
        }
        return JSONObject().apply {
            put("totalAppOpens", s.totalAppOpens)
            put("totalItemClicks", s.totalItemClicks)
            put("totalShares", s.totalShares)
            put("totalFavorites", s.totalFavorites)
            put("totalCheckoutClicks", s.totalCheckoutClicks)
            put("categoryViews", cats)
        }.toString(2)
    }

    private fun update(transform: (InsightsState) -> InsightsState) {
        val next = transform(_state.value)
        _state.value = next
        appContext?.let { ctx ->
            val catsJson = JSONObject().apply {
                next.categoryViews.forEach { (k, v) -> put(k, v) }
            }
            prefs(ctx).edit()
                .putInt(KEY_APP_OPENS, next.totalAppOpens)
                .putInt(KEY_ITEM_CLICKS, next.totalItemClicks)
                .putInt(KEY_SHARES, next.totalShares)
                .putInt(KEY_FAVORITES, next.totalFavorites)
                .putInt(KEY_CHECKOUT_CLICKS, next.totalCheckoutClicks)
                .putString(KEY_CATEGORY_VIEWS, catsJson.toString())
                .apply()
        }
    }

    private fun incrementCategory(map: Map<String, Int>, category: String?): Map<String, Int> {
        val key = category?.trim().orEmpty()
        if (key.isEmpty() || key.equals("All", ignoreCase = true)) return map
        val mutable = map.toMutableMap()
        mutable[key] = (mutable[key] ?: 0) + 1
        return mutable
    }

    private fun loadCategoryViews(p: SharedPreferences): Map<String, Int> {
        val raw = p.getString(KEY_CATEGORY_VIEWS, null) ?: return emptyMap()
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyMap()
        val map = mutableMapOf<String, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            map[k] = obj.optInt(k, 0)
        }
        return map
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
