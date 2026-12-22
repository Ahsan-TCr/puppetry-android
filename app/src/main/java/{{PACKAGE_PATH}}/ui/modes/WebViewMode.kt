package {{PACKAGE_NAME}}.ui.modes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.ui.components.SmartWebView

/**
 * Mode 1: WEBVIEW
 * Honors live AppBlueprint flags plus V4.0 MODE_EXTRAS_JSON keys for chrome style,
 * dark CSS filter, custom JS injection, pinch zoom, and progress style.
 */
@Composable
fun WebViewMode(
    url: String,
    modifier: Modifier = Modifier,
    urlOverride: String = ""
) {
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val effectiveUrl = urlOverride.ifBlank { url }
    val chromeStyle = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("web_chrome_style", "APP_MODE")
    }
    val darkFilter = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("web_dark_filter", false)
    }
    val customJs = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("web_custom_js", "")
    }
    val allowZoom = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("web_allow_zoom", true)
    }
    val progressStyle = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("web_progress_style", "TOP_LINE")
    }

    SmartWebView(
        url = effectiveUrl,
        modifier = modifier,
        showControls = blueprint.showWebControls,
        enableAdBlocker = blueprint.enableAdBlocker,
        enablePullRefresh = blueprint.enablePullRefresh,
        enableDesktopMode = blueprint.enableDesktopMode,
        chromeStyle = chromeStyle,
        darkFilter = darkFilter,
        customJs = customJs,
        allowZoom = allowZoom,
        progressStyle = progressStyle
    )
}
