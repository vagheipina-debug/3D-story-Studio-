package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioStudioEngine
import com.example.audio.OfflineTtsVoiceInfo
import com.example.audio.ProceduralSfxPreset
import com.example.data.CharacterCatalog
import com.example.data.CharacterCatalogEntry
import com.example.data.ProjectRepository
import com.example.data.SampleProjectFactory
import com.example.engine3d.EvaluatedSceneFrame
import com.example.engine3d.SceneEvaluator
import com.example.engine3d.ScenePaletteEngine
import com.example.export.ExportFailureException
import com.example.export.ExportFailureKind
import com.example.export.ExportProgress
import com.example.export.ExportResultInfo
import com.example.export.VideoExporter
import com.example.model.AnimationEasing
import com.example.model.AnimationState
import com.example.model.AnimationStyle
import com.example.model.AudioAsset
import com.example.model.AudioCategory
import com.example.model.BodyProportionPreset
import com.example.model.CameraConfig
import com.example.model.CameraMovement
import com.example.model.CameraPreset
import com.example.model.CharacterPresetType
import com.example.model.CharacterProfile
import com.example.model.CharacterSpecies
import com.example.model.CharacterVoiceProfile
import com.example.model.CharacterVoiceSource
import com.example.model.EnvironmentPreset
import com.example.model.ExportSettings
import com.example.model.FacialExpression
import com.example.model.HeadProportionPreset
import com.example.model.LanguageVersion
import com.example.model.LightingConfig
import com.example.model.LightingPreset
import com.example.model.LipSyncSettings
import com.example.model.OutfitColorPreset
import com.example.model.PoseSequenceStep
import com.example.model.PreviewQuality
import com.example.model.ProceduralObject
import com.example.model.PropType
import com.example.model.ResolutionPreset
import com.example.model.SceneColorPalette
import com.example.model.ScenePackEntry
import com.example.model.SceneProp
import com.example.model.StoryAudioMixSettings
import com.example.model.WeatherPreset
import com.example.model.ScriptDiagnostic
import com.example.model.StoryProject
import com.example.model.StyleRenderConfig
import com.example.model.SubtitleStyle
import com.example.model.TimelineEvent
import com.example.model.TrackType
import com.example.model.VideoQualityTier
import com.example.data.CharacterRegistry
import com.example.model.AiImportPreview
import com.example.script.ScriptAutoDirector
import com.example.script.ScriptEngine
import com.example.script.ScriptStatement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class StudioDestination(val label: String) {
    DASHBOARD("Dashboard"),
    STUDIO("3D Studio"),
    SCENES("Scenes"),
    CHARACTERS("Characters"),
    SCRIPT("Script"),
    TIMELINE("Timeline"),
    AUDIO("Audio"),
    EXPORT("Export"),
    SETTINGS("Settings")
}

enum class SaveStatus {
    SAVED,
    SAVING,
    FAILED
}

enum class StudioRetryAction {
    SAVE_PROJECT,
    SAVE_GALLERY,
    EXPORT_BACKUP
}

data class StudioBannerError(
    val title: String,
    val detail: String,
    val retryAction: StudioRetryAction? = null
)

data class ExportFailureState(
    val title: String,
    val detail: String,
    val canFallbackTo1080p: Boolean = false,
    val canRetry: Boolean = true
)

