package {{PACKAGE_NAME}}.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import {{PACKAGE_NAME}}.BuildConfig
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.ui.components.AppIconBadge
import {{PACKAGE_NAME}}.ui.components.LocalAppStrings
import {{PACKAGE_NAME}}.updater.AppUpdateManager
import {{PACKAGE_NAME}}.updater.AppUpdateStage
import {{PACKAGE_NAME}}.utils.BackupRestoreManager
import {{PACKAGE_NAME}}.utils.CrashHandler
import {{PACKAGE_NAME}}.utils.ProfileManager
import {{PACKAGE_NAME}}.utils.ReminderScheduler
import {{PACKAGE_NAME}}.utils.ThemeManager
import {{PACKAGE_NAME}}.utils.copyToClipboard
import {{PACKAGE_NAME}}.utils.openExternalUriSafely
import {{PACKAGE_NAME}}.utils.openUrlSafely
import {{PACKAGE_NAME}}.utils.shareText
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    enableUpdater: Boolean = true,
    onOpenOwnerStudio: (() -> Unit)? = null,
    onOpenNotifications: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val profileState by ProfileManager.stateFlow.collectAsState()
    val strings = LocalAppStrings.current
    val currentThemeMode by ThemeManager.themeMode.collectAsState()
    val updateState by AppUpdateManager.state.collectAsState()
    var lastCrashLog by remember { mutableStateOf(CrashHandler.getLastCrashLog(context)) }
    var showCrashDialog by remember { mutableStateOf(false) }

    var showNewProfileDialog by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }
    var storageRefreshTick by remember { mutableIntStateOf(0) }
    val cacheBytes = remember(storageRefreshTick) {
        computeDirectoryBytes(context.cacheDir)
    }
    val scansAndExportsBytes = remember(storageRefreshTick) {
        computeDirectoryBytes(File(context.filesDir, "scans")) +
            computeDirectoryBytes(File(context.cacheDir, "exports"))
    }

    var reminderEnabled by remember { mutableStateOf(ReminderScheduler.isEnabled(context)) }
    var reminderHour by remember { mutableIntStateOf(ReminderScheduler.getHour(context)) }
    var reminderMinute by remember { mutableIntStateOf(ReminderScheduler.getMinute(context)) }

    val activeLang = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("app_language", "EN").uppercase(Locale.ROOT)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            ReminderScheduler.scheduleDailyReminder(context, reminderHour, reminderMinute)
            reminderEnabled = true
            Toast.makeText(
                context,
                "Reminder set for ${ReminderScheduler.formatTime(reminderHour, reminderMinute)}",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            reminderEnabled = false
            Toast.makeText(context, "Notification permission denied.", Toast.LENGTH_SHORT).show()
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            BackupRestoreManager.restoreFromUri(context, uri)
                .onSuccess { count ->
                    Toast.makeText(context, "Restored $count settings & records!", Toast.LENGTH_SHORT).show()
                }
                .onFailure { err ->
                    Toast.makeText(context, "Restore failed: ${err.message}", Toast.LENGTH_SHORT).show()
                }
        }
    }

    fun enableReminderWithPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        ReminderScheduler.scheduleDailyReminder(context, reminderHour, reminderMinute)
        reminderEnabled = true
        Toast.makeText(
            context,
            "Reminder set for ${ReminderScheduler.formatTime(reminderHour, reminderMinute)}",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun openTimePicker() {
        TimePickerDialog(
            context,
            { _, hour, minute ->
                reminderHour = hour
                reminderMinute = minute
                if (reminderEnabled) {
                    ReminderScheduler.scheduleDailyReminder(context, hour, minute)
                    Toast.makeText(
                        context,
                        "Reminder updated to ${ReminderScheduler.formatTime(hour, minute)}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            reminderHour,
            reminderMinute,
            false
        ).show()
    }

    val tagline = blueprint.brandTagline.takeIf { it.isNotBlank() }
    val socialUrl = blueprint.socialUrl.takeIf { it.isNotBlank() }
    val contactEmail = blueprint.contactEmail.takeIf { it.isNotBlank() }
    val privacyUrl = blueprint.privacyUrl.takeIf { it.isNotBlank() }
    val developerName = blueprint.developerName.ifBlank { "App Studio" }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Bespoke white-label "About {{APP_NAME}}" brand & legal card
        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AppIconBadge(size = 52.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "About {{APP_NAME}}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!tagline.isNullOrBlank()) {
                            Text(
                                text = tagline,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "Developed by $developerName",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                if (socialUrl != null || contactEmail != null || privacyUrl != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (socialUrl != null) {
                            OutlinedButton(
                                onClick = { context.openUrlSafely(socialUrl) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Language,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .size(18.dp)
                                )
                                Text(text = "Website / Social")
                            }
                        }
                        if (contactEmail != null) {
                            OutlinedButton(
                                onClick = { context.openExternalUriSafely("mailto:$contactEmail") },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Email,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .size(18.dp)
                                )
                                Text(text = "Contact Support")
                            }
                        }
                        if (privacyUrl != null) {
                            OutlinedButton(
                                onClick = { context.openUrlSafely(privacyUrl) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PrivacyTip,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .size(18.dp)
                                )
                                Text(text = "Privacy Policy")
                            }
                        }
                    }
                }
            }
        }

        // Theme Switcher
        Text(
            text = "Appearance",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground
        )

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier.fillMaxWidth()
        ) {
            ThemeManager.ALL_MODES.forEachIndexed { index, mode ->
                SegmentedButton(
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = ThemeManager.ALL_MODES.size
                    ),
                    selected = currentThemeMode == mode,
                    onClick = { ThemeManager.setThemeMode(context, mode) },
                    label = { Text(text = ThemeManager.labelForMode(mode)) }
                )
            }
        }

        // Language & RTL switcher
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Language & Direction",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "EN" to "English",
                    "UR" to "اردو (RTL)",
                    "AR" to "العربية (RTL)",
                    "HI" to "हिन्दी"
                ).forEach { (code, label) ->
                    FilterChip(
                        selected = activeLang == code,
                        onClick = {
                            AppBlueprint.updateBlueprint { it.withExtra("app_language", code) }
                        },
                        label = { Text(text = label) }
                    )
                }
            }
        }

        // Daily Reminder card
        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Daily Reminder",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = if (reminderEnabled) {
                                    "Scheduled at ${ReminderScheduler.formatTime(reminderHour, reminderMinute)}"
                                } else {
                                    "Off · Get a gentle daily check-in"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) enableReminderWithPermission()
                            else {
                                ReminderScheduler.cancelDailyReminder(context)
                                reminderEnabled = false
                            }
                        }
                    )
                }
                OutlinedButton(
                    onClick = { openTimePicker() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = "Change Time (${ReminderScheduler.formatTime(reminderHour, reminderMinute)})")
                }
            }
        }

        // Backup & Restore Data
        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Backup & Restore Data",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = "Export or restore your notes, favorites, expenses, and customizations offline.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            BackupRestoreManager.shareBackup(context)
                                .onFailure { err ->
                                    Toast.makeText(context, "Backup failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(16.dp)
                        )
                        Text(text = "Backup")
                    }
                    OutlinedButton(
                        onClick = { restoreBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(16.dp)
                        )
                        Text(text = "Restore")
                    }
                }
            }
        }

        // Multi-Profile Local Switcher
        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "User Profiles",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Active: ${profileState.activeProfile.name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            newProfileName = ""
                            showNewProfileDialog = true
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(text = " New Profile")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    profileState.profiles.forEach { profile ->
                        val isActive = profile.id == profileState.activeProfileId
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            FilterChip(
                                selected = isActive,
                                onClick = {
                                    ProfileManager.switchProfile(context, profile.id)
                                    Toast.makeText(context, "Switched to ${profile.name}", Toast.LENGTH_SHORT).show()
                                },
                                label = { Text(text = profile.name) }
                            )
                            if (profile.id != ProfileManager.DEFAULT_PROFILE_ID) {
                                IconButton(
                                    onClick = {
                                        ProfileManager.deleteProfile(context, profile.id)
                                        Toast.makeText(context, "Removed ${profile.name}", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete profile",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Smart Storage & Cache Manager
        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Smart Storage & Cache",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "App Cache: ${formatBytesHuman(cacheBytes)} · Scans/Exports: ${formatBytesHuman(scansAndExportsBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            clearDirContentsSafely(context.cacheDir)
                            storageRefreshTick += 1
                            Toast.makeText(context, "Cache cleared successfully", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CleaningServices,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(16.dp)
                        )
                        Text(text = "Clear Cache")
                    }
                    if (onOpenNotifications != null) {
                        OutlinedButton(
                            onClick = onOpenNotifications,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Notifications,
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(16.dp)
                            )
                            Text(text = "Inbox")
                        }
                    }
                }
            }
        }

        // Owner Live Customizer Studio Launcher
        if (onOpenOwnerStudio != null) {
            Button(
                onClick = onOpenOwnerStudio,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(18.dp)
                )
                Text(text = "Owner Live Customizer Studio")
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Share App
        OutlinedButton(
            onClick = {
                val repoSlug = BuildConfig.GITHUB_REPO.trim()
                val shareBody = when {
                    socialUrl != null -> "Check out {{APP_NAME}} v${BuildConfig.VERSION_NAME}: $socialUrl"
                    repoSlug.contains('/') -> "Check out {{APP_NAME}} v${BuildConfig.VERSION_NAME}: https://github.com/$repoSlug/releases/latest"
                    else -> "Check out {{APP_NAME}} v${BuildConfig.VERSION_NAME}!"
                }
                context.shareText(text = shareBody, title = "Share {{APP_NAME}}")
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Rounded.Share,
                contentDescription = null,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(18.dp)
            )
            Text(text = "${strings.share} App")
        }

        // Updates
        if (enableUpdater) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Updates",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { AppUpdateManager.checkForUpdates(context, force = true) },
                    enabled = updateState.stage != AppUpdateStage.CHECKING
                ) {
                    if (updateState.stage == AppUpdateStage.CHECKING) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(18.dp)
                        )
                    }
                    Text(
                        text = if (updateState.stage == AppUpdateStage.CHECKING) {
                            "Checking..."
                        } else {
                            "Check for Updates"
                        }
                    )
                }

                if (updateState.hasNewerRelease) {
                    TextButton(onClick = { AppUpdateManager.openUpdateDialog() }) {
                        Text(text = "View Update")
                    }
                }
            }

            if (updateState.showManualFeedback) {
                val feedbackText = updateState.errorMessage ?: updateState.statusMessage
                if (!feedbackText.isNullOrBlank()) {
                    Text(
                        text = feedbackText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (!updateState.errorMessage.isNullOrBlank()) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }

        // Crash log viewer (only visible if a crash log exists)
        if (!lastCrashLog.isNullOrBlank()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            TextButton(
                onClick = { showCrashDialog = true },
                modifier = Modifier.align(Alignment.Start)
            ) {
                Icon(
                    imageVector = Icons.Rounded.BugReport,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    text = "View Last Crash Log",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
    }

    if (showCrashDialog && !lastCrashLog.isNullOrBlank()) {
        val logText = lastCrashLog.orEmpty()
        AlertDialog(
            onDismissRequest = { showCrashDialog = false },
            title = { Text(text = "Last Crash Log") },
            text = {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    Text(
                        text = logText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        CrashHandler.clearLastCrashLog(context)
                        lastCrashLog = null
                        showCrashDialog = false
                    }
                ) {
                    Text(text = "Clear")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        context.copyToClipboard(
                            label = "Crash Log",
                            text = logText,
                            toastMessage = "Crash log copied"
                        )
                    }
                ) {
                    Text(text = "Copy")
                }
            }
        )
    }

    if (showNewProfileDialog) {
        AlertDialog(
            onDismissRequest = { showNewProfileDialog = false },
            title = { Text(text = "Create Local Profile") },
            text = {
                OutlinedTextField(
                    value = newProfileName,
                    onValueChange = { newProfileName = it.take(28) },
                    label = { Text("Profile Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val created = ProfileManager.createProfile(context, newProfileName, switchImmediately = true)
                        if (created != null) {
                            Toast.makeText(context, "Profile '${created.name}' active", Toast.LENGTH_SHORT).show()
                            showNewProfileDialog = false
                        }
                    },
                    enabled = newProfileName.trim().isNotEmpty()
                ) {
                    Text(text = "Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewProfileDialog = false }) {
                    Text(text = strings.cancel)
                }
            }
        )
    }
}

private fun computeDirectoryBytes(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    if (dir.isFile) return dir.length()
    var sum = 0L
    dir.listFiles()?.forEach { child ->
        sum += computeDirectoryBytes(child)
    }
    return sum
}

private fun clearDirContentsSafely(dir: File?) {
    if (dir == null || !dir.exists()) return
    dir.listFiles()?.forEach { child ->
        runCatching { child.deleteRecursively() }
    }
}

private fun formatBytesHuman(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB", mb)
}
