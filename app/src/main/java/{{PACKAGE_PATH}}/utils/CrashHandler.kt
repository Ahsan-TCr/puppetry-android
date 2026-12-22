package {{PACKAGE_NAME}}.utils

import android.content.Context
import android.os.Build
import android.util.Log
import {{PACKAGE_NAME}}.BuildConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lightweight global uncaught exception logger that persists the latest crash stacktrace
 * to SharedPreferences synchronously before delegating to the default handler.
 */
object CrashHandler {

    private const val PREFS_NAME = "app_crash_logs"
    private const val KEY_LAST_CRASH = "last_crash_stacktrace"
    private const val MAX_LOG_LENGTH = 64_000

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            val appContext = context.applicationContext
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    saveCrashLog(appContext, thread, throwable)
                }
                previousHandler?.uncaughtException(thread, throwable)
            }
            installed = true
        }
    }

    fun getLastCrashLog(context: Context): String? {
        return runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_LAST_CRASH, null)
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun clearLastCrashLog(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_LAST_CRASH)
                .apply()
        }
    }

    private fun saveCrashLog(context: Context, thread: Thread, throwable: Throwable) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())
        val stacktrace = Log.getStackTraceString(throwable)
        val report = buildString {
            appendLine("App: {{APP_NAME}} (v${BuildConfig.VERSION_NAME}, code ${BuildConfig.VERSION_CODE})")
            appendLine("Time: $timestamp")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Thread: ${thread.name}")
            appendLine()
            append(stacktrace)
        }.take(MAX_LOG_LENGTH)

        // Use commit() so the log is flushed before the process exits.
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_CRASH, report)
            .commit()
    }
}
