package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.ai.AiEditPlan
import com.example.ai.CreativeAiService
import com.example.ai.CreativeAiTaskType
import com.example.data.firebase.ProMemberDoc
import com.example.data.local.ProjectRepository
import com.example.data.local.VyroPreferences
import com.example.data.local.VyroProjectSerializer
import com.example.data.local.VyroUserSettings
import com.example.data.remote.ADMIN_EMAIL
import com.example.data.remote.AppReleaseInfo
import com.example.data.remote.GitHubUpdateService
import com.example.data.remote.UpdateCheckState
import com.example.data.remote.UserRoleInfo
import com.example.data.remote.isAdminEmail
import com.example.data.remote.resolveBaseUserRole
import com.example.media.ExportUiState
import com.example.media.MediaInspector
import com.example.media.VideoExportEngine
import com.example.model.AppliedEffect
import com.example.model.AspectRatioPreset
import com.example.model.ClipTransform
import com.example.model.EasingCurve
import com.example.model.EffectType
import com.example.model.ExportFormat
import com.example.model.ExportFps
import com.example.model.ExportQuality
import com.example.model.ExportResolution
import com.example.model.Keyframe
import com.example.model.KeyframeProperty
import com.example.model.MediaType
import com.example.model.PreviewQuality
import com.example.model.TextStyleConfig
import com.example.model.TimelineClip
import com.example.model.TimelineTrack
import com.example.model.TrackType
import com.example.model.TransitionType
import com.example.model.VyroProject
import com.example.model.VyroTemplate
import com.example.model.VyroThemeType
import com.google.firebase.firestore.FirebaseFirestoreException
import android.content.Context
import com.example.media.VyroArchiveManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private const val TAG = "VyroStudioVM"

sealed interface ProjectsUiState {
    data object Loading : ProjectsUiState
    data class Success(val projects: List<VyroProject>) : ProjectsUiState
    data class Error(val message: String) : ProjectsUiState
}

sealed interface AiUiState {
    data object Idle : AiUiState
    data class Loading(val task: CreativeAiTaskType, val streamPreview: String = "") : AiUiState
    data class Success(val plan: AiEditPlan) : AiUiState
    data class Error(val message: String) : AiUiState
}

