package com.example.ui.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.model.ClipTransform
import com.example.model.EasingCurve
import com.example.model.EffectCategory
import com.example.model.EffectType
import com.example.model.KeyframeProperty
import com.example.model.MaskType
import com.example.model.MediaType
import com.example.model.TextAnimationType
import com.example.model.TextStyleConfig
import com.example.model.TimelineClip
import com.example.model.TimelineTrack
import com.example.model.TrackType
import com.example.model.TransitionType
import com.example.model.VyroProject
import com.example.ui.theme.EditorFontCategory
import com.example.ui.theme.LocalVyroPalette
import com.example.ui.theme.LocalVyroStrings
import com.example.ui.theme.VyroFontCatalog
import com.example.viewmodel.VyroStudioViewModel
import com.example.viewmodel.formatTimeMs

enum class EditorToolTab(val label: String) {
    EDIT("Editar"),
    AUDIO("Audio"),
    TEXT("Texto"),
    EFFECTS("Efectos"),
    LAYERS("Capas")
}

private enum class EditSubSection(val label: String) {
    CUT_SPEED("Corte y Velocidad"),
    TRANSFORM("Transformar"),
    KEYFRAMES("Keyframes"),
    TRANSITIONS("Transiciones")
}

@Composable
fun MediaImportDialog(
    onDismiss: () -> Unit,
    onImportVideoUris: (List<Uri>) -> Unit,
    onImportImageUris: (List<Uri>, TrackType) -> Unit,
    onImportAudioUri: (Uri) -> Unit,
    onGenerateStudioSample: () -> Unit
) {
    val palette = LocalVyroPalette.current

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportVideoUris(uris)
            onDismiss()
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportImageUris(uris, TrackType.VIDEO)
            onDismiss()
        }
    }

    val overlayImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onImportImageUris(uris, TrackType.OVERLAY)
            onDismiss()
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportAudioUri(uri)
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = {
            Text("Biblioteca multimedia", color = palette.textPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ImportOptionRow(
                    icon = Icons.Filled.VideoFile,
                    title = "Importar Videos",
                    subtitle = "MP4, MOV, MKV desde galería del dispositivo",
                    tag = "import_videos_option",
                    onClick = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    }
                )
                ImportOptionRow(
                    icon = Icons.Filled.Image,
                    title = "Importar Imágenes (Pista Video)",
                    subtitle = "PNG, JPG, WEBP como escena cronometrada",
                    tag = "import_images_option",
                    onClick = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                )
                ImportOptionRow(
                    icon = Icons.Filled.Layers,
                    title = "Importar Superposición / Sticker",
                    subtitle = "Añade imagen a la pista de superposición",
                    tag = "import_overlay_option",
                    onClick = {
                        overlayImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                )
                ImportOptionRow(
                    icon = Icons.Filled.MusicNote,
                    title = "Importar Audio / Música",
                    subtitle = "MP3, WAV, AAC con detección de onda y BPM",
                    tag = "import_audio_option",
                    onClick = {
                        audioPicker.launch(arrayOf("audio/*"))
                    }
                )
                ImportOptionRow(
                    icon = Icons.Filled.AutoAwesome,
                    title = "Generar Clip MP4 de Estudio",
                    subtitle = "Crea una escena MP4 real 720p lista para editar",
                    tag = "generate_sample_clip_option",
                    onClick = {
                        onGenerateStudioSample()
                        onDismiss()
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = palette.primaryBright)
            }
        }
    )
}

@Composable
private fun ImportOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit
) {
    val palette = LocalVyroPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceCard)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.primary.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = palette.primaryBright)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
        }
    }
}

