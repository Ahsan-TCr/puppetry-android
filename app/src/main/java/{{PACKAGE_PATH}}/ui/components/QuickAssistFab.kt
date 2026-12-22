package {{PACKAGE_NAME}}.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import {{PACKAGE_NAME}}.BuildConfig
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.utils.ThemeManager
import {{PACKAGE_NAME}}.utils.shareText
import {{PACKAGE_NAME}}.utils.shareToWhatsAppOrSheet

/**
 * V5.0 Floating Quick-Assist Overlay FAB controlled by `enable_assist_fab`.
 * Offers 1-tap Dark/Light toggle, Quick Search, WhatsApp Contact, and Share App.
 */
@Composable
fun QuickAssistFab(
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val themeMode by ThemeManager.themeMode.collectAsState()
    val isDarkNow = ThemeManager.isDarkTheme(themeMode, isSystemInDarkTheme())
    val enabled = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("enable_assist_fab", false)
    }

    if (!enabled) return

    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut()
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistMiniItem(
                    label = if (isDarkNow) "Light Mode" else "Dark Mode",
                    icon = if (isDarkNow) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    onClick = {
                        val nextMode = if (isDarkNow) ThemeManager.MODE_LIGHT else ThemeManager.MODE_DARK
                        ThemeManager.setThemeMode(context, nextMode)
                        expanded = false
                    }
                )
                AssistMiniItem(
                    label = "Quick Search",
                    icon = Icons.Rounded.Search,
                    onClick = {
                        expanded = false
                        onOpenSearch()
                    }
                )
                AssistMiniItem(
                    label = "WhatsApp Support",
                    icon = Icons.Rounded.Chat,
                    onClick = {
                        expanded = false
                        val phone = blueprint.whatsappNumber.trim()
                        if (phone.isBlank()) {
                            Toast.makeText(context, "WhatsApp number not set.", Toast.LENGTH_SHORT).show()
                        } else {
                            context.shareToWhatsAppOrSheet(
                                text = "Hi! I'm reaching out from {{APP_NAME}}.",
                                phoneDigits = phone
                            )
                        }
                    }
                )
                AssistMiniItem(
                    label = "Share App",
                    icon = Icons.Rounded.Share,
                    onClick = {
                        expanded = false
                        InsightsTracker.recordShare()
                        context.shareText(
                            text = "Check out {{APP_NAME}} v${BuildConfig.VERSION_NAME}!",
                            title = "Share {{APP_NAME}}"
                        )
                    }
                )
            }
        }

        FloatingActionButton(
            onClick = { expanded = !expanded },
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Icon(
                imageVector = if (expanded) Icons.Rounded.Close else Icons.Rounded.AutoAwesome,
                contentDescription = "Quick Assist"
            )
        }
    }
}

@Composable
private fun AssistMiniItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 4.dp,
            shadowElevation = 4.dp
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        SmallFloatingActionButton(
            onClick = onClick,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ) {
            Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(18.dp))
        }
    }
}
