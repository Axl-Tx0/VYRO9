package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.media.ExportUiState
import com.example.model.ExportFormat
import com.example.model.ExportFps
import com.example.model.ExportQuality
import com.example.model.ExportResolution
import com.example.model.VyroProject
import com.example.ui.theme.LocalVyroPalette
import com.example.ui.theme.LocalVyroStrings
import com.example.viewmodel.formatShortDuration
import java.io.File

@Composable
fun ExportScreen(
    project: VyroProject,
    exportState: ExportUiState,
    isPro: Boolean = false,
    onBack: () -> Unit,
    onStartExport: (String, ExportResolution, ExportFps, ExportQuality, ExportFormat) -> Unit,
    onCancelExport: () -> Unit,
    onResetExport: () -> Unit
) {
    val palette = LocalVyroPalette.current
    val strings = LocalVyroStrings.current
    val context = LocalContext.current

    BackHandler(onBack = onBack)

    val autoExportTitle = remember(project.id, project.name, project.tracks) {
        project.detectedMediaTitle
            ?: project.name.takeIf { !VyroProject.isPlaceholderTitle(it) }
            ?: "VYRO9_Export"
    }
    var fileName by remember(project.id) {
        mutableStateOf(
            if (project.isAutoTitle || VyroProject.isPlaceholderTitle(project.name)) "" else project.name
        )
    }
    var resolution by remember(project.id) { mutableStateOf(project.resolution) }
    var fps by remember(project.id) { mutableStateOf(project.fps) }
    var quality by remember { mutableStateOf(ExportQuality.HIGH) }
    var format by remember { mutableStateOf(ExportFormat.MP4_H264) }
    var qualityMenuOpen by remember { mutableStateOf(false) }

    val resolvedExportName = fileName.trim().ifBlank { autoExportTitle }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        onStartExport(resolvedExportName, resolution, fps, quality, format)
    }

    val (wPx, hPx) = resolution.dimensionsFor(project.aspectRatio)
    val estMb = ((project.totalDurationMs.coerceAtLeast(1000L) / 1000.0) * quality.bitrateMbps / 8.0)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("export_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver al editor",
                        tint = palette.textPrimary
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = strings.exportLabel,
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Thumbnail preview header matching screenshot
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(palette.primaryDeep, palette.surfaceElevated)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val thumb = project.primaryThumbnailPath
                        if (!thumb.isNullOrBlank() && File(thumb).exists()) {
                            AsyncImage(
                                model = File(thumb),
                                contentDescription = project.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth(0.75f)
                                    .aspectRatio(project.aspectRatio.ratioFloat.coerceIn(0.6f, 2.0f))
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        if (!isPro) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(10.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "VYRO9",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.7f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${project.aspectRatio.label} • ${formatShortDuration(project.totalDurationMs)} • ${wPx}x${hPx}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }
                }

                // Filename
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${strings.fileNameLabel} (opcional)", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                        OutlinedTextField(
                            value = fileName,
                            onValueChange = { fileName = it.take(64) },
                            placeholder = { Text("Auto: $autoExportTitle") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("export_filename_input")
                        )
                    }
                }

                // Resolution chips (720p HD, 1080p FHD, 2K QHD, 4K UHD)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(strings.resolutionLabel, style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExportResolution.entries.forEach { res ->
                                val selected = res == resolution
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) palette.primary else palette.surfaceElevated)
                                        .border(
                                            1.dp,
                                            if (selected) palette.primaryBright else palette.border,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable(enabled = exportState !is ExportUiState.Exporting) {
                                            resolution = res
                                        }
                                        .padding(vertical = 10.dp)
                                        .testTag("export_res_${res.label}"),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = res.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (selected) palette.onPrimary else palette.textPrimary
                                    )
                                    Text(
                                        text = res.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) palette.onPrimary.copy(alpha = 0.85f) else palette.textMuted
                                    )
                                }
                            }
                        }
                    }
                }

                // FPS chips (24, 30, 60)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("FPS", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExportFps.entries.forEach { option ->
                                val selected = option == fps
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) palette.primary else palette.surfaceElevated)
                                        .border(
                                            1.dp,
                                            if (selected) palette.primaryBright else palette.border,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable(enabled = exportState !is ExportUiState.Exporting) {
                                            fps = option
                                        }
                                        .testTag("export_fps_${option.value}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${option.value}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (selected) palette.onPrimary else palette.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                // Quality dropdown & Format selector
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(strings.qualityLabel, style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                        Box {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.surfaceElevated)
                                    .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                                    .clickable(enabled = exportState !is ExportUiState.Exporting) {
                                        qualityMenuOpen = true
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${quality.label} • ${quality.bitrateMbps} Mbps",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = palette.textPrimary
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = palette.textSecondary
                                )
                            }
                            DropdownMenu(
                                expanded = qualityMenuOpen,
                                onDismissRequest = { qualityMenuOpen = false }
                            ) {
                                ExportQuality.entries.forEach { q ->
                                    DropdownMenuItem(
                                        text = { Text("${q.label} (${q.bitrateMbps} Mbps)") },
                                        onClick = {
                                            quality = q
                                            qualityMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExportFormat.entries.forEach { fmt ->
                                val selected = fmt == format
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) palette.primary.copy(alpha = 0.2f) else palette.surfaceElevated)
                                        .border(
                                            1.dp,
                                            if (selected) palette.primaryBright else palette.border,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable(enabled = exportState !is ExportUiState.Exporting) {
                                            format = fmt
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = fmt.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) palette.primaryBright else palette.textSecondary
                                    )
                                }
                            }
                        }

                        Text(
                            text = if (isPro) {
                                "Destino: Películas/VYRO9/ • Sin marca de agua (PRO) • Tamaño estimado: ${String.format("%.1f", estMb)} MB"
                            } else {
                                "Destino: Películas/VYRO9/ • Marca de agua VYRO9 (abajo izquierda) • Tamaño estimado: ${String.format("%.1f", estMb)} MB"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isPro) palette.primaryBright else palette.textMuted
                        )
                    }
                }

                // Export Action / Progress / Result
                item {
                    when (exportState) {
                        is ExportUiState.Idle -> {
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        onStartExport(resolvedExportName, resolution, fps, quality, format)
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.primary,
                                    contentColor = palette.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("start_export_button")
                            ) {
                                Icon(Icons.Filled.Upload, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = strings.startExport,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        is ExportUiState.Exporting -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(palette.surfaceElevated)
                                    .border(1.dp, palette.primaryBright, RoundedCornerShape(16.dp))
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = exportState.stageLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = "${exportState.progressPercent}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = palette.primaryBright
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { exportState.progressPercent / 100f },
                                    color = palette.primaryBright,
                                    trackColor = palette.surfaceCard,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                )
                                OutlinedButton(
                                    onClick = onCancelExport,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cancel_export_button")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = null, tint = palette.error)
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.cancelRender, color = palette.error)
                                }
                            }
                        }

                        is ExportUiState.Completed -> {
                            val sizeMb = exportState.fileSizeBytes / (1024.0 * 1024.0)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(palette.success.copy(alpha = 0.12f))
                                    .border(1.dp, palette.success, RoundedCornerShape(16.dp))
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = palette.success)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Exportación completada (${String.format("%.2f", sizeMb)} MB)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary
                                    )
                                }
                                Text(
                                    text = if (exportState.mediaStoreUri != null) {
                                        "Guardado en Películas/VYRO9/ y verificado correctamente."
                                    } else {
                                        "Archivo MP4 generado en ${exportState.outputFilePath}"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = {
                                            val file = File(exportState.outputFilePath)
                                            val shareUri = exportState.mediaStoreUri ?: FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.fileprovider",
                                                file
                                            )
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = "video/mp4"
                                                putExtra(Intent.EXTRA_STREAM, shareUri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(intent, "Compartir video VYRO9"))
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                                    ) {
                                        Icon(Icons.Filled.Share, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.share)
                                    }
                                    OutlinedButton(
                                        onClick = onResetExport,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(strings.newExport, color = palette.textPrimary)
                                    }
                                }
                            }
                        }

                        is ExportUiState.Failed -> {
                            Surface(
                                color = palette.error.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(exportState.message, color = palette.error, style = MaterialTheme.typography.bodyMedium)
                                    OutlinedButton(onClick = onResetExport) {
                                        Text("Reintentar", color = palette.textPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
