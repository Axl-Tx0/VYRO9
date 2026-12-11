package com.example.ui.editor

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.EffectCategory
import com.example.model.EffectType
import com.example.model.TimelineClip
import com.example.model.TransitionType
import com.example.ui.theme.LocalVyroPalette

private enum class EffectsFilterTab(val label: String) {
    ALL("Todos"),
    TRANSITIONS("Transiciones"),
    MOVEMENT("Movimiento"),
    GLITCH("Glitch"),
    LIGHTING("Iluminación"),
    CINEMATIC("Cinematográficos")
}

private sealed class VisualFxItem(
    val key: String,
    val displayLabel: String,
    val primaryColor: Color,
    val secondaryColor: Color,
    val styleTag: String
) {
    class EffectItem(
        key: String,
        displayLabel: String,
        primaryColor: Color,
        secondaryColor: Color,
        styleTag: String,
        val effectType: EffectType
    ) : VisualFxItem(key, displayLabel, primaryColor, secondaryColor, styleTag)

    class TransitionItem(
        key: String,
        displayLabel: String,
        primaryColor: Color,
        secondaryColor: Color,
        styleTag: String,
        val transitionType: TransitionType
    ) : VisualFxItem(key, displayLabel, primaryColor, secondaryColor, styleTag)
}

