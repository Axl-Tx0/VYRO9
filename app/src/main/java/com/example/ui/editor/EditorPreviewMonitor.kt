package com.example.ui.editor

import android.graphics.Bitmap
import android.net.Uri
import android.view.TextureView
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.media.EvaluatedClipVisualState
import com.example.media.KeyframeEvaluator
import com.example.media.MediaInspector
import com.example.media.VyroChromaKeyGlEffect
import com.example.model.ClipTransform
import com.example.model.MaskType
import com.example.model.MediaType
import com.example.model.PreviewQuality
import com.example.model.TextAnimationType
import com.example.model.TimelineClip
import com.example.model.TrackType
import com.example.model.VyroProject
import com.example.ui.theme.LocalVyroPalette
import com.example.ui.theme.LocalVyroStrings
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.VyroFontCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun EditorPreviewMonitor(
    project: VyroProject,
    playheadMs: Long,
    isPlaying: Boolean,
    showWatermark: Boolean = false,
    previewQuality: PreviewQuality = PreviewQuality.AUTO,
    videoProxyEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val palette = LocalVyroPalette.current
    val strings = LocalVyroStrings.current
    val context = LocalContext.current

    val sortedVideoTracks = remember(project) {
        project.tracks.filter { it.visible && it.type == TrackType.VIDEO }.sortedBy { it.orderIndex }
    }
    val sortedOverlayTracks = remember(project) {
        project.tracks.filter { it.visible && it.type == TrackType.OVERLAY }.sortedBy { it.orderIndex }
    }
    val activeAudioTrackList = remember(project) {
        project.tracks.filter { !it.muted && it.type == TrackType.AUDIO }
    }
    val visibleTextTracks = remember(project) {
        project.tracks.filter { it.visible && it.type == TrackType.TEXT }
    }
    val visibleEffectTracks = remember(project) {
        project.tracks.filter { it.visible && it.type == TrackType.EFFECT }
    }

    val activeBaseClip = remember(sortedVideoTracks, playheadMs) {
        sortedVideoTracks
            .flatMap { it.clips }
            .firstOrNull { playheadMs in it.startMs..it.endMs && (it.mediaType == MediaType.VIDEO || it.mediaType == MediaType.IMAGE) }
    }

    val activeOverlayClips = remember(sortedOverlayTracks, playheadMs) {
        sortedOverlayTracks
            .flatMap { it.clips }
            .filter { playheadMs in it.startMs..it.endMs && (it.mediaType == MediaType.VIDEO || it.mediaType == MediaType.IMAGE) }
    }

    val activeVideoOverlayClip = remember(activeOverlayClips) {
        activeOverlayClips.firstOrNull { it.mediaType == MediaType.VIDEO && it.mediaUri.isNotBlank() }
    }

    val activeAudioClips = remember(activeAudioTrackList, playheadMs) {
        activeAudioTrackList
            .flatMap { it.clips }
            .filter { !it.muted && playheadMs in it.startMs..it.endMs && it.mediaUri.isNotBlank() }
            .take(3)
    }

    val activeTextClips = remember(visibleTextTracks, playheadMs) {
        visibleTextTracks
            .flatMap { it.clips }
            .filter { playheadMs in it.startMs..it.endMs && it.textConfig != null }
    }

    val activeEffectLayerClips = remember(visibleEffectTracks, playheadMs) {
        visibleEffectTracks
            .flatMap { it.clips }
            .filter { playheadMs in it.startMs..it.endMs }
    }

    val baseTrackSelector = remember(context) { DefaultTrackSelector(context) }
    val overlayTrackSelector = remember(context) { DefaultTrackSelector(context) }

    LaunchedEffect(previewQuality, videoProxyEnabled) {
        val applyCaps: (DefaultTrackSelector) -> Unit = { selector ->
            val paramsBuilder = selector.buildUponParameters()
            when {
                previewQuality == PreviewQuality.LOW -> paramsBuilder.setMaxVideoSize(854, 480)
                previewQuality == PreviewQuality.AUTO && videoProxyEnabled -> paramsBuilder.setMaxVideoSize(1280, 720)
                else -> paramsBuilder.clearVideoSizeConstraints()
            }
            selector.setParameters(paramsBuilder)
        }
        applyCaps(baseTrackSelector)
        applyCaps(overlayTrackSelector)
    }

    val baseVideoPlayer = remember(context) {
        ExoPlayer.Builder(context)
            .setTrackSelector(baseTrackSelector)
            .build().apply {
                repeatMode = ExoPlayer.REPEAT_MODE_OFF
            }
    }

    val overlayVideoPlayer = remember(context) {
        ExoPlayer.Builder(context)
            .setTrackSelector(overlayTrackSelector)
            .build().apply {
                repeatMode = ExoPlayer.REPEAT_MODE_OFF
            }
    }

    // Pool of up to 3 simultaneous audio players for overlapping SFX/BGM tracks
    val audioPlayers = remember(context) {
        List(3) { ExoPlayer.Builder(context).build() }
    }

    var boundBaseVideoId by remember { mutableStateOf<String?>(null) }
    var boundOverlayVideoId by remember { mutableStateOf<String?>(null) }
    val boundAudioIds = remember { mutableStateListOf<String?>(null, null, null) }

    DisposableEffect(Unit) {
        onDispose {
            baseVideoPlayer.release()
            overlayVideoPlayer.release()
            audioPlayers.forEach { it.release() }
        }
    }

    // Sync Base Video ExoPlayer
    LaunchedEffect(
        activeBaseClip?.id,
        activeBaseClip?.mediaUri,
        activeBaseClip?.trimStartMs,
        activeBaseClip?.speed,
        activeBaseClip?.muted,
        activeBaseClip?.volume,
        activeBaseClip?.transform?.chromaKeyEnabled,
        activeBaseClip?.transform?.chromaTolerance
    ) {
        val clip = activeBaseClip
        if (clip != null && clip.mediaType == MediaType.VIDEO && clip.mediaUri.isNotBlank()) {
            val effects = if (clip.transform.chromaKeyEnabled) {
                listOf(VyroChromaKeyGlEffect(clip.transform.chromaTolerance))
            } else {
                emptyList()
            }
            baseVideoPlayer.setVideoEffects(effects)
            if (boundBaseVideoId != clip.id) {
                boundBaseVideoId = clip.id
                baseVideoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(clip.mediaUri)))
                baseVideoPlayer.prepare()
            }
            val localMs = ((playheadMs - clip.startMs) * clip.speed).toLong() + clip.trimStartMs
            baseVideoPlayer.seekTo(localMs.coerceAtLeast(0L))
            baseVideoPlayer.playbackParameters = PlaybackParameters(clip.speed.coerceIn(0.25f, 4f))
            baseVideoPlayer.volume = KeyframeEvaluator.evaluateAudioGainAt(clip, (playheadMs - clip.startMs).coerceAtLeast(0L))
            baseVideoPlayer.playWhenReady = isPlaying
        } else {
            boundBaseVideoId = null
            baseVideoPlayer.playWhenReady = false
        }
    }

    // Sync Overlay Video ExoPlayer
    LaunchedEffect(
        activeVideoOverlayClip?.id,
        activeVideoOverlayClip?.mediaUri,
        activeVideoOverlayClip?.trimStartMs,
        activeVideoOverlayClip?.speed,
        activeVideoOverlayClip?.muted,
        activeVideoOverlayClip?.volume,
        activeVideoOverlayClip?.transform?.chromaKeyEnabled,
        activeVideoOverlayClip?.transform?.chromaTolerance
    ) {
        val clip = activeVideoOverlayClip
        if (clip != null && clip.mediaType == MediaType.VIDEO && clip.mediaUri.isNotBlank()) {
            val effects = if (clip.transform.chromaKeyEnabled) {
                listOf(VyroChromaKeyGlEffect(clip.transform.chromaTolerance))
            } else {
                emptyList()
            }
            overlayVideoPlayer.setVideoEffects(effects)
            if (boundOverlayVideoId != clip.id) {
                boundOverlayVideoId = clip.id
                overlayVideoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(clip.mediaUri)))
                overlayVideoPlayer.prepare()
            }
            val localMs = ((playheadMs - clip.startMs) * clip.speed).toLong() + clip.trimStartMs
            overlayVideoPlayer.seekTo(localMs.coerceAtLeast(0L))
            overlayVideoPlayer.playbackParameters = PlaybackParameters(clip.speed.coerceIn(0.25f, 4f))
            overlayVideoPlayer.volume = KeyframeEvaluator.evaluateAudioGainAt(clip, (playheadMs - clip.startMs).coerceAtLeast(0L))
            overlayVideoPlayer.playWhenReady = isPlaying
        } else {
            boundOverlayVideoId = null
            overlayVideoPlayer.playWhenReady = false
        }
    }

    // Sync Simultaneous Audio ExoPlayers (up to 3 tracks)
    LaunchedEffect(activeAudioClips, isPlaying) {
        for (slot in 0 until 3) {
            val player = audioPlayers[slot]
            val aClip = activeAudioClips.getOrNull(slot)
            if (aClip != null) {
                if (boundAudioIds[slot] != aClip.id) {
                    boundAudioIds[slot] = aClip.id
                    player.setMediaItem(MediaItem.fromUri(Uri.parse(aClip.mediaUri)))
                    player.prepare()
                    val localMs = ((playheadMs - aClip.startMs) * aClip.speed).toLong() + aClip.trimStartMs
                    player.seekTo(localMs.coerceAtLeast(0L))
                }
                player.playbackParameters = PlaybackParameters(aClip.speed.coerceIn(0.25f, 4f))
                player.volume = KeyframeEvaluator.evaluateAudioGainAt(aClip, (playheadMs - aClip.startMs).coerceAtLeast(0L))
                player.playWhenReady = isPlaying
            } else {
                boundAudioIds[slot] = null
                player.playWhenReady = false
            }
        }
    }

    LaunchedEffect(isPlaying, activeBaseClip?.id, activeVideoOverlayClip?.id) {
        baseVideoPlayer.playWhenReady = isPlaying && activeBaseClip?.mediaType == MediaType.VIDEO
        overlayVideoPlayer.playWhenReady = isPlaying && activeVideoOverlayClip != null
    }

    // Continuous volume envelopes + paused scrubbing sync
    LaunchedEffect(playheadMs, isPlaying) {
        activeBaseClip?.let { clip ->
            if (clip.mediaType == MediaType.VIDEO && clip.mediaUri.isNotBlank()) {
                baseVideoPlayer.volume = KeyframeEvaluator.evaluateAudioGainAt(clip, (playheadMs - clip.startMs).coerceAtLeast(0L))
                if (!isPlaying) {
                    val target = ((playheadMs - clip.startMs) * clip.speed).toLong() + clip.trimStartMs
                    if (abs(baseVideoPlayer.currentPosition - target) > 80L) {
                        baseVideoPlayer.seekTo(target.coerceAtLeast(0L))
                    }
                }
            }
        }
        activeVideoOverlayClip?.let { clip ->
            overlayVideoPlayer.volume = KeyframeEvaluator.evaluateAudioGainAt(clip, (playheadMs - clip.startMs).coerceAtLeast(0L))
            if (!isPlaying) {
                val target = ((playheadMs - clip.startMs) * clip.speed).toLong() + clip.trimStartMs
                if (abs(overlayVideoPlayer.currentPosition - target) > 80L) {
                    overlayVideoPlayer.seekTo(target.coerceAtLeast(0L))
                }
            }
        }
        activeAudioClips.forEachIndexed { slot, aClip ->
            val player = audioPlayers.getOrNull(slot) ?: return@forEachIndexed
            player.volume = KeyframeEvaluator.evaluateAudioGainAt(aClip, (playheadMs - aClip.startMs).coerceAtLeast(0L))
            if (!isPlaying) {
                val target = ((playheadMs - aClip.startMs) * aClip.speed).toLong() + aClip.trimStartMs
                if (abs(player.currentPosition - target) > 90L) {
                    player.seekTo(target.coerceAtLeast(0L))
                }
            }
        }
    }

    val evaluatedState = remember(activeBaseClip, activeEffectLayerClips, playheadMs) {
        val base = activeBaseClip?.let { KeyframeEvaluator.evaluateAt(it, playheadMs) }
            ?: EvaluatedClipVisualState(0f, 0f, 1f, 0f, 1f, 1f)
        KeyframeEvaluator.mergeWithEffectLayers(base, activeEffectLayerClips, playheadMs)
    }

    val imageMaxPx = when {
        previewQuality == PreviewQuality.LOW -> 480
        previewQuality == PreviewQuality.AUTO && videoProxyEnabled -> 960
        else -> 1920
    }

    BoxWithConstraints(
        modifier = modifier
            .background(Color(0xFF030306))
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        val aspect = project.aspectRatio.ratioFloat
        val frameModifier = remember(maxWidth, maxHeight, aspect) {
            if (maxWidth / maxHeight.coerceAtLeast(1.dp) > aspect) {
                Modifier.fillMaxHeight().aspectRatio(aspect)
            } else {
                Modifier.fillMaxWidth().aspectRatio(aspect)
            }
        }

        val baseTransform = activeBaseClip?.transform ?: ClipTransform()
        val maskShape = remember(baseTransform) { shapeForMaskAndCrop(baseTransform) }

        Box(
            modifier = frameModifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black)
                .border(1.dp, palette.border.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (activeBaseClip == null && activeOverlayClips.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (project.totalClipCount == 0) {
                            strings.previewEmptyImportHint
                        } else {
                            "${strings.previewNoClipAt} ${com.example.viewmodel.formatTimeMs(playheadMs)}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                // 1. Base VIDEO / IMAGE layer
                activeBaseClip?.let { baseClip ->
                    VisualClipLayer(
                        clip = baseClip,
                        eval = evaluatedState,
                        player = if (baseClip.mediaType == MediaType.VIDEO) baseVideoPlayer else null,
                        imageMaxPx = imageMaxPx,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(maskShape)
                    )
                }

                // 2. Simultaneous OVERLAY clips (images, cutouts, stickers, or PIP video)
                activeOverlayClips.forEach { ovClip ->
                    val ovEval = remember(ovClip, playheadMs) { KeyframeEvaluator.evaluateAt(ovClip, playheadMs) }
                    val ovShape = remember(ovClip.transform) { shapeForMaskAndCrop(ovClip.transform) }
                    val ovPlayer = if (ovClip.id == activeVideoOverlayClip?.id) overlayVideoPlayer else null
                    VisualClipLayer(
                        clip = ovClip,
                        eval = ovEval,
                        player = ovPlayer,
                        imageMaxPx = imageMaxPx,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(ovShape)
                    )
                }

                // 3. Real-time Effect & Shader Overlays (synchronized 1:1 with VyroCompositionCanvasOverlay)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (evaluatedState.glowIntensity > 0.02f) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    palette.primaryBright.copy(alpha = 0.28f * evaluatedState.glowIntensity),
                                    Color.Transparent
                                )
                            )
                        )
                    }
                    if (evaluatedState.halationIntensity > 0.02f) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFFF6E40).copy(alpha = 0.22f * evaluatedState.halationIntensity),
                                    Color(0xFFFF4020).copy(alpha = 0.16f * evaluatedState.halationIntensity),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.5f, size.height * 0.45f),
                                radius = size.maxDimension * 0.7f
                            )
                        )
                    }
                    if (evaluatedState.duotoneIntensity > 0.02f) {
                        val (cStart, cEnd) = when {
                            evaluatedState.duotonePaletteParam < 0.33f -> Color(0xFF00E5FF) to Color(0xFFEC4899)
                            evaluatedState.duotonePaletteParam < 0.66f -> Color(0xFFF59E0B) to Color(0xFF7C3AED)
                            else -> Color(0xFF10B981) to Color(0xFF1E3A8A)
                        }
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    cStart.copy(alpha = 0.36f * evaluatedState.duotoneIntensity),
                                    cEnd.copy(alpha = 0.38f * evaluatedState.duotoneIntensity)
                                )
                            )
                        )
                    }
                    if (evaluatedState.thermalIntensity > 0.02f) {
                        val a = 0.34f * evaluatedState.thermalIntensity
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF1D4ED8).copy(alpha = a),
                                    Color(0xFFC026D3).copy(alpha = a),
                                    Color(0xFFF97316).copy(alpha = a),
                                    Color(0xFFFACC15).copy(alpha = a)
                                ),
                                start = Offset(0f, size.height),
                                end = Offset(size.width, 0f)
                            )
                        )
                    }
                    if (abs(evaluatedState.colorWarmth) > 0.05f && activeBaseClip?.mediaType == MediaType.VIDEO) {
                        val warmColor = if (evaluatedState.colorWarmth > 0f) Color(0xFFFF9800) else Color(0xFF38BDF8)
                        drawRect(color = warmColor.copy(alpha = abs(evaluatedState.colorWarmth) * 0.14f))
                    }
                    if (evaluatedState.lightLeakIntensity > 0.02f) {
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFFFF7A18).copy(alpha = 0.42f * evaluatedState.lightLeakIntensity),
                                    Color(0xFFAF002D).copy(alpha = 0.18f * evaluatedState.lightLeakIntensity),
                                    Color.Transparent
                                ),
                                start = Offset.Zero,
                                end = Offset(size.width * 0.7f, size.height * 0.6f)
                            )
                        )
                    }
                    if (evaluatedState.prismRaysIntensity > 0.02f) {
                        val a = 0.28f * evaluatedState.prismRaysIntensity
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0xFFF43F5E).copy(alpha = a),
                                    Color(0xFFFACC15).copy(alpha = a),
                                    Color(0xFF38BDF8).copy(alpha = a),
                                    Color.Transparent
                                )
                            )
                        )
                    }
                    if (evaluatedState.lensFlareIntensity > 0.02f) {
                        val center = Offset(size.width * 0.76f, size.height * 0.24f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.75f * evaluatedState.lensFlareIntensity),
                                    palette.primaryBright.copy(alpha = 0.35f * evaluatedState.lensFlareIntensity),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = size.minDimension * 0.45f
                            ),
                            center = center,
                            radius = size.minDimension * 0.45f
                        )
                    }
                    if (evaluatedState.rgbSplitIntensity > 0.02f || evaluatedState.glitchOffsetPx > 1f) {
                        val bandH = size.height * 0.06f
                        val yPos = ((playheadMs / 70L) % 9) * (size.height / 9f)
                        drawRect(
                            color = Color(0xFF00FFFF).copy(alpha = 0.25f * maxOf(evaluatedState.rgbSplitIntensity, 0.4f)),
                            topLeft = Offset(-evaluatedState.glitchOffsetPx * 0.5f, yPos),
                            size = Size(size.width, bandH)
                        )
                        drawRect(
                            color = Color(0xFFFF0055).copy(alpha = 0.25f * maxOf(evaluatedState.rgbSplitIntensity, 0.4f)),
                            topLeft = Offset(evaluatedState.glitchOffsetPx * 0.5f, yPos + bandH * 0.4f),
                            size = Size(size.width, bandH * 0.7f)
                        )
                    }
                    if (evaluatedState.sparkleIntensity > 0.02f) {
                        val count = (12 * evaluatedState.sparkleIntensity).toInt().coerceAtLeast(2)
                        for (i in 0 until count) {
                            val sx = ((i * 137 + playheadMs / 120) % 100) / 100f * size.width
                            val sy = ((i * 251 + playheadMs / 180) % 100) / 100f * size.height
                            drawCircle(
                                color = Color.White.copy(alpha = 0.7f * evaluatedState.sparkleIntensity),
                                radius = 3.5f,
                                center = Offset(sx, sy)
                            )
                        }
                    }
                    if (evaluatedState.rainIntensity > 0.02f) {
                        val drops = (26 * evaluatedState.rainIntensity).toInt().coerceAtLeast(8)
                        val rainColor = Color(0xFFD2EBFF).copy(alpha = 0.42f * evaluatedState.rainIntensity)
                        val tick = playheadMs / 16L
                        for (i in 0 until drops) {
                            val rx = ((i * 193 + tick * 7) % 1000) / 1000f * size.width
                            val ry = ((i * 317 + tick * 23) % 1000) / 1000f * size.height
                            drawLine(
                                color = rainColor,
                                start = Offset(rx, ry),
                                end = Offset(rx - size.width * 0.015f, ry + size.height * 0.055f),
                                strokeWidth = 2f
                            )
                        }
                    }
                    if (evaluatedState.snowIntensity > 0.02f) {
                        val flakes = (24 * evaluatedState.snowIntensity).toInt().coerceAtLeast(8)
                        val snowColor = Color.White.copy(alpha = 0.78f * evaluatedState.snowIntensity)
                        val tick = playheadMs / 30L
                        for (i in 0 until flakes) {
                            val sx = ((i * 223 + tick * 3) % 1000) / 1000f * size.width
                            val sy = ((i * 409 + tick * 7) % 1000) / 1000f * size.height
                            drawCircle(
                                color = snowColor,
                                radius = if (i % 3 == 0) 4.2f else 2.5f,
                                center = Offset(sx, sy)
                            )
                        }
                    }
                    if (evaluatedState.auroraIntensity > 0.02f) {
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF22D3EE).copy(alpha = 0.28f * evaluatedState.auroraIntensity),
                                    Color(0xFFA855F7).copy(alpha = 0.24f * evaluatedState.auroraIntensity),
                                    Color(0xFF34D399).copy(alpha = 0.22f * evaluatedState.auroraIntensity)
                                ),
                                start = Offset(0f, size.height * 0.2f),
                                end = Offset(size.width, size.height * 0.85f)
                            )
                        )
                    }
                    if (evaluatedState.vhsIntensity > 0.02f || evaluatedState.crtScanlinesIntensity > 0.02f) {
                        val scanAlpha = maxOf(evaluatedState.vhsIntensity * 0.35f, evaluatedState.crtScanlinesIntensity * 0.42f)
                        val lineStep = if (evaluatedState.crtScanlinesIntensity > evaluatedState.vhsIntensity) 6f else 8f
                        var y = ((playheadMs / 30L) % 8).toFloat()
                        while (y < size.height) {
                            drawLine(
                                color = Color.Black.copy(alpha = scanAlpha),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 2f
                            )
                            y += lineStep
                        }
                    }
                    if (evaluatedState.oldFilmIntensity > 0.02f) {
                        val flickerAlpha = if (((playheadMs / 85L) % 5L) == 0L) 0.14f else 0.03f
                        drawRect(color = Color(0xFFFFF4D6).copy(alpha = flickerAlpha * evaluatedState.oldFilmIntensity))
                        val scratchCount = (3 * evaluatedState.oldFilmIntensity).toInt().coerceAtLeast(1)
                        val scratchColor = Color.White.copy(alpha = 0.35f * evaluatedState.oldFilmIntensity)
                        for (s in 0 until scratchCount) {
                            val sx = ((s * 331 + (playheadMs / 90L) * 73) % 100) / 100f * size.width
                            drawLine(scratchColor, Offset(sx, 0f), Offset(sx, size.height), strokeWidth = 1.5f)
                        }
                    }
                    if (evaluatedState.pixelateIntensity > 0.02f) {
                        val cell = 16f + 22f * evaluatedState.pixelateIntensity
                        var x = 0f
                        while (x < size.width) {
                            drawLine(
                                color = Color.Black.copy(alpha = 0.14f * evaluatedState.pixelateIntensity),
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = 1f
                            )
                            x += cell
                        }
                        var y = 0f
                        while (y < size.height) {
                            drawLine(
                                color = Color.Black.copy(alpha = 0.14f * evaluatedState.pixelateIntensity),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1f
                            )
                            y += cell
                        }
                    }
                    if (evaluatedState.grainIntensity > 0.02f) {
                        val dots = (90 * evaluatedState.grainIntensity).toInt().coerceAtLeast(15)
                        val dotColor = Color.White.copy(alpha = 0.20f * evaluatedState.grainIntensity)
                        for (i in 0 until dots) {
                            val gx = ((i * 313 + playheadMs * 17) % 1000) / 1000f * size.width
                            val gy = ((i * 577 + playheadMs * 29) % 1000) / 1000f * size.height
                            drawRect(dotColor, topLeft = Offset(gx, gy), size = Size(2.5f, 2.5f))
                        }
                    }
                    if (evaluatedState.sepiaNoirIntensity > 0.02f) {
                        drawRect(
                            color = Color(0xFF704214).copy(alpha = 0.28f * evaluatedState.sepiaNoirIntensity)
                        )
                    }
                    if (evaluatedState.negativeInvert > 0.02f) {
                        drawRect(
                            color = Color(0xFF00E5FF).copy(alpha = 0.25f * evaluatedState.negativeInvert)
                        )
                    }
                    if (evaluatedState.neonEdgeIntensity > 0.02f) {
                        drawRect(
                            color = palette.primaryBright.copy(alpha = 0.85f * evaluatedState.neonEdgeIntensity),
                            style = Stroke(width = 8f * evaluatedState.neonEdgeIntensity + 2f)
                        )
                    }
                    if (evaluatedState.lightSweepProgress in 0f..1f) {
                        val sweepX = (evaluatedState.lightSweepProgress * 1.4f - 0.2f) * size.width
                        val sweepW = size.width * 0.26f
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.72f),
                                    palette.primaryBright.copy(alpha = 0.42f),
                                    Color.Transparent
                                ),
                                start = Offset(sweepX - sweepW, 0f),
                                end = Offset(sweepX + sweepW, size.height)
                            )
                        )
                    }
                    if (evaluatedState.vignetteIntensity > 0.02f) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.82f * evaluatedState.vignetteIntensity)
                                ),
                                radius = size.maxDimension * 0.72f
                            )
                        )
                    }
                    if (evaluatedState.flashAlpha > 0.02f) {
                        drawRect(color = Color.White.copy(alpha = evaluatedState.flashAlpha))
                    }
                    if (evaluatedState.wipeHorizontalProgress < 0.999f) {
                        val openW = size.width * evaluatedState.wipeHorizontalProgress.coerceIn(0f, 1f)
                        val margin = (size.width - openW) / 2f
                        if (margin > 0.5f) {
                            drawRect(Color.Black, topLeft = Offset.Zero, size = Size(margin, size.height))
                            drawRect(Color.Black, topLeft = Offset(size.width - margin, 0f), size = Size(margin, size.height))
                        }
                    }
                    if (evaluatedState.wipeCircleProgress < 0.999f) {
                        val maxRadius = hypot((size.width / 2f).toDouble(), (size.height / 2f).toDouble()).toFloat()
                        val radius = (maxRadius * evaluatedState.wipeCircleProgress.coerceIn(0f, 1f)).coerceAtLeast(1f)
                        val irisPath = Path().apply {
                            fillType = PathFillType.EvenOdd
                            addRect(Rect(0f, 0f, size.width, size.height))
                            addOval(
                                Rect(
                                    size.width / 2f - radius,
                                    size.height / 2f - radius,
                                    size.width / 2f + radius,
                                    size.height / 2f + radius
                                )
                            )
                        }
                        drawPath(irisPath, Color.Black)
                    }
                    val baseMask = activeBaseClip?.transform?.maskType ?: MaskType.NONE
                    if (baseMask == MaskType.CINEMA_BARS || baseMask == MaskType.SPLIT_H || evaluatedState.letterboxAmount > 0.05f) {
                        val barFactor = when {
                            baseMask == MaskType.SPLIT_H -> 0.22f
                            baseMask == MaskType.CINEMA_BARS -> 0.12f
                            else -> 0.13f * evaluatedState.letterboxAmount.coerceIn(0f, 1f)
                        }
                        val barH = size.height * barFactor
                        drawRect(Color.Black, topLeft = Offset.Zero, size = Size(size.width, barH))
                        drawRect(Color.Black, topLeft = Offset(0f, size.height - barH), size = Size(size.width, barH))
                    }
                }
            }

            // Text Overlays
            activeTextClips.forEach { tClip ->
                val tc = tClip.textConfig ?: return@forEach
                val localMs = (playheadMs - tClip.startMs).coerceAtLeast(0L)
                val animProgress = (localMs / 450f).coerceIn(0f, 1f)
                val fontFam = remember(tc.fontFamilyId) {
                    VyroFontCatalog.resolveComposeFontFamily(tc.fontFamilyId)
                }
                val textAlpha = when (tc.animIn) {
                    TextAnimationType.FADE -> animProgress
                    else -> tClip.transform.opacity
                }
                val yShift = when (tc.animIn) {
                    TextAnimationType.SLIDE_UP -> ((1f - animProgress) * 32).roundToInt()
                    else -> 0
                }
                val scaleAnim = when (tc.animIn) {
                    TextAnimationType.POP -> 0.65f + 0.35f * animProgress
                    else -> 1f
                }
                val baseText = if (tc.uppercase) tc.text.uppercase() else tc.text
                val shownText = if (tc.animIn == TextAnimationType.TYPEWRITER && localMs < 1400L) {
                    val chars = (baseText.length * (localMs / 1400f)).toInt().coerceIn(1, baseText.length)
                    baseText.take(chars)
                } else baseText

                val bgAlpha = android.graphics.Color.alpha(tc.bgColorHex.toInt())
                val pillModifier = if (bgAlpha > 0) {
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(tc.bgColorHex))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                } else {
                    Modifier.padding(horizontal = 12.dp)
                }

                Text(
                    text = shownText,
                    style = TextStyle(
                        fontFamily = fontFam,
                        fontWeight = FontWeight.Bold,
                        fontSize = (tc.fontSizeSp * 0.75f).sp,
                        letterSpacing = tc.letterSpacingSp.sp,
                        color = Color(tc.colorHex),
                        shadow = if (tc.hasShadow) {
                            Shadow(
                                color = Color(tc.outlineColorHex),
                                offset = Offset(2f, 2f),
                                blurRadius = tc.outlineWidth * 2f
                            )
                        } else null
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset {
                            IntOffset(
                                (tClip.transform.posX * 140).roundToInt(),
                                (tClip.transform.posY * 140).roundToInt() + yShift
                            )
                        }
                        .graphicsLayer {
                            scaleX = scaleAnim * tClip.transform.scale
                            scaleY = scaleAnim * tClip.transform.scale
                            rotationZ = tClip.transform.rotationDeg
                        }
                        .alpha(textAlpha)
                        .then(pillModifier)
                )
            }

            // VYRO9 Watermark (bottom-left) for Free users; omitted for Pro & Admin
            if (showWatermark) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.42f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "VYRO9",
                        style = TextStyle(
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            letterSpacing = 1.4.sp,
                            color = Color.White.copy(alpha = 0.88f),
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.85f),
                                offset = Offset(1f, 1f),
                                blurRadius = 4f
                            )
                        )
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VisualClipLayer(
    clip: TimelineClip,
    eval: EvaluatedClipVisualState,
    player: ExoPlayer?,
    imageMaxPx: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val transformMod = modifier
        .graphicsLayer {
            val totalScale = eval.scale * eval.zoom
            scaleX = totalScale * (if (eval.mirrorX) -1f else 1f)
            scaleY = totalScale * (if (eval.mirrorY) -1f else 1f)
            rotationZ = eval.rotationDeg
            alpha = eval.opacity
            translationX = eval.posX * size.width * 0.45f + eval.shakeX + eval.glitchOffsetPx * 0.4f
            translationY = eval.posY * size.height * 0.45f + eval.shakeY
        }
        .let { m ->
            if (eval.blurRadius > 0.5f) {
                m.blur(eval.blurRadius.coerceAtMost(24f).dp)
            } else m
        }

    if (clip.mediaType == MediaType.VIDEO && player != null) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    isOpaque = !clip.transform.chromaKeyEnabled
                    player.setVideoTextureView(this)
                }
            },
            update = { tv ->
                tv.isOpaque = !clip.transform.chromaKeyEnabled
                player.setVideoTextureView(tv)
            },
            modifier = transformMod
        )
    } else if (clip.mediaType == MediaType.IMAGE) {
        val colorMatrix = remember(eval.colorSaturation, eval.colorContrast, eval.colorWarmth) {
            ColorMatrix().apply {
                setToSaturation(eval.colorSaturation)
                val c = eval.colorContrast
                val t = (-0.5f * c + 0.5f) * 255f
                val warmShift = eval.colorWarmth * 0.18f
                val contrastWarmth = ColorMatrix(
                    floatArrayOf(
                        c * (1f + warmShift), 0f, 0f, 0f, t,
                        0f, c, 0f, 0f, t,
                        0f, 0f, c * (1f - warmShift), 0f, t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                timesAssign(contrastWarmth)
            }
        }
        if (clip.transform.chromaKeyEnabled) {
            val keyedBitmap by produceState<Bitmap?>(
                initialValue = null,
                clip.id,
                clip.mediaUri,
                clip.transform.chromaTolerance,
                imageMaxPx
            ) {
                value = withContext(Dispatchers.IO) {
                    val raw = MediaInspector.loadBitmapFromClip(context, clip, imageMaxPx) ?: return@withContext null
                    MediaInspector.applyChromaKeyToBitmap(raw, clip.transform.chromaTolerance)
                }
            }
            val bmp = keyedBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = clip.name,
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.colorMatrix(colorMatrix),
                    modifier = transformMod
                )
            }
        } else {
            val dataModel: Any = clip.mediaUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                ?: clip.thumbnailPath?.let { File(it) }
                ?: ""
            val imageRequest = remember(dataModel, imageMaxPx) {
                ImageRequest.Builder(context)
                    .data(dataModel)
                    .size(imageMaxPx)
                    .build()
            }
            AsyncImage(
                model = imageRequest,
                contentDescription = clip.name,
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.colorMatrix(colorMatrix),
                modifier = transformMod
            )
        }
    }
}

