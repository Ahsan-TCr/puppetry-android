package {{PACKAGE_NAME}}.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.UserContentRepository

/**
 * 1-click JSON backup & restore utility covering LocalStore data, blueprint overrides,
 * custom content, offline insights, and theme preferences.
 */
object BackupRestoreManager {

    private val BACKUP_PREFS = listOf(
        "app_local_store",
        "supino_blueprint_prefs",
        "supino_universal_content_prefs",
        "supino_offline_insights_prefs",
        "theme_prefs",
        "supino_reminder_prefs"
    )

    fun buildBackupJson(context: Context): String {
        val root = JSONObject()
        root.put("format", "supino_backup_v1")
        root.put("exportedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date()))
        val storesObj = JSONObject()
        for (prefName in BACKUP_PREFS) {
            val prefs = context.applicationContext.getSharedPreferences(prefName, Context.MODE_PRIVATE)
            val entries = prefs.all
            if (entries.isEmpty()) continue
            val prefObj = JSONObject()
            for ((key, value) in entries) {
                val entry = JSONObject()
                when (value) {
                    is Boolean -> { entry.put("t", "bool"); entry.put("v", value) }
                    is Int -> { entry.put("t", "int"); entry.put("v", value) }
                    is Long -> { entry.put("t", "long"); entry.put("v", value) }
                    is Float -> { entry.put("t", "float"); entry.put("v", value.toDouble()) }
                    is String -> { entry.put("t", "str"); entry.put("v", value) }
                    is Set<*> -> {
                        entry.put("t", "set")
                        entry.put("v", JSONArray().apply { value.forEach { put(it?.toString().orEmpty()) } })
                    }
                    else -> continue
                }
                prefObj.put(key, entry)
            }
            storesObj.put(prefName, prefObj)
        }
        root.put("stores", storesObj)
        return root.toString(2)
    }

    fun exportBackupToFile(context: Context): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val file = File(dir, "app_backup_$stamp.json")
        file.writeText(buildBackupJson(context))
        return file
    }

    fun shareBackup(context: Context): Result<Unit> = runCatching {
        val file = exportBackupToFile(context)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "App Backup")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Backup File"))
    }

    fun restoreFromUri(context: Context, uri: Uri): Result<Int> = runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: error("Could not read selected file")
        val root = JSONObject(raw)
        val storesObj = root.optJSONObject("stores") ?: error("Invalid backup format")
        var restoredKeys = 0

        for (prefName in BACKUP_PREFS) {
            val prefObj = storesObj.optJSONObject(prefName) ?: continue
            val editor = context.applicationContext
                .getSharedPreferences(prefName, Context.MODE_PRIVATE)
                .edit()
            val keys = prefObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val entry = prefObj.optJSONObject(key) ?: continue
                when (entry.optString("t")) {
                    "bool" -> editor.putBoolean(key, entry.optBoolean("v"))
                    "int" -> editor.putInt(key, entry.optInt("v"))
                    "long" -> editor.putLong(key, entry.optLong("v"))
                    "float" -> editor.putFloat(key, entry.optDouble("v").toFloat())
                    "str" -> editor.putString(key, entry.optString("v"))
                    "set" -> {
                        val arr = entry.optJSONArray("v") ?: JSONArray()
                        val set = mutableSetOf<String>()
                        for (i in 0 until arr.length()) {
                            set.add(arr.optString(i))
                        }
                        editor.putStringSet(key, set)
                    }
                    else -> continue
                }
                restoredKeys++
            }
            editor.apply()
        }

        // Refresh reactive engines immediately
        storesObj.optJSONObject("supino_blueprint_prefs")
            ?.optJSONObject("blueprint_overrides_json")
            ?.optString("v")
            ?.takeIf { it.isNotBlank() }
            ?.let { AppBlueprint.importBlueprintJson(it) }
        UserContentRepository.init(context)
        restoredKeys
    }
}
