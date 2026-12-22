package {{PACKAGE_NAME}}.ui.modes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.ui.components.cardShape
import {{PACKAGE_NAME}}.utils.shareFileViaProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Mode 5: PDF_READER (V4.0)
 * Native android.graphics.pdf.PdfRenderer viewer with:
 * - `pdf_scroll_mode`: "VERTICAL_CONTINUOUS" | "HORIZONTAL_PAGE"
 * - `pdf_night_mode`: Boolean default for color-inversion dark reading mode
 * - Pinch/button zoom, page jump slider, OpenDocument picker, and FileProvider share.
 */
@Composable
fun PdfReaderMode(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val blueprint by AppBlueprint.stateFlow.collectAsState()

    val defaultScrollMode = remember(blueprint.modeExtrasJson) {
        val raw = blueprint.extraString("pdf_scroll_mode", "VERTICAL_CONTINUOUS").uppercase(Locale.ROOT)
        if (raw == "HORIZONTAL_PAGE") "HORIZONTAL_PAGE" else "VERTICAL_CONTINUOUS"
    }
    val defaultNightMode = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("pdf_night_mode", false)
    }

    var scrollMode by remember(defaultScrollMode) { mutableStateOf(defaultScrollMode) }
    var nightMode by remember(defaultNightMode) { mutableStateOf(defaultNightMode) }

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var activePdfFile by remember { mutableStateOf<File?>(null) }
    var docTitle by remember { mutableStateOf("Quick Guide.pdf") }
    var activeFileDescriptor by remember { mutableStateOf<ParcelFileDescriptor?>(null) }
    var pdfRenderer by remember { mutableStateOf<PdfRenderer?>(null) }
    val renderMutex = remember { Mutex() }

    var pageCount by remember { mutableIntStateOf(0) }
    var currentPageIndex by remember { mutableIntStateOf(0) }
    val pageCache = remember { mutableStateMapOf<Int, Bitmap>() }
    var isLoading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val listState = rememberLazyListState()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pageCount.coerceAtLeast(1) })

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedUri = uri
            docTitle = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "Document.pdf" } ?: "Document.pdf"
        }
    }

    LaunchedEffect(selectedUri) {
        isLoading = true
        errorText = null
        pageCache.clear()

        renderMutex.withLock {
            runCatching { pdfRenderer?.close() }
            pdfRenderer = null
            runCatching { activeFileDescriptor?.close() }
            activeFileDescriptor = null
        }

        val result = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = if (selectedUri != null) {
                    val temp = File(context.cacheDir, "active_shared.pdf")
                    context.contentResolver.openInputStream(selectedUri!!)?.use { input ->
                        FileOutputStream(temp).use { output -> input.copyTo(output) }
                    }
                    activePdfFile = temp
                    context.contentResolver.openFileDescriptor(selectedUri!!, "r")
                        ?: error("Could not open selected PDF.")
                } else {
                    val sample = ensureSampleGuidePdf(context)
                    activePdfFile = sample
                    ParcelFileDescriptor.open(sample, ParcelFileDescriptor.MODE_READ_ONLY)
                }
                val renderer = PdfRenderer(pfd)
                pfd to renderer
            }
        }

        result.onSuccess { (pfd, renderer) ->
            activeFileDescriptor = pfd
            pdfRenderer = renderer
            pageCount = renderer.pageCount
            currentPageIndex = 0
            scale = 1f
            offsetX = 0f
            offsetY = 0f
        }.onFailure { err ->
            errorText = err.message ?: "Unable to read PDF file."
            pageCount = 0
        }
        isLoading = false
    }

    // Keep currentPageIndex synced with whichever viewport is active
    LaunchedEffect(pagerState.currentPage, scrollMode) {
        if (scrollMode == "HORIZONTAL_PAGE" && pageCount > 0) {
            currentPageIndex = pagerState.currentPage.coerceIn(0, pageCount - 1)
            scale = 1f
            offsetX = 0f
            offsetY = 0f
        }
    }

    LaunchedEffect(listState.firstVisibleItemIndex, scrollMode) {
        if (scrollMode == "VERTICAL_CONTINUOUS" && pageCount > 0) {
            currentPageIndex = listState.firstVisibleItemIndex.coerceIn(0, pageCount - 1)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { pdfRenderer?.close() }
            runCatching { activeFileDescriptor?.close() }
        }
    }

    val invertColorFilter = remember {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    -1f, 0f, 0f, 0f, 255f,
                    0f, -1f, 0f, 0f, 255f,
                    0f, 0f, -1f, 0f, 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }

    fun jumpToPage(target: Int) {
        if (pageCount <= 0) return
        val clamped = target.coerceIn(0, pageCount - 1)
        currentPageIndex = clamped
        scale = 1f
        offsetX = 0f
        offsetY = 0f
        scope.launch {
            if (scrollMode == "HORIZONTAL_PAGE") {
                pagerState.animateScrollToPage(clamped)
            } else {
                listState.animateScrollToItem(clamped)
            }
        }
    }

    @Composable
    fun PdfPageCanvas(pageIndex: Int, modifier: Modifier = Modifier) {
        val cached = pageCache[pageIndex]
        LaunchedEffect(pdfRenderer, pageIndex) {
            val renderer = pdfRenderer ?: return@LaunchedEffect
            if (pageCache.containsKey(pageIndex) || pageIndex !in 0 until renderer.pageCount) return@LaunchedEffect
            val bmp = renderPdfPageSafely(renderer, renderMutex, pageIndex)
            if (bmp != null) {
                if (pageCache.size > 12) {
                    val farthest = pageCache.keys.maxByOrNull { kotlin.math.abs(it - pageIndex) }
                    if (farthest != null && farthest != pageIndex) {
                        pageCache.remove(farthest)
                    }
                }
                pageCache[pageIndex] = bmp
            }
        }
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(595f / 842f),
            shape = blueprint.cardShape(),
            color = if (nightMode) Color(0xFF121212) else Color.White,
            tonalElevation = 1.dp
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (cached != null) {
                    Image(
                        bitmap = cached.asImageBitmap(),
                        contentDescription = "PDF page ${pageIndex + 1}",
                        contentScale = ContentScale.Fit,
                        colorFilter = if (nightMode) invertColorFilter else null,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header toolbar
        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = docTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (pageCount > 0) "Page ${currentPageIndex + 1} / $pageCount" else "No pages",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (blueprint.showShareButton && activePdfFile != null) {
                        IconButton(onClick = {
                            activePdfFile?.let { file ->
                                InsightsTracker.recordShare()
                                context.shareFileViaProvider(file, "application/pdf", "Share PDF")
                            }
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share PDF")
                        }
                    }
                    IconButton(onClick = { nightMode = !nightMode }) {
                        Icon(
                            imageVector = if (nightMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Toggle night mode"
                        )
                    }
                    Button(
                        onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(16.dp)
                        )
                        Text(text = "Open")
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = scrollMode == "VERTICAL_CONTINUOUS",
                        onClick = { scrollMode = "VERTICAL_CONTINUOUS" },
                        leadingIcon = { Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Continuous") }
                    )
                    FilterChip(
                        selected = scrollMode == "HORIZONTAL_PAGE",
                        onClick = { scrollMode = "HORIZONTAL_PAGE" },
                        leadingIcon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Page Flip") }
                    )
                }
            }
        }

        // PDF viewport supporting Vertical Continuous or Horizontal Page Flip
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = blueprint.cardShape(),
            color = if (nightMode) Color(0xFF0E0E0E) else MaterialTheme.colorScheme.surfaceContainerHighest
        ) {
            when {
                isLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                errorText != null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = errorText.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                pageCount == 0 -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(text = "No pages available.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                scrollMode == "HORIZONTAL_PAGE" -> {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(currentPageIndex) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val newScale = (scale * zoom).coerceIn(1f, 3f)
                                    scale = newScale
                                    if (newScale > 1f) {
                                        offsetX += pan.x
                                        offsetY += pan.y
                                    } else {
                                        offsetX = 0f
                                        offsetY = 0f
                                    }
                                }
                            },
                        userScrollEnabled = scale <= 1.05f,
                        contentPadding = PaddingValues(10.dp),
                        pageSpacing = 12.dp
                    ) { pageIdx ->
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            PdfPageCanvas(
                                pageIndex = pageIdx,
                                modifier = Modifier.graphicsLayer(
                                    scaleX = if (pageIdx == currentPageIndex) scale else 1f,
                                    scaleY = if (pageIdx == currentPageIndex) scale else 1f,
                                    translationX = if (pageIdx == currentPageIndex) offsetX else 0f,
                                    translationY = if (pageIdx == currentPageIndex) offsetY else 0f
                                )
                            )
                        }
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val newScale = (scale * zoom).coerceIn(1f, 3f)
                                    scale = newScale
                                    if (newScale > 1f) {
                                        offsetX += pan.x
                                        offsetY += pan.y
                                    } else {
                                        offsetX = 0f
                                        offsetY = 0f
                                    }
                                }
                            }
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offsetX,
                                    translationY = offsetY
                                ),
                            contentPadding = PaddingValues(10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            userScrollEnabled = scale <= 1.05f
                        ) {
                            items(pageCount) { pageIdx ->
                                PdfPageCanvas(pageIndex = pageIdx)
                            }
                        }
                    }
                }
            }
        }

        // Bottom controls: Page jump slider + Prev / Zoom / Next
        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (pageCount > 1) {
                    Slider(
                        value = currentPageIndex.toFloat(),
                        onValueChange = { jumpToPage(it.toInt()) },
                        valueRange = 0f..(pageCount - 1).toFloat(),
                        steps = (pageCount - 2).coerceAtLeast(0),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { jumpToPage(currentPageIndex - 1) },
                        enabled = currentPageIndex > 0
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = "Previous page")
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            scale = (scale - 0.5f).coerceAtLeast(1f)
                            if (scale == 1f) {
                                offsetX = 0f
                                offsetY = 0f
                            }
                        }) {
                            Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom out")
                        }
                        Text(
                            text = "${(scale * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium
                        )
                        IconButton(onClick = { scale = (scale + 0.5f).coerceAtMost(3f) }) {
                            Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom in")
                        }
                    }

                    IconButton(
                        onClick = { jumpToPage(currentPageIndex + 1) },
                        enabled = currentPageIndex + 1 < pageCount
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = "Next page")
                    }
                }
            }
        }
    }
}