class VyroStudioViewModel(
    private val app: Application,
    private val repository: ProjectRepository,
    private val preferences: VyroPreferences,
    private val aiService: CreativeAiService,
    private val exportEngine: VideoExportEngine,
    private val currentUserId: String,
    private val displayName: String,
    private val userEmail: String = "",
    private val githubUpdateService: GitHubUpdateService = GitHubUpdateService()
) : ViewModel() {

    val settings: StateFlow<VyroUserSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), VyroUserSettings())

    val projectsState: StateFlow<ProjectsUiState> = repository.observeProjects(currentUserId)
        .map<List<VyroProject>, ProjectsUiState> { ProjectsUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.e(TAG, "Failed observing projects", root)
            emit(ProjectsUiState.Error(root.localizedMessage ?: "Error al cargar proyectos"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ProjectsUiState.Loading)

    private val _activeProject = MutableStateFlow(VyroProject(userId = currentUserId, isAutoTitle = true))
    val activeProject: StateFlow<VyroProject> = _activeProject.asStateFlow()

    private val _selectedTrackId = MutableStateFlow<String?>("track_v1")
    val selectedTrackId: StateFlow<String?> = _selectedTrackId.asStateFlow()

    private val _selectedClipId = MutableStateFlow<String?>(null)
    val selectedClipId: StateFlow<String?> = _selectedClipId.asStateFlow()

    private val _playheadMs = MutableStateFlow(0L)
    val playheadMs: StateFlow<Long> = _playheadMs.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _timelineZoom = MutableStateFlow(56f) // dp per second
    val timelineZoom: StateFlow<Float> = _timelineZoom.asStateFlow()

    private val _clipboardClip = MutableStateFlow<TimelineClip?>(null)
    val clipboardClip: StateFlow<TimelineClip?> = _clipboardClip.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isMediaBusy = MutableStateFlow(false)
    val isMediaBusy: StateFlow<Boolean> = _isMediaBusy.asStateFlow()

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _aiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    private val _remoteReleaseInfo = MutableStateFlow<AppReleaseInfo?>(null)
    val remoteReleaseInfo: StateFlow<AppReleaseInfo?> = _remoteReleaseInfo.asStateFlow()

    private val _latestGitHubRelease = MutableStateFlow<AppReleaseInfo?>(null)
    val latestGitHubRelease: StateFlow<AppReleaseInfo?> = _latestGitHubRelease.asStateFlow()

    private val _activeUpdatePrompt = MutableStateFlow<AppReleaseInfo?>(null)
    val activeUpdatePrompt: StateFlow<AppReleaseInfo?> = _activeUpdatePrompt.asStateFlow()

    private val _isPublishingRelease = MutableStateFlow(false)
    val isPublishingRelease: StateFlow<Boolean> = _isPublishingRelease.asStateFlow()

    private var dismissedUpdateKeys = mutableSetOf<String>()

    private val _userRole = MutableStateFlow(resolveBaseUserRole(userEmail))
    val userRole: StateFlow<UserRoleInfo> = _userRole.asStateFlow()

    private val _proMembers = MutableStateFlow<List<ProMemberDoc>>(emptyList())
    val proMembers: StateFlow<List<ProMemberDoc>> = _proMembers.asStateFlow()

    private var lastAiDirectionPrompt: String = ""

    private val undoStack = ArrayDeque<VyroProject>()
    private val redoStack = ArrayDeque<VyroProject>()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    val missingMediaClipIds: StateFlow<Set<String>> = _activeProject
        .map { MediaInspector.findMissingLocalMediaClipIds(it) }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    private var autoSaveJob: Job? = null

    init {
        viewModelScope.launch {
            // Pull remote user settings on launch if present
            val remote = repository.fetchRemoteProfile()
            if (remote != null) {
                preferences.setTheme(VyroThemeType.fromId(remote.theme))
                preferences.setLanguage(remote.language)
                preferences.setPreviewQuality(PreviewQuality.fromId(remote.previewQuality))
                preferences.setAutoSaveEnabled(remote.autoSaveEnabled)
            }
            // Pull admin-configured release info on launch & fetch latest GitHub build silently
            val initialCloud = repository.fetchAppReleaseConfig()?.also { cfg ->
                _remoteReleaseInfo.value = cfg
                if (cfg.githubRepo.isNotBlank() && !cfg.githubRepo.equals("axeldelvalle737/VYRO9", ignoreCase = true)) {
                    preferences.setGithubRepo(cfg.githubRepo)
                }
            }
            refreshLatestGitHubBuildInternal(cloudRelease = initialCloud)
            // Resolve Pro & Admin role from Firestore
            val hasPro = repository.checkUserProStatus(userEmail)
            _userRole.value = _userRole.value.copy(
                isPro = isAdminEmail(userEmail) || hasPro
            )
            if (isAdminEmail(userEmail)) {
                _proMembers.value = repository.listProMembers()
            }
        }
        viewModelScope.launch {
            repository.observeAppReleaseConfig().collect { cfg ->
                _remoteReleaseInfo.value = cfg
                if (cfg != null) {
                    val targetRepo = cfg.githubRepo.takeIf {
                        it.isNotBlank() && !it.equals("axeldelvalle737/VYRO9", ignoreCase = true)
                    } ?: settings.value.githubRepo
                    val effective = resolveEffectiveRelease(
                        cloudRelease = cfg,
                        ghRelease = _latestGitHubRelease.value,
                        targetRepo = targetRepo,
                        allowDifferentRepoCloud = true
                    )
                    evaluateAndPromptUpdate(effective)
                }
            }
        }
        viewModelScope.launch {
            repository.observeUserProStatus(userEmail).collect { hasPro ->
                _userRole.value = _userRole.value.copy(
                    isPro = isAdminEmail(userEmail) || hasPro
                )
            }
        }
        viewModelScope.launch {
            val loaded = projectsState.firstOrNull { it is ProjectsUiState.Success } as? ProjectsUiState.Success
            if (loaded != null) {
                withContext(Dispatchers.IO) {
                    MediaInspector.pruneOrphanedMediaFiles(app, loaded.projects + _activeProject.value)
                }
            }
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun createNewProject(
        name: String = "",
        aspectRatio: AspectRatioPreset = AspectRatioPreset.RATIO_16_9,
        initialMedia: Pair<Uri, MediaType>? = null
    ): VyroProject {
        val currentSettings = settings.value
        val trimmed = name.trim().take(100)
        val isAuto = trimmed.isBlank() || VyroProject.isPlaceholderTitle(trimmed)
        val resolvedName = if (trimmed.isBlank()) "Nuevo proyecto" else trimmed
        val fresh = VyroProject(
            userId = currentUserId,
            name = resolvedName,
            aspectRatio = aspectRatio,
            resolution = currentSettings.defaultResolution,
            fps = currentSettings.defaultFps,
            autoSaveEnabled = currentSettings.autoSaveEnabled,
            isAutoTitle = isAuto
        )
        loadProjectIntoEditor(fresh)
        saveCurrentProject(silent = true)
        if (initialMedia != null) {
            val (uri, mediaType) = initialMedia
            when (mediaType) {
                MediaType.AUDIO -> importAudioMedia(uri)
                MediaType.IMAGE -> importVisualMedia(uri, isImage = true)
                MediaType.VIDEO -> importVisualMedia(uri, isImage = false)
                else -> Unit
            }
        }
        return fresh
    }

    fun openProject(project: VyroProject) {
        loadProjectIntoEditor(project)
    }

    private fun loadProjectIntoEditor(project: VyroProject) {
        undoStack.clear()
        redoStack.clear()
        _canUndo.value = false
        _canRedo.value = false
        _isPlaying.value = false
        _playheadMs.value = 0L
        _activeProject.value = project
        val firstTrack = project.tracks.firstOrNull()
        _selectedTrackId.value = firstTrack?.id
        _selectedClipId.value = project.tracks.flatMap { it.clips }.firstOrNull()?.id
    }

    fun renameProject(project: VyroProject, newName: String) {
        val cleaned = newName.trim().ifBlank { return }.take(100)
        viewModelScope.launch {
            val updated = project.copy(name = cleaned, isAutoTitle = false)
            if (_activeProject.value.id == project.id) {
                _activeProject.value = updated
            }
            val result = repository.saveProject(updated, syncToCloud = settings.value.cloudSyncEnabled)
            _statusBanner.value = if (result.isSuccess) {
                "Proyecto renombrado a '$cleaned'"
            } else {
                "Guardado local (sin conexión a la nube)"
            }
        }
    }

    fun duplicateProject(project: VyroProject) {
        viewModelScope.launch {
            val copy = project.copy(
                id = "proj_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                name = "${project.name} (Copia)".take(100),
                createdAtMs = System.currentTimeMillis(),
                updatedAtMs = System.currentTimeMillis()
            )
            repository.saveProject(copy, syncToCloud = settings.value.cloudSyncEnabled)
            _statusBanner.value = "Proyecto duplicado: ${copy.name}"
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
            if (_activeProject.value.id == projectId) {
                _activeProject.value = VyroProject(userId = currentUserId, isAutoTitle = true)
            }
            val currentList = (projectsState.value as? ProjectsUiState.Success)?.projects.orEmpty()
                .filterNot { it.id == projectId }
            withContext(Dispatchers.IO) {
                MediaInspector.pruneOrphanedMediaFiles(app, currentList + _activeProject.value)
            }
            _statusBanner.value = "Proyecto eliminado"
        }
    }

    fun exportProjectJson(): String = VyroProjectSerializer.toJson(_activeProject.value)

    fun importParsedProject(parsed: VyroProject): Boolean {
        val reowned = parsed.copy(
            id = "proj_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            userId = currentUserId,
            updatedAtMs = System.currentTimeMillis()
        )
        loadProjectIntoEditor(reowned)
        saveCurrentProject(silent = false)
        return true
    }

    fun importProjectJson(rawJson: String): Boolean {
        val parsed = VyroProjectSerializer.fromJson(rawJson) ?: return false
        return importParsedProject(parsed)
    }

    suspend fun importProjectArchive(context: Context, uri: Uri): Boolean {
        val parsed = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    VyroArchiveManager.readProjectBundle(context, input)
                }
            }.getOrNull()
        } ?: return false
        return importParsedProject(parsed)
    }

    fun saveCurrentProject(silent: Boolean = false) {
        viewModelScope.launch {
            val result = repository.saveProject(
                _activeProject.value,
                syncToCloud = settings.value.cloudSyncEnabled
            )
            if (!silent) {
                _statusBanner.value = if (result.isSuccess) {
                    "Proyecto guardado y respaldado"
                } else {
                    "Guardado localmente"
                }
            }
        }
    }

    private fun commitMutation(mutator: (VyroProject) -> VyroProject) {
        val prev = _activeProject.value
        val next = mutator(prev).copy(updatedAtMs = System.currentTimeMillis())
        if (next == prev) return

        undoStack.addLast(prev)
        if (undoStack.size > 40) undoStack.removeFirst()
        redoStack.clear()
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = false
        _activeProject.value = next

        if (settings.value.autoSaveEnabled) {
            autoSaveJob?.cancel()
            autoSaveJob = viewModelScope.launch {
                delay(1200L)
                repository.saveProject(next, syncToCloud = settings.value.cloudSyncEnabled)
            }
        }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_activeProject.value)
        _activeProject.value = prev
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_activeProject.value)
        _activeProject.value = next
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    fun selectClip(trackId: String, clipId: String?) {
        _selectedTrackId.value = trackId
        _selectedClipId.value = clipId
    }

    fun setPlayhead(positionMs: Long) {
        val maxMs = _activeProject.value.totalDurationMs.coerceAtLeast(1000L)
        _playheadMs.value = positionMs.coerceIn(0L, maxMs)
    }

    fun setPlaying(playing: Boolean) {
        _isPlaying.value = playing
    }

    fun stepPlayhead(deltaMs: Long) {
        setPlayhead(_playheadMs.value + deltaMs)
    }

    fun setTimelineZoom(pxPerSec: Float) {
        _timelineZoom.value = pxPerSec.coerceIn(24f, 160f)
    }

    fun setAspectRatio(ratio: AspectRatioPreset) {
        commitMutation { it.copy(aspectRatio = ratio) }
    }

    fun updateProjectName(name: String) {
        val cleaned = name.trim().take(100)
        if (cleaned.isNotBlank()) {
            commitMutation { it.copy(name = cleaned, isAutoTitle = false) }
        }
    }

    fun findSelectedClip(): Pair<TimelineTrack, TimelineClip>? {
        val cid = _selectedClipId.value ?: return null
        for (track in _activeProject.value.tracks) {
            val clip = track.clips.firstOrNull { it.id == cid }
            if (clip != null) return track to clip
        }
        return null
    }

    // --- MEDIA IMPORT & DEMO GENERATION ---
    fun attachMediaForAi(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isMediaBusy.value = true
            try {
                var autoTitleApplied: String? = null
                uris.forEach { uri ->
                    val mime = app.contentResolver.getType(uri).orEmpty()
                    val isImage = mime.startsWith("image/")
                    val mediaType = if (isImage) MediaType.IMAGE else MediaType.VIDEO
                    val inspected = MediaInspector.importAndInspect(
                        context = app,
                        sourceUri = uri,
                        mediaType = mediaType,
                        fallbackName = if (isImage) "Foto" else "Video"
                    )
                    val applied = insertClipOnTrack(
                        trackType = TrackType.VIDEO,
                        clip = TimelineClip(
                            name = inspected.displayName.take(48),
                            mediaUri = inspected.localUri,
                            mediaType = mediaType,
                            durationMs = if (isImage) 3000L else inspected.durationMs,
                            trimStartMs = 0L,
                            trimEndMs = if (isImage) 3000L else inspected.durationMs,
                            sourceDurationMs = if (isImage) 3000L else inspected.durationMs,
                            waveformSamples = inspected.waveformSamples,
                            beatMarkersMs = inspected.beatMarkersMs,
                            thumbnailPath = inspected.thumbnailPath
                        ),
                        detectedTitleCandidate = if (!isImage && inspected.hasExplicitTitle) inspected.displayName else null
                    )
                    if (applied != null) autoTitleApplied = applied
                }
                _statusBanner.value = if (autoTitleApplied != null) {
                    "${uris.size} archivo(s) listos • Título detectado: $autoTitleApplied"
                } else {
                    "${uris.size} archivo(s) listos para que la IA los edite"
                }
            } finally {
                _isMediaBusy.value = false
            }
        }
    }

    fun removeClipById(clipId: String) {
        commitMutation { proj ->
            proj.copy(
                tracks = proj.tracks.map { t ->
                    t.copy(clips = t.clips.filterNot { it.id == clipId })
                }
            )
        }
        if (_selectedClipId.value == clipId) {
            _selectedClipId.value = null
        }
    }

    fun importVisualMedia(uri: Uri, isImage: Boolean, targetTrackType: TrackType = TrackType.VIDEO) {
        viewModelScope.launch {
            _isMediaBusy.value = true
            try {
                val mediaType = if (isImage) MediaType.IMAGE else MediaType.VIDEO
                val inspected = MediaInspector.importAndInspect(
                    context = app,
                    sourceUri = uri,
                    mediaType = mediaType,
                    fallbackName = if (isImage) "Imagen" else "Video"
                )
                val appliedTitle = insertClipOnTrack(
                    trackType = targetTrackType,
                    clip = TimelineClip(
                        name = inspected.displayName.take(48),
                        mediaUri = inspected.localUri,
                        mediaType = mediaType,
                        durationMs = inspected.durationMs,
                        trimStartMs = 0L,
                        trimEndMs = inspected.durationMs,
                        sourceDurationMs = inspected.durationMs,
                        waveformSamples = inspected.waveformSamples,
                        beatMarkersMs = inspected.beatMarkersMs,
                        thumbnailPath = inspected.thumbnailPath
                    ),
                    detectedTitleCandidate = if (!isImage && inspected.hasExplicitTitle) inspected.displayName else null
                )
                _statusBanner.value = if (appliedTitle != null) {
                    "${inspected.displayName} importado • Título: $appliedTitle"
                } else {
                    "${inspected.displayName} importado a la línea de tiempo"
                }
            } finally {
                _isMediaBusy.value = false
            }
        }
    }

    fun importAudioMedia(uri: Uri) {
        viewModelScope.launch {
            _isMediaBusy.value = true
            try {
                val inspected = MediaInspector.importAndInspect(
                    context = app,
                    sourceUri = uri,
                    mediaType = MediaType.AUDIO,
                    fallbackName = "Canción"
                )
                val appliedTitle = insertClipOnTrack(
                    trackType = TrackType.AUDIO,
                    clip = TimelineClip(
                        name = inspected.displayName.take(48),
                        mediaUri = inspected.localUri,
                        mediaType = MediaType.AUDIO,
                        durationMs = inspected.durationMs,
                        trimStartMs = 0L,
                        trimEndMs = inspected.durationMs,
                        sourceDurationMs = inspected.durationMs,
                        waveformSamples = inspected.waveformSamples,
                        beatMarkersMs = inspected.beatMarkersMs
                    ),
                    detectedTitleCandidate = if (inspected.hasExplicitTitle) inspected.displayName else null,
                    preferOverAutoVideoTitle = true
                )
                commitMutation { it.copy(beatBpm = inspected.estimatedBpm) }
                _statusBanner.value = if (appliedTitle != null) {
                    "Canción importada • Título detectado: $appliedTitle (${inspected.estimatedBpm} BPM)"
                } else {
                    "Audio importado (${inspected.estimatedBpm} BPM detectado)"
                }
            } finally {
                _isMediaBusy.value = false
            }
        }
    }

    fun generateStudioSampleClip(label: String = "Escena Studio", accentColor: Int = 0xFF8B5CF6.toInt()) {
        viewModelScope.launch {
            _isMediaBusy.value = true
            try {
                val inspected = MediaInspector.createStudioSampleVideo(
                    context = app,
                    label = label,
                    primaryHex = accentColor,
                    secondaryHex = 0xFF3B82F6.toInt(),
                    durationMs = 5000L
                )
                insertClipOnTrack(
                    trackType = TrackType.VIDEO,
                    clip = TimelineClip(
                        name = inspected.displayName,
                        mediaUri = inspected.localUri,
                        mediaType = MediaType.VIDEO,
                        durationMs = inspected.durationMs,
                        trimStartMs = 0L,
                        trimEndMs = inspected.durationMs,
                        sourceDurationMs = inspected.durationMs,
                        waveformSamples = inspected.waveformSamples,
                        beatMarkersMs = inspected.beatMarkersMs,
                        thumbnailPath = inspected.thumbnailPath
                    )
                )
                _statusBanner.value = "Clip MP4 de estudio generado"
            } finally {
                _isMediaBusy.value = false
            }
        }
    }

    fun addSynthesizedSfx(sfxName: String, freqStart: Double, freqEnd: Double) {
        viewModelScope.launch {
            _isMediaBusy.value = true
            try {
                val inspected = MediaInspector.createSynthesizedSfxWav(app, sfxName, freqStart, freqEnd)
                insertClipOnTrack(
                    trackType = TrackType.AUDIO,
                    clip = TimelineClip(
                        name = sfxName,
                        mediaUri = inspected.localUri,
                        mediaType = MediaType.AUDIO,
                        startMs = _playheadMs.value,
                        durationMs = inspected.durationMs,
                        trimStartMs = 0L,
                        trimEndMs = inspected.durationMs,
                        sourceDurationMs = inspected.durationMs,
                        waveformSamples = inspected.waveformSamples,
                        beatMarkersMs = inspected.beatMarkersMs
                    ),
                    useExplicitStartMs = true
                )
                _statusBanner.value = "Efecto de sonido '$sfxName' añadido"
            } finally {
                _isMediaBusy.value = false
            }
        }
    }

    private fun insertClipOnTrack(
        trackType: TrackType,
        clip: TimelineClip,
        useExplicitStartMs: Boolean = false,
        detectedTitleCandidate: String? = null,
        preferOverAutoVideoTitle: Boolean = false
    ): String? {
        var appliedTitle: String? = null
        commitMutation { proj ->
            val tracks = proj.tracks.toMutableList()
            var targetIdx = tracks.indexOfFirst { it.type == trackType && !it.locked }
            if (targetIdx < 0) {
                val newTrack = TimelineTrack(
                    name = "${trackType.label} ${tracks.size + 1}",
                    type = trackType,
                    orderIndex = tracks.size
                )
                tracks.add(newTrack)
                targetIdx = tracks.lastIndex
            }
            val track = tracks[targetIdx]
            val start = if (useExplicitStartMs) clip.startMs else (track.clips.maxOfOrNull { it.endMs } ?: 0L)
            val placed = clip.copy(startMs = start)

            val candidate = detectedTitleCandidate?.trim()?.take(80)?.takeIf { it.isNotBlank() }
            val hadNoNamedAudioYet = proj.tracks.none { t ->
                t.type == TrackType.AUDIO && t.clips.any {
                    it.mediaType == MediaType.AUDIO && !VyroProject.isGenericMediaLabel(it.name)
                }
            }
            val autoTitle = candidate?.takeIf {
                VyroProject.isPlaceholderTitle(proj.name) ||
                    (proj.isAutoTitle && preferOverAutoVideoTitle && hadNoNamedAudioYet)
            }

            tracks[targetIdx] = track.copy(clips = (track.clips + placed).sortedBy { it.startMs })
            _selectedTrackId.value = track.id
            _selectedClipId.value = placed.id
            if (autoTitle != null) {
                appliedTitle = autoTitle
                proj.copy(name = autoTitle, isAutoTitle = true, tracks = tracks)
            } else {
                proj.copy(tracks = tracks)
            }
        }
        return appliedTitle
    }

    // --- CLIP EDITING OPERATIONS ---
    fun splitSelectedClipAtPlayhead() {
        val (track, clip) = findSelectedClip() ?: return
        val splitPoint = _playheadMs.value
        if (splitPoint <= clip.startMs + 200L || splitPoint >= clip.endMs - 200L) {
            _statusBanner.value = "Mueve el cabezal dentro del clip para dividirlo"
            return
        }
        val firstDur = splitPoint - clip.startMs
        val secondDur = clip.durationMs - firstDur
        val mediaCutOffset = (firstDur * clip.speed).toLong()

        val firstPart = clip.copy(
            durationMs = firstDur,
            trimEndMs = (clip.trimStartMs + mediaCutOffset).coerceAtMost(clip.sourceDurationMs)
        )
        val secondPart = clip.copy(
            id = UUID.randomUUID().toString().take(8),
            name = "${clip.name} (2)",
            startMs = splitPoint,
            durationMs = secondDur,
            trimStartMs = (clip.trimStartMs + mediaCutOffset).coerceAtMost(clip.sourceDurationMs)
        )

        commitMutation { proj ->
            proj.copy(
                tracks = proj.tracks.map { t ->
                    if (t.id == track.id) {
                        t.copy(
                            clips = t.clips
                                .filterNot { it.id == clip.id }
                                .plus(listOf(firstPart, secondPart))
                                .sortedBy { it.startMs }
                        )
                    } else t
                }
            )
        }
        _selectedClipId.value = secondPart.id
        _statusBanner.value = "Clip dividido en ${formatTimeMs(splitPoint)}"
    }

    fun duplicateSelectedClip() {
        val (track, clip) = findSelectedClip() ?: return
        val copy = clip.copy(
            id = UUID.randomUUID().toString().take(8),
            name = "${clip.name} (Copia)",
            startMs = track.clips.maxOfOrNull { it.endMs } ?: clip.endMs
        )
        commitMutation { proj ->
            proj.copy(
                tracks = proj.tracks.map { t ->
                    if (t.id == track.id) t.copy(clips = (t.clips + copy).sortedBy { it.startMs }) else t
                }
            )
        }
        _selectedClipId.value = copy.id
    }

    fun copySelectedClip() {
        val (_, clip) = findSelectedClip() ?: return
        _clipboardClip.value = clip
        _statusBanner.value = "'${clip.name}' copiado al portapapeles"
    }

    fun pasteClipboardClip() {
        val clip = _clipboardClip.value ?: return
        val trackType = when (clip.mediaType) {
            MediaType.AUDIO -> TrackType.AUDIO
            MediaType.TEXT -> TrackType.TEXT
            MediaType.EFFECT_LAYER -> TrackType.EFFECT
            else -> TrackType.VIDEO
        }
        val pasted = clip.copy(
            id = UUID.randomUUID().toString().take(8),
            startMs = _playheadMs.value
        )
        insertClipOnTrack(trackType, pasted, useExplicitStartMs = true)
    }

    fun deleteSelectedClip() {
        val (track, clip) = findSelectedClip() ?: return
        commitMutation { proj ->
            proj.copy(
                tracks = proj.tracks.map { t ->
                    if (t.id == track.id) t.copy(clips = t.clips.filterNot { it.id == clip.id }) else t
                }
            )
        }
        _selectedClipId.value = null
    }

    fun freezeFrameAtPlayhead() {
        val (track, clip) = findSelectedClip() ?: return
        if (clip.mediaType != MediaType.VIDEO) {
            _statusBanner.value = "Selecciona un clip de video para congelar fotograma"
            return
        }
        viewModelScope.launch {
            _isMediaBusy.value = true
            try {
                val frameUri = MediaInspector.extractFrameForFreeze(app, clip, _playheadMs.value)
                if (frameUri != null) {
                    val freezeClip = TimelineClip(
                        name = "Freeze • ${clip.name}",
                        mediaUri = frameUri,
                        mediaType = MediaType.IMAGE,
                        startMs = _playheadMs.value,
                        durationMs = 2500L,
                        trimStartMs = 0L,
                        trimEndMs = 2500L,
                        sourceDurationMs = 2500L,
                        thumbnailPath = Uri.parse(frameUri).path
                    )
                    insertClipOnTrack(TrackType.OVERLAY, freezeClip, useExplicitStartMs = true)
                    _statusBanner.value = "Fotograma congelado añadido en Superposición"
                } else {
                    _statusBanner.value = "No se pudo extraer el fotograma"
                }
            } finally {
                _isMediaBusy.value = false
            }
        }
    }

    fun updateSelectedClip(updater: (TimelineClip) -> TimelineClip) {
        val cid = _selectedClipId.value ?: return
        commitMutation { proj ->
            proj.copy(
                tracks = proj.tracks.map { t ->
                    t.copy(
                        clips = t.clips.map { c ->
                            if (c.id == cid) updater(c) else c
                        }.sortedBy { it.startMs }
                    )
                }
            )
        }
    }

    fun trimSelectedClip(newTrimStartMs: Long, newTrimEndMs: Long) {
        updateSelectedClip { clip ->
            val clampedStart = newTrimStartMs.coerceIn(0L, (clip.sourceDurationMs - 400L).coerceAtLeast(0L))
            val clampedEnd = newTrimEndMs.coerceIn(clampedStart + 400L, clip.sourceDurationMs.coerceAtLeast(clampedStart + 400L))
            val newDur = ((clampedEnd - clampedStart) / clip.speed.coerceAtLeast(0.25f)).toLong().coerceAtLeast(300L)
            clip.copy(
                trimStartMs = clampedStart,
                trimEndMs = clampedEnd,
                durationMs = newDur
            )
        }
    }

    fun moveSelectedClip(newStartMs: Long) {
        updateSelectedClip { clip ->
            clip.copy(startMs = newStartMs.coerceAtLeast(0L))
        }
    }

    fun moveClipById(clipId: String, newStartMs: Long) {
        commitMutation { proj ->
            proj.copy(
                tracks = proj.tracks.map { t ->
                    if (t.locked || t.clips.none { it.id == clipId }) t
                    else t.copy(
                        clips = t.clips.map { c ->
                            if (c.id == clipId) c.copy(startMs = newStartMs.coerceAtLeast(0L)) else c
                        }.sortedBy { it.startMs }
                    )
                }
            )
        }
    }

    fun trimClipEdges(clipId: String, newStartMs: Long, newTrimStartMs: Long, newTrimEndMs: Long) {
        commitMutation { proj ->
            proj.copy(
                tracks = proj.tracks.map { t ->
                    if (t.locked || t.clips.none { it.id == clipId }) t
                    else t.copy(
                        clips = t.clips.map { clip ->
                            if (clip.id != clipId) clip
                            else if (clip.mediaType == MediaType.VIDEO || clip.mediaType == MediaType.AUDIO) {
                                val clampedStart = newTrimStartMs.coerceIn(0L, (clip.sourceDurationMs - 300L).coerceAtLeast(0L))
                                val clampedEnd = newTrimEndMs.coerceIn(clampedStart + 300L, clip.sourceDurationMs.coerceAtLeast(clampedStart + 300L))
                                val newDur = ((clampedEnd - clampedStart) / clip.speed.coerceAtLeast(0.25f)).toLong().coerceAtLeast(300L)
                                clip.copy(
                                    startMs = newStartMs.coerceAtLeast(0L),
                                    trimStartMs = clampedStart,
                                    trimEndMs = clampedEnd,
                                    durationMs = newDur
                                )
                            } else {
                                val newDur = newTrimEndMs.coerceIn(400L, 60_000L)
                                clip.copy(
                                    startMs = newStartMs.coerceAtLeast(0L),
                                    durationMs = newDur,
                                    trimEndMs = newDur
                                )
                            }
                        }.sortedBy { it.startMs }
                    )
                }
            )
        }
    }

    fun relinkClipMedia(clipId: String, uri: Uri) {
        val targetClip = _activeProject.value.tracks.flatMap { it.clips }.firstOrNull { it.id == clipId } ?: return
        viewModelScope.launch {
            _isMediaBusy.value = true
            try {
                val inspected = MediaInspector.importAndInspect(
                    context = app,
                    sourceUri = uri,
                    mediaType = targetClip.mediaType,
                    fallbackName = targetClip.name
                )
                commitMutation { proj ->
                    proj.copy(
                        tracks = proj.tracks.map { t ->
                            t.copy(
                                clips = t.clips.map { c ->
                                    if (c.id == clipId) {
                                        val safeSrcDur = inspected.durationMs.coerceAtLeast(400L)
                                        val safeTrimStart = c.trimStartMs.coerceIn(0L, (safeSrcDur - 400L).coerceAtLeast(0L))
                                        val safeTrimEnd = c.trimEndMs.coerceIn(safeTrimStart + 400L, safeSrcDur)
                                        c.copy(
                                            mediaUri = inspected.localUri,
                                            thumbnailPath = inspected.thumbnailPath ?: c.thumbnailPath,
                                            waveformSamples = inspected.waveformSamples.ifEmpty { c.waveformSamples },
                                            beatMarkersMs = inspected.beatMarkersMs.ifEmpty { c.beatMarkersMs },
                                            sourceDurationMs = safeSrcDur,
                                            trimStartMs = safeTrimStart,
                                            trimEndMs = safeTrimEnd,
                                            durationMs = if (c.mediaType == MediaType.IMAGE) c.durationMs else ((safeTrimEnd - safeTrimStart) / c.speed.coerceAtLeast(0.25f)).toLong().coerceAtLeast(300L)
                                        )
                                    } else c
                                }
                            )
                        }
                    )
                }
                _statusBanner.value = "Archivo reconectado para '${targetClip.name}'"
            } finally {
                _isMediaBusy.value = false
            }
        }
    }

    fun setSelectedClipSpeed(speed: Float) {
        val s = speed.coerceIn(0.25f, 4.0f)
        updateSelectedClip { clip ->
            val sourceSpan = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(500L)
            val newDur = if (clip.mediaType == MediaType.VIDEO || clip.mediaType == MediaType.AUDIO) {
                (sourceSpan / s).toLong().coerceAtLeast(300L)
            } else clip.durationMs
            clip.copy(speed = s, durationMs = newDur)
        }
    }

    // --- KEYFRAMES ---
    fun addOrUpdateKeyframe(property: KeyframeProperty, value: Float, curve: EasingCurve) {
        val (_, clip) = findSelectedClip() ?: return
        val localOffset = (_playheadMs.value - clip.startMs).coerceIn(0L, clip.durationMs)
        updateSelectedClip { c ->
            val existing = c.keyframes.filterNot {
                it.property == property && kotlin.math.abs(it.timeOffsetMs - localOffset) <= 120L
            }
            val kf = Keyframe(
                timeOffsetMs = localOffset,
                property = property,
                value = value.coerceIn(property.minVal, property.maxVal),
                curve = curve
            )
            c.copy(keyframes = (existing + kf).sortedBy { it.timeOffsetMs })
        }
    }

    fun removeKeyframe(keyframeId: String) {
        updateSelectedClip { c ->
            c.copy(keyframes = c.keyframes.filterNot { it.id == keyframeId })
        }
    }

    // --- EFFECTS & TRANSITIONS ---
    fun toggleEffectOnSelectedClip(type: EffectType) {
        val (_, clip) = findSelectedClip() ?: return
        val has = clip.effects.any { it.type == type }
        updateSelectedClip { c ->
            if (has) {
                c.copy(effects = c.effects.filterNot { it.type == type })
            } else {
                c.copy(effects = c.effects + AppliedEffect(type = type))
            }
        }
    }

    fun updateEffectParams(effectId: String, intensity: Float, paramA: Float, paramB: Float) {
        updateSelectedClip { c ->
            c.copy(
                effects = c.effects.map { ef ->
                    if (ef.id == effectId) ef.copy(
                        intensity = intensity.coerceIn(0f, 1f),
                        paramA = paramA.coerceIn(0f, 1f),
                        paramB = paramB.coerceIn(0f, 1f)
                    ) else ef
                }
            )
        }
    }

    fun addGlobalEffectLayer(type: EffectType) {
        val effectClip = TimelineClip(
            name = type.label,
            mediaType = MediaType.EFFECT_LAYER,
            startMs = _playheadMs.value,
            durationMs = 3000L,
            effects = listOf(AppliedEffect(type = type, intensity = 0.7f))
        )
        insertClipOnTrack(TrackType.EFFECT, effectClip, useExplicitStartMs = true)
    }

    fun setSelectedClipTransition(
        transitionIn: TransitionType,
        durationMs: Long,
        intensity: Float,
        transitionOut: TransitionType
    ) {
        updateSelectedClip { c ->
            c.copy(
                transitionIn = transitionIn,
                transitionInDurationMs = durationMs.coerceIn(150L, 2500L),
                transitionInIntensity = intensity.coerceIn(0.1f, 1f),
                transitionOut = transitionOut
            )
        }
    }

    // --- TEXT ---
    fun addTextOverlay(config: TextStyleConfig, durationMs: Long = 4000L) {
        val clip = TimelineClip(
            name = config.text.take(28).ifBlank { "Texto" },
            mediaType = MediaType.TEXT,
            startMs = _playheadMs.value,
            durationMs = durationMs.coerceAtLeast(500L),
            trimEndMs = durationMs,
            sourceDurationMs = durationMs,
            textConfig = config
        )
        insertClipOnTrack(TrackType.TEXT, clip, useExplicitStartMs = true)
    }

    fun updateSelectedTextConfig(config: TextStyleConfig) {
        updateSelectedClip { c ->
            c.copy(name = config.text.take(28).ifBlank { "Texto" }, textConfig = config)
        }
    }

    // --- TRACK MANAGEMENT ---
    fun addTrack(type: TrackType) {
        commitMutation { proj ->
            val idx = proj.tracks.size
            val newTrack = TimelineTrack(
                name = "${type.label} ${proj.tracks.count { it.type == type } + 1}",
                type = type,
                orderIndex = idx
            )
            proj.copy(tracks = proj.tracks + newTrack)
        }
    }

    fun removeTrack(trackId: String) {
        commitMutation { proj ->
            val target = proj.tracks.firstOrNull { it.id == trackId } ?: return@commitMutation proj
            if (target.clips.isNotEmpty()) return@commitMutation proj
            if (target.type == TrackType.VIDEO && proj.tracks.count { it.type == TrackType.VIDEO } <= 1) {
                return@commitMutation proj
            }
            val remaining = proj.tracks.filterNot { it.id == trackId }
                .mapIndexed { idx, t -> t.copy(orderIndex = idx) }
            if (_selectedTrackId.value == trackId) {
                _selectedTrackId.value = remaining.firstOrNull()?.id
            }
            proj.copy(tracks = remaining)
        }
    }

    fun moveTrack(trackId: String, delta: Int) {
        commitMutation { proj ->
            val list = proj.tracks.toMutableList()
            val idx = list.indexOfFirst { it.id == trackId }
            val target = (idx + delta).coerceIn(0, list.lastIndex)
            if (idx < 0 || idx == target) return@commitMutation proj
            val item = list.removeAt(idx)
            list.add(target, item)
            proj.copy(tracks = list.mapIndexed { i, t -> t.copy(orderIndex = i) })
        }
    }

    fun toggleTrackMuted(trackId: String) {
        commitMutation { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(muted = !it.muted) else it })
        }
    }

    fun toggleTrackVisible(trackId: String) {
        commitMutation { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(visible = !it.visible) else it })
        }
    }

    fun toggleTrackLocked(trackId: String) {
        commitMutation { proj ->
            proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(locked = !it.locked) else it })
        }
    }

    // --- TEMPLATES ---
    fun applyTemplateAsNewProject(template: VyroTemplate) {
        viewModelScope.launch {
            _isMediaBusy.value = true
            try {
                val sample = MediaInspector.createStudioSampleVideo(
                    context = app,
                    label = template.titleOverlay,
                    primaryHex = template.accentHex.toInt(),
                    secondaryHex = template.secondaryHex.toInt(),
                    durationMs = 6000L
                )
                val keyframes = if (template.sampleVelocityKeyframes) {
                    listOf(
                        Keyframe(timeOffsetMs = 0L, property = KeyframeProperty.ZOOM, value = 1.35f, curve = EasingCurve.VELOCITY_SNAP),
                        Keyframe(timeOffsetMs = 1200L, property = KeyframeProperty.ZOOM, value = 1.0f, curve = EasingCurve.EASE_OUT),
                        Keyframe(timeOffsetMs = 3000L, property = KeyframeProperty.ROTATION, value = 4f, curve = EasingCurve.EASE_IN_OUT),
                        Keyframe(timeOffsetMs = 4500L, property = KeyframeProperty.ROTATION, value = 0f, curve = EasingCurve.EASE_OUT)
                    )
                } else emptyList()

                val videoClip = TimelineClip(
                    name = "${template.badgeText} • Clip 1",
                    mediaUri = sample.localUri,
                    mediaType = MediaType.VIDEO,
                    startMs = 0L,
                    durationMs = sample.durationMs,
                    trimStartMs = 0L,
                    trimEndMs = sample.durationMs,
                    sourceDurationMs = sample.durationMs,
                    effects = template.effects,
                    transitionIn = template.transition,
                    keyframes = keyframes,
                    waveformSamples = sample.waveformSamples,
                    beatMarkersMs = sample.beatMarkersMs,
                    thumbnailPath = sample.thumbnailPath
                )

                val titleClip = TimelineClip(
                    name = template.titleOverlay,
                    mediaType = MediaType.TEXT,
                    startMs = 400L,
                    durationMs = 4000L,
                    textConfig = TextStyleConfig(
                        text = template.titleOverlay,
                        fontSizeSp = 32f,
                        colorHex = 0xFFFFFFFF,
                        outlineColorHex = template.accentHex
                    )
                )

                val tracks = listOf(
                    TimelineTrack(id = "track_v1", name = "Video 1", type = TrackType.VIDEO, orderIndex = 0, clips = listOf(videoClip)),
                    TimelineTrack(id = "track_ov1", name = "Superposición", type = TrackType.OVERLAY, orderIndex = 1),
                    TimelineTrack(id = "track_a1", name = "Audio 1", type = TrackType.AUDIO, orderIndex = 2),
                    TimelineTrack(id = "track_t1", name = "Texto 1", type = TrackType.TEXT, orderIndex = 3, clips = listOf(titleClip)),
                    TimelineTrack(id = "track_e1", name = "Efectos 1", type = TrackType.EFFECT, orderIndex = 4)
                )

                val project = VyroProject(
                    userId = currentUserId,
                    name = template.title,
                    aspectRatio = template.aspectRatio,
                    resolution = settings.value.defaultResolution,
                    fps = template.fps,
                    tracks = tracks,
                    beatBpm = template.bpm,
                    templateTag = template.category.label
                )
                loadProjectIntoEditor(project)
                saveCurrentProject(silent = true)
                _statusBanner.value = "Plantilla '${template.title}' cargada y lista para editar"
            } finally {
                _isMediaBusy.value = false
            }
        }
    }

    fun applyTemplateStyleToCurrentProject(template: VyroTemplate) {
        commitMutation { proj ->
            val updatedTracks = proj.tracks.map { track ->
                when (track.type) {
                    TrackType.VIDEO -> track.copy(
                        clips = track.clips.map { clip ->
                            clip.copy(
                                effects = template.effects,
                                transitionIn = template.transition
                            )
                        }
                    )
                    TrackType.TEXT -> {
                        if (track.clips.isEmpty()) {
                            track.copy(
                                clips = listOf(
                                    TimelineClip(
                                        name = template.titleOverlay,
                                        mediaType = MediaType.TEXT,
                                        startMs = 0L,
                                        durationMs = 3500L,
                                        textConfig = TextStyleConfig(text = template.titleOverlay)
                                    )
                                )
                            )
                        } else track
                    }
                    else -> track
                }
            }
            proj.copy(
                aspectRatio = template.aspectRatio,
                fps = template.fps,
                beatBpm = template.bpm,
                templateTag = template.category.label,
                tracks = updatedTracks
            )
        }
        _statusBanner.value = "Estilo de plantilla '${template.title}' aplicado al proyecto"
    }

    // --- CREATIVE AI (FIREBASE AI LOGIC - ITERATIVE REVIEW LOOP & 5 STUDIO AI TOOLS) ---
    fun runCreativeAi(taskType: CreativeAiTaskType, directionPrompt: String) {
        lastAiDirectionPrompt = directionPrompt
        executeAiEdit(taskType = taskType, directionPrompt = directionPrompt, previousPlan = null, userFeedback = null)
    }

    fun runAiVideoEnhance() {
        val hasVisuals = _activeProject.value.tracks.any { t ->
            t.clips.any { it.mediaType == MediaType.VIDEO || it.mediaType == MediaType.IMAGE }
        }
        if (hasVisuals) {
            commitMutation { proj ->
                proj.copy(
                    tracks = proj.tracks.map { t ->
                        if (t.type == TrackType.VIDEO || t.type == TrackType.OVERLAY) {
                            t.copy(
                                clips = t.clips.map { clip ->
                                    val updatedFx = (clip.effects.filterNot {
                                        it.type == EffectType.SHARPEN || it.type == EffectType.COLOR_GRADING
                                    } + listOf(
                                        AppliedEffect(type = EffectType.SHARPEN, intensity = 0.72f, paramA = 0.78f, paramB = 0.65f),
                                        AppliedEffect(type = EffectType.COLOR_GRADING, intensity = 0.62f, paramA = 0.65f, paramB = 0.55f)
                                    ))
                                    clip.copy(effects = updatedFx)
                                }
                            )
                        } else t
                    }
                )
            }
            _statusBanner.value = "Mejora de video IA (Nitidez + Color Grading) aplicada"
        }
        runCreativeAi(
            CreativeAiTaskType.VIDEO_ENHANCE_AND_FX,
            "Aumenta la calidad, nitidez, contraste y balance cinematográfico del video"
        )
    }

    fun runAiRemoveBackground(onCutoutReady: () -> Unit = {}) {
        val selected = findSelectedClip()?.second?.takeIf {
            it.mediaType == MediaType.VIDEO || it.mediaType == MediaType.IMAGE
        }
        val atPlayhead = _activeProject.value.tracks
            .filter { it.visible && (it.type == TrackType.VIDEO || it.type == TrackType.OVERLAY) }
            .flatMap { it.clips }
            .firstOrNull {
                _playheadMs.value in it.startMs..it.endMs &&
                    (it.mediaType == MediaType.VIDEO || it.mediaType == MediaType.IMAGE)
            }
        val fallbackClip = _activeProject.value.tracks
            .filter { it.type == TrackType.VIDEO || it.type == TrackType.OVERLAY }
            .flatMap { it.clips }
            .firstOrNull { it.mediaType == MediaType.VIDEO || it.mediaType == MediaType.IMAGE }

        val targetClip = selected ?: atPlayhead ?: fallbackClip
        if (targetClip == null) {
            _statusBanner.value = "Agrega primero una foto o video para quitar el fondo"
            return
        }

        viewModelScope.launch {
            _isMediaBusy.value = true
            try {
                val res = MediaInspector.removeBackgroundOnDevice(app, targetClip, _playheadMs.value)
                res.onSuccess { cutout ->
                    val dur = targetClip.durationMs.coerceAtLeast(3000L)
                    insertClipOnTrack(
                        trackType = TrackType.OVERLAY,
                        clip = TimelineClip(
                            name = cutout.displayName,
                            mediaUri = cutout.localUri,
                            mediaType = MediaType.IMAGE,
                            startMs = targetClip.startMs,
                            durationMs = dur,
                            trimStartMs = 0L,
                            trimEndMs = dur,
                            sourceDurationMs = dur,
                            thumbnailPath = cutout.thumbnailPath
                        ),
                        useExplicitStartMs = true
                    )
                    _statusBanner.value = "Fondo eliminado con ML Kit y recorte transparente añadido en Superposición"
                    onCutoutReady()
                }.onFailure { err ->
                    _statusBanner.value = err.localizedMessage
                        ?: "No se detectó una persona para recortar; usa Chroma Key si el clip tiene fondo verde."
                }
            } finally {
                _isMediaBusy.value = false
            }
        }
    }

    fun runAiAutoSubtitles() {
        runCreativeAi(
            CreativeAiTaskType.AUTO_SUBTITLES,
            "Transcribe los diálogos y genera subtítulos cronometrados claros y llamativos"
        )
    }

    fun applyAiSmartReframe(targetRatio: AspectRatioPreset) {
        commitMutation { proj ->
            proj.copy(
                aspectRatio = targetRatio,
                tracks = proj.tracks.map { t ->
                    if (t.type == TrackType.VIDEO || t.type == TrackType.OVERLAY) {
                        t.copy(
                            clips = t.clips.map { clip ->
                                val mid = (clip.durationMs / 2L).coerceAtLeast(300L)
                                val reframeKeyframes = listOf(
                                    Keyframe(timeOffsetMs = 0L, property = KeyframeProperty.ZOOM, value = 1.08f, curve = EasingCurve.EASE_OUT),
                                    Keyframe(timeOffsetMs = mid, property = KeyframeProperty.ZOOM, value = 1.14f, curve = EasingCurve.EASE_IN_OUT),
                                    Keyframe(timeOffsetMs = clip.durationMs, property = KeyframeProperty.ZOOM, value = 1.05f, curve = EasingCurve.EASE_OUT)
                                )
                                clip.copy(
                                    transform = clip.transform.copy(posX = 0f, posY = 0f, zoom = 1.08f),
                                    keyframes = if (clip.keyframes.isEmpty()) reframeKeyframes else clip.keyframes
                                )
                            }
                        )
                    } else t
                }
            )
        }
        _statusBanner.value = "Reencuadre inteligente aplicado (${targetRatio.label})"
    }

    fun refineCreativeAi(userFeedback: String) {
        val currentSuccess = _aiState.value as? AiUiState.Success ?: return
        val cleaned = userFeedback.trim()
        if (cleaned.isBlank()) return
        executeAiEdit(
            taskType = currentSuccess.plan.taskType,
            directionPrompt = lastAiDirectionPrompt,
            previousPlan = currentSuccess.plan,
            userFeedback = cleaned
        )
    }

    fun approveAiPlan() {
        val currentSuccess = _aiState.value as? AiUiState.Success ?: return
        val approved = currentSuccess.plan.copy(isApproved = true)
        _aiState.value = AiUiState.Success(approved)
        applyAiPlanToProject(approved)
        _statusBanner.value = "Edición IA aprobada y aplicada al proyecto"
    }

    private fun executeAiEdit(
        taskType: CreativeAiTaskType,
        directionPrompt: String,
        previousPlan: AiEditPlan?,
        userFeedback: String?
    ) {
        viewModelScope.launch {
            _aiState.value = AiUiState.Loading(taskType)
            try {
                val project = _activeProject.value
                val visualClips = project.tracks
                    .flatMap { it.clips }
                    .filter { it.mediaType == MediaType.VIDEO || it.mediaType == MediaType.IMAGE }
                    .take(6)
                val perClipCount = if (visualClips.size <= 2) 3 else 1
                val keyframes = visualClips.flatMap { clip ->
                    MediaInspector.extractKeyframesForAi(app, clip, count = perClipCount)
                }.take(6)

                val audioCandidates = (project.tracks
                    .filter { it.type == TrackType.AUDIO && !it.muted }
                    .flatMap { it.clips } +
                    project.tracks
                        .filter { it.type == TrackType.VIDEO && !it.muted }
                        .flatMap { it.clips })
                    .filter { !it.muted && it.mediaUri.isNotBlank() && (it.mediaType == MediaType.AUDIO || it.mediaType == MediaType.VIDEO) }
                    .distinctBy { it.id }
                    .take(2)
                val audioClips = audioCandidates.mapNotNull { clip ->
                    MediaInspector.extractAudioSnippetForAi(app, clip)
                }

                val plan = aiService.generateCreativePlan(
                    taskType = taskType,
                    project = project,
                    keyframes = keyframes,
                    creativeDirectionPrompt = directionPrompt,
                    audioClips = audioClips,
                    previousPlan = previousPlan,
                    userFeedback = userFeedback,
                    onStreamChunk = { partial ->
                        _aiState.value = AiUiState.Loading(taskType, partial)
                    }
                )
                _aiState.value = AiUiState.Success(plan)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Creative AI timed out", e)
                _aiState.value = AiUiState.Error("La solicitud de IA superó el tiempo límite. Intenta de nuevo.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Creative AI failed", e)
                _aiState.value = AiUiState.Error(e.localizedMessage ?: "No se pudo completar el análisis con Gemini.")
            }
        }
    }

    fun applyAiPlanToProject(plan: AiEditPlan) {
        commitMutation { proj ->
            var tracks = proj.tracks.toMutableList()

            // 1. Apply recommended effects, transitions, and keyframes to video clips
            val appliedEffects = plan.recommendedEffects.mapNotNull { rec ->
                val effType = EffectType.entries.firstOrNull { it.name == rec.effectName } ?: return@mapNotNull null
                AppliedEffect(type = effType, intensity = rec.intensity)
            }
            val firstTransition = plan.recommendedEffects.firstOrNull()?.let { rec ->
                TransitionType.entries.firstOrNull { it.name == rec.transitionName }
            } ?: TransitionType.NONE

            val aiKeyframes = plan.recommendedKeyframes.mapNotNull { rk ->
                val prop = KeyframeProperty.entries.firstOrNull { it.name == rk.propertyName } ?: return@mapNotNull null
                val curve = EasingCurve.entries.firstOrNull { it.name == rk.curveName } ?: EasingCurve.EASE_IN_OUT
                Keyframe(
                    timeOffsetMs = rk.timeOffsetMs.coerceAtLeast(0L),
                    property = prop,
                    value = rk.value.coerceIn(prop.minVal, prop.maxVal),
                    curve = curve
                )
            }

            if (appliedEffects.isNotEmpty() || firstTransition != TransitionType.NONE || aiKeyframes.isNotEmpty()) {
                tracks = tracks.map { t ->
                    if (t.type == TrackType.VIDEO) {
                        t.copy(
                            clips = t.clips.map { clip ->
                                clip.copy(
                                    effects = if (appliedEffects.isNotEmpty()) appliedEffects.distinctBy { it.type } else clip.effects,
                                    transitionIn = if (firstTransition != TransitionType.NONE) firstTransition else clip.transitionIn,
                                    speed = if (plan.taskType == CreativeAiTaskType.BEAT_CUT_PROPOSAL || plan.taskType == CreativeAiTaskType.AUTO_EDIT_INITIAL) plan.suggestedSpeed else clip.speed,
                                    keyframes = if (aiKeyframes.isNotEmpty()) {
                                        aiKeyframes.map { it.copy(timeOffsetMs = it.timeOffsetMs.coerceIn(0L, clip.durationMs)) }
                                    } else clip.keyframes
                                )
                            }
                        )
                    } else t
                }.toMutableList()
            }

            // 2. Apply generated subtitles or title overlay onto Text track
            val textIdx = tracks.indexOfFirst { it.type == TrackType.TEXT }
            val newTextClips = if (plan.subtitles.isNotEmpty()) {
                plan.subtitles.mapIndexed { idx, sub ->
                    TimelineClip(
                        name = "Sub ${idx + 1}: ${sub.text.take(18)}",
                        mediaType = MediaType.TEXT,
                        startMs = sub.startMs,
                        durationMs = (sub.endMs - sub.startMs).coerceAtLeast(700L),
                        textConfig = TextStyleConfig(
                            text = sub.text,
                            fontSizeSp = 22f,
                            colorHex = 0xFFFFFFFF,
                            outlineColorHex = 0xFF000000
                        )
                    )
                }
            } else if (plan.titleBannerText.isNotBlank() && plan.taskType == CreativeAiTaskType.AUTO_EDIT_INITIAL) {
                listOf(
                    TimelineClip(
                        name = plan.titleBannerText.take(24),
                        mediaType = MediaType.TEXT,
                        startMs = 200L,
                        durationMs = 3500L,
                        textConfig = TextStyleConfig(text = plan.titleBannerText, fontSizeSp = 30f)
                    )
                )
            } else emptyList()

            if (newTextClips.isNotEmpty() && textIdx >= 0) {
                val target = tracks[textIdx]
                tracks[textIdx] = target.copy(clips = (target.clips + newTextClips).sortedBy { it.startMs })
            }

            // 3. Apply beat markers AND split video clips at suggested cut timestamps
            if (plan.cutTimestampsMs.isNotEmpty()) {
                val shouldSplit = plan.taskType == CreativeAiTaskType.BEAT_CUT_PROPOSAL ||
                    plan.taskType == CreativeAiTaskType.AUTO_EDIT_INITIAL ||
                    plan.cutTimestampsMs.size <= 12
                tracks = tracks.map { t ->
                    if (t.type == TrackType.VIDEO) {
                        val marked = t.clips.map { c ->
                            c.copy(beatMarkersMs = (c.beatMarkersMs + plan.cutTimestampsMs).distinct().sorted())
                        }
                        val finalClips = if (shouldSplit) {
                            splitVideoClipsAtTimestamps(marked, plan.cutTimestampsMs)
                        } else marked
                        t.copy(clips = finalClips)
                    } else t
                }.toMutableList()
            }

            proj.copy(
                beatBpm = plan.suggestedBpm,
                tracks = tracks
            )
        }
        _statusBanner.value = "Borrador IA (Rev. #${plan.revisionNumber}) aplicado al Editor"
    }

    // --- EXPORT ---
    fun startVideoExport(
        fileName: String,
        resolution: ExportResolution,
        fps: ExportFps,
        quality: ExportQuality,
        format: ExportFormat,
        accentColorInt: Int = 0xFFA855F7.toInt()
    ) {
        commitMutation { it.copy(resolution = resolution, fps = fps) }
        exportEngine.startExport(
            project = _activeProject.value,
            fileName = fileName,
            resolution = resolution,
            fps = fps,
            quality = quality,
            format = format,
            showWatermark = !_userRole.value.isPro,
            accentColorInt = accentColorInt,
            onStateUpdate = { _exportState.value = it }
        )
    }

    fun cancelVideoExport() {
        exportEngine.cancel()
        _exportState.value = ExportUiState.Idle
    }

    fun resetExportState() {
        _exportState.value = ExportUiState.Idle
    }

    // --- SETTINGS ---
    fun setTheme(theme: VyroThemeType) {
        viewModelScope.launch {
            preferences.setTheme(theme)
            val updated = settings.value.copy(theme = theme)
            repository.syncUserSettings(updated, displayName)
        }
    }

    fun setLanguage(lang: String) {
        viewModelScope.launch {
            preferences.setLanguage(lang)
            val updated = settings.value.copy(languageCode = lang)
            repository.syncUserSettings(updated, displayName)
        }
    }

    fun setPreviewQuality(quality: PreviewQuality) {
        viewModelScope.launch {
            preferences.setPreviewQuality(quality)
            val updated = settings.value.copy(previewQuality = quality)
            repository.syncUserSettings(updated, displayName)
        }
    }

    fun setVideoProxyEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setVideoProxyEnabled(enabled) }
    }

    fun setAutoSaveEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAutoSaveEnabled(enabled)
            val updated = settings.value.copy(autoSaveEnabled = enabled)
            repository.syncUserSettings(updated, displayName)
        }
    }

    fun setDefaultResolution(res: ExportResolution) {
        viewModelScope.launch { preferences.setDefaultResolution(res) }
    }

    fun setDefaultFps(fps: ExportFps) {
        viewModelScope.launch { preferences.setDefaultFps(fps) }
    }

    fun setCloudSyncEnabled(enabled: Boolean) {
        viewModelScope.launch { preferences.setCloudSyncEnabled(enabled) }
    }

    fun triggerManualCloudBackup() {
        viewModelScope.launch {
            val res = repository.saveProject(_activeProject.value, syncToCloud = true)
            _statusBanner.value = if (res.isSuccess) {
                "Respaldo en la nube completado"
            } else {
                "Error al respaldar en Firestore: ${res.exceptionOrNull()?.localizedMessage ?: ""}"
            }
        }
    }

    fun clearCache() {
        MediaInspector.clearTempThumbsAndExports(app)
        _statusBanner.value = "Caché temporal de miniaturas y exportaciones liberada"
    }

    // --- GITHUB UPDATES & ADMIN VERSION CONTROL ---
    fun setGithubRepo(repoSlug: String) {
        viewModelScope.launch {
            val normalized = GitHubUpdateService.normalizeRepoSlug(repoSlug)
            if (normalized != null) {
                preferences.setGithubRepo(normalized)
                _statusBanner.value = "Repositorio GitHub guardado: $normalized"
            } else {
                _statusBanner.value = "Formato inválido. Usa usuario/repositorio"
            }
        }
    }

    fun dismissUpdatePrompt() {
        val current = _activeUpdatePrompt.value ?: return
        if (current.forceUpdate && !isAdminEmail(userEmail)) return
        dismissedUpdateKeys.add(releasePromptKey(current))
        _activeUpdatePrompt.value = null
    }

    fun refreshLatestGitHubBuild() {
        viewModelScope.launch {
            val targetRepo = _remoteReleaseInfo.value?.githubRepo?.takeIf {
                it.isNotBlank() && !it.equals("axeldelvalle737/VYRO9", ignoreCase = true)
            } ?: settings.value.githubRepo
            val ghResult = githubUpdateService.fetchLatestGitHubRelease(targetRepo)
            ghResult.onSuccess { gh ->
                _latestGitHubRelease.value = gh
                _statusBanner.value = "Build detectado en GitHub: v${gh.latestVersionName} (Build #${gh.latestVersionCode})"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "No se pudo consultar GitHub Releases"
            }
        }
    }

    private suspend fun refreshLatestGitHubBuildInternal(cloudRelease: AppReleaseInfo?) {
        val targetRepo = cloudRelease?.githubRepo?.takeIf {
            it.isNotBlank() && !it.equals("axeldelvalle737/VYRO9", ignoreCase = true)
        } ?: settings.value.githubRepo
        val ghRelease = githubUpdateService.fetchLatestGitHubRelease(targetRepo).getOrNull()
        if (ghRelease != null) {
            _latestGitHubRelease.value = ghRelease
        }
        val effective = resolveEffectiveRelease(
            cloudRelease = cloudRelease,
            ghRelease = ghRelease,
            targetRepo = targetRepo,
            allowDifferentRepoCloud = true
        )
        evaluateAndPromptUpdate(effective)
    }

    private fun resolveEffectiveRelease(
        cloudRelease: AppReleaseInfo?,
        ghRelease: AppReleaseInfo?,
        targetRepo: String,
        allowDifferentRepoCloud: Boolean
    ): AppReleaseInfo? {
        val cloudMatchesTarget = cloudRelease != null &&
            GitHubUpdateService.normalizeRepoSlug(cloudRelease.githubRepo)
                ?.equals(GitHubUpdateService.normalizeRepoSlug(targetRepo), ignoreCase = true) == true

        if (cloudRelease != null && cloudMatchesTarget) {
            if (ghRelease == null) return cloudRelease
            val cmp = GitHubUpdateService.compareVersionNames(cloudRelease.latestVersionName, ghRelease.latestVersionName)
            return when {
                cmp > 0 -> cloudRelease
                cmp == 0 -> {
                    val useGhApk = ghRelease.hasApkAsset
                    cloudRelease.copy(
                        latestVersionCode = maxOf(cloudRelease.latestVersionCode, ghRelease.latestVersionCode),
                        downloadUrl = if (useGhApk) ghRelease.downloadUrl else cloudRelease.downloadUrl,
                        hasApkAsset = useGhApk
                    )
                }
                else -> ghRelease
            }
        }
        return ghRelease ?: if (allowDifferentRepoCloud) cloudRelease else null
    }

    private fun evaluateAndPromptUpdate(effective: AppReleaseInfo?) {
        if (effective == null) return
        val hasUpdate = GitHubUpdateService.isUpdateAvailable(
            remoteVersionName = effective.latestVersionName,
            remoteVersionCode = effective.latestVersionCode,
            installedVersionName = BuildConfig.VERSION_NAME,
            installedVersionCode = BuildConfig.VERSION_CODE,
            isGitHubSource = effective.source == "GitHub Releases"
        )
        if (!hasUpdate) {
            _activeUpdatePrompt.value = null
            return
        }
        val key = releasePromptKey(effective)
        if (effective.forceUpdate) {
            if (!isAdminEmail(userEmail) || key !in dismissedUpdateKeys) {
                _activeUpdatePrompt.value = effective
            }
        } else if (key !in dismissedUpdateKeys) {
            _activeUpdatePrompt.value = effective
        }
    }

    private fun releasePromptKey(info: AppReleaseInfo): String =
        "${info.latestVersionName}#${info.latestVersionCode}#${info.forceUpdate}"

    fun checkForUpdates(customRepoSlug: String? = null) {
        viewModelScope.launch {
            _updateState.value = UpdateCheckState.Checking
            val currentSettings = settings.value
            val installedVer = BuildConfig.VERSION_NAME
            val explicitRepo = customRepoSlug?.trim()?.takeIf { it.isNotBlank() }

            // 1. Fetch Admin cloud release config from Firestore
            val cloudRelease = repository.fetchAppReleaseConfig()?.also {
                _remoteReleaseInfo.value = it
            }

            val targetRepo = explicitRepo
                ?: cloudRelease?.githubRepo?.takeIf {
                    it.isNotBlank() && !it.equals("axeldelvalle737/VYRO9", ignoreCase = true)
                }
                ?: currentSettings.githubRepo

            // 2. Fetch latest release from GitHub Releases REST API
            val ghResult = githubUpdateService.fetchLatestGitHubRelease(targetRepo)
            val ghRelease = ghResult.getOrNull()?.also { _latestGitHubRelease.value = it }

            val bestRemote = resolveEffectiveRelease(
                cloudRelease = cloudRelease,
                ghRelease = ghRelease,
                targetRepo = targetRepo,
                allowDifferentRepoCloud = explicitRepo == null
            )

            if (bestRemote != null) {
                val hasUpdate = GitHubUpdateService.isUpdateAvailable(
                    remoteVersionName = bestRemote.latestVersionName,
                    remoteVersionCode = bestRemote.latestVersionCode,
                    installedVersionName = installedVer,
                    installedVersionCode = BuildConfig.VERSION_CODE,
                    isGitHubSource = bestRemote.source == "GitHub Releases"
                )
                if (hasUpdate) {
                    dismissedUpdateKeys.remove(releasePromptKey(bestRemote))
                    _activeUpdatePrompt.value = bestRemote
                }
                _updateState.value = if (hasUpdate) {
                    UpdateCheckState.UpdateAvailable(bestRemote, installedVer)
                } else {
                    UpdateCheckState.UpToDate(installedVer, bestRemote.source)
                }
            } else {
                val err = ghResult.exceptionOrNull()?.localizedMessage
                    ?: "No se encontró ninguna versión publicada todavía."
                _updateState.value = UpdateCheckState.Error(err)
            }
        }
    }

    fun publishAdminReleaseVersion(
        versionName: String,
        versionCode: Int,
        githubRepo: String,
        downloadUrl: String,
        releaseNotes: String,
        forceUpdate: Boolean
    ) {
        if (!isAdminEmail(userEmail)) {
            _statusBanner.value = "Acceso denegado: solo $ADMIN_EMAIL puede publicar versiones"
            return
        }
        val cleanVer = versionName.trim()
        if (cleanVer.isBlank()) {
            _statusBanner.value = "Escribe la versión (ej. 1.0.2)"
            return
        }
        if (versionCode < 1) {
            _statusBanner.value = "El número de Build debe ser mayor o igual a 1"
            return
        }
        if (releaseNotes.trim().isBlank()) {
            _statusBanner.value = "Escribe una descripción de los cambios"
            return
        }
        viewModelScope.launch {
            _isPublishingRelease.value = true
            try {
                GitHubUpdateService.normalizeRepoSlug(githubRepo)?.let { preferences.setGithubRepo(it) }

                val res = repository.publishAppReleaseConfig(
                    AppReleaseInfo(
                        latestVersionName = cleanVer,
                        latestVersionCode = versionCode.coerceIn(1, 999999),
                        githubRepo = githubRepo,
                        downloadUrl = downloadUrl,
                        releaseNotes = releaseNotes.trim(),
                        forceUpdate = forceUpdate,
                        updatedByEmail = ADMIN_EMAIL
                    )
                )
                res.onSuccess { published ->
                    _remoteReleaseInfo.value = published
                    val mode = if (published.forceUpdate) "OBLIGATORIA" else "Opcional"
                    _statusBanner.value = "✓ Versión v${published.latestVersionName} ($mode) publicada para todos"
                }.onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "No se pudo publicar en Firestore"
                }
            } finally {
                _isPublishingRelease.value = false
            }
        }
    }

    fun grantProAccess(targetEmail: String) {
        if (!isAdminEmail(userEmail)) {
            _statusBanner.value = "Solo el administrador ($ADMIN_EMAIL) puede otorgar Pro"
            return
        }
        viewModelScope.launch {
            val res = repository.grantProAccess(targetEmail)
            res.onSuccess {
                _proMembers.value = repository.listProMembers()
                if (targetEmail.trim().equals(userEmail.trim(), ignoreCase = true)) {
                    _userRole.value = _userRole.value.copy(isPro = true)
                }
                _statusBanner.value = "Rol Pro otorgado a ${targetEmail.trim().lowercase()}"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "No se pudo otorgar Pro"
            }
        }
    }

    fun revokeProAccess(targetEmail: String) {
        if (!isAdminEmail(userEmail)) {
            _statusBanner.value = "Solo el administrador ($ADMIN_EMAIL) puede revocar Pro"
            return
        }
        viewModelScope.launch {
            val res = repository.revokeProAccess(targetEmail)
            res.onSuccess {
                _proMembers.value = repository.listProMembers()
                _statusBanner.value = "Rol Pro revocado a ${targetEmail.trim().lowercase()}"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "No se pudo revocar Pro"
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        exportEngine.cancel()
    }
}

fun formatTimeMs(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSec = safe / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val centis = (safe % 1000L) / 10L
    return String.format("%02d:%02d.%02d", mins, secs, centis)
}

fun formatShortDuration(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSec = safe / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format("%02d:%02d", mins, secs)
}

internal fun splitVideoClipsAtTimestamps(
    clips: List<TimelineClip>,
    cutTimestampsMs: List<Long>,
    minSegmentMs: Long = 350L
): List<TimelineClip> {
    if (cutTimestampsMs.isEmpty()) return clips
    val sortedCuts = cutTimestampsMs.distinct().sorted()
    val result = mutableListOf<TimelineClip>()
    for (clip in clips) {
        if (clip.mediaType != MediaType.VIDEO && clip.mediaType != MediaType.IMAGE) {
            result.add(clip)
            continue
        }
        val insideCuts = mutableListOf<Long>()
        var lastBoundary = clip.startMs
        for (cut in sortedCuts) {
            if (cut >= lastBoundary + minSegmentMs && cut <= clip.endMs - minSegmentMs) {
                insideCuts.add(cut)
                lastBoundary = cut
            }
        }
        if (insideCuts.isEmpty()) {
            result.add(clip)
            continue
        }
        val boundaries = listOf(clip.startMs) + insideCuts + listOf(clip.endMs)
        for (segIdx in 0 until boundaries.lastIndex) {
            val segStart = boundaries[segIdx]
            val segEnd = boundaries[segIdx + 1]
            val segDur = segEnd - segStart
            val offsetFromClipStart = segStart - clip.startMs
            val mediaOffset = (offsetFromClipStart * clip.speed).toLong()
            val mediaSpan = (segDur * clip.speed).toLong().coerceAtLeast(250L)
            val segTrimStart = (clip.trimStartMs + mediaOffset).coerceAtMost(clip.sourceDurationMs)
            val segTrimEnd = if (clip.mediaType == MediaType.VIDEO) {
                (segTrimStart + mediaSpan).coerceAtMost(clip.sourceDurationMs)
            } else {
                segDur
            }
            val segKeyframes = clip.keyframes
                .filter { it.timeOffsetMs in offsetFromClipStart..(offsetFromClipStart + segDur) }
                .map { it.copy(timeOffsetMs = (it.timeOffsetMs - offsetFromClipStart).coerceIn(0L, segDur)) }
            result.add(
                clip.copy(
                    id = if (segIdx == 0) clip.id else "${clip.id}_c$segIdx",
                    name = if (segIdx == 0) clip.name else "${clip.name} (${segIdx + 1})",
                    startMs = segStart,
                    durationMs = segDur,
                    trimStartMs = segTrimStart,
                    trimEndMs = segTrimEnd,
                    keyframes = segKeyframes
                )
            )
        }
    }
    return result.sortedBy { it.startMs }
}
