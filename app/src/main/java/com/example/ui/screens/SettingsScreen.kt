package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.firebase.ProMemberDoc
import com.example.data.local.VyroUserSettings
import com.example.data.remote.AppReleaseInfo
import com.example.data.remote.UpdateCheckState
import com.example.data.remote.UserRoleInfo
import com.example.media.MediaInspector
import com.example.model.ExportFps
import com.example.model.ExportResolution
import com.example.model.PreviewQuality
import com.example.model.VyroThemeType
import com.example.ui.components.VyroGoldCrown
import com.example.ui.theme.LocalVyroPalette
import com.example.ui.theme.LocalVyroStrings
import com.example.ui.theme.VyroStrings
import com.example.ui.theme.paletteForTheme

private enum class SettingsSubPage(val title: String) {
    APPEARANCE("Apariencia y temas"),
    EDITING_PREFS("Preferencias de edición"),
    EXPORT_QUALITY("Calidad de exportación"),
    STORAGE("Administrar almacenamiento"),
    CLOUD_BACKUP("Respaldar proyectos (Nube)"),
    ACCOUNT_PRO("Cuenta y Pro"),
    ABOUT("Acerca de VYRO9")
}

@Composable
fun SettingsScreen(
    settings: VyroUserSettings,
    userRole: UserRoleInfo,
    userName: String,
    proMembers: List<ProMemberDoc>,
    updateState: UpdateCheckState,
    remoteReleaseInfo: AppReleaseInfo?,
    onBack: () -> Unit,
    onSelectTheme: (VyroThemeType) -> Unit,
    onSetLanguage: (String) -> Unit,
    onSetPreviewQuality: (PreviewQuality) -> Unit,
    onSetVideoProxy: (Boolean) -> Unit,
    onSetAutoSave: (Boolean) -> Unit,
    onSetDefaultResolution: (ExportResolution) -> Unit,
    onSetDefaultFps: (ExportFps) -> Unit,
    onSetCloudSync: (Boolean) -> Unit,
    onManualBackup: () -> Unit,
    onClearCache: () -> Unit,
    onSetCustomVersion: (String) -> Unit,
    onSetGithubRepo: (String) -> Unit,
    onCheckUpdates: (String) -> Unit,
    onPublishAdminRelease: (String, Int, String, String, String, Boolean) -> Unit,
    onGrantPro: (String) -> Unit,
    onRevokePro: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val palette = LocalVyroPalette.current
    val strings = LocalVyroStrings.current
    val context = LocalContext.current
    var activeSubPage by remember { mutableStateOf<SettingsSubPage?>(null) }

    BackHandler {
        if (activeSubPage != null) {
            activeSubPage = null
        } else {
            onBack()
        }
    }

    var cacheMb by remember { mutableStateOf(MediaInspector.calculateCacheSizeMb(context)) }
    var customVersionInput by remember(settings.customVersionLabel) {
        mutableStateOf(settings.customVersionLabel)
    }
    var githubRepoInput by remember(settings.githubRepo) {
        mutableStateOf(settings.githubRepo)
    }
    var newProEmailInput by remember { mutableStateOf("") }

    var adminVersionName by remember(remoteReleaseInfo, settings.customVersionLabel) {
        mutableStateOf(remoteReleaseInfo?.latestVersionName ?: settings.customVersionLabel)
    }
    var adminVersionCodeText by remember(remoteReleaseInfo) {
        mutableStateOf((remoteReleaseInfo?.latestVersionCode ?: BuildConfig.VERSION_CODE).toString())
    }
    var adminRepoInput by remember(remoteReleaseInfo, settings.githubRepo) {
        mutableStateOf(remoteReleaseInfo?.githubRepo ?: settings.githubRepo)
    }
    var adminDownloadUrl by remember(remoteReleaseInfo, settings.githubRepo) {
        mutableStateOf(
            remoteReleaseInfo?.downloadUrl
                ?: "https://github.com/${settings.githubRepo}/releases/latest"
        )
    }
    var adminNotes by remember(remoteReleaseInfo) {
        mutableStateOf(remoteReleaseInfo?.releaseNotes ?: "Actualización de VYRO9 Studio disponible en GitHub.")
    }
    var adminForceUpdate by remember(remoteReleaseInfo) {
        mutableStateOf(remoteReleaseInfo?.forceUpdate ?: false)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize()
        ) {
            // Top bar matching Reference Image 1: Back Arrow + "Ajustes" (or SubPage Title)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (activeSubPage != null) activeSubPage = null else onBack()
                    },
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver",
                        tint = palette.textPrimary
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = activeSubPage?.let { subPageTitle(it, strings) } ?: strings.settingsTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (userRole.isPro) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFFF59E0B).copy(alpha = 0.16f))
                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VyroGoldCrown(size = 14.dp)
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = userRole.badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFDE047),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (activeSubPage == null) {
                // Main Reference Card Menu matching Screenshot 1
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(palette.surfaceElevated)
                                .border(1.dp, palette.border.copy(alpha = 0.7f), RoundedCornerShape(22.dp))
                                .padding(vertical = 8.dp)
                        ) {
                            SettingsMenuRow(
                                icon = Icons.Filled.Palette,
                                title = strings.settingsAppearance,
                                tag = "settings_row_appearance",
                                onClick = { activeSubPage = SettingsSubPage.APPEARANCE }
                            )
                            SettingsMenuRow(
                                icon = Icons.Filled.Tune,
                                title = strings.settingsEditing,
                                tag = "settings_row_editing",
                                onClick = { activeSubPage = SettingsSubPage.EDITING_PREFS }
                            )
                            SettingsHdMenuRow(
                                title = strings.settingsExport,
                                tag = "settings_row_export",
                                onClick = { activeSubPage = SettingsSubPage.EXPORT_QUALITY }
                            )
                            SettingsMenuRow(
                                icon = Icons.Filled.Storage,
                                title = strings.settingsStorage,
                                tag = "settings_row_storage",
                                onClick = { activeSubPage = SettingsSubPage.STORAGE }
                            )
                            SettingsMenuRow(
                                icon = Icons.Filled.CloudQueue,
                                title = strings.settingsCloud,
                                tag = "settings_row_cloud",
                                onClick = { activeSubPage = SettingsSubPage.CLOUD_BACKUP }
                            )
                            SettingsMenuRow(
                                icon = Icons.Filled.WorkspacePremium,
                                title = strings.settingsAccountPro,
                                trailingBadge = userRole.badgeLabel,
                                isGoldAccent = userRole.isPro,
                                tag = "settings_row_account_pro",
                                onClick = { activeSubPage = SettingsSubPage.ACCOUNT_PRO }
                            )
                            SettingsMenuRow(
                                icon = Icons.Filled.Info,
                                title = strings.settingsAbout,
                                trailingBadge = "v${settings.customVersionLabel}",
                                showDivider = false,
                                tag = "settings_row_about",
                                onClick = { activeSubPage = SettingsSubPage.ABOUT }
                            )
                        }
                    }
                }
            } else {
                // Detailed Functional Sub-Pages
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (activeSubPage) {
                        SettingsSubPage.APPEARANCE -> {
                            item {
                                SettingsSectionCard(
                                    icon = Icons.Filled.Palette,
                                    title = "Los 4 temas oficiales"
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        VyroThemeType.entries.forEach { theme ->
                                            val tPal = paletteForTheme(theme)
                                            val selected = settings.theme == theme
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(palette.surfaceCard)
                                                    .border(
                                                        width = if (selected) 2.dp else 1.dp,
                                                        color = if (selected) tPal.primaryBright else palette.border,
                                                        shape = RoundedCornerShape(14.dp)
                                                    )
                                                    .clickable { onSelectTheme(theme) }
                                                    .padding(10.dp)
                                                    .testTag("theme_option_${theme.id}"),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(
                                                            Brush.linearGradient(
                                                                listOf(tPal.primaryBright, tPal.primaryDeep, Color.Black)
                                                            )
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (selected) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Check,
                                                            contentDescription = "Seleccionado",
                                                            tint = tPal.onPrimary
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    text = theme.displayName,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = palette.textPrimary
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Text(strings.interfaceLanguage, style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("es" to "Español", "en" to "English").forEach { (code, label) ->
                                            val active = settings.languageCode == code
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (active) palette.primary else palette.surfaceCard)
                                                    .clickable { onSetLanguage(code) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = if (active) palette.onPrimary else palette.textSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SettingsSubPage.EDITING_PREFS -> {
                            item {
                                SettingsSectionCard(
                                    icon = Icons.Filled.Tune,
                                    title = strings.settingsEditing
                                ) {
                                    SettingsSwitchRow(
                                        title = strings.autoSaveTitle,
                                        subtitle = strings.autoSaveSubtitle,
                                        checked = settings.autoSaveEnabled,
                                        onCheckedChange = onSetAutoSave
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Text(strings.previewQualityTitle, style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        PreviewQuality.entries.forEach { q ->
                                            val active = settings.previewQuality == q
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (active) palette.primary else palette.surfaceCard)
                                                    .clickable { onSetPreviewQuality(q) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = q.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (active) palette.onPrimary else palette.textSecondary
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    SettingsSwitchRow(
                                        title = strings.videoProxyTitle,
                                        subtitle = strings.videoProxySubtitle,
                                        checked = settings.videoProxyEnabled,
                                        onCheckedChange = onSetVideoProxy
                                    )
                                }
                            }
                        }

                        SettingsSubPage.EXPORT_QUALITY -> {
                            item {
                                SettingsSectionCard(
                                    icon = Icons.Filled.Tune,
                                    title = "Parámetros predeterminados de render"
                                ) {
                                    Text("Resolución predeterminada", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ExportResolution.entries.forEach { res ->
                                            val active = settings.defaultResolution == res
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (active) palette.primary else palette.surfaceCard)
                                                    .clickable { onSetDefaultResolution(res) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(res.label, style = MaterialTheme.typography.labelMedium, color = if (active) palette.onPrimary else palette.textSecondary)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Text("Cuadros por segundo (FPS)", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ExportFps.entries.forEach { fps ->
                                            val active = settings.defaultFps == fps
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (active) palette.primary else palette.surfaceCard)
                                                    .clickable { onSetDefaultFps(fps) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("${fps.value} FPS", style = MaterialTheme.typography.labelMedium, color = if (active) palette.onPrimary else palette.textSecondary)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Surface(
                                        color = palette.surfaceCard,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (userRole.isPro) {
                                                VyroGoldCrown(size = 20.dp)
                                                Spacer(Modifier.width(10.dp))
                                                Text(
                                                    text = "Exportación limpia sin marca de agua (${userRole.badgeLabel}).",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = Color(0xFFFDE047)
                                                )
                                            } else {
                                                Text(
                                                    text = "Plan Gratis: los videos exportados incluyen la marca de agua 'VYRO9' en la esquina inferior izquierda.",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = palette.textSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SettingsSubPage.STORAGE -> {
                            item {
                                SettingsSectionCard(
                                    icon = Icons.Filled.Storage,
                                    title = "Espacio en dispositivo"
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Caché multimedia y renders temporales",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = palette.textPrimary
                                            )
                                            Text(
                                                text = "${String.format("%.2f", cacheMb)} MB ocupados",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = palette.textSecondary
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onClearCache()
                                                cacheMb = MediaInspector.calculateCacheSizeMb(context)
                                            }
                                        ) {
                                            Text(strings.clearCache, color = palette.primaryBright)
                                        }
                                    }
                                }
                            }
                        }

                        SettingsSubPage.CLOUD_BACKUP -> {
                            item {
                                SettingsSectionCard(
                                    icon = Icons.Filled.CloudQueue,
                                    title = strings.settingsCloud
                                ) {
                                    SettingsSwitchRow(
                                        title = "Sincronización automática en Firestore",
                                        subtitle = "Respalda proyectos y preferencias en tu cuenta Google",
                                        checked = settings.cloudSyncEnabled,
                                        onCheckedChange = onSetCloudSync
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Button(
                                        onClick = onManualBackup,
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary)
                                    ) {
                                        Text(strings.cloudBackupNow)
                                    }
                                }
                            }
                        }

                        SettingsSubPage.ACCOUNT_PRO -> {
                            item {
                                SettingsSectionCard(
                                    icon = Icons.Filled.WorkspacePremium,
                                    title = strings.settingsAccountPro
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(userName, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                                            Text(userRole.email.ifBlank { "Cuenta Google" }, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                                        }
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (userRole.isPro) Color(0xFFF59E0B).copy(alpha = 0.2f) else palette.surfaceCard)
                                                .border(1.dp, if (userRole.isPro) Color(0xFFF59E0B) else palette.border, RoundedCornerShape(12.dp))
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (userRole.isPro) {
                                                VyroGoldCrown(size = 16.dp)
                                                Spacer(Modifier.width(4.dp))
                                            }
                                            Text(
                                                text = userRole.badgeLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (userRole.isPro) Color(0xFFFDE047) else palette.textSecondary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = if (userRole.isPro) {
                                            "✓ Plantillas Pro desbloqueadas • Exportación sin marca de agua VYRO9."
                                        } else {
                                            "Plan Gratis: incluye marca de agua 'VYRO9' abajo a la izquierda al previsualizar y exportar. Solicita acceso Pro al administrador."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (userRole.isPro) palette.success else palette.textSecondary
                                    )

                                    Spacer(Modifier.height(14.dp))
                                    OutlinedButton(
                                        onClick = onSignOut,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("sign_out_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = palette.error, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.signOut, color = palette.error)
                                    }
                                }
                            }

                            if (userRole.isAdmin) {
                                item {
                                    SettingsSectionCard(
                                        icon = Icons.Filled.AdminPanelSettings,
                                        title = "Gestión de Usuarios Pro (Admin)"
                                    ) {
                                        Text(
                                            text = "Como Administrador (${userRole.email}), tienes rol Admin + Pro permanente y puedes otorgar Pro a otros correos.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = palette.textSecondary
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedTextField(
                                                value = newProEmailInput,
                                                onValueChange = { newProEmailInput = it.take(120) },
                                                label = { Text("Correo para otorgar Pro") },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f).testTag("grant_pro_email_input")
                                            )
                                            Button(
                                                onClick = {
                                                    if (newProEmailInput.isNotBlank()) {
                                                        onGrantPro(newProEmailInput)
                                                        newProEmailInput = ""
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                                                modifier = Modifier.height(52.dp).testTag("grant_pro_button")
                                            ) {
                                                Text("Dar Pro")
                                            }
                                        }
                                        if (proMembers.isNotEmpty()) {
                                            Spacer(Modifier.height(10.dp))
                                            Text("Miembros Pro asignados (${proMembers.size})", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                            proMembers.forEach { member ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(top = 6.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(palette.surfaceCard)
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        VyroGoldCrown(size = 16.dp)
                                                        Spacer(Modifier.width(8.dp))
                                                        Text(member.email, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                                                    }
                                                    IconButton(
                                                        onClick = { onRevokePro(member.email) },
                                                        modifier = Modifier.size(30.dp)
                                                    ) {
                                                        Icon(Icons.Filled.Delete, contentDescription = "Revocar Pro", tint = palette.error, modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SettingsSubPage.ABOUT -> {
                            item {
                                SettingsSectionCard(
                                    icon = Icons.Filled.Info,
                                    title = "Acerca de VYRO9"
                                ) {
                                    Text(
                                        text = "VYRO9 • Professional Video Editing Studio v${settings.customVersionLabel}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.textPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Motor Media3 ExoPlayer & Transformer • IA Creativa Gemini • 31 efectos y transiciones • Formato .vyro9.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.textSecondary
                                    )
                                }
                            }

                            item {
                                SettingsSectionCard(
                                    icon = Icons.Filled.SystemUpdate,
                                    title = "Actualizaciones por GitHub y Versión"
                                ) {
                                    Text(
                                        text = "Versión activa en app: v${settings.customVersionLabel} (Compilación ${BuildConfig.VERSION_CODE})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.primaryBright,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = customVersionInput,
                                            onValueChange = { customVersionInput = it.take(32) },
                                            label = { Text("Definir versión") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f).testTag("custom_version_input")
                                        )
                                        OutlinedButton(
                                            onClick = { onSetCustomVersion(customVersionInput) },
                                            modifier = Modifier.height(52.dp)
                                        ) {
                                            Text("Aplicar", color = palette.primaryBright)
                                        }
                                    }

                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = githubRepoInput,
                                            onValueChange = { githubRepoInput = it.take(120) },
                                            label = { Text("Repositorio GitHub (usuario/repo)") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f).testTag("github_repo_input")
                                        )
                                        OutlinedButton(
                                            onClick = { onSetGithubRepo(githubRepoInput) },
                                            modifier = Modifier.height(52.dp)
                                        ) {
                                            Text("Guardar", color = palette.textPrimary)
                                        }
                                    }

                                    Spacer(Modifier.height(10.dp))
                                    Button(
                                        onClick = { onCheckUpdates(githubRepoInput) },
                                        enabled = updateState !is UpdateCheckState.Checking,
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                                        modifier = Modifier.fillMaxWidth().testTag("check_github_updates_button")
                                    ) {
                                        if (updateState is UpdateCheckState.Checking) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = palette.onPrimary, strokeWidth = 2.dp)
                                            Spacer(Modifier.width(8.dp))
                                            Text(strings.checkingUpdates)
                                        } else {
                                            Text(strings.checkGithubUpdates)
                                        }
                                    }

                                    when (updateState) {
                                        is UpdateCheckState.Idle, is UpdateCheckState.Checking -> Unit
                                        is UpdateCheckState.UpToDate -> {
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                text = "✓ Estás al día con v${updateState.currentVersion} (${updateState.checkedSource}).",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = palette.success
                                            )
                                        }
                                        is UpdateCheckState.UpdateAvailable -> {
                                            Spacer(Modifier.height(10.dp))
                                            Surface(
                                                color = palette.primary.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.fillMaxWidth().border(1.dp, palette.primaryBright, RoundedCornerShape(12.dp))
                                            ) {
                                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(
                                                        text = "Nueva versión disponible: v${updateState.release.latestVersionName}",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = palette.primaryBright,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = updateState.release.releaseNotes,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = palette.textPrimary
                                                    )
                                                    if (updateState.release.source == "GitHub Releases" && !updateState.release.hasApkAsset) {
                                                        Text(
                                                            text = "Nota: este release no tiene un archivo .apk adjunto en Assets; se abrirá la página de GitHub.",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = palette.textSecondary
                                                        )
                                                    }
                                                    Button(
                                                        onClick = {
                                                            runCatching {
                                                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(updateState.release.downloadUrl))
                                                                context.startActivity(intent)
                                                            }
                                                        },
                                                        colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Text(strings.downloadUpdateGithub)
                                                    }
                                                }
                                            }
                                        }
                                        is UpdateCheckState.Error -> {
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                text = updateState.message,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = palette.textSecondary
                                            )
                                        }
                                    }
                                }
                            }

                            if (userRole.isAdmin) {
                                item {
                                    SettingsSectionCard(
                                        icon = Icons.Filled.AdminPanelSettings,
                                        title = "Publicar Release Oficial (Admin)"
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = adminVersionName,
                                                onValueChange = { adminVersionName = it.take(32) },
                                                label = { Text("Versión (ej. 1.2.0)") },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f).testTag("admin_version_name_input")
                                            )
                                            OutlinedTextField(
                                                value = adminVersionCodeText,
                                                onValueChange = { adminVersionCodeText = it.filter(Char::isDigit).take(6) },
                                                label = { Text("Build #") },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                modifier = Modifier.width(108.dp).testTag("admin_version_code_input")
                                            )
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        OutlinedTextField(
                                            value = adminRepoInput,
                                            onValueChange = {
                                                adminRepoInput = it.take(120)
                                                if (!adminDownloadUrl.contains(it)) {
                                                    adminDownloadUrl = "https://github.com/$it/releases/latest"
                                                }
                                            },
                                            label = { Text("Repositorio GitHub (usuario/repo)") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        OutlinedTextField(
                                            value = adminDownloadUrl,
                                            onValueChange = { adminDownloadUrl = it.take(300) },
                                            label = { Text("URL Release GitHub") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        OutlinedTextField(
                                            value = adminNotes,
                                            onValueChange = { adminNotes = it.take(900) },
                                            label = { Text("Notas de actualización") },
                                            maxLines = 3,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        SettingsSwitchRow(
                                            title = "Actualización prioritaria",
                                            subtitle = "Destaca la nueva versión al verificar",
                                            checked = adminForceUpdate,
                                            onCheckedChange = { adminForceUpdate = it }
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Button(
                                            onClick = {
                                                val codeInt = adminVersionCodeText.toIntOrNull() ?: BuildConfig.VERSION_CODE
                                                onPublishAdminRelease(
                                                    adminVersionName,
                                                    codeInt,
                                                    adminRepoInput,
                                                    adminDownloadUrl,
                                                    adminNotes,
                                                    adminForceUpdate
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                                            modifier = Modifier.fillMaxWidth().testTag("admin_publish_release_button")
                                        ) {
                                            Text("Publicar versión desde la app")
                                        }
                                    }
                                }
                            }
                        }

                        null -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsMenuRow(
    icon: ImageVector,
    title: String,
    trailingBadge: String? = null,
    isGoldAccent: Boolean = false,
    showDivider: Boolean = true,
    tag: String,
    onClick: () -> Unit
) {
    val palette = LocalVyroPalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .testTag(tag),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (isGoldAccent) Color(0xFFFDE047) else palette.textPrimary,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(18.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f)
            )
            if (!trailingBadge.isNullOrBlank()) {
                Text(
                    text = trailingBadge,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isGoldAccent) Color(0xFFFDE047) else palette.textSecondary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.width(6.dp))
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
        if (showDivider) {
            HorizontalDivider(
                color = palette.border.copy(alpha = 0.28f),
                thickness = 0.5.dp,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
    }
}

@Composable
private fun SettingsHdMenuRow(
    title: String,
    tag: String,
    onClick: () -> Unit
) {
    val palette = LocalVyroPalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .testTag(tag),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.textPrimary.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "HD",
                    color = Color.Black,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.width(18.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
        HorizontalDivider(
            color = palette.border.copy(alpha = 0.28f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(horizontal = 20.dp)
        )
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    val palette = LocalVyroPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = palette.primaryBright, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        }
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalVyroPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onPrimary,
                checkedTrackColor = palette.primary
            )
        )
    }
}

private fun subPageTitle(page: SettingsSubPage, strings: VyroStrings): String = when (page) {
    SettingsSubPage.APPEARANCE -> strings.settingsAppearance
    SettingsSubPage.EDITING_PREFS -> strings.settingsEditing
    SettingsSubPage.EXPORT_QUALITY -> strings.settingsExport
    SettingsSubPage.STORAGE -> strings.settingsStorage
    SettingsSubPage.CLOUD_BACKUP -> strings.settingsCloud
    SettingsSubPage.ACCOUNT_PRO -> strings.settingsAccountPro
    SettingsSubPage.ABOUT -> strings.settingsAbout
}
