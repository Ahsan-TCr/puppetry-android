package {{PACKAGE_NAME}}.ui.modes

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import java.util.Locale
import {{PACKAGE_NAME}}.engine.AppBlueprint
import {{PACKAGE_NAME}}.engine.InsightsTracker
import {{PACKAGE_NAME}}.engine.UniversalItem
import {{PACKAGE_NAME}}.engine.UserContentRepository
import {{PACKAGE_NAME}}.ui.components.AdaptiveCard
import {{PACKAGE_NAME}}.ui.components.cardShape
import {{PACKAGE_NAME}}.utils.GestureSide
import {{PACKAGE_NAME}}.utils.RemoteDataHelper
import {{PACKAGE_NAME}}.utils.formatDurationMs
import kotlinx.coroutines.delay

data class VideoItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val uriString: String,
    val isLocal: Boolean = false
)

private val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

/**
 * Mode 6: VIDEO_PLAYER
 * Native VideoView / MediaPlayer Compose wrapper driven by AppFeatureConfig:
 * - BRIGHTNESS_GESTURE_SIDE / VOLUME_GESTURE_SIDE vertical drag gestures with transient HUD
 * - DOUBLE_TAP_SEEK_SEC left/right double-tap seeking
 * - ENABLE_SPEED_CONTROL playback speed menu (0.5x..2.0x)
 */