@Composable
fun EditorInspectorContent(
    activeTab: EditorToolTab,
    project: VyroProject,
    selectedTrack: TimelineTrack?,
    selectedClip: TimelineClip?,
    playheadMs: Long,
    clipboardClip: TimelineClip?,
    viewModel: VyroStudioViewModel,
    isSelectedClipMissingMedia: Boolean = false,
    onRelinkSelectedClip: () -> Unit = {},
    onOpenImportMedia: () -> Unit,
    onOpenEffectsGallery: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalVyroPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.surfaceElevated)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (activeTab) {
            EditorToolTab.EDIT -> EditInspectorPanel(
                selectedClip = selectedClip,
                playheadMs = playheadMs,
                clipboardClip = clipboardClip,
                isMissingMedia = isSelectedClipMissingMedia,
                onRelinkMedia = onRelinkSelectedClip,
                viewModel = viewModel,
                onOpenImportMedia = onOpenImportMedia
            )
            EditorToolTab.AUDIO -> AudioInspectorPanel(
                project = project,
                selectedClip = selectedClip,
                viewModel = viewModel,
                onOpenImportMedia = onOpenImportMedia
            )
            EditorToolTab.TEXT -> TextInspectorPanel(
                selectedClip = selectedClip,
                viewModel = viewModel
            )
            EditorToolTab.EFFECTS -> EffectsInspectorPanel(
                selectedClip = selectedClip,
                viewModel = viewModel,
                onOpenEffectsGallery = onOpenEffectsGallery
            )
            EditorToolTab.LAYERS -> LayersInspectorPanel(
                project = project,
                selectedTrackId = selectedTrack?.id,
                viewModel = viewModel
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditInspectorPanel(
    selectedClip: TimelineClip?,
    playheadMs: Long,
    clipboardClip: TimelineClip?,
    isMissingMedia: Boolean,
    onRelinkMedia: () -> Unit,
    viewModel: VyroStudioViewModel,
    onOpenImportMedia: () -> Unit
) {
    val palette = LocalVyroPalette.current
    val strings = LocalVyroStrings.current
    var subSection by remember { mutableStateOf(EditSubSection.CUT_SPEED) }

    if (selectedClip == null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Sin clip seleccionado", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Text("Toca un clip en la línea de tiempo o importa medios.", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (clipboardClip != null) {
                    OutlinedButton(onClick = { viewModel.pasteClipboardClip() }) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pegar")
                    }
                }
                Button(
                    onClick = onOpenImportMedia,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Medios")
                }
            }
        }
        return
    }

    if (isMissingMedia) {
        OutlinedButton(
            onClick = onRelinkMedia,
            modifier = Modifier.fillMaxWidth().testTag("inspector_relink_button")
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, tint = palette.warning, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("${strings.replaceFile} (${selectedClip.name})", color = palette.warning)
        }
    }

    // Quick Action Bar (Split, Duplicate, Copy, Paste, Freeze, Delete)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ActionPill(Icons.Filled.ContentCut, "Dividir", "tool_split") { viewModel.splitSelectedClipAtPlayhead() }
        ActionPill(Icons.Filled.FileCopy, "Duplicar", "tool_duplicate") { viewModel.duplicateSelectedClip() }
        ActionPill(Icons.Filled.ContentCopy, "Copiar", "tool_copy") { viewModel.copySelectedClip() }
        if (clipboardClip != null) {
            ActionPill(Icons.Filled.ContentPaste, "Pegar", "tool_paste") { viewModel.pasteClipboardClip() }
        }
        if (selectedClip.mediaType == MediaType.VIDEO) {
            ActionPill(Icons.Filled.AcUnit, "Congelar", "tool_freeze") { viewModel.freezeFrameAtPlayhead() }
        }
        ActionPill(Icons.Filled.Delete, "Eliminar", "tool_delete", isDestructive = true) {
            viewModel.deleteSelectedClip()
        }
    }

    // Sub-section pills
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        EditSubSection.entries.forEach { sec ->
            val active = sec == subSection
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (active) palette.primary else palette.surfaceCard)
                    .border(1.dp, if (active) palette.primaryBright else palette.border, RoundedCornerShape(16.dp))
                    .clickable { subSection = sec }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = sec.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) palette.onPrimary else palette.textSecondary
                )
            }
        }
    }

    when (subSection) {
        EditSubSection.CUT_SPEED -> {
            val maxSource = selectedClip.sourceDurationMs.coerceAtLeast(1000L).toFloat()
            var trimStart by remember(selectedClip.id, selectedClip.trimStartMs) {
                mutableFloatStateOf(selectedClip.trimStartMs.toFloat())
            }
            var trimEnd by remember(selectedClip.id, selectedClip.trimEndMs) {
                mutableFloatStateOf(selectedClip.trimEndMs.toFloat())
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Recorte interno (${formatTimeMs(trimStart.toLong())} - ${formatTimeMs(trimEnd.toLong())})",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary
                )
                TextButton(
                    onClick = { viewModel.trimSelectedClip(trimStart.toLong(), trimEnd.toLong()) }
                ) {
                    Text("Aplicar recorte", color = palette.primaryBright)
                }
            }
            Slider(
                value = trimStart,
                onValueChange = { trimStart = it.coerceAtMost(trimEnd - 400f) },
                onValueChangeFinished = { viewModel.trimSelectedClip(trimStart.toLong(), trimEnd.toLong()) },
                valueRange = 0f..(maxSource - 400f).coerceAtLeast(100f),
                colors = SliderDefaults.colors(thumbColor = palette.primaryBright, activeTrackColor = palette.primary)
            )
            Slider(
                value = trimEnd,
                onValueChange = { trimEnd = it.coerceAtLeast(trimStart + 400f) },
                onValueChangeFinished = { viewModel.trimSelectedClip(trimStart.toLong(), trimEnd.toLong()) },
                valueRange = 400f..maxSource.coerceAtLeast(500f),
                colors = SliderDefaults.colors(thumbColor = palette.primaryBright, activeTrackColor = palette.primary)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Posición en línea: ${formatTimeMs(selectedClip.startMs)}", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { viewModel.moveSelectedClip((selectedClip.startMs - 500L).coerceAtLeast(0L)) }) {
                        Text("-0.5s")
                    }
                    OutlinedButton(onClick = { viewModel.moveSelectedClip(selectedClip.startMs + 500L) }) {
                        Text("+0.5s")
                    }
                }
            }

            Text("Velocidad (${String.format("%.2fx", selectedClip.speed)})", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 4.0f).forEach { spd ->
                    val active = kotlin.math.abs(selectedClip.speed - spd) < 0.05f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) palette.primary else palette.surfaceCard)
                            .clickable { viewModel.setSelectedClipSpeed(spd) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("${spd}x", style = MaterialTheme.typography.labelLarge, color = if (active) palette.onPrimary else palette.textPrimary)
                    }
                }
            }
        }

        EditSubSection.TRANSFORM -> {
            val tf = selectedClip.transform
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Transformación, Recorte y Máscara", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                IconButton(onClick = { viewModel.updateSelectedClip { it.copy(transform = ClipTransform()) } }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Restablecer", tint = palette.primaryBright)
                }
            }

            TransformSlider("Posición X", tf.posX, -1f..1f) { v ->
                viewModel.updateSelectedClip { it.copy(transform = it.transform.copy(posX = v)) }
            }
            TransformSlider("Posición Y", tf.posY, -1f..1f) { v ->
                viewModel.updateSelectedClip { it.copy(transform = it.transform.copy(posY = v)) }
            }
            TransformSlider("Escala", tf.scale, 0.25f..3f) { v ->
                viewModel.updateSelectedClip { it.copy(transform = it.transform.copy(scale = v)) }
            }
            TransformSlider("Rotación (${tf.rotationDeg.toInt()}°)", tf.rotationDeg, -180f..180f) { v ->
                viewModel.updateSelectedClip { it.copy(transform = it.transform.copy(rotationDeg = v)) }
            }
            TransformSlider("Opacidad", tf.opacity, 0f..1f) { v ->
                viewModel.updateSelectedClip { it.copy(transform = it.transform.copy(opacity = v)) }
            }

            Text("Recorte espacial (Crop)", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            TransformSlider("Recorte Izquierda (${(tf.cropLeft * 100).toInt()}%)", tf.cropLeft, 0f..0.45f) { v ->
                viewModel.updateSelectedClip {
                    it.copy(transform = it.transform.copy(cropLeft = v.coerceAtMost(it.transform.cropRight - 0.1f)))
                }
            }
            TransformSlider("Recorte Derecha (${((1f - tf.cropRight) * 100).toInt()}%)", tf.cropRight, 0.55f..1f) { v ->
                viewModel.updateSelectedClip {
                    it.copy(transform = it.transform.copy(cropRight = v.coerceAtLeast(it.transform.cropLeft + 0.1f)))
                }
            }
            TransformSlider("Recorte Superior (${(tf.cropTop * 100).toInt()}%)", tf.cropTop, 0f..0.45f) { v ->
                viewModel.updateSelectedClip {
                    it.copy(transform = it.transform.copy(cropTop = v.coerceAtMost(it.transform.cropBottom - 0.1f)))
                }
            }
            TransformSlider("Recorte Inferior (${((1f - tf.cropBottom) * 100).toInt()}%)", tf.cropBottom, 0.55f..1f) { v ->
                viewModel.updateSelectedClip {
                    it.copy(transform = it.transform.copy(cropBottom = v.coerceAtLeast(it.transform.cropTop + 0.1f)))
                }
            }

            Text("Máscara cinematográfica", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MaskType.entries.forEach { mask ->
                    val active = tf.maskType == mask
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) palette.primary else palette.surfaceCard)
                            .border(1.dp, if (active) palette.primaryBright else palette.border, RoundedCornerShape(10.dp))
                            .clickable { viewModel.updateSelectedClip { it.copy(transform = it.transform.copy(maskType = mask)) } }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(mask.label, style = MaterialTheme.typography.labelMedium, color = if (active) palette.onPrimary else palette.textPrimary)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Chroma Key (Fondo verde)", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                Switch(
                    checked = tf.chromaKeyEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.updateSelectedClip { it.copy(transform = it.transform.copy(chromaKeyEnabled = enabled)) }
                    }
                )
            }
            if (tf.chromaKeyEnabled) {
                TransformSlider("Tolerancia Chroma (${(tf.chromaTolerance * 100).toInt()}%)", tf.chromaTolerance, 0.15f..0.8f) { v ->
                    viewModel.updateSelectedClip { it.copy(transform = it.transform.copy(chromaTolerance = v)) }
                }
            }
        }

        EditSubSection.KEYFRAMES -> {
            var selectedProp by remember { mutableStateOf(KeyframeProperty.SCALE) }
            var selectedCurve by remember { mutableStateOf(EasingCurve.EASE_IN_OUT) }
            var kfValue by remember(selectedProp) { mutableFloatStateOf(selectedProp.defaultVal) }

            Text("Animación por Keyframes", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                KeyframeProperty.entries.forEach { prop ->
                    val active = prop == selectedProp
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) palette.primary else palette.surfaceCard)
                            .clickable { selectedProp = prop }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(prop.label, style = MaterialTheme.typography.labelMedium, color = if (active) palette.onPrimary else palette.textPrimary)
                    }
                }
            }

            Text(
                "Valor: ${String.format("%.2f", kfValue)} • Curva: ${selectedCurve.label}",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary
            )
            Slider(
                value = kfValue,
                onValueChange = { kfValue = it },
                valueRange = selectedProp.minVal..selectedProp.maxVal,
                colors = SliderDefaults.colors(thumbColor = palette.primaryBright, activeTrackColor = palette.primary)
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EasingCurve.entries.forEach { curve ->
                    val active = curve == selectedCurve
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) palette.primary.copy(alpha = 0.25f) else palette.surfaceCard)
                            .border(1.dp, if (active) palette.primaryBright else palette.border, RoundedCornerShape(10.dp))
                            .clickable { selectedCurve = curve }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(curve.label, style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                    }
                }
            }

            Button(
                onClick = { viewModel.addOrUpdateKeyframe(selectedProp, kfValue, selectedCurve) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                modifier = Modifier.fillMaxWidth().testTag("add_keyframe_button")
            ) {
                Icon(Icons.Filled.Diamond, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Fijar Keyframe en ${formatTimeMs(playheadMs)}")
            }

            if (selectedClip.keyframes.isNotEmpty()) {
                Text("Keyframes del clip (${selectedClip.keyframes.size})", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                selectedClip.keyframes.forEach { kf ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surfaceCard)
                            .clickable { viewModel.setPlayhead(selectedClip.startMs + kf.timeOffsetMs) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "◆ ${kf.property.label}: ${String.format("%.2f", kf.value)} (${formatTimeMs(kf.timeOffsetMs)} • ${kf.curve.label})",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textPrimary
                        )
                        IconButton(
                            onClick = { viewModel.removeKeyframe(kf.id) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Borrar keyframe", tint = palette.error, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        EditSubSection.TRANSITIONS -> {
            var transIn by remember(selectedClip.id, selectedClip.transitionIn) { mutableStateOf(selectedClip.transitionIn) }
            var transOut by remember(selectedClip.id, selectedClip.transitionOut) { mutableStateOf(selectedClip.transitionOut) }
            var durMs by remember(selectedClip.id, selectedClip.transitionInDurationMs) {
                mutableLongStateOf(selectedClip.transitionInDurationMs)
            }
            var intensity by remember(selectedClip.id, selectedClip.transitionInIntensity) {
                mutableFloatStateOf(selectedClip.transitionInIntensity)
            }

            Text("Transición de entrada", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TransitionType.entries.forEach { t ->
                    val active = t == transIn
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) palette.primary else palette.surfaceCard)
                            .border(1.dp, if (active) palette.primaryBright else palette.border, RoundedCornerShape(10.dp))
                            .clickable {
                                transIn = t
                                viewModel.setSelectedClipTransition(t, durMs, intensity, transOut)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(t.label, style = MaterialTheme.typography.labelMedium, color = if (active) palette.onPrimary else palette.textPrimary)
                    }
                }
            }

            Text("Transición de salida", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TransitionType.entries.forEach { t ->
                    val active = t == transOut
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) palette.primary else palette.surfaceCard)
                            .border(1.dp, if (active) palette.primaryBright else palette.border, RoundedCornerShape(10.dp))
                            .clickable {
                                transOut = t
                                viewModel.setSelectedClipTransition(transIn, durMs, intensity, t)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(t.label, style = MaterialTheme.typography.labelMedium, color = if (active) palette.onPrimary else palette.textPrimary)
                    }
                }
            }

            TransformSlider("Duración (${durMs} ms)", durMs.toFloat(), 150f..2500f) { v ->
                durMs = v.toLong()
                viewModel.setSelectedClipTransition(transIn, durMs, intensity, transOut)
            }
            TransformSlider("Intensidad (${(intensity * 100).toInt()}%)", intensity, 0.1f..1f) { v ->
                intensity = v
                viewModel.setSelectedClipTransition(transIn, durMs, intensity, transOut)
            }
        }
    }
}