private fun shapeForMaskAndCrop(tf: ClipTransform) = when {
    tf.maskType == MaskType.CIRCLE -> CircleShape
    tf.maskType == MaskType.RECTANGLE -> RoundedCornerShape(16.dp)
    tf.maskType == MaskType.SPLIT_H ||
        tf.cropLeft > 0.005f || tf.cropTop > 0.005f ||
        tf.cropRight < 0.995f || tf.cropBottom < 0.995f -> {
        GenericShape { size, _ ->
            val l = (tf.cropLeft.coerceIn(0f, 0.85f) * size.width)
            val r = (tf.cropRight.coerceIn((tf.cropLeft + 0.1f).coerceAtMost(0.95f), 1f) * size.width)
            val topFrac = if (tf.maskType == MaskType.SPLIT_H) maxOf(tf.cropTop, 0.22f) else tf.cropTop
            val bottomFrac = if (tf.maskType == MaskType.SPLIT_H) minOf(tf.cropBottom, 0.78f) else tf.cropBottom
            val t = topFrac.coerceIn(0f, 0.85f) * size.height
            val b = bottomFrac.coerceIn((topFrac + 0.1f).coerceAtMost(0.95f), 1f) * size.height
            addRect(Rect(l, t, r, b))
        }
    }
    else -> RectangleShape
}
