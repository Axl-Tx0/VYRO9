package com.example.ui.editor

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AspectRatioPreset
import com.example.model.TrackType
import com.example.ui.theme.LocalVyroPalette
import com.example.ui.theme.LocalVyroStrings
import com.example.viewmodel.VyroStudioViewModel
import com.example.viewmodel.formatTimeMs
import kotlinx.coroutines.delay

@Composable
fun EditorScreen(
    viewModel: VyroStudioViewModel,
    widthSizeClass: WindowWidthSizeClass,
    onExitEditor: () -> Unit,
    onOpenExport: () -> Unit
) {
    val palette = LocalVyroPalette.current
    val strings = LocalVyroStrings.current

    val project by viewModel.activeProject.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedTrackId by viewModel.selectedTrackId.collectAsStateWithLifecycle()
    val selectedClipId by viewModel.selectedClipId.collectAsStateWithLifecycle()
    val playheadMs by viewModel.playheadMs.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val timelineZoom by viewModel.timelineZoom.collectAsStateWithLifecycle()
    val clipboardClip by viewModel.clipboardClip.collectAsStateWithLifecycle()
    val isMediaBusy by viewModel.isMediaBusy.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val userRole by viewModel.userRole.collectAsStateWithLifecycle()
    val missingMediaClipIds by viewModel.missingMediaClipIds.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf(EditorToolTab.EDIT) }
    var inspectorExpanded by remember { mutableStateOf(false) }
    var showMediaImport by remember { mutableStateOf(false) }
    var showEffectsGallery by remember { mutableStateOf(false) }
    var isFullscreenPreview by remember { mutableStateOf(false) }
    var aspectMenuOpen by remember { mutableStateOf(false) }
    var pendingRelinkClipId by remember { mutableStateOf<String?>(null) }

    val relinkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val cid = pendingRelinkClipId
        pendingRelinkClipId = null
        if (uri != null && cid != null) {
            viewModel.relinkClipMedia(cid, uri)
        }
    }

    val quickVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        uris.forEach { uri -> viewModel.importVisualMedia(uri, isImage = false, targetTrackType = TrackType.VIDEO) }
    }

    val quickImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        uris.forEach { uri -> viewModel.importVisualMedia(uri, isImage = true, targetTrackType = TrackType.VIDEO) }
    }

    val quickOverlayPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        uris.forEach { uri -> viewModel.importVisualMedia(uri, isImage = true, targetTrackType = TrackType.OVERLAY) }
    }

    val quickAudioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importAudioMedia(uri)
        }
    }

    val handleQuickAddForTrack: (TrackType) -> Unit = { trackType ->
        when (trackType) {
            TrackType.VIDEO -> quickVideoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
            )
            TrackType.OVERLAY -> quickOverlayPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
            TrackType.AUDIO -> quickAudioPicker.launch(arrayOf("audio/*"))
            TrackType.TEXT -> {
                activeTab = EditorToolTab.TEXT
                inspectorExpanded = true
            }
            TrackType.EFFECT -> showEffectsGallery = true
        }
    }

    val showWatermark = !userRole.isPro

    BackHandler {
        if (isFullscreenPreview) {
            isFullscreenPreview = false
        } else if (inspectorExpanded && widthSizeClass == WindowWidthSizeClass.Compact) {
            inspectorExpanded = false
        } else {
            viewModel.setPlaying(false)
            viewModel.saveCurrentProject(silent = true)
            onExitEditor()
        }
    }

    // Real-time timeline playback loop
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            val endLimit = project.totalDurationMs.coerceAtLeast(1000L)
            while (true) {
                delay(33L)
                val next = viewModel.playheadMs.value + 33L
                if (next >= endLimit) {
                    viewModel.setPlayhead(0L)
                    viewModel.setPlaying(false)
                    break
                } else {
                    viewModel.setPlayhead(next)
                }
            }
        }
    }

    val selectedTrack = remember(project, selectedTrackId) {
        project.tracks.firstOrNull { it.id == selectedTrackId }
    }
    val selectedClip = remember(project, selectedClipId) {
        project.tracks.flatMap { it.clips }.firstOrNull { it.id == selectedClipId }
    }

    val isDesktopWide = widthSizeClass != WindowWidthSizeClass.Compact

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding()
    ) {
        // Top Studio Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        viewModel.setPlaying(false)
                        viewModel.saveCurrentProject(silent = true)
                        onExitEditor()
                    },
                    modifier = Modifier.testTag("editor_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver",
                        tint = palette.textPrimary
                    )
                }

                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                Spacer(Modifier.width(8.dp))

                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surfaceElevated)
                            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                            .clickable { aspectMenuOpen = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = project.aspectRatio.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textPrimary
                        )
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Relación de aspecto",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = aspectMenuOpen,
                        onDismissRequest = { aspectMenuOpen = false }
                    ) {
                        AspectRatioPreset.entries.forEach { ratio ->
                            DropdownMenuItem(
                                text = { Text(ratio.label) },
                                onClick = {
                                    aspectMenuOpen = false
                                    viewModel.setAspectRatio(ratio)
                                }
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { viewModel.saveCurrentProject(silent = false) },
                    modifier = Modifier.testTag("editor_save_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Save,
                        contentDescription = "Guardar proyecto",
                        tint = palette.textSecondary
                    )
                }
                Button(
                    onClick = {
                        viewModel.setPlaying(false)
                        onOpenExport()
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = palette.onPrimary
                    ),
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("editor_export_button")
                ) {
                    Text(
                        text = strings.exportLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (isMediaBusy) {
            LinearProgressIndicator(
                color = palette.primaryBright,
                trackColor = palette.surface,
                modifier = Modifier.fillMaxWidth().height(3.dp)
            )
        }

        if (missingMediaClipIds.isNotEmpty() && !isFullscreenPreview) {
            val targetRelinkId = selectedClip?.id?.takeIf { it in missingMediaClipIds }
                ?: missingMediaClipIds.first()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.warning.copy(alpha = 0.16f))
                    .border(0.5.dp, palette.warning.copy(alpha = 0.6f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${strings.missingMediaBanner} (${missingMediaClipIds.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.warning,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = strings.replaceFile,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.primaryBright,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surfaceCard)
                        .border(1.dp, palette.primaryBright.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .clickable {
                            pendingRelinkClipId = targetRelinkId
                            relinkLauncher.launch(arrayOf("video/*", "image/*", "audio/*", "*/*"))
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .testTag("editor_relink_missing_button")
                )
            }
        }

        if (isFullscreenPreview) {
            EditorPreviewMonitor(
                project = project,
                playheadMs = playheadMs,
                isPlaying = isPlaying,
                showWatermark = showWatermark,
                previewQuality = settings.previewQuality,
                videoProxyEnabled = settings.videoProxyEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
            TransportControlsBar(
                playheadMs = playheadMs,
                totalDurationMs = project.totalDurationMs,
                isPlaying = isPlaying,
                isFullscreen = true,
                canUndo = canUndo,
                canRedo = canRedo,
                timelineZoom = timelineZoom,
                onToggleFullscreen = { isFullscreenPreview = false },
                onStepBack = { viewModel.stepPlayhead(-1000L) },
                onTogglePlay = { viewModel.setPlaying(!isPlaying) },
                onStepForward = { viewModel.stepPlayhead(1000L) },
                onUndo = { viewModel.undo() },
                onRedo = { viewModel.redo() },
                onZoomChange = { viewModel.setTimelineZoom(it) }
            )
        } else if (isDesktopWide) {
            // 4-Pane Desktop/Tablet Adaptive Studio Layout:
            // Left: Media Library | Center: Preview + Transport | Right: Properties & Inspector | Bottom: Multitrack Timeline
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.56f)
            ) {
                // Left Pane: Media & Tool Switcher
                Column(
                    modifier = Modifier
                        .width(210.dp)
                        .fillMaxHeight()
                        .background(palette.surface)
                        .border(0.5.dp, palette.border)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(strings.libraryAndTools, style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                    Button(
                        onClick = { showMediaImport = true },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.importMedia)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QuickAddMiniChip(
                            icon = Icons.Filled.VideoFile,
                            label = "Video",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                quickVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            }
                        )
                        QuickAddMiniChip(
                            icon = Icons.Filled.Image,
                            label = "Imagen",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                quickImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QuickAddMiniChip(
                            icon = Icons.Filled.MusicNote,
                            label = "Audio",
                            modifier = Modifier.weight(1f),
                            onClick = { quickAudioPicker.launch(arrayOf("audio/*")) }
                        )
                        QuickAddMiniChip(
                            icon = Icons.Filled.TextFields,
                            label = "Texto",
                            modifier = Modifier.weight(1f),
                            onClick = { activeTab = EditorToolTab.TEXT }
                        )
                    }
                    EditorToolTab.entries.forEach { tab ->
                        val active = tab == activeTab
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.primary.copy(alpha = 0.2f) else palette.surfaceElevated)
                                .border(1.dp, if (active) palette.primaryBright else palette.border, RoundedCornerShape(10.dp))
                                .clickable { activeTab = tab }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(iconForToolTab(tab), contentDescription = tab.label, tint = if (active) palette.primaryBright else palette.textSecondary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(labelForToolTab(tab, strings), style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                        }
                    }
                }

                // Center Pane: Preview Monitor + Transport
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    EditorPreviewMonitor(
                        project = project,
                        playheadMs = playheadMs,
                        isPlaying = isPlaying,
                        showWatermark = showWatermark,
                        previewQuality = settings.previewQuality,
                        videoProxyEnabled = settings.videoProxyEnabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                    TransportControlsBar(
                        playheadMs = playheadMs,
                        totalDurationMs = project.totalDurationMs,
                        isPlaying = isPlaying,
                        isFullscreen = false,
                        canUndo = canUndo,
                        canRedo = canRedo,
                        timelineZoom = timelineZoom,
                        onToggleFullscreen = { isFullscreenPreview = true },
                        onStepBack = { viewModel.stepPlayhead(-1000L) },
                        onTogglePlay = { viewModel.setPlaying(!isPlaying) },
                        onStepForward = { viewModel.stepPlayhead(1000L) },
                        onUndo = { viewModel.undo() },
                        onRedo = { viewModel.redo() },
                        onZoomChange = { viewModel.setTimelineZoom(it) }
                    )
                }

                // Right Pane: Clip Properties / Inspector
                EditorInspectorContent(
                    activeTab = activeTab,
                    project = project,
                    selectedTrack = selectedTrack,
                    selectedClip = selectedClip,
                    playheadMs = playheadMs,
                    clipboardClip = clipboardClip,
                    viewModel = viewModel,
                    isSelectedClipMissingMedia = selectedClip?.id in missingMediaClipIds,
                    onRelinkSelectedClip = {
                        selectedClip?.let {
                            pendingRelinkClipId = it.id
                            relinkLauncher.launch(arrayOf("video/*", "image/*", "audio/*", "*/*"))
                        }
                    },
                    onOpenImportMedia = { showMediaImport = true },
                    onOpenEffectsGallery = { showEffectsGallery = true },
                    modifier = Modifier
                        .width(300.dp)
                        .fillMaxHeight()
                        .border(0.5.dp, palette.border)
                )
            }

            // Bottom Pane: Wide Multitrack Timeline
            MultitrackTimeline(
                project = project,
                playheadMs = playheadMs,
                selectedClipId = selectedClipId,
                pxPerSecDp = timelineZoom,
                isPlaying = isPlaying,
                onSeekMs = { viewModel.setPlayhead(it) },
                onSelectClip = { tid, cid -> viewModel.selectClip(tid, cid) },
                onMoveClip = { cid, newStart -> viewModel.moveClipById(cid, newStart) },
                onTrimClipEdges = { cid, newStart, trimS, trimE -> viewModel.trimClipEdges(cid, newStart, trimS, trimE) },
                onToggleTrackVisible = { viewModel.toggleTrackVisible(it) },
                onToggleTrackMuted = { viewModel.toggleTrackMuted(it) },
                onAddTrack = { trackType -> viewModel.addTrack(trackType) },
                onAddMediaClicked = { showMediaImport = true },
                onQuickAddForTrack = handleQuickAddForTrack,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.44f)
            )
        } else {
            // Compact Phone Layout matching VYRO9 reference screenshot
            EditorPreviewMonitor(
                project = project,
                playheadMs = playheadMs,
                isPlaying = isPlaying,
                showWatermark = showWatermark,
                previewQuality = settings.previewQuality,
                videoProxyEnabled = settings.videoProxyEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(if (inspectorExpanded) 0.27f else 0.40f)
            )

            TransportControlsBar(
                playheadMs = playheadMs,
                totalDurationMs = project.totalDurationMs,
                isPlaying = isPlaying,
                isFullscreen = false,
                canUndo = canUndo,
                canRedo = canRedo,
                timelineZoom = timelineZoom,
                onToggleFullscreen = { isFullscreenPreview = true },
                onStepBack = { viewModel.stepPlayhead(-1000L) },
                onTogglePlay = { viewModel.setPlaying(!isPlaying) },
                onStepForward = { viewModel.stepPlayhead(1000L) },
                onUndo = { viewModel.undo() },
                onRedo = { viewModel.redo() },
                onZoomChange = { viewModel.setTimelineZoom(it) }
            )

            EditorQuickAddBar(
                onAddVideo = {
                    quickVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                },
                onAddImage = {
                    quickImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onAddAudio = {
                    quickAudioPicker.launch(arrayOf("audio/*"))
                },
                onAddText = {
                    activeTab = EditorToolTab.TEXT
                    inspectorExpanded = true
                },
                onOpenMore = { showMediaImport = true }
            )

            AnimatedVisibility(visible = inspectorExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .border(0.5.dp, palette.border)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surface)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${labelForToolTab(activeTab, strings)}${selectedClip?.let { " • ${it.name}" } ?: ""}",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.primaryBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = { inspectorExpanded = false },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Ocultar panel", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                    EditorInspectorContent(
                        activeTab = activeTab,
                        project = project,
                        selectedTrack = selectedTrack,
                        selectedClip = selectedClip,
                        playheadMs = playheadMs,
                        clipboardClip = clipboardClip,
                        viewModel = viewModel,
                        isSelectedClipMissingMedia = selectedClip?.id in missingMediaClipIds,
                        onRelinkSelectedClip = {
                            selectedClip?.let {
                                pendingRelinkClipId = it.id
                                relinkLauncher.launch(arrayOf("video/*", "image/*", "audio/*", "*/*"))
                            }
                        },
                        onOpenImportMedia = { showMediaImport = true },
                        onOpenEffectsGallery = { showEffectsGallery = true },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            MultitrackTimeline(
                project = project,
                playheadMs = playheadMs,
                selectedClipId = selectedClipId,
                pxPerSecDp = timelineZoom,
                isPlaying = isPlaying,
                onSeekMs = { viewModel.setPlayhead(it) },
                onSelectClip = { tid, cid ->
                    viewModel.selectClip(tid, cid)
                    inspectorExpanded = true
                },
                onMoveClip = { cid, newStart -> viewModel.moveClipById(cid, newStart) },
                onTrimClipEdges = { cid, newStart, trimS, trimE -> viewModel.trimClipEdges(cid, newStart, trimS, trimE) },
                onToggleTrackVisible = { viewModel.toggleTrackVisible(it) },
                onToggleTrackMuted = { viewModel.toggleTrackMuted(it) },
                onAddTrack = { trackType -> viewModel.addTrack(trackType) },
                onAddMediaClicked = { showMediaImport = true },
                onQuickAddForTrack = handleQuickAddForTrack,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(if (inspectorExpanded) 0.35f else 0.56f)
            )

            // Bottom 5-Tool Dock (Editar, Audio, Texto, Efectos, Capas)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .border(0.5.dp, palette.border)
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                EditorToolTab.entries.forEach { tab ->
                    val selected = inspectorExpanded && activeTab == tab
                    val label = labelForToolTab(tab, strings)
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (activeTab == tab && inspectorExpanded) {
                                    inspectorExpanded = false
                                } else {
                                    activeTab = tab
                                    inspectorExpanded = true
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("editor_tab_${tab.name}"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = iconForToolTab(tab),
                            contentDescription = label,
                            tint = if (selected) palette.primaryBright else palette.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) palette.primaryBright else palette.textSecondary
                        )
                    }
                }
            }
        }
    }

    if (showMediaImport) {
        MediaImportDialog(
            onDismiss = { showMediaImport = false },
            onImportVideoUris = { uris ->
                uris.forEach { uri -> viewModel.importVisualMedia(uri, isImage = false, targetTrackType = TrackType.VIDEO) }
            },
            onImportImageUris = { uris, targetTrack ->
                uris.forEach { uri -> viewModel.importVisualMedia(uri, isImage = true, targetTrackType = targetTrack) }
            },
            onImportAudioUri = { uri ->
                viewModel.importAudioMedia(uri)
            },
            onGenerateStudioSample = {
                viewModel.generateStudioSampleClip(
                    label = project.name.take(18),
                    accentColor = 0xFF8B5CF6.toInt()
                )
            }
        )
    }

    if (showEffectsGallery) {
        EffectsGalleryModal(
            selectedClip = selectedClip,
            isWideScreen = isDesktopWide,
            onDismiss = { showEffectsGallery = false },
            onToggleEffect = { effectType ->
                if (selectedClip != null) {
                    viewModel.toggleEffectOnSelectedClip(effectType)
                } else {
                    viewModel.addGlobalEffectLayer(effectType)
                }
            },
            onSelectTransition = { transitionType ->
                if (selectedClip != null) {
                    viewModel.setSelectedClipTransition(
                        transitionIn = transitionType,
                        durationMs = selectedClip.transitionInDurationMs,
                        intensity = selectedClip.transitionInIntensity,
                        transitionOut = selectedClip.transitionOut
                    )
                }
            }
        )
    }
}

@Composable
private fun TransportControlsBar(
    playheadMs: Long,
    totalDurationMs: Long,
    isPlaying: Boolean,
    isFullscreen: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    timelineZoom: Float,
    onToggleFullscreen: () -> Unit,
    onStepBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onStepForward: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onZoomChange: (Float) -> Unit
) {
    val palette = LocalVyroPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = "Pantalla completa",
                    tint = palette.textSecondary
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onStepBack, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = "Retroceder", tint = palette.textPrimary)
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(palette.primary)
                        .clickable(onClick = onTogglePlay)
                        .testTag("editor_play_pause_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pausa" else "Reproducir",
                        tint = palette.onPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                IconButton(onClick = onStepForward, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "Avanzar", tint = palette.textPrimary)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(36.dp).testTag("editor_undo_button")) {
                    Icon(
                        Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Deshacer",
                        tint = if (canUndo) palette.textPrimary else palette.textMuted.copy(alpha = 0.4f)
                    )
                }
                IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(36.dp).testTag("editor_redo_button")) {
                    Icon(
                        Icons.AutoMirrored.Filled.Redo,
                        contentDescription = "Rehacer",
                        tint = if (canRedo) palette.textPrimary else palette.textMuted.copy(alpha = 0.4f)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${formatTimeMs(playheadMs)} / ${formatTimeMs(totalDurationMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onZoomChange(timelineZoom - 12f) }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Filled.ZoomOut, contentDescription = "Alejar línea de tiempo", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = { onZoomChange(timelineZoom + 12f) }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Filled.ZoomIn, contentDescription = "Acercar línea de tiempo", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

private fun labelForToolTab(tab: EditorToolTab, strings: com.example.ui.theme.VyroStrings): String = when (tab) {
    EditorToolTab.EDIT -> strings.tabEdit
    EditorToolTab.AUDIO -> strings.tabAudio
    EditorToolTab.TEXT -> strings.tabText
    EditorToolTab.EFFECTS -> strings.tabEffects
    EditorToolTab.LAYERS -> strings.tabLayers
}

private fun iconForToolTab(tab: EditorToolTab): ImageVector = when (tab) {
    EditorToolTab.EDIT -> Icons.Filled.ContentCut
    EditorToolTab.AUDIO -> Icons.Filled.MusicNote
    EditorToolTab.TEXT -> Icons.Filled.TextFields
    EditorToolTab.EFFECTS -> Icons.Filled.AutoAwesome
    EditorToolTab.LAYERS -> Icons.Filled.Layers
}

@Composable
private fun EditorQuickAddBar(
    onAddVideo: () -> Unit,
    onAddImage: () -> Unit,
    onAddAudio: () -> Unit,
    onAddText: () -> Unit,
    onOpenMore: () -> Unit
) {
    val palette = LocalVyroPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.background)
            .border(0.5.dp, palette.border.copy(alpha = 0.5f))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        QuickAddMiniChip(
            icon = Icons.Filled.VideoFile,
            label = "+ Video",
            tag = "quick_add_video_button",
            onClick = onAddVideo
        )
        QuickAddMiniChip(
            icon = Icons.Filled.Image,
            label = "+ Imagen",
            tag = "quick_add_image_button",
            onClick = onAddImage
        )
        QuickAddMiniChip(
            icon = Icons.Filled.MusicNote,
            label = "+ Audio",
            tag = "quick_add_audio_button",
            onClick = onAddAudio
        )
        QuickAddMiniChip(
            icon = Icons.Filled.TextFields,
            label = "+ Texto",
            tag = "quick_add_text_button",
            onClick = onAddText
        )
        QuickAddMiniChip(
            icon = Icons.Filled.Add,
            label = "Más",
            tag = "quick_add_more_button",
            onClick = onOpenMore
        )
    }
}

@Composable
private fun QuickAddMiniChip(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    tag: String? = null,
    onClick: () -> Unit
) {
    val palette = LocalVyroPalette.current
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.primaryBright.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .let { if (tag != null) it.testTag(tag) else it },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = palette.primaryBright,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = palette.textPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