@Composable
private fun AudioInspectorPanel(
    project: VyroProject,
    selectedClip: TimelineClip?,
    viewModel: VyroStudioViewModel,
    onOpenImportMedia: () -> Unit
) {
    val palette = LocalVyroPalette.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text("Mezcla y Audio", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            Text("Ritmo detectado: ${project.beatBpm} BPM", style = MaterialTheme.typography.labelMedium, color = palette.primaryBright)
        }
        Button(
            onClick = onOpenImportMedia,
            colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
        ) {
            Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Importar audio")
        }
    }

    Text("Efectos de sonido sintetizados (SFX)", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { viewModel.addSynthesizedSfx("Whoosh", 900.0, 220.0) }, modifier = Modifier.weight(1f)) {
            Text("Whoosh")
        }
        OutlinedButton(onClick = { viewModel.addSynthesizedSfx("Bass Drop", 140.0, 38.0) }, modifier = Modifier.weight(1f)) {
            Text("Bass Drop")
        }
        OutlinedButton(onClick = { viewModel.addSynthesizedSfx("Impact Hit", 260.0, 52.0) }, modifier = Modifier.weight(1f)) {
            Text("Impact")
        }
    }

    if (selectedClip != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Volumen (${selectedClip.name}): ${(selectedClip.volume * 100).toInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textPrimary
            )
            IconButton(
                onClick = { viewModel.updateSelectedClip { it.copy(muted = !it.muted) } }
            ) {
                Icon(
                    imageVector = if (selectedClip.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Silenciar",
                    tint = if (selectedClip.muted) palette.error else palette.primaryBright
                )
            }
        }
        Slider(
            value = selectedClip.volume,
            onValueChange = { vol -> viewModel.updateSelectedClip { it.copy(volume = vol, muted = false) } },
            valueRange = 0f..1.5f,
            colors = SliderDefaults.colors(thumbColor = palette.primaryBright, activeTrackColor = palette.primary)
        )
        TransformSlider("Fade In (${selectedClip.fadeInMs} ms)", selectedClip.fadeInMs.toFloat(), 0f..3000f) { v ->
            viewModel.updateSelectedClip { it.copy(fadeInMs = v.toLong()) }
        }
        TransformSlider("Fade Out (${selectedClip.fadeOutMs} ms)", selectedClip.fadeOutMs.toFloat(), 0f..3000f) { v ->
            viewModel.updateSelectedClip { it.copy(fadeOutMs = v.toLong()) }
        }
    }
}

