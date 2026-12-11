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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import java.io.File

@Composable
fun MultitrackTimeline(
    project: VyroProject,
    playheadMs: Long,
    selectedClipId: String?,
    pxPerSecDp: Float,
    onSeekMs: (Long) -> Unit,
    onSelectClip: (String, String) -> Unit,
    onToggleTrackVisible: (String) -> Unit,
    onToggleTrackMuted: (String) -> Unit,
    onAddMediaClicked: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVyroPalette.current
    val horizontalScroll = rememberScrollState()
    val verticalScroll = rememberScrollState()
    val density = LocalDensity.current

    val totalDurationMs = maxOf(project.totalDurationMs + 6000L, 24_000L)
    val totalWidthDp = ((totalDurationMs / 1000f) * pxPerSecDp).dp
    val playheadOffsetDp = ((playheadMs / 1000f) * pxPerSecDp).dp
    val gutterWidth = 44.dp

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
                    // Beat markers from audio track
                    val beatMarkers = project.tracks
                        .flatMap { it.clips }
                        .flatMap { clip -> clip.beatMarkersMs.map { it + clip.startMs } }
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
                            .offset(x = playheadOffsetDp - 5.dp)
                            .size(width = 10.dp, height = 28.dp),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                }
            }
        }

        // Multitrack Lanes + Vertical Playhead Line
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(verticalScroll)
            ) {
                // Left track visibility/mute gutter
                Column(
                    modifier = Modifier
                        .width(gutterWidth)
                        .background(palette.surface)
                ) {
                    project.tracks.forEach { track ->
                        val rowHeight = trackHeight(track.type)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(rowHeight)
                                .border(0.5.dp, palette.border.copy(alpha = 0.4f)),
                            contentAlignment = Alignment.Center
                        ) {
                            IconButton(
                                onClick = {
                                    if (track.type == TrackType.AUDIO) onToggleTrackMuted(track.id)
                                    else onToggleTrackVisible(track.id)
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                val icon = when {
                                    track.locked -> Icons.Filled.Lock
                                    track.type == TrackType.AUDIO -> if (track.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp
                                    else -> if (track.visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff
                                }
                                Icon(
                                    imageVector = icon,
                                    contentDescription = track.name,
                                    tint = if (track.visible && !track.muted) palette.textSecondary else palette.textMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Scrollable horizontal track area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(horizontalScroll)
                ) {
                    Column(modifier = Modifier.width(totalWidthDp)) {
                        project.tracks.forEach { track ->
                            TrackLaneRow(
                                track = track,
                                pxPerSecDp = pxPerSecDp,
                                selectedClipId = selectedClipId,
                                onSelectClip = { clipId -> onSelectClip(track.id, clipId) },
                                onAddMediaClicked = onAddMediaClicked
                            )
                        }
                    }

                    // Playhead vertical needle across all tracks
                    Box(
                        modifier = Modifier
                            .offset(x = playheadOffsetDp)
                            .width(2.dp)
                            .height(project.tracks.sumOf { trackHeight(it.type).value.toInt() }.dp)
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

@Composable
private fun TrackLaneRow(
    track: TimelineTrack,
    pxPerSecDp: Float,
    selectedClipId: String?,
    onSelectClip: (String) -> Unit,
    onAddMediaClicked: () -> Unit
) {
    val palette = LocalVyroPalette.current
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
            Text(
                text = track.name,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted.copy(alpha = 0.6f),
                modifier = Modifier.padding(start = 10.dp)
            )
        }

        track.clips.forEach { clip ->
            val xDp = ((clip.startMs / 1000f) * pxPerSecDp).dp
            val wDp = ((clip.durationMs / 1000f) * pxPerSecDp).dp.coerceAtLeast(36.dp)
            val isSelected = clip.id == selectedClipId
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
                    .height(h - 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(baseColor)
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) Color.White else palette.primaryBright.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable { onSelectClip(clip.id) }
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
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = clip.name,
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
                            modifier = Modifier.padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = clip.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    MediaType.TEXT -> {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.TextFields, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = clip.textConfig?.text ?: clip.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    MediaType.EFFECT_LAYER -> {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = clip.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Quick "+" Add Media button on primary video track matching reference screenshot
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