@Composable
fun EffectsGalleryModal(
    selectedClip: TimelineClip?,
    isWideScreen: Boolean,
    onDismiss: () -> Unit,
    onToggleEffect: (EffectType) -> Unit,
    onSelectTransition: (TransitionType) -> Unit
) {
    val palette = LocalVyroPalette.current
    var activeFilter by remember { mutableStateOf(EffectsFilterTab.ALL) }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val catalogItems = remember { buildVisualEffectsCatalog() }

    val filteredItems = remember(activeFilter, searchQuery, catalogItems) {
        catalogItems.filter { item ->
            val matchesFilter = when (activeFilter) {
                EffectsFilterTab.ALL -> true
                EffectsFilterTab.TRANSITIONS -> item is VisualFxItem.TransitionItem
                EffectsFilterTab.MOVEMENT -> item is VisualFxItem.EffectItem && item.effectType.category == EffectCategory.MOVEMENT
                EffectsFilterTab.GLITCH -> item is VisualFxItem.EffectItem && item.effectType.category == EffectCategory.DISTORTION
                EffectsFilterTab.LIGHTING -> item is VisualFxItem.EffectItem && item.effectType.category == EffectCategory.LIGHTING
                EffectsFilterTab.CINEMATIC -> item is VisualFxItem.EffectItem && item.effectType.category == EffectCategory.CINEMATIC
            }
            val matchesQuery = searchQuery.isBlank() ||
                item.displayLabel.contains(searchQuery, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(onBack = onDismiss)
        Surface(
            color = palette.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 980.dp)
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    // Header matching Reference Screenshot 4: Back Arrow + "Efectos" + Search Icon
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("effects_gallery_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Cerrar efectos",
                                    tint = palette.textPrimary
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Efectos (${filteredItems.size})",
                                style = MaterialTheme.typography.headlineMedium,
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        IconButton(
                            onClick = {
                                searchExpanded = !searchExpanded
                                if (!searchExpanded) searchQuery = ""
                            },
                            modifier = Modifier.testTag("effects_gallery_search_toggle")
                        ) {
                            Icon(
                                imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = "Buscar efecto",
                                tint = palette.textPrimary
                            )
                        }
                    }

                    AnimatedVisibility(visible = searchExpanded) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Buscar Desenfoque, Zoom, Glitch, Vintage...") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    // Category pills matching Screenshot 4
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EffectsFilterTab.entries.forEach { tab ->
                            val selected = tab == activeFilter
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(if (selected) palette.primary else palette.surfaceElevated)
                                    .border(
                                        1.dp,
                                        if (selected) palette.primaryBright else palette.border.copy(alpha = 0.5f),
                                        RoundedCornerShape(24.dp)
                                    )
                                    .clickable { activeFilter = tab }
                                    .padding(horizontal = 16.dp, vertical = 9.dp)
                                    .testTag("effects_filter_${tab.name}")
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) palette.onPrimary else palette.textSecondary,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (isWideScreen) 5 else 3),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = filteredItems,
                            key = { it.key },
                            contentType = { item -> if (item is VisualFxItem.TransitionItem) "transition" else "effect" }
                        ) { item ->
                            val isActive = when (item) {
                                is VisualFxItem.EffectItem -> selectedClip?.effects?.any { it.type == item.effectType } == true
                                is VisualFxItem.TransitionItem -> selectedClip?.transitionIn == item.transitionType && item.transitionType != TransitionType.NONE
                            }
                            VisualEffectTile(
                                item = item,
                                isActive = isActive,
                                onClick = {
                                    when (item) {
                                        is VisualFxItem.EffectItem -> onToggleEffect(item.effectType)
                                        is VisualFxItem.TransitionItem -> onSelectTransition(item.transitionType)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VisualEffectTile(
    item: VisualFxItem,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalVyroPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("visual_fx_tile_${item.key}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.radialGradient(
                        colors = listOf(item.primaryColor, item.secondaryColor, Color(0xFF0A0A12))
                    )
                )
                .border(
                    width = if (isActive) 2.5.dp else 1.dp,
                    color = if (isActive) palette.primaryBright else palette.border.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp)
                )
        ) {
            // Custom stylized visual effect artwork matching Screenshot 4
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cx = w * 0.5f
                val cy = h * 0.48f

                when (item.styleTag) {
                    "blur" -> {
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color.White.copy(alpha = 0.25f), Color.Transparent),
                                center = Offset(cx, cy),
                                radius = w * 0.36f
                            ),
                            center = Offset(cx, cy),
                            radius = w * 0.36f
                        )
                        drawCircle(Color(0xFF0F172A).copy(alpha = 0.45f), radius = w * 0.16f, center = Offset(cx, cy * 0.8f))
                    }
                    "zoom" -> {
                        for (i in 0 until 12) {
                            val angle = (i * 30.0) * Math.PI / 180.0
                            drawLine(
                                color = Color(0xFF38BDF8).copy(alpha = 0.6f),
                                start = Offset(cx, cy),
                                end = Offset(cx + (w * 0.6f * kotlin.math.cos(angle)).toFloat(), cy + (h * 0.6f * kotlin.math.sin(angle)).toFloat()),
                                strokeWidth = 2.5f
                            )
                        }
                        drawCircle(Color.White.copy(alpha = 0.85f), radius = w * 0.12f, center = Offset(cx, cy))
                    }
                    "glitch" -> {
                        drawRect(Color(0xFF00FFFF).copy(alpha = 0.55f), topLeft = Offset(w * 0.14f, h * 0.28f), size = Size(w * 0.6f, h * 0.12f))
                        drawRect(Color(0xFFFF007F).copy(alpha = 0.55f), topLeft = Offset(w * 0.28f, h * 0.45f), size = Size(w * 0.58f, h * 0.14f))
                        drawRect(Color(0xFFA855F7).copy(alpha = 0.6f), topLeft = Offset(w * 0.10f, h * 0.65f), size = Size(w * 0.66f, h * 0.10f))
                    }
                    "flare", "lux", "3d" -> {
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color.White, item.primaryColor, Color.Transparent),
                                center = Offset(cx, cy),
                                radius = w * 0.46f
                            ),
                            center = Offset(cx, cy),
                            radius = w * 0.46f
                        )
                        drawLine(Color.White.copy(alpha = 0.85f), Offset(0f, cy), Offset(w, cy), strokeWidth = 3.5f)
                        drawLine(Color.White.copy(alpha = 0.65f), Offset(cx, 0f), Offset(cx, h), strokeWidth = 2.5f)
                    }
                    "shake" -> {
                        drawCircle(Color(0xFFEF4444).copy(alpha = 0.35f), radius = w * 0.22f, center = Offset(cx - 8f, cy))
                        drawCircle(Color(0xFFF59E0B).copy(alpha = 0.35f), radius = w * 0.22f, center = Offset(cx + 8f, cy))
                        drawCircle(Color(0xFF111827).copy(alpha = 0.85f), radius = w * 0.19f, center = Offset(cx, cy))
                    }
                    "vintage" -> {
                        drawRect(Color(0xFFD97706).copy(alpha = 0.28f))
                        drawCircle(Color(0xFF78350F).copy(alpha = 0.55f), radius = w * 0.20f, center = Offset(cx, cy * 0.85f))
                        drawOval(Color(0xFF451A03).copy(alpha = 0.65f), topLeft = Offset(w * 0.28f, h * 0.52f), size = Size(w * 0.44f, h * 0.42f))
                    }
                    "thermal" -> {
                        drawRect(
                            brush = Brush.linearGradient(
                                listOf(Color(0xFF1D4ED8).copy(alpha = 0.7f), Color(0xFFC026D3).copy(alpha = 0.7f), Color(0xFFF97316).copy(alpha = 0.8f), Color(0xFFFACC15).copy(alpha = 0.8f))
                            )
                        )
                        drawCircle(Color(0xFFFEF08A).copy(alpha = 0.8f), radius = w * 0.16f, center = Offset(cx, cy))
                    }
                    "rain" -> {
                        for (i in 0 until 8) {
                            val rx = w * (0.14f + i * 0.11f)
                            val ry = h * (0.12f + (i % 3) * 0.16f)
                            drawLine(Color(0xFFBAE6FD).copy(alpha = 0.8f), Offset(rx, ry), Offset(rx - w * 0.08f, ry + h * 0.28f), strokeWidth = 2.5f)
                        }
                    }
                    "snow" -> {
                        for (i in 0 until 10) {
                            val sx = ((i * 29 + 11) % 80 + 10) / 100f * w
                            val sy = ((i * 37 + 17) % 80 + 10) / 100f * h
                            drawCircle(Color.White.copy(alpha = 0.85f), radius = if (i % 2 == 0) 4.5f else 2.8f, center = Offset(sx, sy))
                        }
                    }
                    "prism" -> {
                        drawLine(Color(0xFFF43F5E).copy(alpha = 0.75f), Offset(w * 0.1f, h * 0.8f), Offset(w * 0.75f, h * 0.15f), strokeWidth = 10f)
                        drawLine(Color(0xFFFACC15).copy(alpha = 0.75f), Offset(w * 0.2f, h * 0.85f), Offset(w * 0.85f, h * 0.2f), strokeWidth = 10f)
                        drawLine(Color(0xFF38BDF8).copy(alpha = 0.75f), Offset(w * 0.3f, h * 0.9f), Offset(w * 0.92f, h * 0.28f), strokeWidth = 10f)
                    }
                    "crt" -> {
                        var y = h * 0.12f
                        while (y < h * 0.9f) {
                            drawLine(Color.Black.copy(alpha = 0.55f), Offset(0f, y), Offset(w, y), strokeWidth = 2.5f)
                            y += 8f
                        }
                        drawCircle(Color(0xFF22D3EE).copy(alpha = 0.45f), radius = w * 0.18f, center = Offset(cx, cy))
                    }
                    "wipe" -> {
                        drawRect(Color.Black.copy(alpha = 0.7f), topLeft = Offset.Zero, size = Size(w * 0.22f, h))
                        drawRect(Color.Black.copy(alpha = 0.7f), topLeft = Offset(w * 0.78f, 0f), size = Size(w * 0.22f, h))
                        drawCircle(Color.White.copy(alpha = 0.45f), radius = w * 0.18f, center = Offset(cx, cy))
                    }
                    "duotone" -> {
                        drawCircle(Color(0xFF00E5FF).copy(alpha = 0.65f), radius = w * 0.24f, center = Offset(cx - w * 0.1f, cy))
                        drawCircle(Color(0xFFEC4899).copy(alpha = 0.65f), radius = w * 0.24f, center = Offset(cx + w * 0.1f, cy))
                    }
                    else -> {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.22f),
                            radius = w * 0.26f,
                            center = Offset(cx, cy)
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.45f),
                            start = Offset(w * 0.18f, h * 0.72f),
                            end = Offset(w * 0.82f, h * 0.28f),
                            strokeWidth = 3f
                        )
                    }
                }
            }

            if (isActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(palette.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Activo",
                        tint = palette.onPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = item.displayLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isActive) palette.primaryBright else palette.textPrimary,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

private fun buildVisualEffectsCatalog(): List<VisualFxItem> {
    val featured = listOf(
        VisualFxItem.EffectItem("fx_blur", "Desenfoque", Color(0xFF64748B), Color(0xFF1E293B), "blur", EffectType.BLUR),
        VisualFxItem.EffectItem("fx_zoom", "Zoom", Color(0xFF0EA5E9), Color(0xFF0F172A), "zoom", EffectType.ZOOM),
        VisualFxItem.EffectItem("fx_glitch", "Glitch", Color(0xFFD946EF), Color(0xFF1E1B4B), "glitch", EffectType.GLITCH),
        VisualFxItem.EffectItem("fx_flare", "Destello", Color(0xFFF59E0B), Color(0xFF7C2D12), "flare", EffectType.LENS_FLARE),
        VisualFxItem.EffectItem("fx_shake", "Shake", Color(0xFFEA580C), Color(0xFF18181B), "shake", EffectType.SHAKE),
        VisualFxItem.EffectItem("fx_3d", "3D", Color(0xFFEF4444), Color(0xFF450A0A), "3d", EffectType.CAMERA_MOVEMENT),
        VisualFxItem.EffectItem("fx_lux", "Lux", Color(0xFFEC4899), Color(0xFF581C87), "lux", EffectType.GLOW),
        VisualFxItem.EffectItem("fx_surprise", "Sorpresa", Color(0xFFFACC15), Color(0xFF334155), "flare", EffectType.FLASH),
        VisualFxItem.EffectItem("fx_vintage", "Vintage", Color(0xFFD97706), Color(0xFF451A03), "vintage", EffectType.SEPIA_NOIR)
    )
    val featuredTypes = featured.map { it.effectType }.toSet()

    val remainingEffects = EffectType.entries
        .filterNot { it in featuredTypes }
        .map { ef ->
            val (c1, c2, style) = when (ef) {
                EffectType.THERMAL -> Triple(Color(0xFFF97316), Color(0xFF1D4ED8), "thermal")
                EffectType.SCANLINES_CRT -> Triple(Color(0xFF06B6D4), Color(0xFF0F172A), "crt")
                EffectType.RAIN_OVERLAY -> Triple(Color(0xFF38BDF8), Color(0xFF0F172A), "rain")
                EffectType.SNOW_PARTICLES -> Triple(Color(0xFFCBD5E1), Color(0xFF1E293B), "snow")
                EffectType.PRISM_RAYS -> Triple(Color(0xFFF43F5E), Color(0xFF1E1B4B), "prism")
                EffectType.DUOTONE -> Triple(Color(0xFF06B6D4), Color(0xFF9D174D), "duotone")
                EffectType.HALATION -> Triple(Color(0xFFFB7185), Color(0xFF450A0A), "flare")
                EffectType.OLD_FILM -> Triple(Color(0xFFB45309), Color(0xFF1C1917), "vintage")
                EffectType.HEARTBEAT -> Triple(Color(0xFFEF4444), Color(0xFF450A0A), "shake")
                EffectType.WHIP_PAN -> Triple(Color(0xFF3B82F6), Color(0xFF0F172A), "blur")
                else -> when (ef.category) {
                    EffectCategory.MOVEMENT -> Triple(Color(0xFF3B82F6), Color(0xFF1E3A8A), "zoom")
                    EffectCategory.LIGHTING -> Triple(Color(0xFFA855F7), Color(0xFF3B0764), "lux")
                    EffectCategory.DISTORTION -> Triple(Color(0xFFEC4899), Color(0xFF31102F), "glitch")
                    EffectCategory.CINEMATIC -> Triple(Color(0xFFF59E0B), Color(0xFF27272A), "vintage")
                }
            }
            VisualFxItem.EffectItem("fx_${ef.name}", ef.label, c1, c2, style, ef)
        }

    val transitions = TransitionType.entries
        .filter { it != TransitionType.NONE }
        .map { tr ->
            val style = when (tr) {
                TransitionType.GLITCH -> "glitch"
                TransitionType.WIPE_HORIZONTAL, TransitionType.WIPE_CIRCLE -> "wipe"
                TransitionType.LIGHT_SWEEP, TransitionType.FLASH -> "flare"
                TransitionType.BLUR_DISSOLVE, TransitionType.MOTION_BLUR -> "blur"
                TransitionType.SHAKE_IMPACT -> "shake"
                else -> "zoom"
            }
            VisualFxItem.TransitionItem(
                key = "tr_${tr.name}",
                displayLabel = tr.label,
                primaryColor = Color(0xFF8B5CF6),
                secondaryColor = Color(0xFF1E1B4B),
                styleTag = style,
                transitionType = tr
            )
        }

    return featured + remainingEffects + transitions
}
