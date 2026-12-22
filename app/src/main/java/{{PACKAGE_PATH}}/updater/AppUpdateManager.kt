package {{PACKAGE_NAME}}.updater

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import {{PACKAGE_NAME}}.BuildConfig
import {{PACKAGE_NAME}}.utils.GitHubReleaseChecker
import {{PACKAGE_NAME}}.utils.GitHubReleaseFetchResult
import {{PACKAGE_NAME}}.utils.GitHubReleaseResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppUpdateStage {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    FAILED
}

data class AppUpdateManagerState(
    val stage: AppUpdateStage = AppUpdateStage.IDLE,
    val installedVersion: String = BuildConfig.VERSION_NAME,
    val installedVersionCode: Long = BuildConfig.VERSION_CODE.toLong(),
    val githubRepo: String = BuildConfig.GITHUB_REPO,
    val release: GitHubReleaseResult? = null,
    val storefrontUrl: String = defaultReleasesUrl(BuildConfig.GITHUB_REPO),
    val forceUpdateEnabled: Boolean = false,
    val minRequiredVersion: String = "",
    val forceUpdateMessage: String = "A newer {{APP_NAME}} build is required to continue.",
    val updatesFeatureEnabled: Boolean = true,
    val isSimulatedUpdate: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val bannerDismissed: Boolean = false,
    val dialogDismissedForTag: String? = null,
    val hasCheckedLaunch: Boolean = false,
    val lastCheckWasManual: Boolean = false,
    val showManualFeedback: Boolean = false
) {
    val releaseKey: String?
        get() = release?.let { it.tagName.ifBlank { it.version } }

    val hasNewerRelease: Boolean
        get() {
            val rel = release
            val newerThanRelease = rel != null &&
                GitHubReleaseChecker.isNewerVersion(rel.version, installedVersion)
            val belowRemoteMinimum = minRequiredVersion.isNotBlank() &&
                GitHubReleaseChecker.isNewerVersion(minRequiredVersion, installedVersion)
            return newerThanRelease || belowRemoteMinimum
        }

    val isBlockingForceUpdate: Boolean
        get() = updatesFeatureEnabled &&
            forceUpdateEnabled &&
            hasNewerRelease

    val releasePageUrl: String
        get() = release?.releasePageUrl?.takeIf { it.isNotBlank() }
            ?: release?.downloadUrl?.takeIf { it.isNotBlank() }
            ?: storefrontUrl.takeIf { it.isNotBlank() }
            ?: defaultReleasesUrl(githubRepo)

    val shouldShowAutoUpdateDialog: Boolean
        get() {
            if (!updatesFeatureEnabled) return false
            if (!hasNewerRelease) return false
            if (isBlockingForceUpdate) return true
            val key = releaseKey ?: minRequiredVersion.ifBlank { return false }
            if (dialogDismissedForTag == key) return false
            return stage == AppUpdateStage.UPDATE_AVAILABLE ||
                stage == AppUpdateStage.FAILED
        }
}

private fun defaultReleasesUrl(repoSlug: String = BuildConfig.GITHUB_REPO): String {
    val cleanSlug = repoSlug.trim().removePrefix("https://github.com/").trim('/')
    return if (cleanSlug.contains('/')) {
        "https://github.com/$cleanSlug/releases/latest"
    } else {
        "https://github.com"
    }
}

/**
 * Checks GitHub Releases for newer {{APP_NAME}} versions and opens the release page
 * in the device's external web browser via Intent.ACTION_VIEW.
 */
object AppUpdateManager {

    private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    private val _state = MutableStateFlow(AppUpdateManagerState())
    val state: StateFlow<AppUpdateManagerState> = _state.asStateFlow()

    @Volatile
    private var checkJob: Job? = null

    fun checkForUpdatesOnLaunch(context: Context) {
        val appContext = context.applicationContext
        if (_state.value.hasCheckedLaunch) return
        checkForUpdates(context = appContext, force = false)
    }

