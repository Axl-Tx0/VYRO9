package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.BuildConfig
import com.example.ai.CreativeAiService
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.signOutUser
import com.example.data.local.ProjectRepository
import com.example.data.local.VyroPreferences
import com.example.data.remote.AppReleaseInfo
import com.example.data.remote.GitHubUpdateService
import com.example.media.VideoExportEngine
import com.example.media.VyroArchiveManager
import com.example.model.VyroProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.ui.components.VyroVEmblem
import com.example.ui.editor.EditorScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CreativeAiScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TemplatesScreen
import com.example.ui.theme.LocalVyroPalette
import com.example.ui.theme.LocalVyroStrings
import com.example.ui.theme.vyroStringsFor
import com.example.viewmodel.VyroStudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

enum class HubTab(val label: String, val icon: ImageVector) {
    HOME("Inicio", Icons.Filled.Home),
    AI("IA Creativa", Icons.Filled.AutoAwesome),
    TEMPLATES("Plantillas", Icons.Filled.Layers),
    PROJECTS("Proyectos", Icons.Filled.Folder)
}

sealed interface VyroRoute {
    data object Hub : VyroRoute
    data object Editor : VyroRoute
    data object Export : VyroRoute
    data object Settings : VyroRoute
}

@Composable
fun VyroAppRoot(
    preferences: VyroPreferences,
    widthSizeClass: WindowWidthSizeClass
) {
    val auth = remember { Firebase.auth }
    val currentUser by remember { auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
        return
    }

    val context = LocalContext.current
    val app = context.applicationContext as Application
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val scope = rememberCoroutineScope()

    key(user.uid) {
        val studioViewModel: VyroStudioViewModel = viewModel(
            key = user.uid,
            factory = viewModelFactory {
                initializer {
                    VyroStudioViewModel(
                        app = app,
                        repository = ProjectRepository(app),
                        preferences = preferences,
                        aiService = CreativeAiService(),
                        exportEngine = VideoExportEngine(app),
                        currentUserId = user.uid,
                        displayName = user.displayName ?: user.email ?: "Editor VYRO9",
                        userEmail = user.email.orEmpty()
                    )
                }
            }
        )

        VyroStudioShell(
            viewModel = studioViewModel,
            userEmail = user.email.orEmpty(),
            userName = user.displayName ?: "Creador VYRO9",
            widthSizeClass = widthSizeClass,
            onSignOut = {
                signOutUser(credentialManager = credentialManager, scope = scope)
            }
        )
    }
}

