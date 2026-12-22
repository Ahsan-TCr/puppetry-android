package {{PACKAGE_NAME}}.ui.components

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.utils.AppFeatureConfig
import {{PACKAGE_NAME}}.utils.openExternalUriSafely
import {{PACKAGE_NAME}}.utils.openUrlSafely
import {{PACKAGE_NAME}}.utils.shareText
import java.io.ByteArrayInputStream
import java.util.Locale

private const val MOBILE_CHROME_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

private const val DESKTOP_CHROME_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

private val IN_APP_SCHEMES = setOf("http", "https", "about", "data", "blob")

// Standard curated ad-serving hosts (keeps logins, CDNs, and video players intact).
private val STANDARD_AD_HOSTS = setOf(
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "adservice.google.com",
    "ads.pubmatic.com",
    "adnxs.com",
    "rubiconproject.com",
    "criteo.com",
    "criteo.net",
    "taboola.com",
    "outbrain.com",
    "popads.net",
    "popcash.net",
    "propellerads.com",
    "adsterra.com",
    "highperformanceformat.com",
    "exoclick.com",
    "mgid.com",
    "revcontent.com",
    "unityads.unity3d.com",
    "applovin.com"
)

private fun isAdHost(host: String): Boolean {
    val normalized = host.trim().lowercase(Locale.ROOT)
    if (normalized.isEmpty()) return false
    return STANDARD_AD_HOSTS.any { adDomain ->
        normalized == adDomain || normalized.endsWith(".$adDomain")
    }
}