    fun syncRemoteSettings(
        forceUpdateEnabled: Boolean,
        minRequiredVersion: String,
        forceMessage: String,
        updatesFeatureEnabled: Boolean
    ) {
        _state.update { current ->
            val cleanMin = minRequiredVersion.trim()
            val fallbackUrl = defaultReleasesUrl(current.githubRepo)
            val syntheticRelease = if (current.release == null &&
                cleanMin.isNotBlank() &&
                GitHubReleaseChecker.isNewerVersion(cleanMin, current.installedVersion)
            ) {
                GitHubReleaseResult(
                    tagName = "v$cleanMin",
                    version = cleanMin,
                    releaseName = "{{APP_NAME}} v$cleanMin",
                    releaseDate = "Required Update",
                    downloadUrl = fallbackUrl,
                    releasePageUrl = fallbackUrl,
                    highlights = listOf(forceMessage.ifBlank { "Mandatory update required." })
                )
            } else {
                current.release
            }

            val nextStage = if (current.stage == AppUpdateStage.UP_TO_DATE &&
                cleanMin.isNotBlank() &&
                GitHubReleaseChecker.isNewerVersion(cleanMin, current.installedVersion)
            ) {
                AppUpdateStage.UPDATE_AVAILABLE
            } else {
                current.stage
            }

            current.copy(
                forceUpdateEnabled = forceUpdateEnabled,
                minRequiredVersion = cleanMin,
                forceUpdateMessage = forceMessage.ifBlank { current.forceUpdateMessage },
                updatesFeatureEnabled = updatesFeatureEnabled,
                release = syntheticRelease,
                stage = nextStage,
                dialogDismissedForTag = if (forceUpdateEnabled) null else current.dialogDismissedForTag
            )
        }
    }

    fun openUpdateDialog() {
        _state.update { it.copy(dialogDismissedForTag = null, errorMessage = null) }
    }

