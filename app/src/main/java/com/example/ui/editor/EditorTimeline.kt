package com.example.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.MediaType
import com.example.model.TimelineClip
import com.example.model.TimelineTrack
import com.example.model.TrackType
import com.example.model.VyroProject
import com.example.ui.theme.LocalVyroPalette
import com.example.viewmodel.formatTimeMs
import java.io.File
import kotlin.math.abs

@Composable
fun MultitrackTimeline(
    project: VyroProject,
    playheadMs: Long,
    selectedClipId: String?,
    pxPerSecDp: Float,
    isPlaying: Boolean = false,
    onSeekMs: (Long) -> Unit,
    onSelectClip: (String, String) -> Unit,
    onMoveClip: (String, Long) -> Unit = { _, _ -> },
    onTrimClipEdges: (String, Long, Long, Long) -> Unit = { _, _, _, _ -> },
    onToggleTrackVisible: (String) -> Unit,
    onToggleTrackMuted: (String) -> Unit,
    onAddTrack: (TrackType) -> Unit = {},
    onAddMediaClicked: () -> Unit,
    onQuickAddForTrack: (TrackType) -> Unit = { onAddMediaClicked() },
    modifier: Modifier = Modifier
) {
    val palette = LocalVyroPalette.current
    val horizontalScroll = rememberScrollState()
    val verticalScroll = rememberScrollState()
    val density = LocalDensity.current
    var viewportWidthPx by remember { mutableStateOf(0) }
    var addTrackMenuOpen by remember { mutableStateOf(false) }

    val totalDurationMs = maxOf(project.totalDurationMs + 6000L, 24_000L)
    val totalWidthDp = ((totalDurationMs / 1000f) * pxPerSecDp).dp
    val playheadOffsetDp = ((playheadMs / 1000f) * pxPerSecDp).dp
    val gutterWidth = 44.dp

    val clipSnapTargetsMs = remember(project) {
        buildList {
            add(0L)
            project.tracks.forEach { t ->
                t.clips.forEach { c ->
                    add(c.startMs)
                    add(c.endMs)
                }
            }
        }.distinct()
    }
    val snapTargetsMs = remember(clipSnapTargetsMs, playheadMs) {
        clipSnapTargetsMs + playheadMs
    }
    val beatMarkers = remember(project) {
        project.tracks
            .flatMap { it.clips }
            .flatMap { clip -> clip.beatMarkersMs.map { it + clip.startMs } }
    }
    val tracksTotalHeightDp = remember(project.tracks) {
        project.tracks.sumOf { trackHeight(it.type).value.toInt() }.dp
    }

    // Keep playhead visible during playback
    LaunchedEffect(playheadMs, isPlaying, pxPerSecDp, viewportWidthPx) {
        if (isPlaying && viewportWidthPx > 0) {
            val playheadPx = with(density) { playheadOffsetDp.toPx() }
            val scrollX = horizontalScroll.value
            val margin = viewportWidthPx * 0.18f
            if (playheadPx > scrollX + viewportWidthPx - margin || playheadPx < scrollX) {
                horizontalScroll.scrollTo((playheadPx - viewportWidthPx * 0.25f).toInt().coerceAtLeast(0))
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.surface)
    ) {
        // Time Ruler
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .background(palette.background)
        ) {
            Box(
                modifier = Modifier
                    .width(gutterWidth)
                    .fillMaxHeight()
                    .border(0.5.dp, palette.border),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${project.beatBpm}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.primaryBright
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onSizeChanged { viewportWidthPx = it.width }
                    .horizontalScroll(horizontalScroll)
                    .pointerInput(pxPerSecDp, totalDurationMs) {
                        detectTapGestures { offset ->
                            val dpX = with(density) { offset.x.toDp().value }
                            val ms = ((dpX / pxPerSecDp) * 1000f).toLong().coerceIn(0L, totalDurationMs)
                            onSeekMs(ms)
                        }
                    }
                    .pointerInput(pxPerSecDp, totalDurationMs) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val dpX = with(density) { change.position.x.toDp().value }
                            val ms = ((dpX / pxPerSecDp) * 1000f).toLong().coerceIn(0L, totalDurationMs)
                            onSeekMs(ms)
                        }
                    }
            ) {
                Box(modifier = Modifier.width(totalWidthDp).fillMaxHeight()) {
                    val totalSecs = (totalDurationMs / 1000L).toInt()
                    val stepSec = if (pxPerSecDp < 40f) 10 else 5
                    for (s in 0..totalSecs step stepSec) {
                        val xDp = (s * pxPerSecDp).dp
                        Text(
                            text = String.format("%d:%02d", s / 60, s % 60),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                            modifier = Modifier.offset(x = xDp + 2.dp, y = 4.dp)
                        )
                    }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val pxPerMs = (pxPerSecDp.dp.toPx()) / 1000f
                        beatMarkers.forEach { bMs ->
                            val x = bMs * pxPerMs
                            if (x in 0f..size.width) {
                                drawCircle(
                                    color = palette.primaryBright.copy(alpha = 0.7f),
                                    radius = 3f,
                                    center = Offset(x, size.height - 5f)
                                )
                            }
                        }
                    }

                    // Playhead cap on ruler
                    Box(
                        modifier = Modifier
                            .offset(x = playheadOffsetDp - 5.dp, y = 16.dp)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
            }
        }

        // Scrollable Track Lanes
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(verticalScroll)
        ) {
            // Track Gutter (Visibility / Mute / Add Track)
            Column(
                modifier = Modifier
                    .width(gutterWidth)
                    .background(palette.background)
            ) {
                project.tracks.forEach { track ->
                    val h = trackHeight(track.type)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(h)
                            .border(0.5.dp, palette.border.copy(alpha = 0.4f)),
                        contentAlignment = Alignment.Center
                    ) {
                        when (track.type) {
                            TrackType.AUDIO -> {
                                IconButton(
                                    onClick = { onToggleTrackMuted(track.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (track.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = "Silenciar pista",
                                        tint = if (track.muted) palette.error else palette.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            else -> {
                                IconButton(
                                    onClick = { onToggleTrackVisible(track.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (track.visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                        contentDescription = "Alternar visibilidad",
                                        tint = if (track.visible) palette.textSecondary else palette.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        if (track.locked) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Bloqueada",
                                tint = palette.warning,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(2.dp)
                                    .size(10.dp)
                            )
                        }
                    }
                }

                // Add Track (+) button in gutter
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .border(0.5.dp, palette.border.copy(alpha = 0.4f))
                        .clickable { addTrackMenuOpen = true }
                        .testTag("timeline_add_track_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Añadir pista",
                        tint = palette.primaryBright,
                        modifier = Modifier.size(16.dp)
                    )
                    DropdownMenu(
                        expanded = addTrackMenuOpen,
                        onDismissRequest = { addTrackMenuOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("+ Pista de Audio") },
                            onClick = {
                                addTrackMenuOpen = false
                                onAddTrack(TrackType.AUDIO)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("+ Pista de Superposición") },
                            onClick = {
                                addTrackMenuOpen = false
                                onAddTrack(TrackType.OVERLAY)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("+ Pista de Texto") },
                            onClick = {
                                addTrackMenuOpen = false
                                onAddTrack(TrackType.TEXT)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("+ Pista de Efectos") },
                            onClick = {
                                addTrackMenuOpen = false
                                onAddTrack(TrackType.EFFECT)
                            }
                        )
                    }
                }
            }

            // Clips Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(horizontalScroll)
            ) {
                Box(modifier = Modifier.width(totalWidthDp)) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        project.tracks.forEach { track ->
                            TrackLaneRow(
                                track = track,
                                pxPerSecDp = pxPerSecDp,
                                selectedClipId = selectedClipId,
                                snapTargetsMs = snapTargetsMs,
                                onSelectClip = { clipId -> onSelectClip(track.id, clipId) },
                                onMoveClip = onMoveClip,
                                onTrimClipEdges = onTrimClipEdges,
                                onAddMediaClicked = onAddMediaClicked,
                                onQuickAddTrack = { onQuickAddForTrack(track.type) }
                            )
                        }
                    }

                    // Playhead vertical needle across all tracks
                    Box(
                        modifier = Modifier
                            .offset(x = playheadOffsetDp)
                            .width(2.dp)
                            .height(tracksTotalHeightDp)
                            .background(Color.White)
                    )
                }
            }
        }
    }
}

private fun trackHeight(type: TrackType): Dp = when (type) {
    TrackType.VIDEO -> 56.dp
    TrackType.AUDIO -> 44.dp
    TrackType.TEXT, TrackType.EFFECT -> 36.dp
    TrackType.OVERLAY -> 46.dp
}

private fun snapMs(candidateMs: Long, durationMs: Long, targets: List<Long>, thresholdMs: Long = 160L): Long {
    var best = candidateMs
    var minDelta = thresholdMs + 1L
    targets.forEach { target ->
        val dStart = abs(candidateMs - target)
        if (dStart < minDelta) {
            minDelta = dStart
            best = target
        }
        val dEnd = abs((candidateMs + durationMs) - target)
        if (dEnd < minDelta && target >= durationMs) {
            minDelta = dEnd
            best = target - durationMs
        }
    }
    return best.coerceAtLeast(0L)
}

@Composable
private fun TrackLaneRow(
    track: TimelineTrack,
    pxPerSecDp: Float,
    selectedClipId: String?,
    snapTargetsMs: List<Long>,
    onSelectClip: (String) -> Unit,
    onMoveClip: (String, Long) -> Unit,
    onTrimClipEdges: (String, Long, Long, Long) -> Unit,
    onAddMediaClicked: () -> Unit,
    onQuickAddTrack: () -> Unit
) {
    val palette = LocalVyroPalette.current
    val density = LocalDensity.current
    val h = trackHeight(track.type)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(h)
            .background(palette.background.copy(alpha = 0.55f))
            .border(0.5.dp, palette.border.copy(alpha = 0.35f)),
        contentAlignment = Alignment.CenterStart
    ) {
        if (track.clips.isEmpty() && track.type != TrackType.VIDEO) {
            val hintLabel = when (track.type) {
                TrackType.VIDEO -> "+ Añadir video"
                TrackType.AUDIO -> "+ Añadir audio / canción"
                TrackType.TEXT -> "+ Añadir texto"
                TrackType.OVERLAY -> "+ Añadir imagen / sticker"
                TrackType.EFFECT -> "+ Añadir efecto"
            }
            Row(
                modifier = Modifier
                    .padding(start = 10.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surfaceElevated.copy(alpha = 0.72f))
                    .border(0.75.dp, palette.border.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onQuickAddTrack)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = hintLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.primaryBright,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        track.clips.forEach { clip ->
            TimelineClipItem(
                clip = clip,
                track = track,
                laneHeight = h,
                pxPerSecDp = pxPerSecDp,
                isSelected = clip.id == selectedClipId,
                snapTargetsMs = snapTargetsMs,
                density = density,
                onSelect = { onSelectClip(clip.id) },
                onMoveClip = { newStart -> onMoveClip(clip.id, newStart) },
                onTrimClipEdges = { newStart, newTrimStart, newTrimEnd ->
                    onTrimClipEdges(clip.id, newStart, newTrimStart, newTrimEnd)
                }
            )
        }

        // Quick "+" Add Media button on primary video track
        if (track.type == TrackType.VIDEO) {
            val endMs = track.clips.maxOfOrNull { it.endMs } ?: 0L
            val plusX = ((endMs / 1000f) * pxPerSecDp).dp + 8.dp
            Box(
                modifier = Modifier
                    .offset(x = plusX)
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.primary)
                    .clickable(onClick = onAddMediaClicked)
                    .testTag("timeline_add_media_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Agregar medios",
                    tint = palette.onPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun TimelineClipItem(
    clip: TimelineClip,
    track: TimelineTrack,
    laneHeight: Dp,
    pxPerSecDp: Float,
    isSelected: Boolean,
    snapTargetsMs: List<Long>,
    density: androidx.compose.ui.unit.Density,
    onSelect: () -> Unit,
    onMoveClip: (Long) -> Unit,
    onTrimClipEdges: (Long, Long, Long) -> Unit
) {
    val palette = LocalVyroPalette.current
    val latestClip by rememberUpdatedState(clip)
    val latestPxPerSec by rememberUpdatedState(pxPerSecDp)
    val latestSnaps by rememberUpdatedState(snapTargetsMs)

    var isDraggingMove by remember(clip.id) { mutableStateOf(false) }
    var previewStartMs by remember(clip.id, clip.startMs) { mutableStateOf(clip.startMs) }
    var dragDeltaPx by remember(clip.id) { mutableFloatStateOf(0f) }

    val displayedStartMs = if (isDraggingMove) previewStartMs else clip.startMs
    val xDp = ((displayedStartMs / 1000f) * pxPerSecDp).dp
    val wDp = ((clip.durationMs / 1000f) * pxPerSecDp).dp.coerceAtLeast(36.dp)
    val baseColor = when (track.type) {
        TrackType.VIDEO -> palette.trackVideo
        TrackType.OVERLAY -> palette.trackOverlay
        TrackType.AUDIO -> palette.trackAudio
        TrackType.TEXT -> palette.trackText
        TrackType.EFFECT -> palette.trackEffect
    }

    Box(
        modifier = Modifier
            .offset(x = xDp)
            .width(wDp)
            .height(laneHeight - 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(baseColor)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) Color.White else palette.primaryBright.copy(alpha = 0.4f),
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onSelect)
            .pointerInput(clip.id, track.locked) {
                if (track.locked) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = {
                        onSelect()
                        isDraggingMove = true
                        dragDeltaPx = 0f
                        previewStartMs = latestClip.startMs
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragDeltaPx += dragAmount
                        val deltaDp = with(density) { dragDeltaPx.toDp().value }
                        val deltaMs = ((deltaDp / latestPxPerSec) * 1000f).toLong()
                        val rawStart = (latestClip.startMs + deltaMs).coerceAtLeast(0L)
                        val ownSnaps = latestSnaps.filter { it != latestClip.startMs && it != latestClip.endMs }
                        previewStartMs = snapMs(rawStart, latestClip.durationMs, ownSnaps)
                    },
                    onDragEnd = {
                        isDraggingMove = false
                        if (previewStartMs != latestClip.startMs) {
                            onMoveClip(previewStartMs)
                        }
                    },
                    onDragCancel = {
                        isDraggingMove = false
                    }
                )
            }
            .testTag("timeline_clip_${clip.id}"),
        contentAlignment = Alignment.CenterStart
    ) {
        when (clip.mediaType) {
            MediaType.VIDEO, MediaType.IMAGE -> {
                if (!clip.thumbnailPath.isNullOrBlank() && File(clip.thumbnailPath).exists()) {
                    AsyncImage(
                        model = File(clip.thumbnailPath),
                        contentDescription = clip.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.3f))
                        .padding(horizontal = if (isSelected) 12.dp else 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (isDraggingMove) formatTimeMs(previewStartMs) else clip.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                    if (clip.keyframes.isNotEmpty()) {
                        Text(
                            text = "◆ ${clip.keyframes.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.primaryBright,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.BottomStart)
                        )
                    }
                    if (clip.effects.isNotEmpty()) {
                        Text(
                            text = "FX ${clip.effects.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.align(Alignment.BottomEnd)
                        )
                    }
                }
            }

            MediaType.AUDIO -> {
                val samples = clip.waveformSamples
                Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 6.dp)) {
                    if (samples.isNotEmpty()) {
                        val step = size.width / samples.size.coerceAtLeast(1)
                        samples.forEachIndexed { idx, amp ->
                            val barH = (size.height * amp).coerceAtLeast(3f)
                            val x = idx * step
                            drawLine(
                                color = Color(0xFF38BDF8),
                                start = Offset(x, size.height / 2f - barH / 2f),
                                end = Offset(x, size.height / 2f + barH / 2f),
                                strokeWidth = (step * 0.6f).coerceIn(2f, 5f)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.padding(horizontal = if (isSelected) 12.dp else 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isDraggingMove) formatTimeMs(previewStartMs) else clip.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            MediaType.TEXT -> {
                Row(
                    modifier = Modifier.padding(horizontal = if (isSelected) 12.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.TextFields, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isDraggingMove) formatTimeMs(previewStartMs) else (clip.textConfig?.text ?: clip.name),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            MediaType.EFFECT_LAYER -> {
                Row(
                    modifier = Modifier.padding(horizontal = if (isSelected) 12.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isDraggingMove) formatTimeMs(previewStartMs) else clip.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Direct Left & Right Trim Handles when selected
        if (isSelected && !track.locked && wDp >= 44.dp) {
            var leftDragAcc by remember(clip.id) { mutableFloatStateOf(0f) }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(11.dp)
                    .fillMaxHeight()
                    .background(Color.White.copy(alpha = 0.92f))
                    .pointerInput(clip.id) {
                        detectHorizontalDragGestures(
                            onDragStart = { leftDragAcc = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                leftDragAcc += dragAmount
                            },
                            onDragEnd = {
                                val deltaDp = with(density) { leftDragAcc.toDp().value }
                                val deltaMs = ((deltaDp / latestPxPerSec) * 1000f).toLong()
                                val c = latestClip
                                val isMedia = c.mediaType == MediaType.VIDEO || c.mediaType == MediaType.AUDIO
                                if (isMedia) {
                                    val maxAdvance = (c.durationMs - 400L).coerceAtLeast(0L)
                                    val minRewind = -minOf(c.startMs, c.trimStartMs)
                                    val clampedDelta = deltaMs.coerceIn(minRewind, maxAdvance)
                                    val newStart = (c.startMs + clampedDelta).coerceAtLeast(0L)
                                    val mediaShift = (clampedDelta * c.speed).toLong()
                                    val newTrimStart = (c.trimStartMs + mediaShift).coerceIn(0L, c.trimEndMs - 300L)
                                    onTrimClipEdges(newStart, newTrimStart, c.trimEndMs)
                                } else {
                                    val clampedDelta = deltaMs.coerceIn(-c.startMs, c.durationMs - 400L)
                                    val newStart = (c.startMs + clampedDelta).coerceAtLeast(0L)
                                    val newDur = (c.durationMs - clampedDelta).coerceAtLeast(400L)
                                    onTrimClipEdges(newStart, 0L, newDur)
                                }
                            }
                        )
                    }
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(2.dp)
                        .height(14.dp)
                        .background(palette.background)
                )
            }

            var rightDragAcc by remember(clip.id) { mutableFloatStateOf(0f) }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(11.dp)
                    .fillMaxHeight()
                    .background(Color.White.copy(alpha = 0.92f))
                    .pointerInput(clip.id) {
                        detectHorizontalDragGestures(
                            onDragStart = { rightDragAcc = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                rightDragAcc += dragAmount
                            },
                            onDragEnd = {
                                val deltaDp = with(density) { rightDragAcc.toDp().value }
                                val deltaMs = ((deltaDp / latestPxPerSec) * 1000f).toLong()
                                val c = latestClip
                                val isMedia = c.mediaType == MediaType.VIDEO || c.mediaType == MediaType.AUDIO
                                if (isMedia) {
                                    val mediaDelta = (deltaMs * c.speed).toLong()
                                    val newTrimEnd = (c.trimEndMs + mediaDelta).coerceIn(
                                        c.trimStartMs + 400L,
                                        c.sourceDurationMs.coerceAtLeast(c.trimStartMs + 400L)
                                    )
                                    onTrimClipEdges(c.startMs, c.trimStartMs, newTrimEnd)
                                } else {
                                    val newDur = (c.durationMs + deltaMs).coerceIn(400L, 60_000L)
                                    onTrimClipEdges(c.startMs, 0L, newDur)
                                }
                            }
                        )
                    }
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(2.dp)
                        .height(14.dp)
                        .background(palette.background)
                )
            }
        }
    }
}
