package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.remote.UserRoleInfo
import com.example.media.MediaInspector
import com.example.model.AspectRatioPreset
import com.example.model.MediaType
import com.example.model.VyroProject
import com.example.ui.components.VyroGoldCrown
import com.example.ui.components.VyroVEmblem
import com.example.ui.components.VyroWordmark
import com.example.ui.theme.LocalVyroPalette
import com.example.ui.theme.LocalVyroStrings
import com.example.viewmodel.ProjectsUiState
import com.example.viewmodel.formatShortDuration
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeDashboardScreen(
    projectsState: ProjectsUiState,
    userRole: UserRoleInfo = UserRoleInfo(),
    onCreateProject: (String, AspectRatioPreset, Pair<Uri, MediaType>?) -> Unit,
    onOpenProject: (VyroProject) -> Unit,
    onQuickEditVideo: () -> Unit,
    onOpenAi: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenAllProjects: () -> Unit,
    onOpenSettings: () -> Unit,
    onRenameProject: (VyroProject, String) -> Unit,
    onDuplicateProject: (VyroProject) -> Unit,
    onDeleteProject: (String) -> Unit,
    onExportVyroFile: (VyroProject) -> Unit
) {
    val palette = LocalVyroPalette.current
    val strings = LocalVyroStrings.current
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var projectToRename by remember { mutableStateOf<VyroProject?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header bar matching reference sheet
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Menu,
                                contentDescription = "Menú y Configuración",
                                tint = palette.textPrimary
                            )
                        }
                        VyroVEmblem(size = 28.dp)
                        Spacer(Modifier.width(8.dp))
                        VyroWordmark(fontSizeSp = 20f)
                        if (userRole.isPro) {
                            Spacer(Modifier.width(8.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFFF59E0B).copy(alpha = 0.16f))
                                    .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                VyroGoldCrown(size = 12.dp)
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = userRole.badgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFDE047),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showHelpDialog = true },
                            modifier = Modifier.testTag("home_help_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = "Ayuda",
                                tint = palette.textSecondary
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_gear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Configuración",
                                tint = palette.primaryBright
                            )
                        }
                    }
                }
            }

            // Primary "+ Nuevo proyecto" hero CTA matching reference
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(108.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(palette.primaryBright, palette.primary, palette.primaryDeep)
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
                        .clickable { showNewProjectDialog = true }
                        .testTag("new_project_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Nuevo proyecto",
                            tint = palette.onPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = strings.newProject,
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.onPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 2x2 Quick Studio Grid: Editar video | IA Creativa | Plantillas | Proyectos
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DashboardTile(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Filled.MovieCreation,
                            label = strings.editVideo,
                            tag = "tile_edit_video",
                            onClick = onQuickEditVideo
                        )
                        DashboardTile(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Filled.AutoAwesome,
                            label = strings.creativeAi,
                            tag = "tile_creative_ai",
                            onClick = onOpenAi
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DashboardTile(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Filled.Layers,
                            label = strings.templates,
                            tag = "tile_templates",
                            onClick = onOpenTemplates
                        )
                        DashboardTile(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Filled.Folder,
                            label = strings.myProjects,
                            tag = "tile_projects",
                            onClick = onOpenAllProjects
                        )
                    }
                }
            }

            // Proyectos recientes header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.recentProjects,
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary
                    )
                    TextButton(
                        onClick = onOpenAllProjects,
                        modifier = Modifier.testTag("home_see_all_projects")
                    ) {
                        Text(
                            text = strings.seeAll,
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.primaryBright
                        )
                    }
                }
            }

            // Recent projects list
            when (projectsState) {
                is ProjectsUiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = palette.primaryBright)
                        }
                    }
                }
                is ProjectsUiState.Error -> {
                    item {
                        Text(
                            text = projectsState.message,
                            color = palette.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                is ProjectsUiState.Success -> {
                    val recents = projectsState.projects.take(6)
                    if (recents.isEmpty()) {
                        item {
                            EmptyProjectsCard(onCreateClick = { showNewProjectDialog = true })
                        }
                    } else {
                        items(recents, key = { it.id }) { project ->
                            ProjectListCard(
                                project = project,
                                onOpen = { onOpenProject(project) },
                                onRename = { projectToRename = project },
                                onDuplicate = { onDuplicateProject(project) },
                                onExportVyro = { onExportVyroFile(project) },
                                onDelete = { onDeleteProject(project.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewProjectDialog) {
        NewProjectDialog(
            onDismiss = { showNewProjectDialog = false },
            onConfirm = { name, ratio, initialMedia ->
                showNewProjectDialog = false
                onCreateProject(name, ratio, initialMedia)
            }
        )
    }

    projectToRename?.let { target ->
        RenameProjectDialog(
            initialName = target.name,
            onDismiss = { projectToRename = null },
            onConfirm = { newName ->
                onRenameProject(target, newName)
                projectToRename = null
            }
        )
    }

    if (showHelpDialog) {
        VyroHelpDialog(onDismiss = { showHelpDialog = false })
    }
}

@Composable
private fun DashboardTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    val palette = LocalVyroPalette.current
    Column(
        modifier = modifier
            .height(92.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = palette.textPrimary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ProjectListCard(
    project: VyroProject,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onExportVyro: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalVyroPalette.current
    var menuExpanded by remember { mutableStateOf(false) }
    val dateFmt = remember { SimpleDateFormat("dd MMM • HH:mm", Locale.getDefault()) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .padding(12.dp)
            .testTag("project_card_${project.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 84.dp, height = 56.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.linearGradient(
                        listOf(palette.primaryDeep, palette.surfaceCard)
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
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.VideoFile,
                    contentDescription = null,
                    tint = palette.primaryBright,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = project.name,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "${formatShortDuration(project.totalDurationMs)} • ${project.resolution.label} • ${project.aspectRatio.label}",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Modificado: ${dateFmt.format(Date(project.updatedAtMs))}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("project_menu_${project.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Opciones de proyecto",
                    tint = palette.textSecondary
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Abrir en el Editor") },
                    onClick = { menuExpanded = false; onOpen() }
                )
                DropdownMenuItem(
                    text = { Text("Renombrar") },
                    onClick = { menuExpanded = false; onRename() }
                )
                DropdownMenuItem(
                    text = { Text("Duplicar") },
                    onClick = { menuExpanded = false; onDuplicate() }
                )
                DropdownMenuItem(
                    text = { Text("Guardar archivo .vyro9") },
                    onClick = { menuExpanded = false; onExportVyro() }
                )
                DropdownMenuItem(
                    text = { Text("Eliminar", color = palette.error) },
                    onClick = { menuExpanded = false; onDelete() }
                )
            }
        }
    }
}

@Composable
fun EmptyProjectsCard(onCreateClick: () -> Unit) {
    val palette = LocalVyroPalette.current
    val strings = LocalVyroStrings.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surface)
            .border(1.dp, palette.border, RoundedCornerShape(18.dp))
            .clickable(onClick = onCreateClick)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Filled.MovieCreation,
            contentDescription = null,
            tint = palette.primaryBright,
            modifier = Modifier.size(36.dp)
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = strings.noProjectsYet,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = strings.noProjectsHint,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary
        )
    }
}

@Composable
fun NewProjectDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, AspectRatioPreset, Pair<Uri, MediaType>?) -> Unit
) {
    val palette = LocalVyroPalette.current
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var selectedRatio by remember { mutableStateOf(AspectRatioPreset.RATIO_16_9) }
    var pickedMedia by remember { mutableStateOf<Pair<Uri, MediaType>?>(null) }
    var detectedTitlePreview by remember { mutableStateOf<String?>(null) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedMedia = uri to MediaType.VIDEO
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickedMedia = uri to MediaType.AUDIO
        }
    }

    LaunchedEffect(pickedMedia) {
        val current = pickedMedia
        if (current == null) {
            detectedTitlePreview = null
        } else {
            val (title, _) = MediaInspector.peekMediaTitle(context, current.first, current.second)
            detectedTitlePreview = title
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = {
            Text("Nuevo proyecto VYRO9", color = palette.textPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text("Título del proyecto (opcional)") },
                    placeholder = {
                        Text(
                            detectedTitlePreview?.let { "Auto: $it" }
                                ?: "Se detectará de tu canción o video"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_project_title_input")
                )
                Text(
                    text = "Si lo dejas vacío, el título se detecta automáticamente al elegir una canción o video.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        modifier = Modifier.weight(1f).testTag("new_project_pick_video")
                    ) {
                        Icon(Icons.Filled.VideoFile, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.primaryBright)
                        Spacer(Modifier.width(4.dp))
                        Text("Video", color = palette.textPrimary, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { audioPicker.launch(arrayOf("audio/*")) },
                        modifier = Modifier.weight(1f).testTag("new_project_pick_audio")
                    ) {
                        Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.primaryBright)
                        Spacer(Modifier.width(4.dp))
                        Text("Canción", color = palette.textPrimary, maxLines = 1)
                    }
                }

                if (pickedMedia != null) {
                    Surface(
                        color = palette.primary.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.primaryBright.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Detectado: ${detectedTitlePreview ?: "Leyendo título..."}",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.primaryBright,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { pickedMedia = null },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Quitar selección",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Relación de aspecto",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AspectRatioPreset.entries.forEach { ratio ->
                        val active = ratio == selectedRatio
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.primary else palette.surfaceCard)
                                .border(1.dp, if (active) palette.primaryBright else palette.border, RoundedCornerShape(10.dp))
                                .clickable { selectedRatio = ratio },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = ratio.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) palette.onPrimary else palette.textPrimary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val effectiveName = name.trim().ifBlank { detectedTitlePreview.orEmpty() }
                onConfirm(effectiveName, selectedRatio, pickedMedia)
            }) {
                Text("Crear y editar", color = palette.primaryBright, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = palette.textSecondary)
            }
        }
    )
}

@Composable
fun RenameProjectDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val palette = LocalVyroPalette.current
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = { Text("Renombrar proyecto", color = palette.textPrimary) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(80) },
                singleLine = true,
                label = { Text("Nuevo nombre") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onConfirm(name) }) {
                Text("Guardar", color = palette.primaryBright)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = palette.textSecondary)
            }
        }
    )
}

@Composable
fun VyroHelpDialog(onDismiss: () -> Unit) {
    val palette = LocalVyroPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceElevated,
        title = { Text("Guía rápida • VYRO9 Studio", color = palette.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("1. Importa videos, fotos o música con el botón '+' en la línea de tiempo.", color = palette.textSecondary, style = MaterialTheme.typography.bodyMedium)
                Text("2. Toca un clip para recortar, dividir, cambiar velocidad, congelar fotograma o animar keyframes.", color = palette.textSecondary, style = MaterialTheme.typography.bodyMedium)
                Text("3. Aplica efectos (Movimiento, Iluminación, Distorsión, Cinematográficos) y transiciones desde la barra inferior.", color = palette.textSecondary, style = MaterialTheme.typography.bodyMedium)
                Text("4. Usa IA Creativa para detectar cortes al ritmo, generar subtítulos o crear una edición inicial.", color = palette.textSecondary, style = MaterialTheme.typography.bodyMedium)
                Text("5. Exporta en MP4 real (720p a 4K, 24/30/60 FPS) con Media3 Transformer.", color = palette.textSecondary, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Entendido", color = palette.primaryBright)
            }
        }
    )
}
