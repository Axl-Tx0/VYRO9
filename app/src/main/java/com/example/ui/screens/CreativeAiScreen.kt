package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ai.AiEditPlan
import com.example.ai.CreativeAiTaskType
import com.example.data.remote.UserRoleInfo
import com.example.model.AspectRatioPreset
import com.example.model.MediaType
import com.example.model.TimelineClip
import com.example.model.VyroProject
import com.example.ui.components.VyroGoldCrown
import com.example.ui.theme.LocalVyroPalette
import com.example.ui.theme.LocalVyroStrings
import com.example.viewmodel.AiUiState
import com.example.viewmodel.formatShortDuration
import com.example.viewmodel.formatTimeMs
import java.io.File

@Composable
fun CreativeAiScreen(
    activeProject: VyroProject,
    aiState: AiUiState,
    isMediaBusy: Boolean,
    userRole: UserRoleInfo,
    onBackToHome: (() -> Unit)? = null,
    onAttachMediaForAi: (List<Uri>) -> Unit,
    onAttachAudioForAi: (Uri) -> Unit,
    onRemoveAttachedClip: (String) -> Unit,
    onEnhanceVideo: () -> Unit,
    onRemoveBackground: () -> Unit,
    onAutoSubtitles: () -> Unit,
    onSmartReframe: (AspectRatioPreset) -> Unit,
    onRunTask: (CreativeAiTaskType, String) -> Unit,
    onRefinePlan: (String) -> Unit,
    onApproveAndApplyPlan: () -> Unit,
    onApplyPlanToEditor: (AiEditPlan) -> Unit
) {
    val palette = LocalVyroPalette.current
    val strings = LocalVyroStrings.current
    var selectedTask by remember { mutableStateOf(CreativeAiTaskType.AUTO_EDIT_INITIAL) }
    var creativePrompt by remember { mutableStateOf("") }
    var showReframeDialog by remember { mutableStateOf(false) }
    var showProRoleDialog by remember { mutableStateOf(false) }

    val visualMediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAttachMediaForAi(uris)
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onAttachAudioForAi(uri)
        }
    }

    val attachedVisualClips = remember(activeProject) {
        activeProject.tracks
            .flatMap { it.clips }
            .filter { it.mediaType == MediaType.VIDEO || it.mediaType == MediaType.IMAGE }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar matching Reference Screenshot 3: Back Arrow + "Herramientas IA" + Gold Crown
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onBackToHome != null) {
                            IconButton(
                                onClick = onBackToHome,
                                modifier = Modifier.testTag("ai_tools_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Volver",
                                    tint = palette.textPrimary
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = strings.aiToolsTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    IconButton(
                        onClick = { showProRoleDialog = true },
                        modifier = Modifier.testTag("ai_tools_crown_button")
                    ) {
                        VyroGoldCrown(size = 24.dp)
                    }
                }
            }

            // AI Tools Cards
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AiToolFeatureCard(
                        title = strings.aiEnhanceTitle,
                        subtitle = strings.aiEnhanceSubtitle,
                        icon = Icons.Filled.AutoFixHigh,
                        tag = "ai_tool_enhance",
                        onClick = {
                            selectedTask = CreativeAiTaskType.VIDEO_ENHANCE_AND_FX
                            onEnhanceVideo()
                        }
                    )
                    AiToolCheckeredCard(
                        title = strings.aiRemoveBgTitle,
                        subtitle = strings.aiRemoveBgSubtitle,
                        tag = "ai_tool_remove_bg",
                        onClick = onRemoveBackground
                    )
                    AiToolFeatureCard(
                        title = strings.aiSubtitlesTitle,
                        subtitle = strings.aiSubtitlesSubtitle,
                        icon = Icons.Filled.Subtitles,
                        tag = "ai_tool_subtitles",
                        onClick = {
                            selectedTask = CreativeAiTaskType.AUTO_SUBTITLES
                            onAutoSubtitles()
                        }
                    )
                    AiToolFeatureCard(
                        title = strings.aiReframeTitle,
                        subtitle = strings.aiReframeSubtitle,
                        icon = Icons.Filled.CropFree,
                        tag = "ai_tool_smart_reframe",
                        onClick = { showReframeDialog = true }
                    )
                }
            }

            // Direct Media Upload + Iterative Gemini Auto-Edit Studio below
            item {
                Spacer(Modifier.height(4.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(palette.surfaceElevated, palette.surfaceCard)
                            )
                        )
                        .border(1.dp, palette.primaryBright.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${strings.aiDirectorTitle} (${attachedVisualClips.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = strings.aiDirectorSubtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary
                    )

                    if (isMediaBusy) {
                        LinearProgressIndicator(
                            color = palette.primaryBright,
                            trackColor = palette.surface,
                            modifier = Modifier.fillMaxWidth().height(3.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                visualMediaPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = palette.onPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("ai_attach_media_button")
                        ) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Videos / Fotos")
                        }
                        OutlinedButton(
                            onClick = { audioPicker.launch(arrayOf("audio/*")) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_attach_audio_button")
                        ) {
                            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = palette.primaryBright, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Música", color = palette.textPrimary)
                        }
                    }

                    if (attachedVisualClips.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(attachedVisualClips, key = { it.id }) { clip ->
                                AttachedMediaThumb(
                                    clip = clip,
                                    onRemove = { onRemoveAttachedClip(clip.id) }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CreativeAiTaskType.entries.forEach { task ->
                            val active = task == selectedTask
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (active) palette.primary else palette.surfaceElevated)
                                    .border(1.dp, if (active) palette.primaryBright else palette.border, RoundedCornerShape(14.dp))
                                    .clickable { selectedTask = task }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("ai_task_${task.name}")
                            ) {
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) palette.onPrimary else palette.textSecondary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Edit dinámico AMV con flash y zoom",
                            "Reel rápido al ritmo de la música",
                            "Look cinematográfico 2.39:1 con subtítulos",
                            "Edit Gaming con Shake y Borde Neón"
                        ).forEach { preset ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(palette.surfaceElevated)
                                    .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                                    .clickable { creativePrompt = preset }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(preset, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = creativePrompt,
                        onValueChange = { creativePrompt = it },
                        label = { Text("¿Qué estilo de edit quieres?") },
                        placeholder = { Text("Ej. Corta en los momentos clave, agrega Flash y subtítulos") },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = { onRunTask(selectedTask, creativePrompt) },
                        enabled = aiState !is AiUiState.Loading && !isMediaBusy,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            contentColor = palette.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("run_creative_ai_button")
                    ) {
                        if (aiState is AiUiState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = palette.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(strings.aiRunningButton)
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.aiRunButton)
                        }
                    }
                }
            }

            when (aiState) {
                is AiUiState.Idle -> Unit
                is AiUiState.Loading -> {
                    item {
                        Surface(
                            color = palette.surfaceElevated,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Analizando tus clips y creando propuesta editable...",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.primaryBright
                                )
                                if (aiState.streamPreview.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = aiState.streamPreview.takeLast(220),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
                is AiUiState.Error -> {
                    item {
                        Surface(
                            color = palette.error.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = aiState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.error,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
                is AiUiState.Success -> {
                    item {
                        AiPlanResultCard(
                            plan = aiState.plan,
                            onApproveAndApply = onApproveAndApplyPlan,
                            onApplyDraft = { onApplyPlanToEditor(aiState.plan) },
                            onRefine = onRefinePlan
                        )
                    }
                }
            }
        }
    }

    if (showReframeDialog) {
        AlertDialog(
            onDismissRequest = { showReframeDialog = false },
            containerColor = palette.surfaceElevated,
            title = { Text("Reencuadre inteligente", color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Elige el formato destino y la IA ajustará el encuadre con keyframes suaves:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                    listOf(
                        AspectRatioPreset.RATIO_9_16 to "9:16 • TikTok / Reels / Shorts",
                        AspectRatioPreset.RATIO_1_1 to "1:1 • Cuadrado Instagram",
                        AspectRatioPreset.RATIO_4_5 to "4:5 • Feed Vertical",
                        AspectRatioPreset.RATIO_16_9 to "16:9 • YouTube / Cine"
                    ).forEach { (preset, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.surfaceCard)
                                .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                .clickable {
                                    showReframeDialog = false
                                    onSmartReframe(preset)
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.AspectRatio, contentDescription = null, tint = palette.primaryBright)
                            Spacer(Modifier.width(10.dp))
                            Text(label, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReframeDialog = false }) {
                    Text("Cerrar", color = palette.textSecondary)
                }
            }
        )
    }

    if (showProRoleDialog) {
        AlertDialog(
            onDismissRequest = { showProRoleDialog = false },
            containerColor = palette.surfaceElevated,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    VyroGoldCrown(size = 22.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("VYRO9 • ${userRole.badgeLabel}", color = palette.textPrimary)
                }
            },
            text = {
                Text(
                    text = if (userRole.isPro) {
                        "Tienes acceso completo PRO (${userRole.email}). Todas las herramientas IA, plantillas Pro y exportación limpia sin marca de agua están activas."
                    } else {
                        "Cuenta Gratis (${userRole.email}). Puedes usar IA Creativa y el editor completo; las exportaciones incluyen la marca de agua VYRO9 abajo a la izquierda."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showProRoleDialog = false }) {
                    Text("Entendido", color = palette.primaryBright, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun AiToolFeatureCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    val palette = LocalVyroPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            palette.primary.copy(alpha = 0.55f),
                            palette.primaryDeep.copy(alpha = 0.35f),
                            Color(0xFF0A0812)
                        )
                    )
                )
                .border(1.dp, palette.primaryBright.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = palette.primaryBright,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )
        }
    }
}

@Composable
private fun AiToolCheckeredCard(
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit
) {
    val palette = LocalVyroPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, palette.primaryBright.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            // Transparency checkerboard background matching Screenshot 3
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cells = 6
                val cellW = size.width / cells
                val cellH = size.height / cells
                for (row in 0 until cells) {
                    for (col in 0 until cells) {
                        val isLight = (row + col) % 2 == 0
                        drawRect(
                            color = if (isLight) Color(0xFF3E3852) else Color(0xFF1D1A29),
                            topLeft = Offset(col * cellW, row * cellH),
                            size = Size(cellW + 0.5f, cellH + 0.5f)
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(palette.primary.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.LayersClear,
                    contentDescription = title,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )
        }
    }
}

@Composable
private fun AttachedMediaThumb(
    clip: TimelineClip,
    onRemove: () -> Unit
) {
    val palette = LocalVyroPalette.current
    Box(
        modifier = Modifier
            .size(width = 96.dp, height = 74.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
    ) {
        if (!clip.thumbnailPath.isNullOrBlank() && File(clip.thumbnailPath).exists()) {
            AsyncImage(
                model = File(clip.thumbnailPath),
                contentDescription = clip.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Filled.VideoFile,
                contentDescription = clip.name,
                tint = palette.primaryBright,
                modifier = Modifier.align(Alignment.Center).size(28.dp)
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(20.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.72f))
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Close, contentDescription = "Quitar clip", tint = Color.White, modifier = Modifier.size(13.dp))
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 5.dp, vertical = 2.dp)
        ) {
            Text(
                text = "${if (clip.mediaType == MediaType.IMAGE) "IMG" else "VID"} • ${formatShortDuration(clip.durationMs)}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AiPlanResultCard(
    plan: AiEditPlan,
    onApproveAndApply: () -> Unit,
    onApplyDraft: () -> Unit,
    onRefine: (String) -> Unit
) {
    val palette = LocalVyroPalette.current
    var feedbackInput by remember(plan.revisionNumber) { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surfaceElevated)
            .border(
                width = 1.5.dp,
                color = if (plan.isApproved) palette.success else palette.primaryBright.copy(alpha = 0.6f),
                shape = RoundedCornerShape(18.dp)
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Revisión #${plan.revisionNumber} • ${plan.suggestedBpm} BPM • ${plan.suggestedSpeed}x",
                style = MaterialTheme.typography.labelLarge,
                color = palette.primaryBright
            )
            if (plan.isApproved) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = palette.success, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Aprobada", style = MaterialTheme.typography.labelMedium, color = palette.success, fontWeight = FontWeight.Bold)
                }
            }
        }

        Text(
            text = plan.summary,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textPrimary
        )

        if (plan.highlights.isNotEmpty()) {
            Text("Momentos destacados:", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            plan.highlights.forEach { hl ->
                Text(
                    text = "• ${formatTimeMs(hl.timestampMs)} — ${hl.label} (${hl.score}/100)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary
                )
            }
        }

        if (plan.cutTimestampsMs.isNotEmpty()) {
            Text(
                text = "Cortes sugeridos: ${plan.cutTimestampsMs.joinToString { formatTimeMs(it) }}",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )
        }

        if (plan.recommendedKeyframes.isNotEmpty()) {
            Text(
                text = "Keyframes animados (${plan.recommendedKeyframes.size}): ${plan.recommendedKeyframes.joinToString { "${it.propertyName}→${String.format("%.2f", it.value)}" }}",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )
        }

        if (plan.subtitles.isNotEmpty()) {
            Text("Subtítulos (${plan.subtitles.size}):", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            plan.subtitles.take(4).forEach { sub ->
                Text(
                    text = "[${formatTimeMs(sub.startMs)}] ${sub.text}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary
                )
            }
        }

        if (plan.recommendedEffects.isNotEmpty()) {
            Text("Efectos y transiciones:", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            plan.recommendedEffects.forEach { ef ->
                Text(
                    text = "• ${ef.effectName} (${(ef.intensity * 100).toInt()}%) + ${ef.transitionName}: ${ef.reason}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.surfaceCard)
                .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "¿Está bien así o quieres que la IA mejore/agregue algo?",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onApproveAndApply,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.success,
                        contentColor = palette.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("approve_ai_plan_button")
                ) {
                    Icon(Icons.Filled.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(LocalVyroStrings.current.aiApproveButton, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onApplyDraft,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("apply_ai_plan_button")
                ) {
                    Text(LocalVyroStrings.current.aiPreviewButton, color = palette.primaryBright)
                }
            }

            if (plan.feedbackHistory.isNotEmpty()) {
                Text(
                    text = "Tus correcciones anteriores: ${plan.feedbackHistory.joinToString(" → ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "Agrega más ritmo y cortes",
                    "Agrega Borde Neón y Flash",
                    "Agrega keyframes de Zoom",
                    "Agrega subtítulos llamativos",
                    "Estilo VHS Retro / Noir"
                ).forEach { chip ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.surfaceElevated)
                            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                            .clickable { feedbackInput = chip }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(chip, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = feedbackInput,
                    onValueChange = { feedbackInput = it },
                    placeholder = { Text("Dile a la IA qué mejorar o agregar...") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_feedback_input")
                )
                Button(
                    onClick = {
                        if (feedbackInput.isNotBlank()) {
                            onRefine(feedbackInput)
                        }
                    },
                    enabled = feedbackInput.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("refine_ai_plan_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Enviar mejora a IA")
                }
            }
        }
    }
}
