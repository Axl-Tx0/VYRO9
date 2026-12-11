package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.TemplateCategory
import com.example.model.TemplatesCatalog
import com.example.model.VyroTemplate
import com.example.ui.components.VyroGoldCrown
import com.example.ui.theme.LocalVyroPalette
import com.example.ui.theme.LocalVyroStrings

@Composable
fun TemplatesScreen(
    isAdaptiveWide: Boolean,
    hasActiveClips: Boolean,
    isPro: Boolean = false,
    onBackToHome: (() -> Unit)? = null,
    onCreateFromTemplate: (VyroTemplate) -> Unit,
    onApplyStyleToCurrent: (VyroTemplate) -> Unit
) {
    val palette = LocalVyroPalette.current
    val strings = LocalVyroStrings.current
    var query by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf<TemplateCategory?>(TemplateCategory.TRENDING) }
    var pendingTemplate by remember { mutableStateOf<VyroTemplate?>(null) }

    val filtered = remember(query, selectedCategory) {
        TemplatesCatalog.allTemplates.filter { tpl ->
            val matchCat = selectedCategory == null || tpl.category == selectedCategory
            val matchQ = query.isBlank() ||
                tpl.title.contains(query, ignoreCase = true) ||
                tpl.subtitle.contains(query, ignoreCase = true)
            matchCat && matchQ
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 1040.dp)
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // Top bar matching Reference Image 2: Back arrow + "Plantillas" + Search icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onBackToHome != null) {
                        IconButton(
                            onClick = onBackToHome,
                            modifier = Modifier.testTag("templates_back_button")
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
                        text = strings.templates,
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPro) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFFF59E0B).copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VyroGoldCrown(size = 14.dp)
                            Spacer(Modifier.width(4.dp))
                            Text("PRO", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFDE047), fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    IconButton(
                        onClick = {
                            searchExpanded = !searchExpanded
                            if (!searchExpanded) query = ""
                        },
                        modifier = Modifier.testTag("templates_search_toggle")
                    ) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = "Buscar plantillas",
                            tint = palette.textPrimary
                        )
                    }
                }
            }

            AnimatedVisibility(visible = searchExpanded) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Buscar Tendencia, AMV, Reels, Intros...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )
            }

            Spacer(Modifier.height(8.dp))

            // Pill tabs matching Screenshot 2: Tendencia | AMV | Reels | Intros | Todas...
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TemplateCategory.entries.forEach { cat ->
                    TemplateCatChip(
                        label = cat.label,
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat }
                    )
                }
                TemplateCatChip(
                    label = "Todas",
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null }
                )
            }

            Spacer(Modifier.height(14.dp))

            // 3-column tall portrait grid matching Screenshot 2
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (isAdaptiveWide) 4 else 3),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { tpl ->
                    TemplatePortraitCard(
                        template = tpl,
                        onClick = { pendingTemplate = tpl }
                    )
                }
            }
        }
    }

    pendingTemplate?.let { tpl ->
        val lockedForFreeUser = tpl.isPro && !isPro
        AlertDialog(
            onDismissRequest = { pendingTemplate = null },
            containerColor = palette.surfaceElevated,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (tpl.isPro) {
                        VyroGoldCrown(size = 20.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(tpl.title, color = palette.textPrimary)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tpl.subtitle, color = palette.textSecondary, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${tpl.aspectRatio.label} • ${tpl.fps.value} FPS • ${tpl.bpm} BPM • ${tpl.effects.joinToString { it.type.label }}",
                        color = palette.primaryBright,
                        style = MaterialTheme.typography.labelMedium
                    )
                    if (lockedForFreeUser) {
                        Text(
                            text = "Esta plantilla requiere acceso PRO. Solicita al administrador que active tu correo como Pro en Ajustes.",
                            color = Color(0xFFFDE047),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                if (!lockedForFreeUser) {
                    TextButton(
                        onClick = {
                            pendingTemplate = null
                            onCreateFromTemplate(tpl)
                        }
                    ) {
                        Text("Usar plantilla", color = palette.primaryBright, fontWeight = FontWeight.Bold)
                    }
                } else {
                    TextButton(onClick = { pendingTemplate = null }) {
                        Text("Entendido", color = Color(0xFFFDE047), fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                if (!lockedForFreeUser && hasActiveClips) {
                    TextButton(
                        onClick = {
                            pendingTemplate = null
                            onApplyStyleToCurrent(tpl)
                        }
                    ) {
                        Text("Aplicar al actual", color = palette.textPrimary)
                    }
                } else {
                    TextButton(onClick = { pendingTemplate = null }) {
                        Text("Cerrar", color = palette.textSecondary)
                    }
                }
            }
        )
    }
}

@Composable
private fun TemplateCatChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalVyroPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(if (selected) palette.primary else palette.surfaceElevated)
            .border(
                width = 1.dp,
                color = if (selected) palette.primaryBright else palette.border.copy(alpha = 0.5f),
                shape = RoundedCornerShape(24.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp)
            .testTag("template_cat_$label")
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) palette.onPrimary else palette.textSecondary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun TemplatePortraitCard(
    template: VyroTemplate,
    onClick: () -> Unit
) {
    val palette = LocalVyroPalette.current
    val c1 = Color(template.accentHex)
    val c2 = Color(template.secondaryHex)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.68f)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A0A14), c2.copy(alpha = 0.85f), c1)
                )
            )
            .border(1.dp, palette.border.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("template_card_${template.id}")
    ) {
        // Atmospheric stylized artwork matching Screenshot 2
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(c1.copy(alpha = 0.65f), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.38f),
                    radius = w * 0.65f
                ),
                center = Offset(w * 0.5f, h * 0.38f),
                radius = w * 0.65f
            )

            // Stylized horizon / reflections / V-shape depending on template
            if (template.titleOverlay == "V") {
                val vPath = Path().apply {
                    moveTo(w * 0.16f, h * 0.22f)
                    lineTo(w * 0.36f, h * 0.22f)
                    lineTo(w * 0.50f, h * 0.56f)
                    lineTo(w * 0.64f, h * 0.22f)
                    lineTo(w * 0.84f, h * 0.22f)
                    lineTo(w * 0.55f, h * 0.72f)
                    lineTo(w * 0.45f, h * 0.72f)
                    close()
                }
                drawPath(
                    path = vPath,
                    brush = Brush.linearGradient(listOf(Color(0xFF00F0FF), Color(0xFFD946EF)))
                )
            } else {
                // Atmospheric silhouette & neon horizon lines
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))
                    ),
                    topLeft = Offset(0f, h * 0.55f),
                    size = Size(w, h * 0.45f)
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.55f),
                    radius = w * 0.14f,
                    center = Offset(w * 0.5f, h * 0.34f)
                )
                drawOval(
                    color = Color.Black.copy(alpha = 0.62f),
                    topLeft = Offset(w * 0.28f, h * 0.48f),
                    size = Size(w * 0.44f, h * 0.44f)
                )
            }
        }

        // Center dramatic text overlay like "EDIT" in Screenshot 2
        if (template.titleOverlay.isNotBlank() && template.titleOverlay != "V") {
            Text(
                text = template.titleOverlay,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 6.dp)
            )
        }

        // Subtle top-left title tag
        Text(
            text = template.title,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 7.dp, end = 34.dp, bottom = 7.dp)
        )

        // Gold Crown Pro badge in bottom-right corner matching Screenshot 2
        if (template.isPro) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(4.dp)
            ) {
                VyroGoldCrown(size = 15.dp)
            }
        }
    }
}