/**
 * Production-ready Compose WebView driven by [AppFeatureConfig]:
 * - ENABLE_AD_BLOCKER (standard ad hosts only)
 * - ENABLE_PULL_REFRESH (pull-to-refresh gesture)
 * - SHOW_WEB_CONTROLS (Back / Forward / Reload / Open in Browser bar)
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Suppress("DEPRECATION")
@Composable
fun SmartWebView(
    url: String,
    modifier: Modifier = Modifier,
    showControls: Boolean = AppBlueprint.state.showWebControls,
    enableAdBlocker: Boolean = AppBlueprint.state.enableAdBlocker,
    enablePullRefresh: Boolean = AppBlueprint.state.enablePullRefresh,
    enableDesktopMode: Boolean = AppBlueprint.state.enableDesktopMode,
    chromeStyle: String = "APP_MODE",
    darkFilter: Boolean = false,
    customJs: String = "",
    allowZoom: Boolean = true,
    progressStyle: String = "TOP_LINE"
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findHostingActivity() }
    val sanitizedUrl = remember(url) { sanitizeWebViewUrl(url) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var desktopMode by remember(enableDesktopMode) { mutableStateOf(enableDesktopMode) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var currentUrl by remember(sanitizedUrl) { mutableStateOf(sanitizedUrl.orEmpty()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(desktopMode, allowZoom) {
        val wv = webViewRef ?: return@LaunchedEffect
        wv.settings.userAgentString = if (desktopMode) DESKTOP_CHROME_USER_AGENT else MOBILE_CHROME_USER_AGENT
        wv.settings.useWideViewPort = true
        wv.settings.loadWithOverviewMode = true
        wv.settings.setSupportZoom(allowZoom)
        wv.settings.builtInZoomControls = allowZoom
        wv.settings.displayZoomControls = false
        wv.reload()
    }

    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customVideoCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    fun exitFullscreenVideo() {
        val hadCustomView = customVideoView != null
        customVideoView = null
        customVideoCallback?.onCustomViewHidden()
        customVideoCallback = null
        if (hadCustomView) {
            activity?.setSystemBarsVisible(true)
        }
    }

    BackHandler(enabled = customVideoView != null || canGoBack) {
        if (customVideoView != null) {
            exitFullscreenVideo()
        } else {
            webViewRef?.goBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            exitFullscreenVideo()
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    if (sanitizedUrl == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Web URL is not configured.",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Set a valid http:// or https:// URL to display this page.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        return
    }

    val webViewContent: @Composable () -> Unit = {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )

                    if (enablePullRefresh) {
                        val refreshThresholdPx = 140f * ctx.resources.displayMetrics.density
                        var pullStartY = -1f
                        setOnTouchListener { v, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    pullStartY = if (v.scrollY == 0) event.y else -1f
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    if (v.scrollY > 0) {
                                        pullStartY = -1f
                                    }
                                }
                                MotionEvent.ACTION_UP -> {
                                    if (pullStartY >= 0f &&
                                        v.scrollY == 0 &&
                                        (event.y - pullStartY) > refreshThresholdPx &&
                                        !isRefreshing
                                    ) {
                                        isRefreshing = true
                                        errorMessage = null
                                        reload()
                                    }
                                    pullStartY = -1f
                                }
                                MotionEvent.ACTION_CANCEL -> {
                                    pullStartY = -1f
                                }
                            }
                            false
                        }
                    }

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        allowFileAccess = true
                        allowContentAccess = true
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        javaScriptCanOpenWindowsAutomatically = true
                        mediaPlaybackRequiresUserGesture = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        cacheMode = WebSettings.LOAD_DEFAULT
                        setSupportZoom(allowZoom)
                        builtInZoomControls = allowZoom
                        displayZoomControls = false
                        userAgentString = if (desktopMode) DESKTOP_CHROME_USER_AGENT else MOBILE_CHROME_USER_AGENT
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            loadProgress = newProgress.coerceIn(0, 100)
                            isLoading = newProgress < 100
                            if (newProgress >= 100) {
                                isRefreshing = false
                            }
                        }

                        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                            if (view == null) return
                            if (customVideoView != null) {
                                callback?.onCustomViewHidden()
                                return
                            }
                            customVideoView = view
                            customVideoCallback = callback
                            activity?.setSystemBarsVisible(false)
                        }

                        override fun onHideCustomView() {
                            exitFullscreenVideo()
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            if (enableAdBlocker) {
                                val host = request?.url?.host.orEmpty()
                                if (isAdHost(host)) {
                                    return WebResourceResponse(
                                        "text/plain",
                                        "utf-8",
                                        ByteArrayInputStream(ByteArray(0))
                                    )
                                }
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            isLoading = true
                            errorMessage = null
                            if (!url.isNullOrBlank()) currentUrl = url
                            canGoBack = view?.canGoBack() == true
                            canGoForward = view?.canGoForward() == true
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            isLoading = false
                            isRefreshing = false
                            if (!url.isNullOrBlank()) currentUrl = url
                            canGoBack = view?.canGoBack() == true
                            canGoForward = view?.canGoForward() == true
                            if (darkFilter && view != null) {
                                val darkCssJs = """
                                    (function(){
                                      var id='supino-dark-filter';
                                      if(document.getElementById(id)) return;
                                      var s=document.createElement('style'); s.id=id;
                                      s.innerHTML='html{filter:invert(0.92) hue-rotate(180deg)!important;background:#121212!important;} img,video,picture,canvas{filter:invert(1) hue-rotate(180deg)!important;}';
                                      document.head.appendChild(s);
                                    })();
                                """.trimIndent()
                                view.evaluateJavascript(darkCssJs, null)
                            }
                            if (customJs.isNotBlank() && view != null) {
                                view.evaluateJavascript(customJs, null)
                            }
                        }

                        override fun doUpdateVisitedHistory(
                            view: WebView?,
                            url: String?,
                            isReload: Boolean
                        ) {
                            if (!url.isNullOrBlank()) currentUrl = url
                            canGoBack = view?.canGoBack() == true
                            canGoForward = view?.canGoForward() == true
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?
                        ) {
                            if (request?.isForMainFrame == true) {
                                isLoading = false
                                isRefreshing = false
                                errorMessage = error?.description?.toString()
                                    ?.takeIf { it.isNotBlank() }
                                    ?: "Unable to load this page."
                            }
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val targetUrl = request?.url?.toString().orEmpty()
                            val scheme = request?.url?.scheme?.lowercase().orEmpty()
                            if (scheme.isBlank() || scheme in IN_APP_SCHEMES) {
                                return false
                            }
                            ctx.openExternalUriSafely(targetUrl)
                            return true
                        }
                    }

                    webViewRef = this
                    loadUrl(sanitizedUrl)
                }
            },
            update = { view ->
                webViewRef = view
                canGoBack = view.canGoBack()
                canGoForward = view.canGoForward()
            }
        )
    }

    val normalizedChrome = chromeStyle.uppercase(Locale.ROOT)
    val normalizedProgress = progressStyle.uppercase(Locale.ROOT)
    val currentHost = remember(currentUrl) {
        runCatching { android.net.Uri.parse(currentUrl).host.orEmpty() }.getOrDefault("")
    }
    val isHttps = currentUrl.startsWith("https://", ignoreCase = true)

    Column(modifier = modifier.fillMaxSize()) {
        if (normalizedChrome == "MINI_BROWSER" && customVideoView == null) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isHttps) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "HTTPS",
                            tint = Color(0xFF2E7D32),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = currentHost.ifBlank { sanitizedUrl },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (enablePullRefresh) {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = {
                        isRefreshing = true
                        errorMessage = null
                        webViewRef?.reload()
                    },
                    modifier = Modifier.fillMaxSize()
                ) {
                    webViewContent()
                }
            } else {
                webViewContent()
            }

            if (normalizedProgress == "TOP_LINE") {
                androidx.compose.animation.AnimatedVisibility(
                    visible = isLoading && loadProgress in 0..99,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                ) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else if (normalizedProgress == "CENTER_SPINNER" && isLoading && loadProgress in 0..99) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "Could not load page",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = {
                            errorMessage = null
                            isLoading = true
                            webViewRef?.loadUrl(sanitizedUrl)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(18.dp)
                        )
                        Text(text = "Retry")
                    }
                }
            }

            val activeVideoView = customVideoView
            if (activeVideoView != null) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            (activeVideoView.parent as? ViewGroup)?.removeView(activeVideoView)
                            addView(activeVideoView)
                        }
                    },
                    update = { container ->
                        if (activeVideoView.parent !== container) {
                            container.removeAllViews()
                            (activeVideoView.parent as? ViewGroup)?.removeView(activeVideoView)
                            container.addView(activeVideoView)
                        }
                    }
                )
            }
        }

        if (showControls && customVideoView == null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { webViewRef?.goBack() },
                        enabled = canGoBack
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    IconButton(
                        onClick = { webViewRef?.goForward() },
                        enabled = canGoForward
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Forward"
                        )
                    }
                    IconButton(
                        onClick = {
                            errorMessage = null
                            isLoading = true
                            webViewRef?.reload()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reload"
                        )
                    }
                    FilterChip(
                        selected = desktopMode,
                        onClick = { desktopMode = !desktopMode },
                        label = { Text(if (desktopMode) "Desktop" else "Mobile", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (desktopMode) Icons.Rounded.DesktopWindows else Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                    IconButton(
                        onClick = {
                            val shareUrl = currentUrl.ifBlank { sanitizedUrl }
                            InsightsTracker.recordShare()
                            context.shareText(shareUrl, "Share Page")
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share"
                        )
                    }
                    IconButton(
                        onClick = {
                            context.openUrlSafely(currentUrl.ifBlank { sanitizedUrl })
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open in browser"
                        )
                    }
                }
            }
        }
    }
}

private fun sanitizeWebViewUrl(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    if (trimmed.isBlank() || trimmed.contains("{{") || trimmed.contains("}}")) {
        return null
    }
    val hasScheme = trimmed.substringBefore('/').contains(':')
    val candidate = if (hasScheme) trimmed else "https://$trimmed"
    return candidate.takeIf {
        it.startsWith("https://", ignoreCase = true) ||
            it.startsWith("http://", ignoreCase = true)
    }
}

private fun Context.findHostingActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private fun Activity.setSystemBarsVisible(visible: Boolean) {
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    if (visible) {
        controller.show(WindowInsetsCompat.Type.systemBars())
    } else {
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