private suspend fun renderPdfPageSafely(
    renderer: PdfRenderer,
    mutex: Mutex,
    index: Int
): Bitmap? = withContext(Dispatchers.IO) {
    mutex.withLock {
        runCatching {
            if (index !in 0 until renderer.pageCount) return@withLock null
            renderer.openPage(index).use { page ->
                val renderScale = 2
                val bitmap = Bitmap.createBitmap(
                    (page.width * renderScale).coerceAtMost(1800),
                    (page.height * renderScale).coerceAtMost(2400),
                    Bitmap.Config.ARGB_8888
                )
                bitmap.eraseColor(AndroidColor.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        }.getOrNull()
    }
}

private fun ensureSampleGuidePdf(context: Context): File {
    val file = File(context.cacheDir, "sample_guide.pdf")
    if (file.exists() && file.length() > 0L) return file

    val document = PdfDocument()
    val pages = listOf(
        "Welcome to {{APP_NAME}}" to listOf(
            "This built-in sample guide demonstrates native",
            "offline PDF rendering using Android PdfRenderer.",
            "",
            "• Tap Open to browse any PDF on your device.",
            "• Switch between Continuous and Page Flip modes.",
            "• Toggle the moon icon for comfortable Night Mode."
        ),
        "Reading Tips" to listOf(
            "Smooth Page Navigation:",
            "Use the slider or Previous/Next arrows at the bottom",
            "to jump between pages effortlessly.",
            "",
            "Zero Cloud Required:",
            "All documents stay private and render 100% locally",
            "with no external PDF viewer or internet needed."
        ),
        "Night Mode & Zoom" to listOf(
            "Low-Light Comfort:",
            "Night Mode applies a crisp color inversion matrix",
            "so white pages become dark and easy on your eyes.",
            "",
            "Ready to read your own ebooks, notes, or invoices?",
            "Tap the Open button in the top bar anytime."
        )
    )

    val titlePaint = Paint().apply {
        color = AndroidColor.rgb(33, 33, 33)
        textSize = 24f
        isFakeBoldText = true
        isAntiAlias = true
    }
    val bodyPaint = Paint().apply {
        color = AndroidColor.rgb(66, 66, 66)
        textSize = 15f
        isAntiAlias = true
    }
    val footerPaint = Paint().apply {
        color = AndroidColor.rgb(130, 130, 130)
        textSize = 11f
        isAntiAlias = true
    }

    pages.forEachIndexed { index, (heading, lines) ->
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, index + 1).create()
        val page = document.startPage(pageInfo)
        val canvas: Canvas = page.canvas
        canvas.drawColor(AndroidColor.WHITE)

        val accentPaint = Paint().apply { color = AndroidColor.rgb(98, 0, 238) }
        canvas.drawRect(0f, 0f, 595f, 16f, accentPaint)

        canvas.drawText(heading, 48f, 96f, titlePaint)
        var y = 148f
        lines.forEach { line ->
            canvas.drawText(line, 48f, y, bodyPaint)
            y += 28f
        }
        canvas.drawText("Page ${index + 1} of ${pages.size}  ·  {{APP_NAME}}", 48f, 796f, footerPaint)
        document.finishPage(page)
    }

    FileOutputStream(file).use { document.writeTo(it) }
    document.close()
    return file
}