@Composable
fun VideoPlayerMode(
    dataUrl: String = "",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val blueprint by AppBlueprint.stateFlow.collectAsState()
    val customItems by UserContentRepository.itemsFlow.collectAsState()
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val maxVolume = remember(audioManager) {
        (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
    }

    var localVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var remoteVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var autoPlayNext by remember(blueprint.autoPlayNext) { mutableStateOf(blueprint.autoPlayNext) }
    var loopPlayback by remember(blueprint.loopPlayback) { mutableStateOf(blueprint.loopPlayback) }
    var isControlsLocked by remember { mutableStateOf(false) }
    var isFillAspect by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }

    val videoLayout = remember(blueprint.modeExtrasJson) {
        blueprint.extraString("video_layout", "CINEMA_FULL").uppercase(Locale.ROOT)
    }
    val swipeSeekEnabled = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("video_swipe_seek", true)
    }
    val pinchZoomEnabled = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("video_pinch_zoom", true)
    }
    val lockButtonEnabled = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("video_lock_button", true)
    }
    val allowLocalVideo = remember(blueprint.modeExtrasJson) {
        blueprint.extraBool("video_allow_local", true)
    }

    val playlist = remember(localVideos, remoteVideos, customItems) {
        val fallback = (if (remoteVideos.isNotEmpty()) remoteVideos else starterVideos()).map {
            UniversalItem(id = it.id, title = it.title, subtitle = it.subtitle, body = it.uriString, mode = "VIDEO_PLAYER")
        }
        val hydrated = UserContentRepository.getItemsForMode("VIDEO_PLAYER", fallback).mapNotNull { u ->
            val src = u.body.ifBlank { u.imageUrl }.trim()
            if (src.isEmpty()) null else VideoItem(id = u.id, title = u.title, subtitle = u.subtitle.ifBlank { u.category }, uriString = src)
        }
        localVideos + hydrated
    }

    val brightnessSide = when (blueprint.brightnessGestureSide.uppercase(Locale.ROOT)) {
        "LEFT" -> GestureSide.LEFT
        "RIGHT" -> GestureSide.RIGHT
        else -> GestureSide.NONE
    }
    val volumeSide = when (blueprint.volumeGestureSide.uppercase(Locale.ROOT)) {
        "LEFT" -> GestureSide.LEFT
        "RIGHT" -> GestureSide.RIGHT
        else -> GestureSide.NONE
    }

    // Gesture HUD state (shown strictly while dragging or immediately after double-tap seek)
    var brightnessLevel by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it in 0f..1f } ?: 0.5f
        )
    }
    var volumeLevel by remember {
        mutableFloatStateOf(
            ((audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 7).toFloat() / maxVolume.toFloat())
                .coerceIn(0f, 1f)
        )
    }
    var hudVisible by remember { mutableStateOf(false) }
    var hudLabel by remember { mutableStateOf("") }
    var hudIcon by remember { mutableStateOf<ImageVector>(Icons.Rounded.BrightnessHigh) }
    var hudToken by remember { mutableIntStateOf(0) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(hudToken, isDragging) {
        if (!isDragging && hudVisible) {
            delay(800L)
            if (!isDragging) hudVisible = false
        }
    }

    fun applySpeed(speed: Float) {
        playbackSpeed = speed
        val mp = mediaPlayerRef ?: return
        runCatching {
            mp.playbackParams = mp.playbackParams.setSpeed(speed)
        }
    }

    fun seekBySeconds(deltaSec: Int) {
        val view = videoViewRef ?: return
        if (durationMs <= 0L) return
        val target = (view.currentPosition.toLong() + deltaSec * 1000L).coerceIn(0L, durationMs)
        view.seekTo(target.toInt())
        positionMs = target
        hudIcon = if (deltaSec >= 0) Icons.Rounded.FastForward else Icons.Rounded.FastRewind
        hudLabel = if (deltaSec >= 0) "+${deltaSec}s" else "${deltaSec}s"
        hudVisible = true
        hudToken += 1
    }

    BackHandler(enabled = isFullscreen) { isFullscreen = false }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "Local Video" } ?: "Local Video"
            val item = VideoItem(
                id = "local_${System.currentTimeMillis()}",
                title = name,
                subtitle = "From device storage",
                uriString = uri.toString(),
                isLocal = true
            )
            localVideos = listOf(item) + localVideos
            currentIndex = 0
        }
    }

    LaunchedEffect(dataUrl) {
        if (RemoteDataHelper.sanitizeRemoteDataUrl(dataUrl) == null) return@LaunchedEffect
        val remote = fetchRemoteVideos(dataUrl)
        if (remote.isNotEmpty()) {
            remoteVideos = remote
            currentIndex = 0
        }
    }

    val currentVideo = playlist.getOrNull(currentIndex)

    LaunchedEffect(videoViewRef, isPlaying, currentVideo?.uriString) {
        while (true) {
            val view = videoViewRef
            if (view != null && isPlaying) {
                runCatching {
                    positionMs = view.currentPosition.toLong()
                    val dur = view.duration.toLong()
                    if (dur > 0L) durationMs = dur
                }
            }
            delay(500L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
            mediaPlayerRef = null
        }
    }

    if (videoLayout == "REELS_VERTICAL" && playlist.isNotEmpty() && !isFullscreen) {
        val pagerState = rememberPagerState(initialPage = currentIndex.coerceIn(0, playlist.lastIndex)) {
            playlist.size
        }
        LaunchedEffect(pagerState.currentPage) {
            currentIndex = pagerState.currentPage
        }
        VerticalPager(
            state = pagerState,
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
        ) { page ->
            val reel = playlist[page]
            val isActive = page == pagerState.currentPage
            var reelPlaying by remember(reel.id) { mutableStateOf(true) }
            var reelView by remember(reel.id) { mutableStateOf<VideoView?>(null) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable {
                        reelView?.let { v ->
                            if (v.isPlaying) {
                                v.pause()
                                reelPlaying = false
                            } else {
                                v.start()
                                reelPlaying = true
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isActive) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setOnPreparedListener { mp ->
                                    mp.isLooping = true
                                    start()
                                    reelPlaying = true
                                }
                                setVideoURI(Uri.parse(reel.uriString))
                                reelView = this
                            }
                        }
                    )
                }
                if (!reelPlaying) {
                    Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play",
                            tint = Color.White,
                            modifier = Modifier.padding(16.dp).size(42.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = reel.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${reel.subtitle}  ·  Swipe up for next",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }
        return
    }

    val isCardLayout = videoLayout == "CARD_PLAYER" && !isFullscreen
    val surfaceShape = if (isFullscreen) RoundedCornerShape(0.dp) else blueprint.cardShape()

    Column(
        modifier = modifier
            .fillMaxSize()
            .then(
                when {
                    isFullscreen -> Modifier.background(Color.Black)
                    isCardLayout -> Modifier.padding(16.dp)
                    else -> Modifier.padding(bottom = 12.dp)
                }
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Video surface with vertical drag gestures, horizontal seek, pinch-zoom & double-tap seek
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isFullscreen) Modifier.weight(1f) else Modifier.aspectRatio(16f / 9f))
                .clip(if (isCardLayout) blueprint.cardShape() else RoundedCornerShape(0.dp))
                .background(Color.Black)
                .pointerInput(blueprint.doubleTapSeekSec, durationMs, isControlsLocked) {
                    if (isControlsLocked) return@pointerInput
                    val seekSec = blueprint.doubleTapSeekSec
                    if (seekSec <= 0) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = { offset ->
                            val isRightHalf = offset.x >= size.width / 2f
                            seekBySeconds(if (isRightHalf) seekSec else -seekSec)
                        }
                    )
                }
                .pointerInput(pinchZoomEnabled, isControlsLocked) {
                    if (!pinchZoomEnabled || isControlsLocked) return@pointerInput
                    detectTransformGestures { _, _, zoom, _ ->
                        zoomScale = (zoomScale * zoom).coerceIn(1f, 3f)
                    }
                }
                .pointerInput(swipeSeekEnabled, durationMs, isControlsLocked) {
                    if (!swipeSeekEnabled || isControlsLocked) return@pointerInput
                    var accumulatedPx = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            accumulatedPx = 0f
                            isDragging = true
                        },
                        onDragEnd = {
                            if (durationMs > 0L && kotlin.math.abs(accumulatedPx) > 24f) {
                                val deltaSec = ((accumulatedPx / size.width.toFloat().coerceAtLeast(1f)) * 90f).toInt()
                                if (deltaSec != 0) seekBySeconds(deltaSec)
                            }
                            isDragging = false
                            hudToken += 1
                        },
                        onDragCancel = {
                            isDragging = false
                            hudToken += 1
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            accumulatedPx += dragAmount
                            val previewSec = ((accumulatedPx / size.width.toFloat().coerceAtLeast(1f)) * 90f).toInt()
                            hudIcon = if (previewSec >= 0) Icons.Rounded.FastForward else Icons.Rounded.FastRewind
                            hudLabel = if (previewSec >= 0) "Seek +${previewSec}s" else "Seek ${previewSec}s"
                            hudVisible = true
                        }
                    )
                }
                .pointerInput(brightnessSide, volumeSide, isControlsLocked) {
                    if (isControlsLocked) return@pointerInput
                    var activeSide = GestureSide.NONE
                    detectVerticalDragGestures(
                        onDragStart = { startOffset ->
                            activeSide = if (startOffset.x < size.width / 2f) {
                                GestureSide.LEFT
                            } else {
                                GestureSide.RIGHT
                            }
                            isDragging = true
                        },
                        onDragEnd = {
                            isDragging = false
                            hudToken += 1
                        },
                        onDragCancel = {
                            isDragging = false
                            hudToken += 1
                        },
                        onVerticalDrag = { change, dragAmount ->
                            val delta = -dragAmount / size.height.toFloat().coerceAtLeast(1f)
                            when (activeSide) {
                                brightnessSide -> {
                                    change.consume()
                                    val next = (brightnessLevel + delta).coerceIn(0.05f, 1.0f)
                                    brightnessLevel = next
                                    activity?.window?.let { win ->
                                        val params = win.attributes
                                        params.screenBrightness = next
                                        win.attributes = params
                                    }
                                    hudIcon = Icons.Rounded.BrightnessHigh
                                    hudLabel = "Brightness ${(next * 100).toInt()}%"
                                    hudVisible = true
                                }
                                volumeSide -> {
                                    change.consume()
                                    val next = (volumeLevel + delta).coerceIn(0f, 1f)
                                    volumeLevel = next
                                    val targetVol = (next * maxVolume).toInt().coerceIn(0, maxVolume)
                                    audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                    hudIcon = Icons.AutoMirrored.Rounded.VolumeUp
                                    hudLabel = "Volume ${(next * 100).toInt()}%"
                                    hudVisible = true
                                }
                                else -> Unit
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val effectiveScale = (if (isFillAspect) 1.32f else 1f) * zoomScale
            if (currentVideo != null) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = effectiveScale
                            scaleY = effectiveScale
                        },
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setOnPreparedListener { mp ->
                                mediaPlayerRef = mp
                                isBuffering = false
                                errorMessage = null
                                durationMs = mp.duration.toLong().coerceAtLeast(0L)
                                if (blueprint.enableSpeedControl && playbackSpeed != 1.0f) {
                                    runCatching {
                                        mp.playbackParams = mp.playbackParams.setSpeed(playbackSpeed)
                                    }
                                }
                                mp.isLooping = loopPlayback
                                start()
                                isPlaying = true
                            }
                            setOnCompletionListener {
                                isPlaying = false
                                when {
                                    loopPlayback -> {
                                        videoViewRef?.seekTo(0)
                                        videoViewRef?.start()
                                        isPlaying = true
                                    }
                                    autoPlayNext && currentIndex + 1 < playlist.size -> {
                                        currentIndex += 1
                                    }
                                }
                            }
                            setOnErrorListener { _, _, _ ->
                                isBuffering = false
                                isPlaying = false
                                errorMessage = "Unable to play this video source."
                                true
                            }
                            videoViewRef = this
                            isBuffering = true
                            setVideoURI(Uri.parse(currentVideo.uriString))
                        }
                    },
                    update = { view ->
                        val targetTag = currentVideo.uriString
                        if (view.tag != targetTag) {
                            view.tag = targetTag
                            isBuffering = true
                            errorMessage = null
                            positionMs = 0L
                            durationMs = 0L
                            view.setVideoURI(Uri.parse(targetTag))
                        }
                    }
                )
            }

            if (isBuffering) {
                CircularProgressIndicator(color = Color.White)
            }

            // Drag-only Gesture / Double-Tap Seek HUD Overlay
            androidx.compose.animation.AnimatedVisibility(
                visible = hudVisible,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.72f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(hudIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Text(
                            text = hudLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage.orEmpty(),
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
            if (lockButtonEnabled) {
                IconButton(
                    onClick = { isControlsLocked = !isControlsLocked },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (isControlsLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = if (isControlsLocked) "Unlock controls" else "Lock controls",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Playback controls card
        if (!isControlsLocked) {
        AdaptiveCard(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isFullscreen) Modifier.padding(horizontal = 12.dp, vertical = 8.dp) else if (!isCardLayout) Modifier.padding(horizontal = 12.dp) else Modifier)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentVideo?.title ?: "No video selected",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${formatDurationMs(positionMs)} / ${formatDurationMs(durationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (blueprint.enableSpeedControl) {
                        Box {
                            IconButton(onClick = { showSpeedMenu = true }) {
                                Icon(Icons.Rounded.Speed, contentDescription = "Playback speed")
                            }
                            DropdownMenu(
                                expanded = showSpeedMenu,
                                onDismissRequest = { showSpeedMenu = false }
                            ) {
                                SPEED_OPTIONS.forEach { spd ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "${spd}x" + if (spd == playbackSpeed) "  ✓" else ""
                                            )
                                        },
                                        onClick = {
                                            applySpeed(spd)
                                            showSpeedMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            val view = videoViewRef ?: return@IconButton
                            if (view.isPlaying) {
                                view.pause()
                                isPlaying = false
                            } else {
                                view.start()
                                isPlaying = true
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play"
                        )
                    }
                    IconButton(onClick = { isFullscreen = !isFullscreen }) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            contentDescription = "Toggle fullscreen"
                        )
                    }
                }

                Slider(
                    value = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                    onValueChange = { fraction ->
                        val target = (fraction * durationMs).toLong()
                        positionMs = target
                        videoViewRef?.seekTo(target.toInt())
                    },
                    enabled = durationMs > 0L
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = autoPlayNext,
                        onClick = { autoPlayNext = !autoPlayNext },
                        label = { Text("Auto-Next", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = loopPlayback,
                        onClick = {
                            loopPlayback = !loopPlayback
                            runCatching { mediaPlayerRef?.isLooping = loopPlayback }
                        },
                        label = { Text("Loop", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Rounded.Repeat, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = isFillAspect,
                        onClick = {
                            isFillAspect = !isFillAspect
                            zoomScale = 1f
                        },
                        label = { Text(if (isFillAspect) "Fill" else "Fit", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Rounded.AspectRatio, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }
        }
        }

        if (!isFullscreen && !isControlsLocked) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (!isCardLayout) Modifier.padding(horizontal = 12.dp) else Modifier),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Playlist (${playlist.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                if (blueprint.showFabAddButton && allowLocalVideo) {
                    Button(onClick = { pickVideoLauncher.launch("video/*") }) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(16.dp))
                        Text(text = "Pick Video")
                    }
                }
            }

            if (blueprint.listLayoutMode.equals("CAROUSEL", true)) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    itemsIndexed(playlist, key = { _, item -> item.id }) { index, item ->
                        val selected = index == currentIndex
                        AdaptiveCard(
                            onClick = {
                                currentIndex = index
                                InsightsTracker.recordItemClick("VideoPlayer")
                            },
                            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else null,
                            modifier = Modifier.width(220.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(
                                    imageVector = if (selected) Icons.Rounded.PlayArrow else Icons.Rounded.VideoLibrary,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                                )
                                Text(item.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    itemsIndexed(playlist, key = { _, item -> item.id }) { index, item ->
                        val selected = index == currentIndex
                        AdaptiveCard(
                            onClick = {
                                currentIndex = index
                                InsightsTracker.recordItemClick("VideoPlayer")
                            },
                            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (selected) Icons.Rounded.PlayArrow else Icons.Rounded.VideoLibrary,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(item.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private suspend fun fetchRemoteVideos(url: String): List<VideoItem> {
    val body = RemoteDataHelper.fetchText(url) ?: return emptyList()
    val array = RemoteDataHelper.extractJsonArray(body, "videos", "playlist", "items", "data") ?: return emptyList()
    val result = mutableListOf<VideoItem>()
    for (i in 0 until array.length()) {
        val o = array.optJSONObject(i) ?: continue
        val src = o.optString("url").ifBlank { o.optString("videoUrl") }.trim()
        if (src.isEmpty()) continue
        result.add(
            VideoItem(
                id = o.optString("id").ifBlank { "remote_vid_$i" },
                title = o.optString("title").trim().ifBlank { "Video ${i + 1}" },
                subtitle = o.optString("subtitle").ifBlank { o.optString("category") }.trim().ifBlank { "Remote MP4" },
                uriString = src
            )
        )
    }
    return result
}

private fun starterVideos(): List<VideoItem> = listOf(
    VideoItem(
        id = "v1",
        title = "Sample Nature Clip",
        subtitle = "Streaming MP4 · Demo",
        uriString = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4"
    ),
    VideoItem(
        id = "v2",
        title = "Big Buck Bunny (Preview)",
        subtitle = "Streaming MP4 · Demo",
        uriString = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4"
    )
)