@Composable
private fun VyroStudioShell(
    viewModel: VyroStudioViewModel,
    userEmail: String,
    userName: String,
    widthSizeClass: WindowWidthSizeClass,
    onSignOut: () -> Unit
) {
    val palette = LocalVyroPalette.current
    val context = LocalContext.current

    var currentRoute by remember { mutableStateOf<VyroRoute>(VyroRoute.Hub) }
    var currentTab by remember { mutableStateOf(HubTab.HOME) }
    var pendingVyroExportProject by remember { mutableStateOf<VyroProject?>(null) }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val remoteReleaseInfo by viewModel.remoteReleaseInfo.collectAsStateWithLifecycle()
    val latestGitHubRelease by viewModel.latestGitHubRelease.collectAsStateWithLifecycle()
    val activeUpdatePrompt by viewModel.activeUpdatePrompt.collectAsStateWithLifecycle()
    val isPublishingRelease by viewModel.isPublishingRelease.collectAsStateWithLifecycle()
    val isMediaBusy by viewModel.isMediaBusy.collectAsStateWithLifecycle()
    val userRole by viewModel.userRole.collectAsStateWithLifecycle()
    val proMembers by viewModel.proMembers.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    val scope = rememberCoroutineScope()

    // SAF .vyro9 portable bundle export launcher
    val vyroExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val proj = pendingVyroExportProject
        pendingVyroExportProject = null
        if (uri != null && proj != null) {
            scope.launch(Dispatchers.IO) {
                val res = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        VyroArchiveManager.writeProjectBundle(proj, out).getOrThrow()
                    } ?: error("No se pudo abrir destino")
                }
                withContext(Dispatchers.Main) {
                    if (res.isSuccess) {
                        Toast.makeText(context, "Proyecto .vyro9 portátil guardado", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "No se pudo guardar .vyro9", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    // SAF .vyro9 import launcher (supports both ZIP bundles and legacy JSON)
    val vyroImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = viewModel.importProjectArchive(context, uri)
                if (ok) {
                    currentRoute = VyroRoute.Editor
                } else {
                    Toast.makeText(context, "Archivo .vyro9 inválido", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val isAdaptiveWide = widthSizeClass != WindowWidthSizeClass.Compact
    val strings = remember(settings.languageCode) { vyroStringsFor(settings.languageCode) }

    CompositionLocalProvider(LocalVyroStrings provides strings) {
        Scaffold(
            containerColor = palette.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (currentRoute == VyroRoute.Hub && !isAdaptiveWide) {
                    NavigationBar(
                        containerColor = palette.surface,
                        tonalElevation = 0.dp
                    ) {
                        HubTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            val label = hubTabLabel(tab, strings)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = { Icon(tab.icon, contentDescription = label) },
                                label = { Text(label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = palette.primaryBright,
                                    selectedTextColor = palette.primaryBright,
                                    indicatorColor = palette.primary.copy(alpha = 0.18f),
                                    unselectedIconColor = palette.textSecondary,
                                    unselectedTextColor = palette.textSecondary
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            when (currentRoute) {
                VyroRoute.Hub -> {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (isAdaptiveWide) {
                            NavigationRail(
                                containerColor = palette.surface,
                                modifier = Modifier.safeDrawingPadding()
                            ) {
                                Spacer(Modifier.height(12.dp))
                                VyroVEmblem(size = 34.dp)
                                Spacer(Modifier.height(20.dp))
                                HubTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    val label = hubTabLabel(tab, strings)
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = { Icon(tab.icon, contentDescription = label) },
                                        label = { Text(label) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = palette.primaryBright,
                                            selectedTextColor = palette.primaryBright,
                                            indicatorColor = palette.primary.copy(alpha = 0.18f),
                                            unselectedIconColor = palette.textSecondary,
                                            unselectedTextColor = palette.textSecondary
                                        )
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                NavigationRailItem(
                                    selected = false,
                                    onClick = { currentRoute = VyroRoute.Settings },
                                    icon = { Icon(Icons.Filled.Settings, contentDescription = strings.navSettings) },
                                    label = { Text(strings.navSettings) },
                                    colors = NavigationRailItemDefaults.colors(
                                        unselectedIconColor = palette.textSecondary,
                                        unselectedTextColor = palette.textSecondary
                                    )
                                )
                                Spacer(Modifier.height(12.dp))
                            }
                        }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .background(palette.background)
                    ) {
                        when (currentTab) {
                            HubTab.HOME -> HomeDashboardScreen(
                                projectsState = projectsState,
                                userRole = userRole,
                                onCreateProject = { name, ratio ->
                                    viewModel.createNewProject(name, ratio)
                                    currentRoute = VyroRoute.Editor
                                },
                                onOpenProject = { proj ->
                                    viewModel.openProject(proj)
                                    currentRoute = VyroRoute.Editor
                                },
                                onQuickEditVideo = {
                                    if (activeProject.totalClipCount == 0) {
                                        viewModel.createNewProject("Edición rápida")
                                    }
                                    currentRoute = VyroRoute.Editor
                                },
                                onOpenAi = { currentTab = HubTab.AI },
                                onOpenTemplates = { currentTab = HubTab.TEMPLATES },
                                onOpenAllProjects = { currentTab = HubTab.PROJECTS },
                                onOpenSettings = { currentRoute = VyroRoute.Settings },
                                onRenameProject = { p, newName -> viewModel.renameProject(p, newName) },
                                onDuplicateProject = { p -> viewModel.duplicateProject(p) },
                                onDeleteProject = { id -> viewModel.deleteProject(id) },
                                onExportVyroFile = { p ->
                                    pendingVyroExportProject = p
                                    vyroExportLauncher.launch("${p.name.replace(" ", "_")}.vyro9")
                                }
                            )

                            HubTab.AI -> CreativeAiScreen(
                                activeProject = activeProject,
                                aiState = aiState,
                                isMediaBusy = isMediaBusy,
                                userRole = userRole,
                                onBackToHome = { currentTab = HubTab.HOME },
                                onAttachMediaForAi = { uris -> viewModel.attachMediaForAi(uris) },
                                onAttachAudioForAi = { uri -> viewModel.importAudioMedia(uri) },
                                onRemoveAttachedClip = { clipId -> viewModel.removeClipById(clipId) },
                                onEnhanceVideo = { viewModel.runAiVideoEnhance() },
                                onRemoveBackground = {
                                    viewModel.runAiRemoveBackground {
                                        currentRoute = VyroRoute.Editor
                                    }
                                },
                                onAutoSubtitles = { viewModel.runAiAutoSubtitles() },
                                onSmartReframe = { ratio ->
                                    viewModel.applyAiSmartReframe(ratio)
                                    currentRoute = VyroRoute.Editor
                                },
                                onRunTask = { task, prompt -> viewModel.runCreativeAi(task, prompt) },
                                onRefinePlan = { feedback -> viewModel.refineCreativeAi(feedback) },
                                onApproveAndApplyPlan = {
                                    viewModel.approveAiPlan()
                                    currentRoute = VyroRoute.Editor
                                },
                                onApplyPlanToEditor = { plan ->
                                    viewModel.applyAiPlanToProject(plan)
                                    currentRoute = VyroRoute.Editor
                                }
                            )

                            HubTab.TEMPLATES -> TemplatesScreen(
                                isAdaptiveWide = isAdaptiveWide,
                                hasActiveClips = activeProject.totalClipCount > 0,
                                isPro = userRole.isPro,
                                onBackToHome = { currentTab = HubTab.HOME },
                                onCreateFromTemplate = { tpl ->
                                    viewModel.applyTemplateAsNewProject(tpl)
                                    currentRoute = VyroRoute.Editor
                                },
                                onApplyStyleToCurrent = { tpl ->
                                    viewModel.applyTemplateStyleToCurrentProject(tpl)
                                    currentRoute = VyroRoute.Editor
                                }
                            )

                            HubTab.PROJECTS -> ProjectsScreen(
                                projectsState = projectsState,
                                onCreateProject = { name, ratio ->
                                    viewModel.createNewProject(name, ratio)
                                    currentRoute = VyroRoute.Editor
                                },
                                onOpenProject = { proj ->
                                    viewModel.openProject(proj)
                                    currentRoute = VyroRoute.Editor
                                },
                                onRenameProject = { p, newName -> viewModel.renameProject(p, newName) },
                                onDuplicateProject = { p -> viewModel.duplicateProject(p) },
                                onDeleteProject = { id -> viewModel.deleteProject(id) },
                                onExportVyroFile = { p ->
                                    pendingVyroExportProject = p
                                    vyroExportLauncher.launch("${p.name.replace(" ", "_")}.vyro9")
                                },
                                onImportVyroFile = {
                                    vyroImportLauncher.launch(arrayOf("application/json", "*/*"))
                                }
                            )
                        }
                    }
                }
            }

            VyroRoute.Editor -> {
                EditorScreen(
                    viewModel = viewModel,
                    widthSizeClass = widthSizeClass,
                    onExitEditor = { currentRoute = VyroRoute.Hub },
                    onOpenExport = {
                        viewModel.resetExportState()
                        currentRoute = VyroRoute.Export
                    }
                )
            }

            VyroRoute.Export -> {
                ExportScreen(
                    project = activeProject,
                    exportState = exportState,
                    isPro = userRole.isPro,
                    onBack = { currentRoute = VyroRoute.Editor },
                    onStartExport = { fileName, res, fps, quality, format ->
                        viewModel.startVideoExport(
                            fileName = fileName,
                            resolution = res,
                            fps = fps,
                            quality = quality,
                            format = format,
                            accentColorInt = palette.primaryBright.toArgb()
                        )
                    },
                    onCancelExport = { viewModel.cancelVideoExport() },
                    onResetExport = { viewModel.resetExportState() }
                )
            }

            VyroRoute.Settings -> {
                SettingsScreen(
                    settings = settings,
                    userRole = userRole,
                    userName = userName,
                    proMembers = proMembers,
                    updateState = updateState,
                    remoteReleaseInfo = remoteReleaseInfo,
                    latestGitHubRelease = latestGitHubRelease,
                    isPublishingRelease = isPublishingRelease,
                    onBack = { currentRoute = VyroRoute.Hub },
                    onSelectTheme = { viewModel.setTheme(it) },
                    onSetLanguage = { viewModel.setLanguage(it) },
                    onSetPreviewQuality = { viewModel.setPreviewQuality(it) },
                    onSetVideoProxy = { viewModel.setVideoProxyEnabled(it) },
                    onSetAutoSave = { viewModel.setAutoSaveEnabled(it) },
                    onSetDefaultResolution = { viewModel.setDefaultResolution(it) },
                    onSetDefaultFps = { viewModel.setDefaultFps(it) },
                    onSetCloudSync = { viewModel.setCloudSyncEnabled(it) },
                    onManualBackup = { viewModel.triggerManualCloudBackup() },
                    onClearCache = { viewModel.clearCache() },
                    onSetGithubRepo = { viewModel.setGithubRepo(it) },
                    onCheckUpdates = { viewModel.checkForUpdates(it) },
                    onRefreshGitHubBuild = { viewModel.refreshLatestGitHubBuild() },
                    onPublishAdminRelease = { verName, verCode, repo, url, notes, force ->
                        viewModel.publishAdminReleaseVersion(verName, verCode, repo, url, notes, force)
                    },
                    onGrantPro = { email -> viewModel.grantProAccess(email) },
                    onRevokePro = { email -> viewModel.revokeProAccess(email) },
                    onSignOut = {
                        currentRoute = VyroRoute.Hub
                        onSignOut()
                    }
                )
            }
        }
        }

        activeUpdatePrompt?.let { prompt ->
            AppUpdateDialog(
                release = prompt,
                isAdmin = userRole.isAdmin,
                onDownload = {
                    val url = prompt.downloadUrl.takeIf { GitHubUpdateService.isTrustedGitHubUrl(it) }
                        ?: "https://github.com/${prompt.githubRepo}/releases/latest"
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }.onFailure {
                        Toast.makeText(context, "No se pudo abrir el enlace de actualización", Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { viewModel.dismissUpdatePrompt() }
            )
        }
    }
}

@Composable
private fun AppUpdateDialog(
    release: AppReleaseInfo,
    isAdmin: Boolean,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalVyroPalette.current
    val canDismiss = !release.forceUpdate || isAdmin

    AlertDialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = canDismiss,
            dismissOnClickOutside = canDismiss
        ),
        containerColor = palette.surfaceElevated,
        icon = {
            Icon(
                imageVector = Icons.Filled.SystemUpdate,
                contentDescription = "Actualización disponible",
                tint = if (release.forceUpdate) palette.error else palette.primaryBright,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (release.forceUpdate) palette.error.copy(alpha = 0.18f)
                            else palette.primary.copy(alpha = 0.18f)
                        )
                        .border(
                            1.dp,
                            if (release.forceUpdate) palette.error else palette.primaryBright,
                            RoundedCornerShape(50)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (release.forceUpdate) "ACTUALIZACIÓN OBLIGATORIA" else "NUEVA VERSIÓN DISPONIBLE",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (release.forceUpdate) palette.error else palette.primaryBright,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "VYRO9 Studio v${release.latestVersionName}",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Instalada: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})  →  Nueva: v${release.latestVersionName} (Build ${release.latestVersionCode})",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surfaceCard)
                        .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = release.releaseNotes.ifBlank { "Mejoras generales y optimizaciones de VYRO9 Studio." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary
                    )
                }
                if (release.forceUpdate) {
                    Text(
                        text = "Esta actualización es obligatoria para continuar usando la aplicación.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDownload,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (release.forceUpdate) palette.error else palette.primary
                ),
                modifier = Modifier.testTag("update_dialog_download_button")
            ) {
                Text("Actualizar ahora", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            if (!release.forceUpdate) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("update_dialog_later_button")
                ) {
                    Text("Más tarde", color = palette.textSecondary)
                }
            } else if (isAdmin) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("update_dialog_admin_skip_button")
                ) {
                    Text("Cerrar (Admin)", color = palette.textSecondary)
                }
            }
        }
    )
}

private fun hubTabLabel(tab: HubTab, strings: com.example.ui.theme.VyroStrings): String = when (tab) {
    HubTab.HOME -> strings.navHome
    HubTab.AI -> strings.navAi
    HubTab.TEMPLATES -> strings.navTemplates
    HubTab.PROJECTS -> strings.navProjects
}
