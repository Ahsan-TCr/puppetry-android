package {{PACKAGE_NAME}}

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.AutomationEngine
import {{PACKAGE_NAME}}.engine.GlobalAppLockGate
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.engine.MaintenanceLockScreen
import {{PACKAGE_NAME}}.engine.RemoteCloudSync
import {{PACKAGE_NAME}}.engine.UserContentRepository
import {{PACKAGE_NAME}}.ui.components.LocalAppStrings
import {{PACKAGE_NAME}}.ui.components.OnboardingGate
import {{PACKAGE_NAME}}.ui.components.WelcomePromoPopup
import {{PACKAGE_NAME}}.ui.components.layoutDirectionForLanguage
import {{PACKAGE_NAME}}.ui.components.localizedStrings
import {{PACKAGE_NAME}}.ui.navigation.AppNavigation
import {{PACKAGE_NAME}}.ui.theme.AppTheme
import {{PACKAGE_NAME}}.updater.AppUpdateManager
import {{PACKAGE_NAME}}.updater.AutoUpdateDialog
import {{PACKAGE_NAME}}.utils.CrashHandler
import {{PACKAGE_NAME}}.utils.NotificationInbox
import {{PACKAGE_NAME}}.utils.ProfileManager
import {{PACKAGE_NAME}}.utils.ThemeManager

class MainActivity : ComponentActivity() {

    private val enableUpdater: Boolean = "{{ENABLE_UPDATER}}".trim().equals("true", ignoreCase = true)

    override fun onCreate(savedInstanceState: Bundle?) {
        CrashHandler.install(this)
        ThemeManager.init(this)
        ProfileManager.init(this)
        NotificationInbox.init(this)
        AppBlueprint.init(this)
        UserContentRepository.init(this)
        InsightsTracker.init(this)
        RemoteCloudSync.init(this)
        if (savedInstanceState == null) {
            InsightsTracker.recordAppOpen()
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (enableUpdater) {
            AppUpdateManager.checkForUpdatesOnLaunch(this)
        }

        setContent {
            val blueprint by AppBlueprint.stateFlow.collectAsState()
            val syncState by RemoteCloudSync.stateFlow.collectAsState()
            val updateState by AppUpdateManager.state.collectAsState()
            val syncScope = rememberCoroutineScope()

            val langCode = blueprint.extraString("app_language", "EN")
            val keepScreenAwake = blueprint.extraBool("keep_screen_awake", false)

            LaunchedEffect(Unit) {
                RemoteCloudSync.syncFromCloud(this@MainActivity)
            }

            LaunchedEffect(blueprint.modeExtrasJson) {
                AutomationEngine.evaluateAutoNightMode(this@MainActivity, blueprint)
            }

            DisposableEffect(keepScreenAwake) {
                if (keepScreenAwake) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            CompositionLocalProvider(
                LocalLayoutDirection provides layoutDirectionForLanguage(langCode),
                LocalAppStrings provides localizedStrings(langCode)
            ) {
                AppTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        if (syncState.maintenanceMode) {
                            MaintenanceLockScreen(
                                message = syncState.maintenanceMessage,
                                onRetry = {
                                    syncScope.launch {
                                        RemoteCloudSync.syncFromCloud(this@MainActivity)
                                    }
                                }
                            )
                        } else {
                            OnboardingGate {
                                GlobalAppLockGate {
                                    AppNavigation()
                                    WelcomePromoPopup()

                                    if (enableUpdater && updateState.shouldShowAutoUpdateDialog) {
                                        AutoUpdateDialog(
                                            state = updateState,
                                            onDismiss = { AppUpdateManager.dismissAutoUpdateDialog() }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