    fun checkForUpdates(context: Context, force: Boolean = true) {
        if (!force && _state.value.hasCheckedLaunch) return
        if (checkJob?.isActive == true) return

        val appContext = context.applicationContext
        val installedVer = readInstalledVersionName(appContext)
        val installedCode = readInstalledVersionCode(appContext)
        val configuredRepo = BuildConfig.GITHUB_REPO.trim()
        val fallbackReleasesUrl = defaultReleasesUrl(configuredRepo)

        if (!configuredRepo.contains('/')) {
            _state.update {
                it.copy(
                    stage = if (it.hasNewerRelease) AppUpdateStage.UPDATE_AVAILABLE else AppUpdateStage.IDLE,
                    installedVersion = installedVer,
                    installedVersionCode = installedCode,
                    githubRepo = configuredRepo,
                    storefrontUrl = fallbackReleasesUrl,
                    statusMessage = null,
                    errorMessage = if (force) "Updates are not configured for this build." else null,
                    hasCheckedLaunch = true,
                    lastCheckWasManual = force,
                    showManualFeedback = force
                )
            }
            return
        }

        checkJob = scope.launch {
            try {
                _state.update {
                    it.copy(
                        stage = AppUpdateStage.CHECKING,
                        installedVersion = installedVer,
                        installedVersionCode = installedCode,
                        githubRepo = configuredRepo,
                        storefrontUrl = fallbackReleasesUrl,
                        errorMessage = null,
                        statusMessage = if (force) "Checking $configuredRepo releases..." else null,
                        hasCheckedLaunch = true,
                        lastCheckWasManual = force,
                        showManualFeedback = force
                    )
                }

                when (val result = GitHubReleaseChecker.fetchLatestReleaseDetailed(configuredRepo)) {
                    is GitHubReleaseFetchResult.Failure -> {
                        _state.update {
                            val fallbackStage = if (it.hasNewerRelease) {
                                AppUpdateStage.UPDATE_AVAILABLE
                            } else {
                                AppUpdateStage.FAILED
                            }
                            it.copy(
                                stage = fallbackStage,
                                statusMessage = null,
                                errorMessage = if (force) result.message else null,
                                showManualFeedback = force
                            )
                        }
                    }

                    is GitHubReleaseFetchResult.Success -> {
                        val release = result.release
                        val resolvedUrl = release.releasePageUrl
                            ?: release.downloadUrl
                            ?: fallbackReleasesUrl
                        val isNewerRelease = GitHubReleaseChecker.isNewerVersion(release.version, installedVer)
                        val belowMin = _state.value.minRequiredVersion.isNotBlank() &&
                            GitHubReleaseChecker.isNewerVersion(_state.value.minRequiredVersion, installedVer)

                        if (!isNewerRelease && !belowMin) {
                            _state.update {
                                it.copy(
                                    stage = AppUpdateStage.UP_TO_DATE,
                                    release = release,
                                    storefrontUrl = resolvedUrl,
                                    isSimulatedUpdate = false,
                                    statusMessage = if (force) "You are on the latest {{APP_NAME}} release (v$installedVer)." else null,
                                    errorMessage = null,
                                    showManualFeedback = force
                                )
                            }
                        } else {
                            _state.update {
                                it.copy(
                                    stage = AppUpdateStage.UPDATE_AVAILABLE,
                                    release = release,
                                    storefrontUrl = resolvedUrl,
                                    isSimulatedUpdate = false,
                                    bannerDismissed = false,
                                    dialogDismissedForTag = if (force || it.forceUpdateEnabled) null else it.dialogDismissedForTag,
                                    statusMessage = "{{APP_NAME}} v${release.version} is available.",
                                    errorMessage = null,
                                    showManualFeedback = force
                                )
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        stage = if (it.hasNewerRelease) AppUpdateStage.UPDATE_AVAILABLE else AppUpdateStage.FAILED,
                        statusMessage = null,
                        errorMessage = if (force) (t.localizedMessage ?: "Unable to check updates.") else null,
                        showManualFeedback = force
                    )
                }
            }
        }
    }

    fun setSimulatedUpdate(enabled: Boolean, simulatedVersion: String = "9.9.9") {
        if (!enabled) {
            _state.update { current ->
                current.copy(
                    isSimulatedUpdate = false,
                    release = if (current.isSimulatedUpdate) null else current.release,
                    stage = AppUpdateStage.UP_TO_DATE,
                    errorMessage = null,
                    statusMessage = "Simulated update cleared."
                )
            }
            return
        }
        val cleanVer = simulatedVersion.trim().ifBlank { "9.9.9" }
        _state.update { current ->
            val fallbackUrl = defaultReleasesUrl(current.githubRepo)
            current.copy(
                isSimulatedUpdate = true,
                stage = AppUpdateStage.UPDATE_AVAILABLE,
                dialogDismissedForTag = null,
                bannerDismissed = false,
                errorMessage = null,
                release = GitHubReleaseResult(
                    tagName = "v$cleanVer",
                    version = cleanVer,
                    releaseName = "{{APP_NAME}} v$cleanVer (Preview)",
                    releaseDate = "Simulated",
                    downloadUrl = fallbackUrl,
                    releasePageUrl = fallbackUrl,
                    highlights = listOf(
                        "Blocking forced update preview",
                        "Remote minimum version enforcement",
                        "External browser release handoff"
                    )
                )
            )
        }
    }

    fun clearManualFeedback() {
        _state.update { state ->
            state.copy(
                showManualFeedback = false,
                statusMessage = if (state.hasNewerRelease) state.statusMessage else null,
                errorMessage = null
            )
        }
    }

    fun openStorefrontInBrowser(
        context: Context,
        targetUrl: String = _state.value.releasePageUrl
    ): Boolean {
        val safeUrl = normalizeHttpsUrl(targetUrl) ?: defaultReleasesUrl(_state.value.githubRepo)
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
            true
        }.getOrElse {
            _state.update { state ->
                state.copy(errorMessage = "No browser app found to open $safeUrl.")
            }
            false
        }
    }

    fun openReleaseInBrowser(context: Context): Boolean =
        openStorefrontInBrowser(context, _state.value.releasePageUrl)

    fun dismissHomeBanner() {
        _state.update { it.copy(bannerDismissed = true) }
    }

    fun dismissAutoUpdateDialog() {
        _state.update { state ->
            if (state.isBlockingForceUpdate) state
            else state.copy(dialogDismissedForTag = state.releaseKey ?: state.dialogDismissedForTag)
        }
    }

    internal fun normalizeHttpsUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return null
        val upgraded = if (trimmed.startsWith("http://", ignoreCase = true)) {
            "https://${trimmed.substring(7)}"
        } else {
            trimmed
        }
        return upgraded.takeIf { it.startsWith("https://", ignoreCase = true) }
    }

    @Suppress("DEPRECATION")
    private fun readInstalledVersionName(context: Context): String {
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: BuildConfig.VERSION_NAME
    }

    @Suppress("DEPRECATION")
    private fun readInstalledVersionCode(context: Context): Long {
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            PackageInfoCompat.getLongVersionCode(info)
        }.getOrDefault(BuildConfig.VERSION_CODE.toLong())
    }
}