@Composable
private fun TextInspectorPanel(
    selectedClip: TimelineClip?,
    viewModel: VyroStudioViewModel
) {
    val palette = LocalVyroPalette.current
    val existing = selectedClip?.takeIf { it.mediaType == MediaType.TEXT }?.textConfig

    val detectedMediaTitle = viewModel.activeProject.value.detectedMediaTitle
    val fallbackOverlayText = detectedMediaTitle ?: "VYRO9"

    var textValue by remember(selectedClip?.id) { mutableStateOf(existing?.text ?: "") }
    var fontId by remember(selectedClip?.id) { mutableStateOf(existing?.fontFamilyId ?: "space_grotesk") }
    var fontSize by remember(selectedClip?.id) { mutableFloatStateOf(existing?.fontSizeSp ?: 28f) }
    var colorHex by remember(selectedClip?.id) { mutableLongStateOf(existing?.colorHex ?: 0xFFFFFFFF) }
    var bgColorHex by remember(selectedClip?.id) { mutableLongStateOf(existing?.bgColorHex ?: 0x00000000L) }
    var letterSpacingSp by remember(selectedClip?.id) { mutableFloatStateOf(existing?.letterSpacingSp ?: 0f) }
    var uppercase by remember(selectedClip?.id) { mutableStateOf(existing?.uppercase ?: false) }
    var hasShadow by remember(selectedClip?.id) { mutableStateOf(existing?.hasShadow ?: true) }
    var animIn by remember(selectedClip?.id) { mutableStateOf(existing?.animIn ?: TextAnimationType.POP) }
    var selectedFontCategory by remember { mutableStateOf(EditorFontCategory.ALL) }

    OutlinedTextField(
        value = textValue,
        onValueChange = { textValue = it.take(120) },
        label = { Text("Título o texto (opcional)") },
        placeholder = { Text("Auto: $fallbackOverlayText") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("text_overlay_input")
    )

    // Font categories
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        EditorFontCategory.entries.forEach { cat ->
            val active = cat == selectedFontCategory
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) palette.primary.copy(alpha = 0.24f) else palette.surfaceCard)
                    .border(1.dp, if (active) palette.primaryBright else palette.border, RoundedCornerShape(14.dp))
                    .clickable { selectedFontCategory = cat }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = cat.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) palette.primaryBright else palette.textSecondary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    val visibleFonts = remember(selectedFontCategory) {
        if (selectedFontCategory == EditorFontCategory.ALL) {
            VyroFontCatalog.allFonts
        } else {
            VyroFontCatalog.allFonts.filter { it.category == selectedFontCategory }
        }
    }

    // 20 real bundled fonts rendered with their own FontFamily
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        visibleFonts.forEach { fontOpt ->
            val active = fontId == fontOpt.id
            val previewFamily = remember(fontOpt.id) { VyroFontCatalog.resolveComposeFontFamily(fontOpt.id) }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (active) palette.primary else palette.surfaceCard)
                    .border(1.dp, if (active) palette.primaryBright else palette.border, RoundedCornerShape(10.dp))
                    .clickable { fontId = fontOpt.id }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
                    .testTag("font_option_${fontOpt.id}")
            ) {
                Text(
                    text = fontOpt.displayName,
                    fontFamily = previewFamily,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) palette.onPrimary else palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    TransformSlider("Tamaño (${fontSize.toInt()} sp)", fontSize, 14f..54f) { fontSize = it }
    TransformSlider("Espaciado letras (${String.format("%.1f", letterSpacingSp)})", letterSpacingSp, 0f..8f) { letterSpacingSp = it }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Texto:", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
        listOf(0xFFFFFFFF, 0xFFA855F7, 0xFF3B82F6, 0xFFEF4444, 0xFFFACC15, 0xFF000000).forEach { hex ->
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(hex))
                    .border(
                        width = if (colorHex == hex) 2.5.dp else 1.dp,
                        color = if (colorHex == hex) palette.primaryBright else palette.border,
                        shape = CircleShape
                    )
                    .clickable { colorHex = hex }
            )
        }
        Spacer(Modifier.weight(1f))
        Text("Sombra", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
        Switch(checked = hasShadow, onCheckedChange = { hasShadow = it })
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Fondo:", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
        listOf(0x00000000L, 0xCC09090FL, 0xDDA855F7L, 0xEEFFFFFFL, 0xEEFACC15L, 0xDDEF4444L).forEach { bgHex ->
            val isNone = bgHex == 0x00000000L
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (isNone) palette.surfaceCard else Color(bgHex))
                    .border(
                        width = if (bgColorHex == bgHex) 2.5.dp else 1.dp,
                        color = if (bgColorHex == bgHex) palette.primaryBright else palette.border,
                        shape = CircleShape
                    )
                    .clickable { bgColorHex = bgHex },
                contentAlignment = Alignment.Center
            ) {
                if (isNone) {
                    Text("∅", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text("MAYÚS", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
        Switch(checked = uppercase, onCheckedChange = { uppercase = it })
    }

    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        TextAnimationType.entries.forEach { anim ->
            val active = anim == animIn
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (active) palette.primary else palette.surfaceCard)
                    .clickable { animIn = anim }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(anim.label, style = MaterialTheme.typography.labelSmall, color = if (active) palette.onPrimary else palette.textPrimary)
            }
        }
    }

    val builtConfig = TextStyleConfig(
        text = textValue.trim().ifBlank { fallbackOverlayText },
        fontFamilyId = fontId,
        fontSizeSp = fontSize,
        colorHex = colorHex,
        hasShadow = hasShadow,
        animIn = animIn,
        bgColorHex = bgColorHex,
        letterSpacingSp = letterSpacingSp,
        uppercase = uppercase
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (existing != null) {
            Button(
                onClick = { viewModel.updateSelectedTextConfig(builtConfig) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                modifier = Modifier.weight(1f)
            ) {
                Text("Actualizar texto")
            }
        }
        Button(
            onClick = { viewModel.addTextOverlay(builtConfig) },
            colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
            modifier = Modifier.weight(1f).testTag("add_text_overlay_button")
        ) {
            Icon(Icons.Filled.TextFields, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Añadir a pista Texto")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EffectsInspectorPanel(
    selectedClip: TimelineClip?,
    viewModel: VyroStudioViewModel,
    onOpenEffectsGallery: () -> Unit
) {
    val palette = LocalVyroPalette.current
    var selectedCategory by remember { mutableStateOf(EffectCategory.MOVEMENT) }

    Button(
        onClick = onOpenEffectsGallery,
        colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("open_effects_gallery_button")
    ) {
        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Galería Visual de Efectos y Transiciones", fontWeight = FontWeight.SemiBold)
    }

    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        EffectCategory.entries.forEach { cat ->
            val active = cat == selectedCategory
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (active) palette.primary else palette.surfaceCard)
                    .border(1.dp, if (active) palette.primaryBright else palette.border, RoundedCornerShape(16.dp))
                    .clickable { selectedCategory = cat }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("effect_cat_${cat.name}")
            ) {
                Text(cat.label, style = MaterialTheme.typography.labelLarge, color = if (active) palette.onPrimary else palette.textPrimary)
            }
        }
    }

    val categoryEffects = EffectType.entries.filter { it.category == selectedCategory }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        categoryEffects.forEach { efType ->
            val isActive = selectedClip?.effects?.any { it.type == efType } == true
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isActive) palette.primary else palette.surfaceCard)
                    .border(1.dp, if (isActive) palette.primaryBright else palette.border, RoundedCornerShape(12.dp))
                    .clickable {
                        if (selectedClip != null) {
                            viewModel.toggleEffectOnSelectedClip(efType)
                        } else {
                            viewModel.addGlobalEffectLayer(efType)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("effect_chip_${efType.name}")
            ) {
                Text(
                    text = if (isActive) "✓ ${efType.label}" else efType.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isActive) palette.onPrimary else palette.textPrimary
                )
            }
        }
    }

    if (selectedClip != null) {
        if (selectedClip.effects.isEmpty()) {
            Text(
                text = "Toca cualquier efecto para combinarlo en '${selectedClip.name}' o añádelo a la pista global de Efectos.",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )
        } else {
            selectedClip.effects.forEach { applied ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surfaceCard)
                        .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${applied.type.label} (${applied.type.category.label})",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.primaryBright
                        )
                        Row {
                            TextButton(onClick = { viewModel.addGlobalEffectLayer(applied.type) }) {
                                Text("Capa global", style = MaterialTheme.typography.labelSmall)
                            }
                            IconButton(
                                onClick = { viewModel.toggleEffectOnSelectedClip(applied.type) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Quitar efecto", tint = palette.error, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    TransformSlider("Intensidad (${(applied.intensity * 100).toInt()}%)", applied.intensity, 0f..1f) { v ->
                        viewModel.updateEffectParams(applied.id, v, applied.paramA, applied.paramB)
                    }
                    TransformSlider(applied.type.paramALabel, applied.paramA, 0f..1f) { v ->
                        viewModel.updateEffectParams(applied.id, applied.intensity, v, applied.paramB)
                    }
                    TransformSlider(applied.type.paramBLabel, applied.paramB, 0f..1f) { v ->
                        viewModel.updateEffectParams(applied.id, applied.intensity, applied.paramA, v)
                    }
                }
            }
        }
    }
}

