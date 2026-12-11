package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalVyroPalette
import com.example.ui.theme.SpaceGroteskFontFamily

@Composable
fun VyroVEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val palette = LocalVyroPalette.current
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Left metallic silver wing
        val leftWing = Path().apply {
            moveTo(w * 0.12f, h * 0.14f)
            lineTo(w * 0.36f, h * 0.14f)
            lineTo(w * 0.50f, h * 0.56f)
            lineTo(w * 0.50f, h * 0.88f)
            lineTo(w * 0.39f, h * 0.88f)
            close()
        }
        drawPath(
            path = leftWing,
            brush = Brush.linearGradient(
                colors = listOf(Color.White, Color(0xFFD6D3E6), Color(0xFF9E98B8)),
                start = Offset(0f, 0f),
                end = Offset(w * 0.5f, h)
            )
        )

        // Right theme-accented wing
        val rightWing = Path().apply {
            moveTo(w * 0.50f, h * 0.56f)
            lineTo(w * 0.64f, h * 0.14f)
            lineTo(w * 0.88f, h * 0.14f)
            lineTo(w * 0.61f, h * 0.88f)
            lineTo(w * 0.50f, h * 0.88f)
            close()
        }
        drawPath(
            path = rightWing,
            brush = Brush.linearGradient(
                colors = listOf(palette.primaryBright, palette.primary, palette.primaryDeep),
                start = Offset(w * 0.88f, h * 0.14f),
                end = Offset(w * 0.5f, h * 0.88f)
            )
        )
    }
}

@Composable
fun VyroGoldCrown(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val crownPath = Path().apply {
            moveTo(w * 0.12f, h * 0.72f)
            lineTo(w * 0.08f, h * 0.30f)
            lineTo(w * 0.34f, h * 0.48f)
            lineTo(w * 0.50f, h * 0.20f)
            lineTo(w * 0.66f, h * 0.48f)
            lineTo(w * 0.92f, h * 0.30f)
            lineTo(w * 0.88f, h * 0.72f)
            close()
        }
        drawPath(
            path = crownPath,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFDE047), Color(0xFFF59E0B), Color(0xFFD97706)),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
        )
        drawRect(
            color = Color(0xFFF59E0B),
            topLeft = Offset(w * 0.14f, h * 0.76f),
            size = androidx.compose.ui.geometry.Size(w * 0.72f, h * 0.10f)
        )
    }
}

@Composable
fun VyroWordmark(
    modifier: Modifier = Modifier,
    fontSizeSp: Float = 22f,
    showSubtitle: Boolean = false
) {
    val palette = LocalVyroPalette.current
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = palette.textPrimary)) {
                    append("VYRO")
                }
                withStyle(SpanStyle(color = palette.primaryBright)) {
                    append("9")
                }
            },
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSizeSp.sp,
            letterSpacing = 2.sp
        )
        if (showSubtitle) {
            Text(
                text = "VIDEO EDITOR",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
                letterSpacing = 3.sp
            )
        }
    }
}

enum class HubTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Inicio", Icons.Filled.Home, Icons.Outlined.Home),
    PROJECTS("projects", "Proyectos", Icons.Filled.Folder, Icons.Outlined.Folder),
    TEMPLATES("templates", "Plantillas", Icons.Filled.Layers, Icons.Outlined.Layers),
    AI("ai", "IA", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome)
}

@Composable
fun VyroBottomNavBar(
    currentTab: HubTab,
    onSelectTab: (HubTab) -> Unit
) {
    val palette = LocalVyroPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface)
            .border(width = 0.5.dp, color = palette.border)
            .navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        HubTab.entries.forEach { tab ->
            val selected = tab == currentTab
            Column(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectTab(tab) }
                    .padding(vertical = 6.dp)
                    .testTag("nav_${tab.route}"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) palette.primary.copy(alpha = 0.2f) else Color.Transparent)
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = tab.label,
                        tint = if (selected) palette.primaryBright else palette.textMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) palette.primaryBright else palette.textMuted,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
fun VyroSideNavRail(
    currentTab: HubTab,
    onSelectTab: (HubTab) -> Unit
) {
    val palette = LocalVyroPalette.current
    NavigationRail(
        containerColor = palette.surface,
        contentColor = palette.textPrimary,
        header = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(vertical = 12.dp)
            ) {
                VyroVEmblem(size = 36.dp)
            }
        },
        modifier = Modifier.width(84.dp)
    ) {
        HubTab.entries.forEach { tab ->
            val selected = tab == currentTab
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = tab.label
                    )
                },
                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = palette.primaryBright,
                    selectedTextColor = palette.primaryBright,
                    indicatorColor = palette.primary.copy(alpha = 0.22f),
                    unselectedIconColor = palette.textMuted,
                    unselectedTextColor = palette.textMuted
                ),
                modifier = Modifier.testTag("rail_${tab.route}")
            )
        }
    }
}