data class StudioUiState(
    val projects: List<StoryProject> = emptyList(),
    val activeProject: StoryProject? = null,
    val destination: StudioDestination = StudioDestination.DASHBOARD,
    val isLoading: Boolean = true,
    val playbackTimeSec: Float = 0f,
    val isPlaying: Boolean = false,
    val playbackSpeed: Float = 1f,
    val isAudioMuted: Boolean = false,
    val isVoiceMuted: Boolean = false,
    val isSfxMuted: Boolean = false,
    val previewAspectRatio: String = "9:16",
    val selectedCharacterId: String? = null,
    val selectedPropId: String? = null,
    val selectedEventId: String? = null,
    val selectedAudioId: String? = null,
    val showGrid: Boolean = true,
    val showSafeArea: Boolean = true,
    val fullscreenViewport: Boolean = false,
    val manualCameraOverride: Boolean = false,
    val diagnostics: List<ScriptDiagnostic> = emptyList(),
    val saveStatus: SaveStatus = SaveStatus.SAVED,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val toastMessage: String? = null,
    val bannerError: StudioBannerError? = null,
    val isRecordingAudio: Boolean = false,
    val recordingMicLevel: Float = 0f,
    val availableTtsVoices: List<OfflineTtsVoiceInfo> = emptyList(),
    val isGeneratingTts: Boolean = false,
    val scriptTtsProgressText: String? = null,
    val lastGeneratedVoiceAssetId: String? = null,
    val isExporting: Boolean = false,
    val exportProgress: ExportProgress? = null,
    val lastExportResult: ExportResultInfo? = null,
    val exportError: ExportFailureState? = null,
    val lastBackupFile: File? = null,
    val favoriteSceneIds: Set<String> = setOf("town_square", "indian_village", "spaceship_bridge"),
    val recentSceneIds: List<String> = listOf("town_square"),
    val activeScenePackId: String? = null
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    val audioEngine = AudioStudioEngine(application)
    private val repository = ProjectRepository(application, audioEngine)
    private val videoExporter = VideoExporter(application, audioEngine)

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<StoryProject>()
    private val redoStack = ArrayDeque<StoryProject>()

    private var playbackJob: Job? = null
    private var autoSaveJob: Job? = null
    private var scriptCompileJob: Job? = null
    private var exportJob: Job? = null
    private var toastJob: Job? = null
    private val audioFileReadyCache = ConcurrentHashMap<String, Boolean>()

    init {
        viewModelScope.launch {
            repository.initializeSampleProjectIfEmpty()
            repository.allProjects.collect { list ->
                val currentActive = _uiState.value.activeProject
                val refreshedActive = currentActive?.let { cur ->
                    list.firstOrNull { it.id == cur.id } ?: cur
                }
                _uiState.update {
                    it.copy(
                        projects = list,
                        activeProject = refreshedActive,
                        isLoading = false
                    )
                }
            }
        }
    }

    fun evaluateCurrentFrame(): EvaluatedSceneFrame? {
        val state = _uiState.value
        val project = state.activeProject ?: return null
        return SceneEvaluator.evaluate(
            project = project,
            timeSec = state.playbackTimeSec,
            audioEngine = audioEngine,
            selectedCharacterId = state.selectedCharacterId,
            showGrid = state.showGrid,
            manualCameraOverride = state.manualCameraOverride,
            manualCamera = project.cameraConfig
        )
    }

    fun navigateTo(dest: StudioDestination) {
        if (dest == StudioDestination.DASHBOARD) {
            pausePlayback()
        }
        _uiState.update { it.copy(destination = dest, fullscreenViewport = false) }
    }

    fun openProject(project: StoryProject) {
        scriptCompileJob?.cancel()
        scriptCompileJob = null
        pausePlayback()
        undoStack.clear()
        redoStack.clear()
        val compiled = ScriptEngine.compile(
            scriptText = project.scriptText,
            characters = project.characters,
            audioAssets = project.audioAssets,
            pauseBufferSec = project.lipSyncSettings.pauseBufferSec,
            autoSpawnMissing = true
        )
        val syncedChars = if (compiled.resolvedCharacters.isNotEmpty()) compiled.resolvedCharacters else project.characters
        val ready = project.copy(
            characters = syncedChars,
            timelineEvents = if (project.timelineEvents.isEmpty()) compiled.events else project.timelineEvents
        )
        _uiState.update {
            it.copy(
                activeProject = ready,
                destination = StudioDestination.STUDIO,
                playbackTimeSec = 0f,
                isPlaying = false,
                previewAspectRatio = "9:16",
                selectedCharacterId = ready.characters.firstOrNull()?.id,
                selectedPropId = ready.props.firstOrNull()?.id,
                selectedEventId = ready.timelineEvents.firstOrNull()?.id,
                selectedAudioId = ready.audioAssets.firstOrNull()?.id,
                diagnostics = compiled.diagnostics,
                canUndo = false,
                canRedo = false,
                manualCameraOverride = false,
                lastExportResult = null,
                exportError = null
            )
        }
    }

    fun createFromTemplate(templateId: String) {
        viewModelScope.launch {
            val created = repository.createFromTemplate(templateId)
            openProject(created)
            showToast("Created '${created.name}'")
        }
    }

    fun createProjectFromAiImport(
        preview: AiImportPreview,
        createNewIds: Set<String>
    ) {
        viewModelScope.launch {
            val base = repository.createFromTemplate("blank")
            val envHint = preview.sceneBeats.firstOrNull { it.environment != null }?.environment
            val named = if (envHint != null) {
                base.copy(name = "${envHint.displayName} AI Story", characters = emptyList())
            } else {
                base.copy(name = "AI Imported Story", characters = emptyList())
            }
            openProject(named)
            importAiBundle(preview = preview, replaceExisting = true, createNewIds = createNewIds)
        }
    }

    fun duplicateProject(project: StoryProject) {
        viewModelScope.launch {
            val copy = repository.duplicateProject(project)
            showToast("Duplicated '${copy.name}'")
        }
    }

    fun renameProject(project: StoryProject, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val updated = repository.saveProject(project.copy(name = trimmed))
            if (_uiState.value.activeProject?.id == updated.id) {
                _uiState.update { it.copy(activeProject = updated) }
            }
            showToast("Renamed project to '$trimmed'")
        }
    }

    fun deleteProject(project: StoryProject) {
        viewModelScope.launch {
            if (_uiState.value.activeProject?.id == project.id) {
                pausePlayback()
                _uiState.update { it.copy(activeProject = null, destination = StudioDestination.DASHBOARD) }
            }
            repository.deleteProject(project.id)
            showToast("Deleted '${project.name}'")
        }
    }

    fun exportProjectBackup() {
        val project = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            runCatching { repository.exportProjectBackupJson(project) }
                .onSuccess { file ->
                    _uiState.update { it.copy(lastBackupFile = file, bannerError = null) }
                    showToast("Backup saved: ${file.name}")
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            bannerError = StudioBannerError(
                                title = "Backup Save Failed",
                                detail = err.message ?: "Could not write backup JSON to local storage. Free up space and retry.",
                                retryAction = StudioRetryAction.EXPORT_BACKUP
                            )
                        )
                    }
                }
        }
    }

    fun importProjectBackup(uri: Uri) {
        viewModelScope.launch {
            repository.importProjectFromUri(uri).onSuccess { imported ->
                _uiState.update { it.copy(bannerError = null) }
                openProject(imported)
                showToast("Imported '${imported.name}'")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        bannerError = StudioBannerError(
                            title = "Project Backup Import Failed",
                            detail = err.message ?: "Selected file is not a valid 3D Story Studio JSON backup."
                        )
                    )
                }
            }
        }
    }

    fun dismissBannerError() {
        _uiState.update { it.copy(bannerError = null) }
    }

    fun executeBannerRetry() {
        val action = _uiState.value.bannerError?.retryAction ?: return
        _uiState.update { it.copy(bannerError = null) }
        when (action) {
            StudioRetryAction.SAVE_PROJECT -> saveNow()
            StudioRetryAction.SAVE_GALLERY -> saveLastExportToGallery()
            StudioRetryAction.EXPORT_BACKUP -> exportProjectBackup()
        }
    }

    // --- State Mutation with Undo/Redo & Debounced Autosave ---

    private fun updateActiveProject(recordUndo: Boolean = true, transform: (StoryProject) -> StoryProject) {
        val current = _uiState.value.activeProject ?: return
        val next = transform(current)
        if (next == current) return
        if (recordUndo) {
            undoStack.addLast(current)
            if (undoStack.size > 30) undoStack.removeFirst()
            redoStack.clear()
        }
        _uiState.update {
            it.copy(
                activeProject = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                saveStatus = SaveStatus.SAVING
            )
        }
        scheduleAutosave(next)
    }

    private fun scheduleAutosave(project: StoryProject) {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(450L)
            runCatching { repository.saveProject(project) }
                .onSuccess { _uiState.update { it.copy(saveStatus = SaveStatus.SAVED) } }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            saveStatus = SaveStatus.FAILED,
                            bannerError = StudioBannerError(
                                title = "Autosave Failed",
                                detail = err.message ?: "Could not save project to local storage. Check free space and retry.",
                                retryAction = StudioRetryAction.SAVE_PROJECT
                            )
                        )
                    }
                }
        }
    }

    fun saveNow() {
        val project = _uiState.value.activeProject ?: return
        autoSaveJob?.cancel()
        viewModelScope.launch {
            _uiState.update { it.copy(saveStatus = SaveStatus.SAVING) }
            runCatching { repository.saveProject(project) }
                .onSuccess {
                    _uiState.update { it.copy(saveStatus = SaveStatus.SAVED, bannerError = null) }
                    showToast("Project saved")
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            saveStatus = SaveStatus.FAILED,
                            bannerError = StudioBannerError(
                                title = "Project Save Failed",
                                detail = err.message ?: "Could not write changes to local storage. Free up device space and retry.",
                                retryAction = StudioRetryAction.SAVE_PROJECT
                            )
                        )
                    }
                }
        }
    }

    fun undo() {
        val current = _uiState.value.activeProject ?: return
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(current)
        _uiState.update {
            it.copy(
                activeProject = prev,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        scheduleAutosave(prev)
        showToast("Undid last change")
    }

    fun redo() {
        val current = _uiState.value.activeProject ?: return
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(current)
        _uiState.update {
            it.copy(
                activeProject = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        scheduleAutosave(next)
        showToast("Redid change")
    }

    // --- Playback Controls ---

    fun togglePlayPause() {
        if (_uiState.value.isPlaying) pausePlayback() else startPlayback()
    }

    private suspend fun computeReadyRealVoiceFileNames(assets: List<AudioAsset>): Set<String> =
        withContext(Dispatchers.IO) {
            val ready = HashSet<String>(assets.size)
            for (asset in assets) {
                if (asset.muted || AudioStudioEngine.isDemoPlaceholderAsset(asset)) continue
                val path = asset.localFilePath
                if (path.isBlank()) continue
                val exists = File(path).exists()
                audioFileReadyCache[path] = exists
                if (exists) {
                    ready.add(asset.fileName.lowercase())
                }
            }
            ready
        }

    private fun cachedReadyRealVoiceFileNames(assets: List<AudioAsset>): Set<String> {
        val ready = HashSet<String>(assets.size)
        for (asset in assets) {
            if (asset.muted || AudioStudioEngine.isDemoPlaceholderAsset(asset)) continue
            val path = asset.localFilePath
            if (path.isNotBlank() && audioFileReadyCache[path] == true) {
                ready.add(asset.fileName.lowercase())
            }
        }
        return ready
    }

    fun startPlayback() {
        val project = _uiState.value.activeProject ?: return
        val total = project.totalDurationSec
        val startFrom = if (_uiState.value.playbackTimeSec >= total - 0.08f) 0f else _uiState.value.playbackTimeSec
        val speed = _uiState.value.playbackSpeed
        _uiState.update { it.copy(isPlaying = true, playbackTimeSec = startFrom, manualCameraOverride = false) }
        audioEngine.startTimelineAudioPlayback(
            scope = viewModelScope,
            project = project,
            startTimeSec = startFrom,
            playbackSpeed = speed,
            skipDemoVoicePlaceholders = true
        )

        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            var cachedAssetsRef: List<AudioAsset> = project.audioAssets
            var readyRealVoiceFileNames: Set<String> = computeReadyRealVoiceFileNames(cachedAssetsRef)
            var assetRefreshJob: Job? = null
            var lastNs = System.nanoTime()
            var lastLiveSpokenSubId: String? = null

            fun triggerLiveTtsIfNeeded(proj: StoryProject, timeSec: Float, curSpeed: Float) {
                if (_uiState.value.isAudioMuted || _uiState.value.isVoiceMuted) return
                val activeSub = proj.timelineEvents.lastOrNull { ev ->
                    ev.trackType == TrackType.SUBTITLE &&
                        !ev.subtitleText.isNullOrBlank() &&
                        timeSec >= ev.startTimeSec &&
                        timeSec <= ev.endTimeSec
                }
                if (activeSub == null) {
                    return
                }
                if (activeSub.id == lastLiveSpokenSubId) return

                if (proj.audioAssets !== cachedAssetsRef) {
                    val latestAssets = proj.audioAssets
                    cachedAssetsRef = latestAssets
                    readyRealVoiceFileNames = cachedReadyRealVoiceFileNames(latestAssets)
                    assetRefreshJob?.cancel()
                    assetRefreshJob = launch {
                        val refreshed = computeReadyRealVoiceFileNames(latestAssets)
                        if (cachedAssetsRef === latestAssets) {
                            readyRealVoiceFileNames = refreshed
                        }
                    }
                }

                // Check cached in-memory readiness (zero disk I/O on main thread)
                val matchingRealDialogue = readyRealVoiceFileNames.isNotEmpty() && proj.timelineEvents.any { dlg ->
                    dlg.trackType == TrackType.DIALOGUE &&
                        timeSec >= dlg.startTimeSec - 0.05f &&
                        timeSec <= dlg.endTimeSec + 0.05f &&
                        dlg.audioFileName?.lowercase()?.let { it in readyRealVoiceFileNames } == true
                }
                if (matchingRealDialogue) {
                    lastLiveSpokenSubId = activeSub.id
                    return
                }

                lastLiveSpokenSubId = activeSub.id
                val speaker = activeSub.characterName?.let { name ->
                    proj.characters.firstOrNull {
                        it.name.equals(name, ignoreCase = true) ||
                            it.alias.equals(name, ignoreCase = true) ||
                            it.aliases.any { a -> a.equals(name, ignoreCase = true) }
                    }
                }
                audioEngine.speakLiveDialogue(
                    scope = viewModelScope,
                    dialogueText = activeSub.subtitleText.orEmpty(),
                    character = speaker,
                    activeProjectLangCode = proj.activeLanguageCode,
                    playbackSpeed = curSpeed
                )
            }

            // Trigger immediately for any unvoiced line active at startFrom
            triggerLiveTtsIfNeeded(project, startFrom, speed)

            try {
                while (isActive && _uiState.value.isPlaying) {
                    delay(16L)
                    val nowNs = System.nanoTime()
                    val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    lastNs = nowNs
                    val state = _uiState.value
                    val proj = state.activeProject ?: break
                    val nextT = state.playbackTimeSec + dt * state.playbackSpeed
                    if (nextT >= proj.totalDurationSec) {
                        _uiState.update { it.copy(playbackTimeSec = proj.totalDurationSec, isPlaying = false) }
                        audioEngine.stopPlayback()
                        break
                    } else {
                        _uiState.update { it.copy(playbackTimeSec = nextT) }
                        triggerLiveTtsIfNeeded(proj, nextT, state.playbackSpeed)
                    }
                }
            } finally {
                assetRefreshJob?.cancel()
            }
        }
    }

    fun pausePlayback() {
        playbackJob?.cancel()
        playbackJob = null
        audioEngine.stopPlayback()
        _uiState.update { it.copy(isPlaying = false) }
    }

    fun stopPlayback() {
        pausePlayback()
        _uiState.update { it.copy(playbackTimeSec = 0f) }
    }

    fun seekTo(timeSec: Float) {
        val total = _uiState.value.activeProject?.totalDurationSec ?: 10f
        val clamped = timeSec.coerceIn(0f, total)
        val wasPlaying = _uiState.value.isPlaying
        if (wasPlaying) pausePlayback()
        _uiState.update { it.copy(playbackTimeSec = clamped) }
        if (wasPlaying) startPlayback()
    }

    fun stepFrame(deltaFrames: Int) {
        val fps = _uiState.value.activeProject?.exportSettings?.fps ?: 30
        seekTo(_uiState.value.playbackTimeSec + deltaFrames.toFloat() / fps)
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 2f)
        _uiState.update { it.copy(playbackSpeed = clamped) }
        audioEngine.setPlaybackSpeed(clamped)
    }

    fun toggleAudioMute() {
        val nextMuted = !_uiState.value.isAudioMuted
        audioEngine.setMasterMuted(nextMuted)
        _uiState.update { it.copy(isAudioMuted = nextMuted) }
        showToast(if (nextMuted) "Audio muted" else "Audio unmuted")
    }

    fun toggleVoiceMute() {
        val nextMuted = !_uiState.value.isVoiceMuted
        audioEngine.setVoiceMuted(nextMuted)
        _uiState.update { it.copy(isVoiceMuted = nextMuted) }
        showToast(if (nextMuted) "Voice muted" else "Voice unmuted")
    }

    fun toggleSfxMute() {
        val nextMuted = !_uiState.value.isSfxMuted
        audioEngine.setSfxMuted(nextMuted)
        _uiState.update { it.copy(isSfxMuted = nextMuted) }
        showToast(if (nextMuted) "SFX muted" else "SFX unmuted")
    }

    fun duplicateActiveProject() {
        val active = _uiState.value.activeProject ?: return
        duplicateProject(active)
    }

    // --- Viewport & Camera ---

    fun togglePreviewAspectRatio() {
        val next = if (_uiState.value.previewAspectRatio == "9:16") "16:9" else "9:16"
        _uiState.update { it.copy(previewAspectRatio = next) }
        showToast("Preview framing: $next (export settings unchanged)")
    }

    fun toggleGrid() = _uiState.update { it.copy(showGrid = !it.showGrid) }
    fun toggleSafeArea() = _uiState.update { it.copy(showSafeArea = !it.showSafeArea) }
    fun toggleFullscreen() = _uiState.update { it.copy(fullscreenViewport = !it.fullscreenViewport) }

    fun orbitCameraBy(deltaYaw: Float, deltaPitch: Float) {
        _uiState.update { it.copy(manualCameraOverride = true) }
        updateActiveProject(recordUndo = false) { p ->
            p.copy(
                cameraConfig = p.cameraConfig.copy(
                    orbitYawDeg = (p.cameraConfig.orbitYawDeg - deltaYaw * 0.45f) % 360f,
                    orbitPitchDeg = (p.cameraConfig.orbitPitchDeg + deltaPitch * 0.35f).coerceIn(-6f, 60f)
                )
            )
        }
    }

    fun zoomCameraBy(scaleFactor: Float) {
        _uiState.update { it.copy(manualCameraOverride = true) }
        updateActiveProject(recordUndo = false) { p ->
            p.copy(
                cameraConfig = p.cameraConfig.copy(
                    distance = (p.cameraConfig.distance / scaleFactor).coerceIn(2.2f, 20f)
                )
            )
        }
    }

    fun updateCameraConfig(config: CameraConfig, overrideTimeline: Boolean = true) {
        _uiState.update { it.copy(manualCameraOverride = overrideTimeline) }
        updateActiveProject { it.copy(cameraConfig = config) }
    }

    fun useTimelineCamera() {
        _uiState.update { it.copy(manualCameraOverride = false) }
        showToast("Following timeline camera director")
    }

    fun addCameraKeyframeAtPlayhead(
        preset: CameraPreset,
        movement: CameraMovement,
        targetName: String?,
        speed: Float = 1.0f,
        zoom: Float = 1.0f,
        rotationDeg: Float = 0f,
        fov: Float? = null,
        durationSec: Float = 3.0f
    ) {
        val t = _uiState.value.playbackTimeSec
        val moveTag = if (movement != CameraMovement.STATIC) " · ${movement.displayName}" else ""
        val label = if (targetName != null) "${preset.displayName}$moveTag → $targetName" else "${preset.displayName}$moveTag"
        val newEvent = TimelineEvent(
            trackType = TrackType.CAMERA,
            label = label,
            startTimeSec = t,
            durationSec = durationSec.coerceIn(0.5f, 12f),
            cameraPreset = preset,
            cameraMovement = movement,
            cameraTarget = targetName,
            cameraSpeed = speed.coerceIn(0.25f, 2.5f),
            cameraZoom = zoom.coerceIn(0.6f, 1.8f),
            cameraRotationDeg = rotationDeg,
            cameraFov = fov
        )
        updateActiveProject { p ->
            p.copy(timelineEvents = (p.timelineEvents + newEvent).sortedBy { it.startTimeSec })
        }
        _uiState.update { it.copy(selectedEventId = newEvent.id, manualCameraOverride = false) }
        showToast("Added camera keyframe at ${"%.1f".format(t)}s")
    }

    // --- Animation Style, Toon/Outline & Color Palette System ---

    fun selectAnimationStyle(style: AnimationStyle) {
        updateActiveProject { p ->
            val cur = p.styleConfig
            val next = when (style) {
                AnimationStyle.LOW_POLY_3D -> cur.copy(
                    animationStyle = style,
                    outlinesEnabled = true,
                    outlineThickness = 0.85f,
                    toonShadingIntensity = 0.45f,
                    shadowIntensity = 0.45f,
                    flatShadingEnabled = false
                )
                AnimationStyle.LAYERED_2_5D -> cur.copy(
                    animationStyle = style,
                    outlinesEnabled = true,
                    outlineThickness = 1.05f,
                    toonShadingIntensity = 0.65f,
                    parallaxStrength = cur.parallaxStrength.coerceAtLeast(0.85f)
                )
                AnimationStyle.CEL_TOON_3D -> cur.copy(
                    animationStyle = style,
                    outlinesEnabled = true,
                    outlineThickness = 1.25f,
                    toonShadingIntensity = 0.90f,
                    shadowIntensity = 0.62f
                )
                AnimationStyle.NOODLE_RIG -> cur.copy(
                    animationStyle = style,
                    outlinesEnabled = true,
                    outlineThickness = 1.35f,
                    toonShadingIntensity = 0.85f,
                    shadowIntensity = 0.25f,
                    flatShadingEnabled = true,
                    motionQuantizeFps = 0
                )
                AnimationStyle.SOFT_SMOOTH_3D -> cur.copy(
                    animationStyle = style,
                    outlinesEnabled = false,
                    outlineThickness = 0.5f,
                    toonShadingIntensity = 0.25f,
                    shadowIntensity = 0.52f,
                    lightingIntensity = 1.08f,
                    flatShadingEnabled = false,
                    motionQuantizeFps = 0
                )
                AnimationStyle.STOP_MOTION_12FPS -> cur.copy(
                    animationStyle = style,
                    outlinesEnabled = true,
                    outlineThickness = 1.0f,
                    toonShadingIntensity = 0.65f,
                    shadowIntensity = 0.55f,
                    flatShadingEnabled = true,
                    motionQuantizeFps = 12
                )
                AnimationStyle.NEON_GLOW_3D -> cur.copy(
                    animationStyle = style,
                    outlinesEnabled = true,
                    outlineThickness = 1.15f,
                    outlineColorHex = "#22D3EE",
                    toonShadingIntensity = 0.50f,
                    shadowIntensity = 0.30f,
                    lightingIntensity = 0.72f,
                    flatShadingEnabled = false,
                    motionQuantizeFps = 0
                )
            }
            p.copy(styleConfig = next)
        }
        showToast("Animation Style: ${style.displayName}")
    }

    fun updateStyleConfig(config: StyleRenderConfig, recordUndo: Boolean = false) {
        updateActiveProject(recordUndo = recordUndo) { it.copy(styleConfig = config) }
    }

    fun applyColorPalette(palette: SceneColorPalette) {
        updateActiveProject { p -> ScenePaletteEngine.applyPalette(p, palette) }
        showToast("Applied '${palette.displayName}' palette")
    }

    // --- Pose Keyframes & Multi-Pose Sequences ---

    fun addPoseKeyframeAtPlayhead(
        characterName: String,
        animation: AnimationState,
        expression: FacialExpression?,
        durationSec: Float = 1.6f,
        easing: AnimationEasing = AnimationEasing.SNAPPY_CARTOON,
        intensity: Float = 1.0f,
        holdPose: Boolean = false
    ) {
        val t = _uiState.value.playbackTimeSec
        val newEvent = TimelineEvent(
            trackType = TrackType.CHARACTER,
            label = "$characterName: ${animation.displayName}",
            startTimeSec = t,
            durationSec = durationSec.coerceIn(0.3f, 10f),
            characterName = characterName,
            animation = animation,
            expression = expression,
            easing = easing,
            movementIntensity = intensity.coerceIn(0.3f, 1.8f),
            holdPose = holdPose
        )
        updateActiveProject { p ->
            p.copy(timelineEvents = (p.timelineEvents + newEvent).sortedBy { it.startTimeSec })
        }
        _uiState.update { it.copy(selectedEventId = newEvent.id) }
        showToast("Keyframed $characterName (${animation.displayName}) at ${"%.1f".format(t)}s")
    }

    fun addPoseSequenceAtPlayhead(
        characterName: String,
        steps: List<PoseSequenceStep>,
        sequenceName: String = "Custom Sequence"
    ) {
        if (steps.isEmpty()) return
        var cursor = _uiState.value.playbackTimeSec
        val newEvents = steps.map { step ->
            val ev = TimelineEvent(
                trackType = TrackType.CHARACTER,
                label = "$characterName: ${step.animation.displayName}",
                startTimeSec = cursor,
                durationSec = step.durationSec.coerceIn(0.3f, 8f),
                characterName = characterName,
                animation = step.animation,
                expression = step.expression,
                easing = step.easing,
                movementIntensity = step.intensity.coerceIn(0.3f, 1.8f),
                holdPose = step.holdPose
            )
            cursor += ev.durationSec
            ev
        }
        updateActiveProject { p ->
            p.copy(timelineEvents = (p.timelineEvents + newEvents).sortedBy { it.startTimeSec })
        }
        _uiState.update { it.copy(selectedEventId = newEvents.first().id) }
        showToast("Added '$sequenceName' (${steps.size} poses) for $characterName")
    }

    // --- Characters ---

    fun selectCharacter(id: String?) = _uiState.update { it.copy(selectedCharacterId = id) }

    fun addCharacterFromPreset(preset: CharacterPresetType) {
        val count = (_uiState.value.activeProject?.characters?.size ?: 0) + 1
        val newName = "${preset.displayName.uppercase()}_$count"
        val offsetX = if (count % 2 == 0) 1.5f else -1.5f
        val created = SampleProjectFactory.createCharacterFromPreset(preset, newName, x = offsetX, z = 0.5f)
        updateActiveProject { it.copy(characters = it.characters + created) }
        _uiState.update { it.copy(selectedCharacterId = created.id) }
        showToast("Added character $newName")
    }

    fun addCharacterFromCatalog(entry: CharacterCatalogEntry) {
        val existing = _uiState.value.activeProject?.characters.orEmpty()
        val existingNames = existing.map { it.name.uppercase() }.toSet()
        var uniqueName = entry.scriptName.uppercase()
        var suffix = 2
        while (uniqueName in existingNames) {
            uniqueName = "${entry.scriptName.uppercase()}_$suffix"
            suffix++
        }
        val index = existing.size
        val col = index % 4
        val row = index / 4
        val offsetX = when (col) {
            0 -> -1.4f
            1 -> 1.4f
            2 -> -2.7f
            else -> 2.7f
        }
        val offsetZ = 0.45f - row * 1.15f
        val facingYaw = if (offsetX < 0f) 18f else -18f
        val created = entry.toCharacterProfile(
            resolvedName = uniqueName,
            x = offsetX,
            z = offsetZ,
            rotationY = facingYaw
        )
        updateActiveProject { it.copy(characters = it.characters + created) }
        _uiState.update { it.copy(selectedCharacterId = created.id) }
        showToast("Added ${entry.displayName} ($uniqueName)")
    }

    fun setCharacterSpecies(char: CharacterProfile, species: CharacterSpecies) {
        if (char.species == species) return
        val updated = if (species.isAnimal) {
            val template = CharacterCatalog.ALL_ENTRIES.firstOrNull { it.species == species }
            if (template != null) {
                char.copy(
                    species = species,
                    presetType = CharacterPresetType.ANIMAL,
                    shirtColorHex = template.primaryColorHex,
                    pantsColorHex = template.secondaryColorHex,
                    accentColorHex = template.accentColorHex,
                    accessoryColorHex = template.accentColorHex,
                    skinColorHex = template.skinOrBellyHex,
                    hairColorHex = template.hairOrManeHex,
                    shoesColorHex = template.shoesOrPawsHex,
                    scale = template.scale
                )
            } else {
                char.copy(species = species, presetType = CharacterPresetType.ANIMAL)
            }
        } else {
            char.copy(
                species = CharacterSpecies.HUMAN,
                presetType = if (char.presetType == CharacterPresetType.ANIMAL) CharacterPresetType.CUSTOM else char.presetType,
                scale = char.scale.coerceIn(0.85f, 1.15f)
            )
        }
        updateCharacter(updated)
        showToast("${char.name} form: ${species.displayName}")
    }

    fun updateCharacter(updated: CharacterProfile, recordUndo: Boolean = true) {
        updateActiveProject(recordUndo = recordUndo) { p ->
            p.copy(characters = p.characters.map { if (it.id == updated.id) updated else it })
        }
    }

    fun duplicateCharacter(char: CharacterProfile) {
        val copy = char.copy(
            id = UUID.randomUUID().toString(),
            name = "${char.name}_2",
            x = char.x + 1.2f
        )
        updateActiveProject { it.copy(characters = it.characters + copy) }
        _uiState.update { it.copy(selectedCharacterId = copy.id) }
        showToast("Duplicated ${char.name}")
    }

    fun deleteCharacter(charId: String) {
        updateActiveProject { p ->
            val remaining = p.characters.filterNot { it.id == charId }
            p.copy(characters = remaining)
        }
        _uiState.update { s ->
            s.copy(selectedCharacterId = s.activeProject?.characters?.firstOrNull()?.id)
        }
        showToast("Removed character")
    }

    fun resetCharacterAppearance(char: CharacterProfile) {
        val fresh = SampleProjectFactory.createCharacterFromPreset(
            char.presetType, char.name, char.x, char.z, char.rotationY
        ).copy(id = char.id, alias = char.alias)
        updateCharacter(fresh)
        showToast("Reset ${char.name} appearance")
    }

    fun applyOutfitPreset(char: CharacterProfile, preset: OutfitColorPreset) {
        updateCharacter(
            char.copy(
                shirtColorHex = preset.shirtHex,
                pantsColorHex = preset.pantsHex,
                shoesColorHex = preset.shoesHex,
                accentColorHex = preset.accentHex,
                accessoryColorHex = preset.accentHex
            )
        )
        showToast("Applied ${preset.displayName} outfit")
    }

    fun applyHeadPreset(char: CharacterProfile, preset: HeadProportionPreset) {
        updateCharacter(char.copy(headScale = preset.headScale))
    }

    fun applyBodyPreset(char: CharacterProfile, preset: BodyProportionPreset) {
        updateCharacter(char.copy(torsoWidth = preset.torsoWidth, limbLength = preset.limbLength))
    }

    // --- Environment & Props ---

    fun selectEnvironment(env: EnvironmentPreset) {
        val defaultLight = SceneEvaluator.lightingPresetDefaults(env.defaultLighting)
        updateActiveProject { p ->
            val updatedEvents = p.timelineEvents.mapIndexed { idx, ev ->
                if (ev.trackType == TrackType.SCENE && idx == p.timelineEvents.indexOfFirst { it.trackType == TrackType.SCENE }) {
                    ev.copy(environment = env, lighting = env.defaultLighting, label = "${env.displayName} (${env.defaultLighting.displayName})")
                } else ev
            }
            p.copy(activeEnvironment = env, lighting = defaultLight, timelineEvents = updatedEvents)
        }
        showToast("Switched scene to ${env.displayName}")
    }

    fun applyScenePack(
        entry: ScenePackEntry,
        overrideLighting: LightingPreset? = null,
        overrideWeather: WeatherPreset? = null
    ) {
        val chosenLight = overrideLighting ?: entry.defaultLighting
        val chosenWeather = overrideWeather ?: entry.defaultWeather
        val baseLight = SceneEvaluator.lightingPresetDefaults(chosenLight).copy(
            weather = chosenWeather,
            fogDensity = when (chosenWeather) {
                WeatherPreset.FOG -> 0.036f
                WeatherPreset.RAIN -> 0.024f
                WeatherPreset.SNOW -> 0.026f
                WeatherPreset.CLOUDY, WeatherPreset.OVERCAST -> 0.018f
                else -> entry.fogDensity
            },
            skyTopColorHex = entry.skyTopHex,
            backgroundColorHex = entry.horizonHex,
            groundColorHex = entry.groundHex
        )
        updateActiveProject { p ->
            val firstSceneIdx = p.timelineEvents.indexOfFirst { it.trackType == TrackType.SCENE }
            val updatedEvents = p.timelineEvents.mapIndexed { idx, ev ->
                if (idx == firstSceneIdx) {
                    ev.copy(
                        environment = entry.basePreset,
                        lighting = chosenLight,
                        label = "${entry.name} (${chosenLight.displayName})"
                    )
                } else ev
            }
            val preservedUserProps = p.props.filterNot { it.id.startsWith("pack_") }
            p.copy(
                activeEnvironment = entry.basePreset,
                lighting = baseLight,
                props = preservedUserProps + entry.defaultProps,
                timelineEvents = updatedEvents
            )
        }
        _uiState.update { state ->
            val updatedRecent = (listOf(entry.id) + state.recentSceneIds.filterNot { it == entry.id }).take(12)
            state.copy(recentSceneIds = updatedRecent, activeScenePackId = entry.id)
        }
        showToast("Applied '${entry.name}' (${chosenLight.displayName} · ${chosenWeather.displayName})")
    }

    fun toggleFavoriteScene(sceneId: String) {
        _uiState.update { state ->
            val next = if (sceneId in state.favoriteSceneIds) {
                state.favoriteSceneIds - sceneId
            } else {
                state.favoriteSceneIds + sceneId
            }
            state.copy(favoriteSceneIds = next)
        }
    }

    fun selectWeatherPreset(weather: WeatherPreset) {
        val fog = when (weather) {
            WeatherPreset.FOG -> 0.038f
            WeatherPreset.RAIN -> 0.024f
            WeatherPreset.SNOW -> 0.026f
            WeatherPreset.CLOUDY, WeatherPreset.OVERCAST -> 0.019f
            WeatherPreset.GOLDEN_HAZE -> 0.014f
            WeatherPreset.NIGHT_MIST -> 0.020f
            WeatherPreset.CLEAR -> 0.006f
        }
        updateActiveProject { p ->
            p.copy(lighting = p.lighting.copy(weather = weather, fogDensity = fog))
        }
        showToast("Weather set to ${weather.displayName}")
    }

    fun setShadowQuality(enabled: Boolean, intensity: Float) {
        updateActiveProject { p ->
            p.copy(
                shadowsEnabled = enabled,
                lighting = p.lighting.copy(shadowIntensity = intensity.coerceIn(0f, 1f))
            )
        }
    }

    fun selectLightingPreset(preset: LightingPreset) {
        val cfg = SceneEvaluator.lightingPresetDefaults(preset)
        updateActiveProject { p ->
            p.copy(
                lighting = cfg.copy(
                    skyTopColorHex = p.lighting.skyTopColorHex,
                    groundColorHex = p.lighting.groundColorHex,
                    backgroundColorHex = p.lighting.backgroundColorHex
                )
            )
        }
    }

    fun updateLighting(config: LightingConfig) {
        updateActiveProject(recordUndo = false) { it.copy(lighting = config) }
    }

    fun updateEnvironmentColors(
        skyTopHex: String? = null,
        groundHex: String? = null,
        backgroundHex: String? = null
    ) {
        updateActiveProject { p ->
            p.copy(
                lighting = p.lighting.copy(
                    skyTopColorHex = skyTopHex ?: p.lighting.skyTopColorHex,
                    groundColorHex = groundHex ?: p.lighting.groundColorHex,
                    backgroundColorHex = backgroundHex ?: p.lighting.backgroundColorHex
                )
            )
        }
    }

    fun resetEnvironmentColors() {
        updateActiveProject { p ->
            p.copy(
                lighting = p.lighting.copy(
                    skyTopColorHex = null,
                    groundColorHex = null,
                    backgroundColorHex = null
                )
            )
        }
        showToast("Reset scene colors to preset defaults")
    }

    fun selectProp(id: String?) = _uiState.update { it.copy(selectedPropId = id) }

    fun addProp(type: PropType) {
        val prop = SceneProp(
            name = type.displayName,
            type = type,
            x = 0f,
            y = 0f,
            z = -1.2f,
            colorHex = when (type) {
                PropType.CAR_BLOCK -> "#E05A6D"
                PropType.TREE -> "#3D995E"
                PropType.FOUNTAIN -> "#8D96A6"
                else -> "#8B6443"
            }
        )
        updateActiveProject { it.copy(props = it.props + prop) }
        _uiState.update { it.copy(selectedPropId = prop.id) }
        showToast("Added ${type.displayName} to scene")
    }

    fun updateProp(prop: SceneProp) {
        updateActiveProject(recordUndo = false) { p ->
            p.copy(props = p.props.map { if (it.id == prop.id) prop else it })
        }
    }

    fun deleteProp(propId: String) {
        updateActiveProject { p -> p.copy(props = p.props.filterNot { it.id == propId }) }
        _uiState.update { it.copy(selectedPropId = null) }
    }

    // --- Procedural 3D Lab Objects ---

    fun addProceduralObject(obj: ProceduralObject) {
        updateActiveProject { p -> p.copy(proceduralObjects = p.proceduralObjects + obj) }
        showToast("Added '${obj.name}' (${obj.mode.displayName}) to scene")
    }

    fun toggleProceduralObjectVisibility(id: String) {
        updateActiveProject { p ->
            p.copy(
                proceduralObjects = p.proceduralObjects.map {
                    if (it.id == id) it.copy(visible = !it.visible) else it
                }
            )
        }
    }

    fun deleteProceduralObject(id: String) {
        updateActiveProject { p ->
            p.copy(proceduralObjects = p.proceduralObjects.filterNot { it.id == id })
        }
        showToast("Removed procedural object from scene")
    }

    // --- Script Editor & Compilation ---

    fun updateScriptText(newText: String) {
        val project = _uiState.value.activeProject ?: return
        val projectId = project.id
        updateActiveProject(recordUndo = false) { p ->
            val updatedLangs = p.languageVersions.map {
                if (it.code == p.activeLanguageCode) it.copy(scriptText = newText) else it
            }
            p.copy(
                scriptText = newText,
                languageVersions = updatedLangs
            )
        }
        scriptCompileJob?.cancel()
        scriptCompileJob = viewModelScope.launch {
            delay(300L)
            val snapshot = _uiState.value.activeProject ?: return@launch
            if (snapshot.id != projectId || snapshot.scriptText != newText) return@launch
            val compiled = withContext(Dispatchers.Default) {
                ScriptEngine.compile(
                    scriptText = newText,
                    characters = snapshot.characters,
                    audioAssets = snapshot.audioAssets,
                    pauseBufferSec = snapshot.lipSyncSettings.pauseBufferSec,
                    autoSpawnMissing = true
                )
            }
            val latest = _uiState.value.activeProject ?: return@launch
            if (latest.id != projectId || latest.scriptText != newText) return@launch
            _uiState.update { it.copy(diagnostics = compiled.diagnostics) }
            if (compiled.newlySpawnedCharacters.isNotEmpty()) {
                updateActiveProject(recordUndo = false) { p ->
                    if (p.id != projectId || p.scriptText != newText) p
                    else {
                        val existingIds = p.characters.mapTo(HashSet()) { it.id }
                        val toAdd = compiled.newlySpawnedCharacters.filter { it.id !in existingIds }
                        if (toAdd.isEmpty()) p else p.copy(characters = p.characters + toAdd)
                    }
                }
            }
        }
    }

    fun compileScriptToTimeline() {
        scriptCompileJob?.cancel()
        scriptCompileJob = null
        val project = _uiState.value.activeProject ?: return
        val result = ScriptEngine.compile(
            scriptText = project.scriptText,
            characters = project.characters,
            audioAssets = project.audioAssets,
            pauseBufferSec = project.lipSyncSettings.pauseBufferSec,
            autoSpawnMissing = true
        )
        _uiState.update { it.copy(diagnostics = result.diagnostics) }
        if (result.events.isNotEmpty() || result.newlySpawnedCharacters.isNotEmpty()) {
            updateActiveProject { p ->
                val firstScene = result.events.firstOrNull { it.trackType == TrackType.SCENE }
                p.copy(
                    characters = if (result.resolvedCharacters.isNotEmpty()) result.resolvedCharacters else p.characters,
                    timelineEvents = if (result.events.isNotEmpty()) result.events else p.timelineEvents,
                    activeEnvironment = firstScene?.environment ?: p.activeEnvironment,
                    lighting = firstScene?.lighting?.let { SceneEvaluator.lightingPresetDefaults(it) } ?: p.lighting
                )
            }
        }
        val spawnNote = if (result.newlySpawnedCharacters.isNotEmpty()) {
            " · spawned ${result.newlySpawnedCharacters.joinToString { it.name }}"
        } else ""
        val msg = when {
            result.errorCount > 0 -> "Compiled with ${result.errorCount} error(s), ${result.warningCount} warning(s)$spawnNote"
            result.warningCount > 0 -> "Timeline compiled (${result.events.size} clips, ${result.warningCount} warning(s))$spawnNote"
            else -> "Timeline compiled cleanly (${result.events.size} clips)$spawnNote"
        }
        showToast(msg)
    }

    /**
     * Automatically converts plain dialogue or a single-scene script into a full multi-scene
     * Story Studio script with environment switches, lighting, transitions, cameras, and poses,
     * then compiles directly to the timeline (supports Undo).
     */
    fun autoDirectCurrentScript() {
        val project = _uiState.value.activeProject ?: return
        if (project.scriptText.isBlank()) {
            showToast("Paste or type a script first to Auto-Direct")
            return
        }
        val directed = ScriptAutoDirector.autoDirect(project.scriptText, project.characters)
        if (directed.dialogueLineCount == 0) {
            showToast("Add at least one dialogue line to Auto-Direct")
            return
        }
        val compiled = ScriptEngine.compile(
            scriptText = directed.directedScript,
            characters = project.characters,
            audioAssets = project.audioAssets,
            pauseBufferSec = project.lipSyncSettings.pauseBufferSec,
            autoSpawnMissing = true
        )
        updateActiveProject { p ->
            val updatedLangs = p.languageVersions.map {
                if (it.code == p.activeLanguageCode) it.copy(scriptText = directed.directedScript) else it
            }
            val firstScene = compiled.events.firstOrNull { it.trackType == TrackType.SCENE }
            p.copy(
                scriptText = directed.directedScript,
                languageVersions = updatedLangs,
                characters = if (compiled.resolvedCharacters.isNotEmpty()) compiled.resolvedCharacters else p.characters,
                timelineEvents = if (compiled.events.isNotEmpty()) compiled.events else p.timelineEvents,
                activeEnvironment = firstScene?.environment ?: p.activeEnvironment,
                lighting = firstScene?.lighting?.let { SceneEvaluator.lightingPresetDefaults(it) } ?: p.lighting
            )
        }
        _uiState.update { it.copy(diagnostics = compiled.diagnostics) }
        showToast("Auto-directed ${directed.sceneCount} scene(s) across ${directed.dialogueLineCount} lines!")
    }

    /**
     * Imports a previewed offline bundle from external AI (Gemini / Claude / ChatGPT):
     * resolves matched or newly-created characters, merges or replaces editable script text,
     * and compiles timeline events immediately (full Undo support).
     */
    fun importAiBundle(
        preview: AiImportPreview,
        replaceExisting: Boolean,
        createNewIds: Set<String>
    ) {
        val project = _uiState.value.activeProject ?: return
        val workingChars = project.characters.toMutableList()
        var addedCharCount = 0

        for (match in preview.characterMatches) {
            val forceNew = match.candidate.id in createNewIds
            val existing = if (!forceNew) match.existingMatch else null
            if (existing != null) continue

            val canonicalBase = match.candidate.canonicalScriptName
            val existingNames = workingChars.map { it.name.uppercase() }.toSet()
            var resolvedName = canonicalBase
            var suffix = 2
            if (forceNew) {
                while (resolvedName in existingNames) {
                    resolvedName = "${canonicalBase}_$suffix"
                    suffix++
                }
            } else if (resolvedName in existingNames) {
                continue
            }

            val anchor = CharacterRegistry.nextNonOverlappingAnchor(workingChars, match.suggestedCustomProfile.resolvedRigType)
            val newProfile = if (!forceNew && match.hasStrongMatch && match.catalogMatch != null) {
                match.catalogMatch.toCharacterProfile(
                    resolvedName = resolvedName,
                    x = anchor.x,
                    z = anchor.z,
                    rotationY = anchor.rotationY
                )
            } else {
                match.suggestedCustomProfile.copy(
                    id = UUID.randomUUID().toString(),
                    name = resolvedName,
                    x = anchor.x,
                    z = anchor.z,
                    rotationY = anchor.rotationY
                )
            }
            workingChars += newProfile
            addedCharCount++
        }

        val hasScriptContent = preview.generatedScriptText.isNotBlank()
        val finalScript = when {
            !hasScriptContent -> project.scriptText
            replaceExisting || project.scriptText.isBlank() -> preview.generatedScriptText
            else -> "${project.scriptText.trimEnd()}\n\n${preview.generatedScriptText}"
        }

        val compiled = if (hasScriptContent) {
            ScriptEngine.compile(
                scriptText = finalScript,
                characters = workingChars,
                audioAssets = project.audioAssets,
                pauseBufferSec = project.lipSyncSettings.pauseBufferSec,
                autoSpawnMissing = true
            )
        } else null

        val finalChars = compiled?.resolvedCharacters?.takeIf { it.isNotEmpty() } ?: workingChars

        updateActiveProject { p ->
            val updatedLangs = p.languageVersions.map {
                if (it.code == p.activeLanguageCode) it.copy(scriptText = finalScript) else it
            }
            val firstScene = compiled?.events?.firstOrNull { it.trackType == TrackType.SCENE }
            p.copy(
                characters = finalChars,
                scriptText = finalScript,
                languageVersions = updatedLangs,
                timelineEvents = compiled?.events?.takeIf { it.isNotEmpty() } ?: p.timelineEvents,
                activeEnvironment = firstScene?.environment ?: p.activeEnvironment,
                lighting = firstScene?.lighting?.let { SceneEvaluator.lightingPresetDefaults(it) } ?: p.lighting
            )
        }

        compiled?.let { res ->
            _uiState.update { it.copy(diagnostics = res.diagnostics) }
        }
        if (addedCharCount > 0) {
            _uiState.update { it.copy(selectedCharacterId = finalChars.lastOrNull()?.id) }
        }

        val summary = buildList {
            if (addedCharCount > 0) add("$addedCharCount actor(s)")
            if (preview.sceneCount > 0) add("${preview.sceneCount} scene(s)")
            if (preview.dialogueLines.size > 0) add("${preview.dialogueLines.size} line(s)")
        }.joinToString(", ").ifBlank { "AI content" }
        showToast("Imported $summary!")
    }

    /**
     * Links an existing project AudioAsset directly to a timeline subtitle/dialogue line.
     */
    fun linkAudioAssetToDialogueLine(eventId: String, asset: AudioAsset) {
        val project = _uiState.value.activeProject ?: return
        val targetEvent = project.timelineEvents.firstOrNull { it.id == eventId } ?: return
        val clipDur = asset.effectiveDurationSec.coerceAtLeast(0.4f)

        updateActiveProject { p ->
            val existingDialogue = p.timelineEvents.firstOrNull { ev ->
                ev.trackType == TrackType.DIALOGUE &&
                    kotlin.math.abs(ev.startTimeSec - targetEvent.startTimeSec) < 0.25f &&
                    ev.characterName == targetEvent.characterName
            }
            val updatedEvents = if (existingDialogue != null) {
                p.timelineEvents.map { ev ->
                    if (ev.id == existingDialogue.id) {
                        ev.copy(
                            audioFileName = asset.fileName,
                            durationSec = clipDur,
                            volume = asset.volume
                        )
                    } else if (ev.id == targetEvent.id) {
                        ev.copy(durationSec = clipDur)
                    } else ev
                }
            } else {
                val dlg = TimelineEvent(
                    trackType = TrackType.DIALOGUE,
                    label = "${targetEvent.characterName ?: "Voice"}: ${asset.displayName}",
                    startTimeSec = targetEvent.startTimeSec,
                    durationSec = clipDur,
                    characterName = targetEvent.characterName,
                    audioFileName = asset.fileName,
                    volume = asset.volume
                )
                (p.timelineEvents + dlg).sortedBy { it.startTimeSec }
            }
            p.copy(timelineEvents = updatedEvents)
        }
        showToast("Linked '${asset.fileName}' to ${targetEvent.characterName ?: "line"}")
    }

    /**
     * Synthesizes offline Android TTS for a single timeline subtitle/dialogue line and links it.
     */
    fun generateTtsForTimelineLine(eventId: String) {
        val project = _uiState.value.activeProject ?: return
        val ev = project.timelineEvents.firstOrNull { it.id == eventId } ?: return
        val text = ev.subtitleText?.takeIf { it.isNotBlank() } ?: return
        val speaker = ev.characterName?.let { name ->
            project.characters.firstOrNull {
                it.name.equals(name, ignoreCase = true) ||
                    it.alias.equals(name, ignoreCase = true) ||
                    it.aliases.any { a -> a.equals(name, ignoreCase = true) }
            }
        } ?: project.characters.firstOrNull() ?: return
        if (_uiState.value.isGeneratingTts) return

        pausePlayback()
        _uiState.update { it.copy(isGeneratingTts = true, bannerError = null) }
        viewModelScope.launch {
            val result = audioEngine.synthesizeTtsToAsset(
                dialogueText = text,
                characterName = speaker.name,
                characterId = speaker.id,
                voiceProfile = speaker.voiceProfile,
                activeProjectLangCode = project.activeLanguageCode,
                characterPresetType = speaker.presetType
            )
            result.onSuccess { asset ->
                updateActiveProject { p -> p.copy(audioAssets = p.audioAssets + asset) }
                linkAudioAssetToDialogueLine(eventId, asset)
                _uiState.update { it.copy(isGeneratingTts = false, selectedAudioId = asset.id) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isGeneratingTts = false,
                        bannerError = StudioBannerError(
                            title = "Offline TTS Failed",
                            detail = err.message ?: "Android built-in TTS could not synthesize this line."
                        )
                    )
                }
            }
        }
    }

    /**
     * Generates offline Android TTS voice files for every dialogue line in the current script
     * that does not already reference an existing audio clip, using native hi-IN male/female voices
     * for Hindi, NFC normalization, Hinglish-to-Devanagari transliteration, -45 dB silence trimming,
     * sequential take filenames (sheru_01.wav, raju_01.wav), and exact millisecond timeline sync.
     */
    fun generateOfflineTtsVoicesForScript() {
        val project = _uiState.value.activeProject ?: return
        if (_uiState.value.isGeneratingTts) return

        val parsed = ScriptEngine.compile(
            scriptText = project.scriptText,
            characters = project.characters,
            audioAssets = project.audioAssets,
            pauseBufferSec = project.lipSyncSettings.pauseBufferSec,
            autoSpawnMissing = true
        )
        val activeCast = if (parsed.resolvedCharacters.isNotEmpty()) parsed.resolvedCharacters else project.characters
        val realExistingAssetMap = project.audioAssets
            .filter { !AudioStudioEngine.isDemoPlaceholderAsset(it) && File(it.localFilePath).exists() }
            .associateBy { it.fileName.lowercase() }
        val reservedFileNames = realExistingAssetMap.keys.toMutableSet()

        val unvoicedCmds = parsed.statements
            .filterIsInstance<ScriptStatement.CharacterActionCmd>()
            .filter { cmd ->
                val hasDialogue = !cmd.dialogueText.isNullOrBlank()
                val existingReal = cmd.audioFileName?.lowercase()?.let { realExistingAssetMap[it] }
                hasDialogue && existingReal == null
            }

        if (unvoicedCmds.isEmpty()) {
            compileScriptToTimeline()
            showToast("All script dialogue lines already have real voice audio")
            return
        }

        pausePlayback()
        _uiState.update {
            it.copy(
                isGeneratingTts = true,
                scriptTtsProgressText = "Voicing 1/${unvoicedCmds.size}…",
                bannerError = null
            )
        }

        viewModelScope.launch {
            val lines = project.scriptText.lines().toMutableList()
            val generatedAssets = mutableListOf<AudioAsset>()
            val perCharTakeCounter = mutableMapOf<String, Int>()
            var lastError: Throwable? = null

            for ((index, cmd) in unvoicedCmds.withIndex()) {
                _uiState.update {
                    it.copy(scriptTtsProgressText = "Voicing ${index + 1}/${unvoicedCmds.size}…")
                }
                val character = activeCast.firstOrNull {
                    it.name.equals(cmd.characterName.trim(), ignoreCase = true) ||
                        (it.alias.isNotBlank() && it.alias.equals(cmd.characterName.trim(), ignoreCase = true)) ||
                        it.aliases.any { a -> a.equals(cmd.characterName.trim(), ignoreCase = true) }
                } ?: continue
                val dialogue = cmd.dialogueText?.trim().orEmpty()
                if (dialogue.isEmpty()) continue

                val safePrefix = character.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "actor" }
                // Reuse existing filename if upgrading a demo cue placeholder (e.g. sheru_01.wav)
                val requestedDemoName = cmd.audioFileName?.takeIf {
                    it.lowercase().endsWith(".wav") && it.lowercase() !in reservedFileNames
                }
                val candidateFileName = if (requestedDemoName != null) {
                    reservedFileNames.add(requestedDemoName.lowercase())
                    requestedDemoName
                } else {
                    var takeIdx = (perCharTakeCounter[safePrefix] ?: 0) + 1
                    var name = "${safePrefix}_${"%02d".format(takeIdx)}.wav"
                    while (name.lowercase() in reservedFileNames) {
                        takeIdx++
                        name = "${safePrefix}_${"%02d".format(takeIdx)}.wav"
                    }
                    perCharTakeCounter[safePrefix] = takeIdx
                    reservedFileNames.add(name.lowercase())
                    name
                }

                val res = audioEngine.synthesizeTtsToAsset(
                    dialogueText = dialogue,
                    characterName = character.name,
                    characterId = character.id,
                    voiceProfile = character.voiceProfile,
                    activeProjectLangCode = project.activeLanguageCode,
                    characterPresetType = character.presetType,
                    preferredFileName = candidateFileName
                )
                res.onSuccess { asset ->
                    generatedAssets += asset
                    val lineIdx = cmd.line - 1
                    if (lineIdx in lines.indices) {
                        val original = lines[lineIdx]
                        val cleanSubtitle = asset.generatedDialogueText?.takeIf { it.isNotBlank() } ?: dialogue
                        lines[lineIdx] = rewriteScriptLineWithAudio(
                            originalLine = original,
                            characterName = character.name,
                            audioFileName = asset.fileName,
                            cleanSubtitle = cleanSubtitle
                        )
                    }
                }.onFailure { err ->
                    lastError = err
                }
            }

            if (generatedAssets.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isGeneratingTts = false,
                        scriptTtsProgressText = null,
                        bannerError = StudioBannerError(
                            title = "Script Offline TTS Failed",
                            detail = lastError?.message
                                ?: "Android built-in Text-to-Speech could not synthesize the script dialogue. Verify TTS voice data is installed on this device."
                        )
                    )
                }
                return@launch
            }

            val updatedScript = lines.joinToString("\n")
            val generatedNamesLower = generatedAssets.map { it.fileName.lowercase() }.toSet()
            val mergedAssets = project.audioAssets.filterNot { it.fileName.lowercase() in generatedNamesLower } + generatedAssets
            val recompiled = ScriptEngine.compile(
                scriptText = updatedScript,
                characters = activeCast,
                audioAssets = mergedAssets,
                pauseBufferSec = project.lipSyncSettings.pauseBufferSec,
                autoSpawnMissing = true
            )

            updateActiveProject { p ->
                val updatedLangs = p.languageVersions.map {
                    if (it.code == p.activeLanguageCode) it.copy(scriptText = updatedScript) else it
                }
                val firstScene = recompiled.events.firstOrNull { it.trackType == TrackType.SCENE }
                val nextAssets = p.audioAssets.filterNot { it.fileName.lowercase() in generatedNamesLower } + generatedAssets
                p.copy(
                    scriptText = updatedScript,
                    languageVersions = updatedLangs,
                    characters = if (recompiled.resolvedCharacters.isNotEmpty()) recompiled.resolvedCharacters else activeCast,
                    audioAssets = nextAssets,
                    timelineEvents = if (recompiled.events.isNotEmpty()) recompiled.events else p.timelineEvents,
                    activeEnvironment = firstScene?.environment ?: p.activeEnvironment,
                    lighting = firstScene?.lighting?.let { SceneEvaluator.lightingPresetDefaults(it) } ?: p.lighting
                )
            }
            _uiState.update {
                it.copy(
                    isGeneratingTts = false,
                    scriptTtsProgressText = null,
                    diagnostics = recompiled.diagnostics,
                    selectedAudioId = generatedAssets.last().id
                )
            }
            showToast("Generated ${generatedAssets.size} silence-trimmed voice takes & locked timeline sync!")
        }
    }

    private fun rewriteScriptLineWithAudio(
        originalLine: String,
        characterName: String,
        audioFileName: String,
        cleanSubtitle: String
    ): String {
        val trimmed = originalLine.trim()
        val openBracket = trimmed.indexOf('[')
        val closeBracket = trimmed.indexOf(']')
        if (openBracket == 0 && closeBracket > 0) {
            val headInner = trimmed.substring(1, closeBracket)
            val updatedHeadInner = if (headInner.contains("audio:", ignoreCase = true)) {
                headInner.replace(Regex("""audio\s*:\s*[^|\]]+""", RegexOption.IGNORE_CASE), "audio: $audioFileName")
            } else {
                "$headInner | audio: $audioFileName"
            }
            val rest = trimmed.substring(closeBracket + 1)
            val firstQuote = rest.indexOf('"')
            val lastQuote = rest.lastIndexOf('"')
            val updatedRest = if (firstQuote >= 0 && lastQuote > firstQuote) {
                // Preserve any companion tags before or after the quoted dialogue (e.g. [VFX: DUST] [CHEEKU: RUN])
                rest.substring(0, firstQuote + 1) + cleanSubtitle + rest.substring(lastQuote)
            } else {
                ": \"$cleanSubtitle\""
            }
            return "[$updatedHeadInner]$updatedRest"
        }
        // Plain script format (e.g. SHERU: "Hello") -> structured format with audio link
        return "[$characterName, talk | audio: $audioFileName]: \"$cleanSubtitle\""
    }

    fun switchLanguageVersion(langCode: String) {
        val project = _uiState.value.activeProject ?: return
        val target = project.languageVersions.firstOrNull { it.code == langCode } ?: return
        val compiled = ScriptEngine.compile(
            scriptText = target.scriptText,
            characters = project.characters,
            audioAssets = project.audioAssets,
            pauseBufferSec = project.lipSyncSettings.pauseBufferSec,
            autoSpawnMissing = true
        )
        _uiState.update { it.copy(diagnostics = compiled.diagnostics) }
        updateActiveProject { p ->
            p.copy(
                activeLanguageCode = langCode,
                scriptText = target.scriptText,
                characters = if (compiled.resolvedCharacters.isNotEmpty()) compiled.resolvedCharacters else p.characters,
                timelineEvents = compiled.events
            )
        }
        showToast("Switched language track to ${target.displayName}")
    }

    fun addLanguageVersion(code: String, displayName: String) {
        val project = _uiState.value.activeProject ?: return
        if (project.languageVersions.any { it.code == code }) {
            switchLanguageVersion(code)
            return
        }
        val newLang = LanguageVersion(code, displayName, project.scriptText)
        updateActiveProject { it.copy(languageVersions = it.languageVersions + newLang, activeLanguageCode = code) }
        showToast("Added language version: $displayName")
    }

    // --- Timeline Editing ---

    fun selectEvent(id: String?) = _uiState.update { it.copy(selectedEventId = id) }

    fun updateTimelineEvent(updated: TimelineEvent) {
        updateActiveProject { p ->
            p.copy(
                timelineEvents = p.timelineEvents
                    .map { if (it.id == updated.id) updated else it }
                    .sortedBy { it.startTimeSec }
            )
        }
    }

    fun splitSelectedEventAtPlayhead() {
        val state = _uiState.value
        val project = state.activeProject ?: return
        val ev = project.timelineEvents.firstOrNull { it.id == state.selectedEventId } ?: return
        val t = state.playbackTimeSec
        if (t <= ev.startTimeSec + 0.15f || t >= ev.endTimeSec - 0.15f) {
            showToast("Move playhead inside the selected clip to split")
            return
        }
        val firstHalf = ev.copy(durationSec = t - ev.startTimeSec)
        val secondHalf = ev.copy(
            id = UUID.randomUUID().toString(),
            startTimeSec = t,
            durationSec = ev.endTimeSec - t,
            label = "${ev.label} (Part 2)"
        )
        updateActiveProject { p ->
            p.copy(
                timelineEvents = (p.timelineEvents.filterNot { it.id == ev.id } + firstHalf + secondHalf)
                    .sortedBy { it.startTimeSec }
            )
        }
        _uiState.update { it.copy(selectedEventId = secondHalf.id) }
        showToast("Split clip at ${"%.2f".format(t)}s")
    }

    fun deleteTimelineEvent(eventId: String) {
        updateActiveProject { p ->
            p.copy(timelineEvents = p.timelineEvents.filterNot { it.id == eventId })
        }
        _uiState.update { it.copy(selectedEventId = null) }
        showToast("Deleted timeline clip")
    }

    // --- Audio Studio & Lip-Sync ---

    fun selectAudio(id: String?) = _uiState.update { it.copy(selectedAudioId = id) }

    fun refreshOfflineTtsVoices(force: Boolean = false) {
        if (!force && _uiState.value.availableTtsVoices.isNotEmpty()) return
        viewModelScope.launch {
            val voices = audioEngine.listOfflineTtsVoices()
            _uiState.update { it.copy(availableTtsVoices = voices) }
        }
    }

    fun importAudioFile(
        uri: Uri,
        category: AudioCategory,
        assignToCharacterId: String? = null
    ) {
        viewModelScope.launch {
            audioEngine.importAudioFromUri(uri, category).onSuccess { rawAsset ->
                val asset = if (assignToCharacterId != null) {
                    rawAsset.copy(
                        category = AudioCategory.VOICE,
                        assignedCharacterId = assignToCharacterId
                    )
                } else {
                    rawAsset
                }
                var assignedCharName: String? = null
                updateActiveProject { p ->
                    val updatedChars = if (assignToCharacterId != null) {
                        p.characters.map { ch ->
                            if (ch.id == assignToCharacterId) {
                                assignedCharName = ch.name
                                ch.copy(
                                    voiceProfile = ch.voiceProfile.copy(
                                        source = CharacterVoiceSource.UPLOADED,
                                        voiceAssetId = asset.id
                                    )
                                )
                            } else {
                                ch
                            }
                        }
                    } else {
                        p.characters
                    }
                    p.copy(
                        audioAssets = p.audioAssets + asset,
                        characters = updatedChars
                    )
                }
                _uiState.update { it.copy(selectedAudioId = asset.id, bannerError = null) }
                if (assignedCharName != null) {
                    showToast("Assigned '${asset.fileName}' to $assignedCharName (${"%.1f".format(asset.durationSec)}s)")
                } else {
                    showToast("Imported '${asset.fileName}' (${"%.1f".format(asset.durationSec)}s)")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        bannerError = StudioBannerError(
                            title = "Audio Import Failed",
                            detail = err.message ?: "Could not decode this audio file. Please pick a standard MP3, WAV, or M4A recording."
                        )
                    )
                }
            }
        }
    }

    fun updateCharacterVoiceProfile(
        characterId: String,
        profile: CharacterVoiceProfile,
        recordUndo: Boolean = false
    ) {
        updateActiveProject(recordUndo = recordUndo) { p ->
            p.copy(
                characters = p.characters.map { ch ->
                    if (ch.id == characterId) ch.copy(voiceProfile = profile) else ch
                }
            )
        }
    }

    fun assignVoiceAssetToCharacter(assetId: String, characterId: String?) {
        val project = _uiState.value.activeProject ?: return
        val asset = project.audioAssets.firstOrNull { it.id == assetId } ?: return
        val targetChar = characterId?.let { cid -> project.characters.firstOrNull { it.id == cid } }
        updateActiveProject { p ->
            val updatedAssets = p.audioAssets.map { a ->
                if (a.id == assetId) a.copy(assignedCharacterId = characterId) else a
            }
            val updatedChars = p.characters.map { ch ->
                when {
                    characterId != null && ch.id == characterId -> ch.copy(
                        voiceProfile = ch.voiceProfile.copy(
                            source = if (asset.isTtsGenerated) CharacterVoiceSource.TTS_OFFLINE else CharacterVoiceSource.UPLOADED,
                            voiceAssetId = assetId
                        )
                    )
                    ch.voiceProfile.voiceAssetId == assetId && ch.id != characterId -> ch.copy(
                        voiceProfile = ch.voiceProfile.copy(voiceAssetId = null)
                    )
                    else -> ch
                }
            }
            p.copy(audioAssets = updatedAssets, characters = updatedChars)
        }
        if (targetChar != null) {
            showToast("Assigned '${asset.fileName}' to ${targetChar.name}")
        } else {
            showToast("Unassigned '${asset.fileName}'")
        }
    }

    fun generateCharacterTtsSpeech(
        characterId: String,
        dialogueText: String,
        voiceProfile: CharacterVoiceProfile,
        autoPreview: Boolean = true,
        addToTimeline: Boolean = false
    ) {
        val project = _uiState.value.activeProject ?: return
        val character = project.characters.firstOrNull { it.id == characterId } ?: return
        val trimmed = dialogueText.trim()
        if (trimmed.isEmpty()) {
            showToast("Type dialogue text to generate offline speech")
            return
        }
        if (_uiState.value.isGeneratingTts) return

        pausePlayback()
        _uiState.update { it.copy(isGeneratingTts = true, bannerError = null) }

        viewModelScope.launch {
            val result = audioEngine.synthesizeTtsToAsset(
                dialogueText = trimmed,
                characterName = character.name,
                characterId = character.id,
                voiceProfile = voiceProfile,
                activeProjectLangCode = project.activeLanguageCode,
                characterPresetType = character.presetType
            )
            result.onSuccess { asset ->
                val cleanSub = asset.generatedDialogueText?.takeIf { it.isNotBlank() } ?: trimmed
                updateActiveProject { p ->
                    p.copy(
                        audioAssets = p.audioAssets + asset,
                        characters = p.characters.map { ch ->
                            if (ch.id == characterId) {
                                ch.copy(
                                    voiceProfile = voiceProfile.copy(
                                        source = CharacterVoiceSource.TTS_OFFLINE,
                                        voiceAssetId = asset.id,
                                        lastDialogueText = cleanSub
                                    )
                                )
                            } else {
                                ch
                            }
                        }
                    )
                }
                _uiState.update {
                    it.copy(
                        isGeneratingTts = false,
                        selectedAudioId = asset.id,
                        lastGeneratedVoiceAssetId = asset.id,
                        bannerError = null
                    )
                }
                if (addToTimeline) {
                    addVoiceAssetToTimelineAtPlayhead(
                        asset = asset,
                        characterId = character.id,
                        subtitleText = cleanSub
                    )
                } else {
                    showToast("Generated ${character.name} voice (${asset.durationMs}ms trimmed)")
                }
                if (autoPreview) {
                    audioEngine.previewAudioAsset(viewModelScope, asset)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isGeneratingTts = false,
                        bannerError = StudioBannerError(
                            title = "Offline TTS Failed",
                            detail = err.message ?: "Android built-in Text-to-Speech could not generate audio. Make sure an offline voice data pack is installed in Android Settings."
                        )
                    )
                }
            }
        }
    }

    fun addVoiceAssetToTimelineAtPlayhead(
        asset: AudioAsset,
        characterId: String?,
        subtitleText: String? = null
    ) {
        val state = _uiState.value
        val project = state.activeProject ?: return
        val resolvedChar = characterId?.let { cid -> project.characters.firstOrNull { it.id == cid } }
            ?: asset.assignedCharacterId?.let { cid -> project.characters.firstOrNull { it.id == cid } }
        val startSec = state.playbackTimeSec.coerceAtLeast(0f)
        val clipDuration = asset.effectiveDurationSec.coerceAtLeast(0.4f)
        val caption = (subtitleText ?: asset.generatedDialogueText)?.trim().orEmpty()

        val dialogueEvent = TimelineEvent(
            trackType = TrackType.DIALOGUE,
            label = if (resolvedChar != null) "${resolvedChar.name}: ${asset.displayName}" else asset.displayName,
            startTimeSec = startSec,
            durationSec = clipDuration,
            characterName = resolvedChar?.name,
            audioFileName = asset.fileName,
            volume = asset.volume
        )

        val extraEvents = mutableListOf(dialogueEvent)

        if (resolvedChar != null) {
            extraEvents += TimelineEvent(
                trackType = TrackType.CHARACTER,
                label = "${resolvedChar.name} · Talk",
                startTimeSec = startSec,
                durationSec = clipDuration,
                characterName = resolvedChar.name,
                animation = AnimationState.TALK,
                expression = resolvedChar.expression
            )
        }

        if (caption.isNotBlank()) {
            extraEvents += TimelineEvent(
                trackType = TrackType.SUBTITLE,
                label = if (resolvedChar != null) "${resolvedChar.name}: $caption" else caption,
                startTimeSec = startSec,
                durationSec = clipDuration,
                characterName = resolvedChar?.name,
                subtitleText = caption
            )
        }

        updateActiveProject { p ->
            p.copy(
                timelineEvents = (p.timelineEvents + extraEvents).sortedBy { it.startTimeSec }
            )
        }
        _uiState.update { it.copy(selectedEventId = dialogueEvent.id) }
        val ownerLabel = resolvedChar?.name ?: "Voice"
        showToast("Added $ownerLabel voice clip to timeline at ${"%.1f".format(startSec)}s")
    }

    fun toggleVoiceRecording() {
        if (_uiState.value.isRecordingAudio) {
            audioEngine.stopVoiceRecording()
            _uiState.update { it.copy(isRecordingAudio = false, recordingMicLevel = 0f) }
        } else {
            pausePlayback()
            _uiState.update { it.copy(isRecordingAudio = true) }
            audioEngine.startVoiceRecording(
                scope = viewModelScope,
                onLevel = { lvl -> _uiState.update { it.copy(recordingMicLevel = lvl) } },
                onComplete = { res ->
                    _uiState.update { it.copy(isRecordingAudio = false, recordingMicLevel = 0f) }
                    res.onSuccess { asset ->
                        updateActiveProject { p -> p.copy(audioAssets = p.audioAssets + asset) }
                        _uiState.update { it.copy(selectedAudioId = asset.id, bannerError = null) }
                        showToast("Recorded '${asset.fileName}' (${"%.1f".format(asset.durationSec)}s)")
                    }.onFailure { err ->
                        _uiState.update {
                            it.copy(
                                bannerError = StudioBannerError(
                                    title = "Voice Recording Failed",
                                    detail = err.message ?: "Microphone is unavailable or in use by another app."
                                )
                            )
                        }
                    }
                }
            )
        }
    }

    fun previewAudioAsset(asset: AudioAsset) {
        audioEngine.previewAudioAsset(viewModelScope, asset)
    }

    fun stopAudioPreview() {
        audioEngine.stopPlayback()
    }

    fun updateAudioAsset(updated: AudioAsset) {
        updateActiveProject { p ->
            p.copy(audioAssets = p.audioAssets.map { if (it.id == updated.id) updated else it })
        }
    }

    fun deleteAudioAsset(assetId: String) {
        updateActiveProject { p ->
            p.copy(
                audioAssets = p.audioAssets.filterNot { it.id == assetId },
                characters = p.characters.map { ch ->
                    if (ch.voiceProfile.voiceAssetId == assetId) {
                        ch.copy(voiceProfile = ch.voiceProfile.copy(voiceAssetId = null))
                    } else {
                        ch
                    }
                }
            )
        }
        _uiState.update { it.copy(selectedAudioId = null) }
        showToast("Removed audio clip")
    }

    fun updateLipSyncSettings(settings: LipSyncSettings) {
        updateActiveProject(recordUndo = false) { it.copy(lipSyncSettings = settings) }
    }

    fun updateAudioMixSettings(settings: StoryAudioMixSettings) {
        updateActiveProject(recordUndo = false) { it.copy(audioMixSettings = settings) }
    }

    fun addSpotSfxEvent(preset: ProceduralSfxPreset) {
        val state = _uiState.value
        val start = state.playbackTimeSec.coerceAtLeast(0f)
        val ev = TimelineEvent(
            trackType = TrackType.SFX,
            label = "SFX: ${preset.displayName}",
            startTimeSec = start,
            durationSec = preset.defaultDurationSec,
            sfxPreset = preset.name,
            volume = preset.defaultVolume
        )
        updateActiveProject { p ->
            p.copy(timelineEvents = (p.timelineEvents + ev).sortedBy { it.startTimeSec })
        }
        showToast("Added [SFX: ${preset.displayName}] at ${"%.1f".format(start)}s")
    }

    // --- Subtitles & Studio Settings ---

    fun updateSubtitleStyle(style: SubtitleStyle) {
        updateActiveProject(recordUndo = false) { it.copy(subtitleStyle = style) }
    }

    fun setPreviewQuality(quality: PreviewQuality) {
        updateActiveProject(recordUndo = false) { it.copy(previewQuality = quality) }
    }

    fun toggleShadows() {
        updateActiveProject(recordUndo = false) { it.copy(shadowsEnabled = !it.shadowsEnabled) }
    }

    // --- Real MP4 Video Export ---

    fun updateExportSettings(settings: ExportSettings) {
        updateActiveProject(recordUndo = false) { it.copy(exportSettings = settings) }
    }

    fun startVideoExport() {
        val project = _uiState.value.activeProject ?: return
        if (_uiState.value.isExporting) return
        pausePlayback()
        _uiState.update {
            it.copy(
                isExporting = true,
                exportProgress = ExportProgress(0.01f, "Checking storage & initializing encoders…"),
                lastExportResult = null,
                exportError = null
            )
        }
        exportJob = viewModelScope.launch {
            val res = videoExporter.exportToMp4(
                project = project,
                settings = project.exportSettings,
                onProgress = { prog -> _uiState.update { it.copy(exportProgress = prog) } }
            )
            res.onSuccess { info ->
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        lastExportResult = info,
                        exportProgress = ExportProgress(1f, "Export complete!", info.fps, info.fps),
                        exportError = null
                    )
                }
                showToast("MP4 exported (${info.width}×${info.height})")
            }.onFailure { err ->
                val settings = project.exportSettings
                val failureState = when {
                    err is kotlinx.coroutines.CancellationException -> ExportFailureState(
                        title = "Export Cancelled",
                        detail = "Video export was cancelled before completion.",
                        canFallbackTo1080p = false,
                        canRetry = true
                    )
                    err is ExportFailureException && err.kind == ExportFailureKind.INSUFFICIENT_STORAGE -> ExportFailureState(
                        title = "Not Enough Storage Space",
                        detail = err.message,
                        canFallbackTo1080p = settings.resolution.qualityTier.ordinal > VideoQualityTier.FHD_1080P.ordinal,
                        canRetry = true
                    )
                    err is ExportFailureException && err.kind == ExportFailureKind.CODEC_UNSUPPORTED -> ExportFailureState(
                        title = "Resolution Unsupported on This Device",
                        detail = err.message,
                        canFallbackTo1080p = settings.resolution.qualityTier != VideoQualityTier.FHD_1080P &&
                            settings.resolution.qualityTier != VideoQualityTier.HD_720P || settings.fps > 30,
                        canRetry = true
                    )
                    else -> ExportFailureState(
                        title = "Video Export Interrupted",
                        detail = err.message ?: "An unexpected encoder error occurred while rendering MP4. Try lowering resolution or FPS.",
                        canFallbackTo1080p = settings.resolution.qualityTier.ordinal > VideoQualityTier.FHD_1080P.ordinal || settings.fps > 30,
                        canRetry = true
                    )
                }
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportError = failureState
                    )
                }
            }
        }
    }

    fun fallbackTo1080pAndRetryExport() {
        val project = _uiState.value.activeProject ?: return
        val current = project.exportSettings
        val safeRes = ResolutionPreset.forAspectAndTier(current.resolution.aspectLabel, VideoQualityTier.FHD_1080P)
        updateExportSettings(
            current.copy(
                resolution = safeRes,
                fps = 30,
                videoBitrateMbps = VideoQualityTier.FHD_1080P.recommendedBitrateMbps
            )
        )
        startVideoExport()
    }

    fun clearExportError() {
        _uiState.update { it.copy(exportError = null) }
    }

    fun cancelVideoExport() {
        exportJob?.cancel()
        exportJob = null
        _uiState.update {
            it.copy(
                isExporting = false,
                exportProgress = null,
                exportError = ExportFailureState(
                    title = "Export Cancelled",
                    detail = "Video export was cancelled by user.",
                    canFallbackTo1080p = false,
                    canRetry = true
                )
            )
        }
    }

    fun saveLastExportToGallery() {
        val file = _uiState.value.lastExportResult?.outputFile ?: return
        viewModelScope.launch {
            videoExporter.saveVideoToGallery(file)
                .onSuccess { msg ->
                    _uiState.update { it.copy(bannerError = null) }
                    showToast(msg)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            bannerError = StudioBannerError(
                                title = "Could Not Save to Gallery",
                                detail = err.message ?: "Unable to write video to Movies/3DStoryStudio. You can retry or use Share MP4.",
                                retryAction = StudioRetryAction.SAVE_GALLERY
                            )
                        )
                    }
                }
        }
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _uiState.update { it.copy(toastMessage = message) }
        toastJob = viewModelScope.launch {
            delay(2800L)
            _uiState.update { it.copy(toastMessage = null) }
        }
    }

    override fun onCleared() {
        super.onCleared()
        scriptCompileJob?.cancel()
        playbackJob?.cancel()
        audioEngine.stopPlayback()
        audioEngine.stopVoiceRecording()
        audioEngine.clearPcmCache()
        audioEngine.releaseTts()
    }
}
