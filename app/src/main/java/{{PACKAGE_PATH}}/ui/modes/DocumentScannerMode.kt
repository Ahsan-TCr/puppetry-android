package {{PACKAGE_NAME}}.ui.modes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.ui.components.BespokeEmptyState
import {{PACKAGE_NAME}}.utils.openFileViaProvider
import {{PACKAGE_NAME}}.utils.shareFileViaProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Mode 8: DOCUMENT_SCANNER (V4.0)
 * Multi-image to PDF converter powered by native android.graphics.pdf.PdfDocument.
 * Extras:
 * - `scanner_default_filter`: "ORIGINAL" | "MAGIC_COLOR" | "BW"
 * - `pdf_footer_text`: Optional footer stamped onto every generated PDF page
 */
@Composable
fun DocumentScannerMode(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val blueprint by AppBlueprint.stateFlow.collectAsState()

    val defaultFilter = remember(blueprint.modeExtrasJson) {
        when (blueprint.extraString("scanner_default_filter", "ORIGINAL").uppercase(Locale.ROOT)) {
            "MAGIC_COLOR" -> "MAGIC_COLOR"
            "BW" -> "BW"
            else -> "ORIGINAL"
        }
    }
    val footerText = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("pdf_footer_text", "")
    }

    var pageUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var fileName by remember { mutableStateOf("Scanned_Document") }
    var selectedFilter by remember(defaultFilter) { mutableStateOf(defaultFilter) }
    var isExporting by remember { mutableStateOf(false) }
    var generatedPdf by remember { mutableStateOf<File?>(null) }
    var savedPdfs by remember { mutableStateOf(listSavedScanPdfs(context)) }

    val multiPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30)
    ) { uris ->
        if (uris.isNotEmpty()) {
            pageUris = pageUris + uris
            generatedPdf = null
        }
    }

    fun movePage(from: Int, to: Int) {
        if (to !in pageUris.indices) return
        val copy = pageUris.toMutableList()
        val moved = copy.removeAt(from)
        copy.add(to, moved)
        pageUris = copy
        generatedPdf = null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = fileName,
            onValueChange = {
                fileName = it
                generatedPdf = null
            },
            label = { Text(text = "PDF Filename") },
            suffix = { Text(text = ".pdf") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Scan Filter",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "ORIGINAL" to "Original",
                    "MAGIC_COLOR" to "Magic Color",
                    "BW" to "B&W Scan"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = selectedFilter == key,
                        onClick = {
                            selectedFilter = key
                            generatedPdf = null
                        },
                        label = { Text(text = label) }
                    )
                }
            }
            if (footerText.isNotBlank()) {
                Text(
                    text = "PDF Footer: $footerText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    multiPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddPhotoAlternate,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(18.dp)
                )
                Text(text = "Add Photos")
            }

            Button(
                onClick = {
                    if (pageUris.isEmpty() || isExporting) return@Button
                    isExporting = true
                    scope.launch {
                        val file = buildPdfFromImages(
                            context = context,
                            uris = pageUris,
                            rawFileName = fileName,
                            filterMode = selectedFilter,
                            footerText = footerText
                        )
                        isExporting = false
                        if (file != null) {
                            generatedPdf = file
                            savedPdfs = listSavedScanPdfs(context)
                            InsightsTracker.recordItemClick("DocumentScanner")
                            Toast.makeText(context, "PDF created (${pageUris.size} pages)!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Failed to generate PDF.", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                enabled = pageUris.isNotEmpty() && !isExporting,
                modifier = Modifier.weight(1f)
            ) {
                if (isExporting) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PictureAsPdf,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(18.dp)
                    )
                }
                Text(text = if (isExporting) "Building..." else "Create PDF")
            }
        }

        val readyFile = generatedPdf
        if (readyFile != null && readyFile.exists()) {
            AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${readyFile.name} (${readyFile.length() / 1024} KB)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { context.openFileViaProvider(readyFile, "application/pdf") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(16.dp))
                            Text(text = "Open")
                        }
                        if (blueprint.showShareButton) {
                            Button(
                                onClick = {
                                    InsightsTracker.recordShare()
                                    context.shareFileViaProvider(readyFile, "application/pdf", "Share PDF")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(16.dp))
                                Text(text = "Share PDF")
                            }
                        }
                    }
                }
            }
        }

        if (pageUris.isEmpty()) {
            if (savedPdfs.isEmpty()) {
                Box(modifier = Modifier.weight(1f)) {
                    BespokeEmptyState(
                        titleOverride = "No Pages Selected Yet",
                        subtitleOverride = "Tap Add Photos to combine images into a crisp multi-page PDF.",
                        icon = Icons.Rounded.Description
                    )
                }
            } else {
                Text(
                    text = "Saved PDFs (${savedPdfs.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    itemsIndexed(savedPdfs, key = { _, f -> f.absolutePath }) { _, pdfFile ->
                        AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pdfFile.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("${pdfFile.length() / 1024} KB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { context.openFileViaProvider(pdfFile, "application/pdf") }) {
                                    Icon(Icons.Rounded.OpenInNew, contentDescription = "Open")
                                }
                                if (blueprint.showShareButton) {
                                    IconButton(onClick = {
                                        InsightsTracker.recordShare()
                                        context.shareFileViaProvider(pdfFile, "application/pdf", "Share PDF")
                                    }) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Share")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Text(
                text = "Pages (${pageUris.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                itemsIndexed(pageUris, key = { index, uri -> "${index}_${uri}" }) { idx, uri ->
                    AdaptiveCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AsyncImage(
                                model = uri,
                                contentDescription = "Page ${idx + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Page ${idx + 1}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = "A4 Portrait · ${when (selectedFilter) {
                                        "MAGIC_COLOR" -> "Magic Color"
                                        "BW" -> "B&W Scan"
                                        else -> "Original"
                                    }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { movePage(idx, idx - 1) },
                                enabled = idx > 0
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up")
                            }
                            IconButton(
                                onClick = { movePage(idx, idx + 1) },
                                enabled = idx < pageUris.lastIndex
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down")
                            }
                            IconButton(
                                onClick = {
                                    pageUris = pageUris.toMutableList().apply { removeAt(idx) }
                                    generatedPdf = null
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Remove page",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun listSavedScanPdfs(context: Context): List<File> {
    val dir = File(context.cacheDir, "scans")
    if (!dir.exists()) return emptyList()
    return dir.listFiles { f -> f.isFile && f.extension.equals("pdf", ignoreCase = true) }
        ?.sortedByDescending { it.lastModified() }
        .orEmpty()
}

private suspend fun buildPdfFromImages(
    context: Context,
    uris: List<Uri>,
    rawFileName: String,
    filterMode: String,
    footerText: String
): File? = withContext(Dispatchers.IO) {
    val safeName = rawFileName.trim()
        .replace(Regex("[^a-zA-Z0-9_-]"), "_")
        .ifBlank { "Scanned_Document" }
    val dir = File(context.cacheDir, "scans").apply { mkdirs() }
    val outputFile = File(dir, "$safeName.pdf")
    val pdf = PdfDocument()
    val pageWidth = 595
    val pageHeight = 842
    val margin = 24f
    val footerReserve = if (footerText.isNotBlank()) 24f else 0f

    val filterPaint: Paint? = when (filterMode) {
        "BW" -> {
            val matrix = ColorMatrix().apply { setSaturation(0f) }
            val contrast = 1.45f
            val shift = (-0.5f * contrast + 0.5f) * 255f
            matrix.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, shift,
                        0f, contrast, 0f, 0f, shift,
                        0f, 0f, contrast, 0f, shift,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) }
        }
        "MAGIC_COLOR" -> {
            val matrix = ColorMatrix().apply { setSaturation(1.22f) }
            val contrast = 1.24f
            val shift = (-0.5f * contrast + 0.5f) * 255f + 14f
            matrix.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, shift,
                        0f, contrast, 0f, 0f, shift,
                        0f, 0f, contrast, 0f, shift,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) }
        }
        else -> null
    }

    val footerPaint = Paint().apply {
        color = AndroidColor.rgb(110, 110, 110)
        textSize = 10f
        isAntiAlias = true
    }

    val success = runCatching {
        uris.forEachIndexed { index, uri ->
            val bitmap = decodeScaledBitmap(context, uri, 1200, 1600) ?: return@forEachIndexed
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(AndroidColor.WHITE)

            val availW = pageWidth - margin * 2
            val availH = pageHeight - margin * 2 - footerReserve
            val scale = minOf(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
            val drawW = bitmap.width * scale
            val drawH = bitmap.height * scale
            val left = (pageWidth - drawW) / 2f
            val top = margin + (availH - drawH) / 2f
            canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawW, top + drawH), filterPaint)

            if (footerText.isNotBlank()) {
                val stamp = "$footerText  ·  Page ${index + 1}/${uris.size}"
                val textWidth = footerPaint.measureText(stamp)
                canvas.drawText(stamp, (pageWidth - textWidth) / 2f, pageHeight - 14f, footerPaint)
            }

            pdf.finishPage(page)
            bitmap.recycle()
        }
        FileOutputStream(outputFile).use { pdf.writeTo(it) }
        true
    }.getOrDefault(false)

    pdf.close()
    if (success && outputFile.exists() && outputFile.length() > 0L) outputFile else null
}

private fun decodeScaledBitmap(context: Context, uri: Uri, maxW: Int, maxH: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (bounds.outWidth / sample > maxW || bounds.outHeight / sample > maxH) {
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}
