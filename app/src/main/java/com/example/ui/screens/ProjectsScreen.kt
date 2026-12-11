package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AspectRatioPreset
import com.example.model.MediaType
import com.example.model.VyroProject
import com.example.ui.theme.LocalVyroPalette
import com.example.ui.theme.LocalVyroStrings
import com.example.viewmodel.ProjectsUiState

@Composable
fun ProjectsScreen(
    projectsState: ProjectsUiState,
    onCreateProject: (String, AspectRatioPreset, Pair<Uri, MediaType>?) -> Unit,
    onOpenProject: (VyroProject) -> Unit,
    onRenameProject: (VyroProject, String) -> Unit,
    onDuplicateProject: (VyroProject) -> Unit,
    onDeleteProject: (String) -> Unit,
    onExportVyroFile: (VyroProject) -> Unit,
    onImportVyroFile: () -> Unit
) {
    val palette = LocalVyroPalette.current
    val strings = LocalVyroStrings.current
    var query by remember { mutableStateOf("") }
    var selectedRatio by remember { mutableStateOf<AspectRatioPreset?>(null) }
    var showNewDialog by remember { mutableStateOf(false) }
    var projectToRename by remember { mutableStateOf<VyroProject?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.myProjects,
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = onImportVyroFile,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surfaceElevated)
                            .testTag("import_vyro_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FileOpen,
                            contentDescription = "Importar archivo .vyro9",
                            tint = palette.textPrimary
                        )
                    }
                    IconButton(
                        onClick = { showNewDialog = true },
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.primary)
                            .testTag("projects_new_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Nuevo proyecto",
                            tint = palette.onPrimary
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Buscar por nombre o plantilla...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RatioFilterChip(
                    label = "Todos",
                    selected = selectedRatio == null,
                    onClick = { selectedRatio = null }
                )
                AspectRatioPreset.entries.forEach { ratio ->
                    RatioFilterChip(
                        label = ratio.label,
                        selected = selectedRatio == ratio,
                        onClick = { selectedRatio = ratio }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            when (projectsState) {
                is ProjectsUiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.primaryBright)
                    }
                }
                is ProjectsUiState.Error -> {
                    Text(
                        text = projectsState.message,
                        color = palette.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                is ProjectsUiState.Success -> {
                    val filtered = projectsState.projects.filter { proj ->
                        val matchesQ = query.isBlank() ||
                            proj.name.contains(query, ignoreCase = true) ||
                            (proj.templateTag?.contains(query, ignoreCase = true) == true)
                        val matchesR = selectedRatio == null || proj.aspectRatio == selectedRatio
                        matchesQ && matchesR
                    }
                    if (filtered.isEmpty()) {
                        EmptyProjectsCard(onCreateClick = { showNewDialog = true })
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filtered, key = { it.id }) { proj ->
                                ProjectListCard(
                                    project = proj,
                                    onOpen = { onOpenProject(proj) },
                                    onRename = { projectToRename = proj },
                                    onDuplicate = { onDuplicateProject(proj) },
                                    onExportVyro = { onExportVyroFile(proj) },
                                    onDelete = { onDeleteProject(proj.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewDialog) {
        NewProjectDialog(
            onDismiss = { showNewDialog = false },
            onConfirm = { name, ratio, initialMedia ->
                showNewDialog = false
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
}

@Composable
private fun RatioFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalVyroPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) palette.primary else palette.surfaceElevated)
            .border(1.dp, if (selected) palette.primaryBright else palette.border, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) palette.onPrimary else palette.textSecondary
        )
    }
}