@Composable
private fun LayersInspectorPanel(
    project: VyroProject,
    selectedTrackId: String?,
    viewModel: VyroStudioViewModel
) {
    val palette = LocalVyroPalette.current

    Text("Agregar pista multipista", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        TrackType.entries.forEach { t ->
            OutlinedButton(onClick = { viewModel.addTrack(t) }) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(t.label, style = MaterialTheme.typography.labelMedium)
            }
        }
    }

    Text("Orden y control de pistas (${project.tracks.size})", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
    project.tracks.forEachIndexed { idx, track ->
        val selected = track.id == selectedTrackId
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) palette.primary.copy(alpha = 0.14f) else palette.surfaceCard)
                .border(1.dp, if (selected) palette.primaryBright else palette.border, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(track.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${track.type.label} • ${track.clips.size} clips", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
            }
            IconButton(onClick = { viewModel.moveTrack(track.id, -1) }, enabled = idx > 0, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.ArrowUpward, contentDescription = "Subir pista", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = { viewModel.moveTrack(track.id, 1) }, enabled = idx < project.tracks.lastIndex, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.ArrowDownward, contentDescription = "Bajar pista", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
            }
            IconButton(
                onClick = {
                    if (track.type == TrackType.AUDIO) viewModel.toggleTrackMuted(track.id)
                    else viewModel.toggleTrackVisible(track.id)
                },
                modifier = Modifier.size(34.dp)
            ) {
                val icon = if (track.type == TrackType.AUDIO) {
                    if (track.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp
                } else {
                    if (track.visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff
                }
                Icon(icon, contentDescription = "Alternar visibilidad/silencio", tint = palette.primaryBright, modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = { viewModel.toggleTrackLocked(track.id) }, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (track.locked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                    contentDescription = "Bloquear pista",
                    tint = if (track.locked) palette.warning else palette.textMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
            val canRemoveTrack = track.clips.isEmpty() &&
                (track.type != TrackType.VIDEO || project.tracks.count { it.type == TrackType.VIDEO } > 1)
            if (canRemoveTrack) {
                IconButton(onClick = { viewModel.removeTrack(track.id) }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = LocalVyroStrings.current.removeEmptyTrack,
                        tint = palette.error,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    tag: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalVyroPalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (isDestructive) palette.error.copy(alpha = 0.14f) else palette.surfaceCard)
            .border(1.dp, if (isDestructive) palette.error.copy(alpha = 0.5f) else palette.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (isDestructive) palette.error else palette.primaryBright,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isDestructive) palette.error else palette.textPrimary,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun TransformSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    val palette = LocalVyroPalette.current
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
            Text(String.format("%.2f", value), style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = palette.primaryBright, activeTrackColor = palette.primary)
        )
    }
}
