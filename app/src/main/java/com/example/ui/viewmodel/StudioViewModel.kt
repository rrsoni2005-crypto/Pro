package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.ProCutContainer
import com.example.data.repository.ProjectSummary
import com.example.data.settings.AppSettings
import com.example.domain.engine.HistoryManager
import com.example.domain.engine.TimelineEngine
import com.example.domain.model.CanvasAspectRatio
import com.example.domain.model.ClipType
import com.example.domain.model.ColorAdjustments
import com.example.domain.model.CropPreset
import com.example.domain.model.DeviceExportCapabilities
import com.example.domain.model.EasingType
import com.example.domain.model.ExportCodec
import com.example.domain.model.ExportResolution
import com.example.domain.model.ExportSettings
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.MediaAssetMetadata
import com.example.domain.model.PreviewQuality
import com.example.domain.model.Project
import com.example.domain.model.TextProperties
import com.example.domain.model.TimelineClip
import com.example.domain.model.TrackType
import com.example.domain.model.Transform2D
import com.example.domain.model.TransitionSpec
import com.example.engine.ExportForegroundWorker
import com.example.engine.ExportUiState
import com.example.ui.theme.StudioThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class UndoRedoStatus(
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val undoLabel: String? = null,
    val redoLabel: String? = null
)

@UnstableApi
class StudioViewModel(application: Application) : AndroidViewModel(application) {

    val container = ProCutContainer.get(application)
    private val projectRepo = container.projectRepository
    private val settingsRepo = container.settingsRepository
    private val mediaInspector = container.mediaInspector
    val thumbnailCache = container.thumbnailCache
    private val waveformExtractor = container.waveformExtractor
    private val previewController = container.previewController
    private val exportEngine = container.exportEngine

    private val historyManager = HistoryManager<Project>(maxHistorySize = 50)
    private var autosaveJob: Job? = null

    val recentProjects: StateFlow<List<ProjectSummary>> = projectRepo.recentProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingAutosave: StateFlow<ProjectSummary?> = projectRepo.pendingAutosaveRecovery
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val appSettings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val _currentProject = MutableStateFlow<Project?>(null)
    val currentProject: StateFlow<Project?> = _currentProject.asStateFlow()

    private val _selectedClipId = MutableStateFlow<String?>(null)
    val selectedClipId: StateFlow<String?> = _selectedClipId.asStateFlow()

    private val _undoRedoStatus = MutableStateFlow(UndoRedoStatus())
    val undoRedoStatus: StateFlow<UndoRedoStatus> = _undoRedoStatus.asStateFlow()

    private val _timelineZoom = MutableStateFlow(1.0f)
    val timelineZoom: StateFlow<Float> = _timelineZoom.asStateFlow()

    private val _inspectedMedia = MutableStateFlow<List<MediaAssetMetadata>>(emptyList())
    val inspectedMedia: StateFlow<List<MediaAssetMetadata>> = _inspectedMedia.asStateFlow()

    private val _isInspectingMedia = MutableStateFlow(false)
    val isInspectingMedia: StateFlow<Boolean> = _isInspectingMedia.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _capabilities = MutableStateFlow(container.capabilitiesDetector.detect())
    val capabilities: StateFlow<DeviceExportCapabilities> = _capabilities.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(thumbnailCache.calculateCacheSizeBytes())
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    val playerFlow: StateFlow<Player?> = previewController.playerFlow
    val isPlaying: StateFlow<Boolean> = previewController.isPlaying
    val playheadMs: StateFlow<Long> = previewController.currentPositionMs
    val totalDurationMs: StateFlow<Long> = previewController.totalDurationMs
    val previewError: StateFlow<String?> = previewController.previewError
    val exportState: StateFlow<ExportUiState> = exportEngine.exportState

    val selectedClip: StateFlow<TimelineClip?> = combine(_currentProject, _selectedClipId) { proj, id ->
        if (proj == null || id == null) null else TimelineEngine.findClip(proj, id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(msg: String) {
        _statusMessage.value = msg
    }

    // --- Project Management ---

    suspend fun createNewProject(
        name: String,
        aspectRatio: CanvasAspectRatio,
        customWidth: Int?,
        customHeight: Int?,
        frameRate: Int
    ): Project {
        val settings = appSettings.value
        val defaultExport = ExportSettings(
            resolution = settings.defaultExportResolution,
            fps = frameRate,
            codec = settings.defaultExportCodec
        )
        val project = TimelineEngine.createNewProject(
            name = name,
            aspectRatio = aspectRatio,
            customWidth = customWidth,
            customHeight = customHeight,
            frameRate = frameRate,
            defaultExportSettings = defaultExport
        )
        historyManager.clear()
        syncHistoryStatus()
        projectRepo.saveProject(project, clearAutosave = true)
        loadProjectIntoWorkspace(project)
        return project
    }

    suspend fun openProject(projectId: String): Project? {
        val loaded = projectRepo.loadProject(projectId, preferAutosave = false) ?: return null
        val validated = validateMissingSources(loaded)
        historyManager.clear()
        syncHistoryStatus()
        loadProjectIntoWorkspace(validated)
        return validated
    }

    suspend fun recoverAutosave(projectId: String): Project? {
        val recovered = projectRepo.recoverAutosave(projectId) ?: return null
        val validated = validateMissingSources(recovered)
        historyManager.clear()
        syncHistoryStatus()
        loadProjectIntoWorkspace(validated)
        return validated
    }

    fun discardAutosave(projectId: String) {
        viewModelScope.launch { projectRepo.discardAutosave(projectId) }
    }

    fun renameProject(projectId: String, newName: String) {
        viewModelScope.launch {
            if (projectRepo.renameProject(projectId, newName)) {
                _currentProject.value?.let { cur ->
                    if (cur.id == projectId) {
                        _currentProject.value = cur.copy(name = newName.trim())
                    }
                }
            }
        }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            val dup = projectRepo.duplicateProject(projectId)
            if (dup != null) showMessage("Duplicated as \"${dup.name}\"")
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            projectRepo.deleteProject(projectId)
            if (_currentProject.value?.id == projectId) {
                previewController.release()
                _currentProject.value = null
            }
        }
    }

    fun saveCurrentProject() {
        val project = _currentProject.value ?: return
        viewModelScope.launch {
            val updatedThumb = generateCoverIfNeeded(project)
            projectRepo.saveProject(updatedThumb, clearAutosave = true)
            _currentProject.value = updatedThumb
            showMessage("Project saved")
        }
    }

    private suspend fun generateCoverIfNeeded(project: Project): Project {
        val firstVisual = project.tracks
            .flatMap { it.clips }
            .firstOrNull { (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE) && it.sourceUri.isNotBlank() && !it.isMissingSource }
            ?: return project
        val path = thumbnailCache.saveProjectCoverThumbnail(project.id, firstVisual.sourceUri, firstVisual.type)
        return if (path != null) project.copy(thumbnailPath = path) else project
    }

    private fun loadProjectIntoWorkspace(project: Project) {
        _currentProject.value = project
        _selectedClipId.value = null
        previewController.seekTo(0L)
        previewController.updateComposition(project, appSettings.value.previewQuality)
    }

    private fun validateMissingSources(project: Project): Project {
        var missingCount = 0
        val updatedTracks = project.tracks.map { track ->
            track.copy(
                clips = track.clips.map { clip ->
                    if (clip.sourceUri.isNotBlank() && !mediaInspector.isUriAccessible(clip.sourceUri)) {
                        missingCount++
                        clip.copy(isMissingSource = true)
                    } else {
                        clip.copy(isMissingSource = false)
                    }
                }
            )
        }
        if (missingCount > 0) {
            showMessage("$missingCount source media file(s) missing or moved.")
        }
        return project.copy(tracks = updatedTracks)
    }

    // --- Media Inspection & Import ---

    fun inspectMediaUris(uris: List<Uri>, expectedType: ClipType?) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isInspectingMedia.value = true
            val list = uris.map { uri -> mediaInspector.inspect(uri, expectedType) }
            _inspectedMedia.value = list
            _isInspectingMedia.value = false
            val unsupported = list.count { !it.isSupported }
            if (unsupported > 0) {
                showMessage("$unsupported file(s) had an unsupported format.")
            }
        }
    }

    fun clearInspectedMedia() {
        _inspectedMedia.value = emptyList()
    }

    fun addAssetsToTimeline(assets: List<MediaAssetMetadata>, asOverlay: Boolean = false) {
        val valid = assets.filter { it.isSupported }
        if (valid.isEmpty()) return

        viewModelScope.launch {
            var proj = _currentProject.value ?: return@launch
            val before = proj
            for (asset in valid) {
                val clipType = if (asOverlay && asset.clipType == ClipType.IMAGE) ClipType.OVERLAY else asset.clipType
                val waveforms = if (clipType == ClipType.AUDIO || clipType == ClipType.VIDEO) {
                    waveformExtractor.extractWaveform(asset.uri, targetBars = 64)
                } else {
                    emptyList()
                }
                val newClip = TimelineClip(
                    trackId = "",
                    type = clipType,
                    startTimeMs = 0L,
                    durationMs = asset.durationMs.coerceAtLeast(1000L),
                    sourceUri = asset.uri,
                    sourceDisplayName = asset.displayName,
                    sourceDurationMs = asset.durationMs.coerceAtLeast(1000L),
                    sourceWidth = asset.width,
                    sourceHeight = asset.height,
                    sourceFrameRate = asset.frameRate,
                    sourceSizeBytes = asset.sizeBytes,
                    trimStartMs = 0L,
                    trimEndMs = asset.durationMs.coerceAtLeast(1000L),
                    waveformPeaks = waveforms
                )
                proj = TimelineEngine.addClip(
                    project = proj,
                    clip = newClip,
                    atTimeMs = if (clipType == ClipType.VIDEO || clipType == ClipType.IMAGE) null else playheadMs.value
                )
            }
            commitProjectMutation(before, proj, "Add media")
            val withCover = generateCoverIfNeeded(proj)
            _currentProject.value = withCover
            projectRepo.saveProject(withCover, clearAutosave = false)
            _cacheSizeBytes.value = thumbnailCache.calculateCacheSizeBytes()
        }
    }

    fun addOrUpdateTextClip(clipId: String?, props: TextProperties, startMs: Long?, durationMs: Long?) {
        val proj = _currentProject.value ?: return
        if (clipId == null) {
            val dur = (durationMs ?: 3000L).coerceAtLeast(TimelineEngine.MIN_CLIP_DURATION_MS)
            val newClip = TimelineClip(
                trackId = "",
                type = ClipType.TEXT,
                startTimeMs = startMs ?: playheadMs.value,
                durationMs = dur,
                sourceDisplayName = props.text.take(24).ifBlank { "Text" },
                textProperties = props
            )
            val updated = TimelineEngine.addClip(proj, newClip, atTimeMs = startMs ?: playheadMs.value)
            commitProjectMutation(proj, updated, "Add text")
        } else {
            val updated = TimelineEngine.updateClip(proj, clipId) { existing ->
                val newStart = startMs ?: existing.startTimeMs
                val newDur = (durationMs ?: existing.durationMs).coerceAtLeast(TimelineEngine.MIN_CLIP_DURATION_MS)
                existing.copy(
                    startTimeMs = newStart,
                    durationMs = newDur,
                    sourceDisplayName = props.text.take(24).ifBlank { "Text" },
                    textProperties = props
                )
            }
            commitProjectMutation(proj, updated, "Edit text")
        }
    }

    // --- Editing Operations ---

    fun selectClip(clipId: String?) {
        _selectedClipId.value = clipId
    }

    fun setTimelineZoom(zoom: Float) {
        _timelineZoom.value = zoom.coerceIn(0.4f, 4.0f)
    }

    fun trimClipStart(clipId: String, newStartMs: Long) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.trimClipStart(proj, clipId, newStartMs)
        commitProjectMutation(proj, updated, "Trim start")
    }

    fun trimClipEnd(clipId: String, newDurationMs: Long) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.trimClipEnd(proj, clipId, newDurationMs)
        commitProjectMutation(proj, updated, "Trim end")
    }

    fun splitSelectedClipAtPlayhead() {
        val proj = _currentProject.value ?: return
        val targetId = _selectedClipId.value
            ?: TimelineEngine.activeClipsAt(proj, playheadMs.value).firstOrNull()?.id
            ?: return
        val updated = TimelineEngine.splitClipAtPlayhead(proj, targetId, playheadMs.value)
        if (updated == proj) {
            showMessage("Move playhead inside a clip to split")
        } else {
            commitProjectMutation(proj, updated, "Split clip")
        }
    }

    fun moveClip(clipId: String, targetTrackId: String?, requestedStartMs: Long) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.moveClip(
            project = proj,
            clipId = clipId,
            targetTrackId = targetTrackId,
            requestedStartMs = requestedStartMs,
            playheadMs = playheadMs.value,
            snapEnabled = appSettings.value.snapToClipsEnabled
        )
        commitProjectMutation(proj, updated, "Move clip")
    }

    fun duplicateSelectedClip() {
        val proj = _currentProject.value ?: return
        val clipId = _selectedClipId.value ?: return
        val updated = TimelineEngine.duplicateClip(proj, clipId)
        commitProjectMutation(proj, updated, "Duplicate clip")
    }

    fun deleteSelectedClip(ripple: Boolean) {
        val proj = _currentProject.value ?: return
        val clipId = _selectedClipId.value ?: return
        val updated = TimelineEngine.deleteClip(proj, clipId, rippleDelete = ripple)
        _selectedClipId.value = null
        commitProjectMutation(proj, updated, if (ripple) "Ripple delete" else "Delete clip")
    }

    fun setClipSpeed(clipId: String, speed: Float) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.setClipSpeed(proj, clipId, speed)
        commitProjectMutation(proj, updated, "Speed ${speed}x")
    }

    fun setClipCrop(clipId: String, preset: CropPreset, left: Float, top: Float, right: Float, bottom: Float) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.updateClip(proj, clipId) {
            it.copy(
                cropPreset = preset,
                cropLeft = left.coerceIn(0f, 0.9f),
                cropTop = top.coerceIn(0f, 0.9f),
                cropRight = right.coerceIn(left + 0.05f, 1f),
                cropBottom = bottom.coerceIn(top + 0.05f, 1f)
            )
        }
        commitProjectMutation(proj, updated, "Crop clip")
    }

    fun rotateClip(clipId: String, degreesDelta: Float = 90f, exactDegrees: Float? = null) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.updateClip(proj, clipId) {
            val next = exactDegrees ?: ((it.rotationDegrees + degreesDelta) % 360f)
            it.copy(rotationDegrees = if (next < 0f) next + 360f else next)
        }
        commitProjectMutation(proj, updated, "Rotate clip")
    }

    fun flipClipHorizontal(clipId: String) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.updateClip(proj, clipId) {
            it.copy(flipHorizontal = !it.flipHorizontal)
        }
        commitProjectMutation(proj, updated, "Flip horizontal")
    }

    fun flipClipVertical(clipId: String) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.updateClip(proj, clipId) {
            it.copy(flipVertical = !it.flipVertical)
        }
        commitProjectMutation(proj, updated, "Flip vertical")
    }

    fun updateAudioSettings(clipId: String, volume: Float, isMuted: Boolean, fadeInMs: Long, fadeOutMs: Long) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.updateClip(proj, clipId) {
            it.copy(
                volume = volume.coerceIn(0f, 2f),
                isMuted = isMuted,
                fadeInMs = fadeInMs.coerceIn(0L, it.durationMs / 2L),
                fadeOutMs = fadeOutMs.coerceIn(0L, it.durationMs / 2L)
            )
        }
        commitProjectMutation(proj, updated, "Audio mix")
    }

    fun updateColorAdjustments(clipId: String, adjustments: ColorAdjustments) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.updateClip(proj, clipId) {
            it.copy(colorAdjustments = adjustments)
        }
        commitProjectMutation(proj, updated, "Color grading")
    }

    fun updateTransition(clipId: String, transitionSpec: TransitionSpec) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.updateClip(proj, clipId) {
            it.copy(transitionIn = transitionSpec)
        }
        commitProjectMutation(proj, updated, "Transition ${transitionSpec.type.label}")
    }

    fun updateTransform2D(clipId: String, transform: Transform2D) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.updateClip(proj, clipId) {
            it.copy(transform = transform)
        }
        commitProjectMutation(proj, updated, "Transform overlay")
    }

    fun addOrUpdateKeyframe(
        clipId: String,
        timeOffsetMs: Long,
        property: KeyframeProperty,
        value: Float,
        easing: EasingType = EasingType.EASE_IN_OUT
    ) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.addOrUpdateKeyframe(proj, clipId, timeOffsetMs, property, value, easing)
        commitProjectMutation(proj, updated, "Add keyframe")
    }

    fun deleteKeyframe(clipId: String, keyframeId: String) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.deleteKeyframe(proj, clipId, keyframeId)
        commitProjectMutation(proj, updated, "Delete keyframe")
    }

    fun addTrack(type: TrackType) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.addTrack(proj, type)
        commitProjectMutation(proj, updated, "Add ${type.label} track")
    }

    fun toggleTrackLock(trackId: String) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.toggleTrackLock(proj, trackId)
        commitProjectMutation(proj, updated, "Toggle track lock")
    }

    fun toggleTrackHide(trackId: String) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.toggleTrackHide(proj, trackId)
        commitProjectMutation(proj, updated, "Toggle track visibility")
    }

    fun toggleTrackMute(trackId: String) {
        val proj = _currentProject.value ?: return
        val updated = TimelineEngine.toggleTrackMute(proj, trackId)
        commitProjectMutation(proj, updated, "Toggle track mute")
    }

    fun updateProjectSettings(
        name: String,
        aspectRatio: CanvasAspectRatio,
        customWidth: Int?,
        customHeight: Int?,
        frameRate: Int
    ) {
        val proj = _currentProject.value ?: return
        val (w, h) = if (aspectRatio == CanvasAspectRatio.CUSTOM && customWidth != null && customHeight != null) {
            (customWidth.coerceIn(240, 3840) and 1.inv()) to (customHeight.coerceIn(240, 3840) and 1.inv())
        } else {
            aspectRatio.dimensionsForHeight()
        }
        val updated = proj.copy(
            name = name.ifBlank { proj.name },
            canvasAspectRatio = aspectRatio,
            canvasWidth = w,
            canvasHeight = h,
            frameRate = frameRate,
            exportSettings = proj.exportSettings.copy(fps = frameRate),
            updatedAtMs = System.currentTimeMillis()
        )
        commitProjectMutation(proj, updated, "Project settings")
    }

    // --- Undo / Redo & Autosave ---

    fun undo() {
        val current = _currentProject.value ?: return
        val prev = historyManager.undo(current) ?: return
        applyRestoredState(prev)
    }

    fun redo() {
        val current = _currentProject.value ?: return
        val next = historyManager.redo(current) ?: return
        applyRestoredState(next)
    }

    private fun commitProjectMutation(before: Project, after: Project, label: String) {
        if (before == after) return
        historyManager.record(before, label)
        syncHistoryStatus()
        _currentProject.value = after
        previewController.updateComposition(after, appSettings.value.previewQuality)
        scheduleAutosave(after)
    }

    private fun applyRestoredState(restored: Project) {
        syncHistoryStatus()
        _currentProject.value = restored
        if (_selectedClipId.value != null && TimelineEngine.findClip(restored, _selectedClipId.value!!) == null) {
            _selectedClipId.value = null
        }
        previewController.updateComposition(restored, appSettings.value.previewQuality)
        scheduleAutosave(restored)
    }

    private fun syncHistoryStatus() {
        _undoRedoStatus.value = UndoRedoStatus(
            canUndo = historyManager.canUndo,
            canRedo = historyManager.canRedo,
            undoLabel = historyManager.undoLabel,
            redoLabel = historyManager.redoLabel
        )
    }

    private fun scheduleAutosave(project: Project) {
        if (!appSettings.value.autosaveEnabled) return
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(2500L)
            projectRepo.autosaveDraft(project)
        }
    }

    // --- Playback ---

    fun togglePlayPause() = previewController.togglePlayPause()
    fun pausePreview() = previewController.pause()
    fun seekTo(ms: Long) = previewController.seekTo(ms)
    fun stepForwardFrame() = previewController.stepForwardFrame()
    fun stepBackwardFrame() = previewController.stepBackwardFrame()

    fun refreshPreview() {
        val proj = _currentProject.value ?: return
        previewController.updateComposition(proj, appSettings.value.previewQuality)
    }

    // --- Export ---

    fun updateExportSettings(settings: ExportSettings) {
        val proj = _currentProject.value ?: return
        _currentProject.value = proj.copy(exportSettings = settings)
    }

    fun startExport(settings: ExportSettings) {
        val proj = _currentProject.value ?: return
        previewController.pause()
        val updated = proj.copy(exportSettings = settings)
        _currentProject.value = updated
        viewModelScope.launch { projectRepo.saveProject(updated, clearAutosave = true) }

        exportEngine.startExport(updated, settings)
        val workReq = OneTimeWorkRequestBuilder<ExportForegroundWorker>().build()
        WorkManager.getInstance(getApplication()).enqueueUniqueWork(
            "procut_export_work",
            ExistingWorkPolicy.REPLACE,
            workReq
        )
    }

    fun cancelExport() = exportEngine.cancelExport()
    fun resetExportState() = exportEngine.resetState()

    fun saveExportedToGallery(file: File) {
        viewModelScope.launch {
            exportEngine.saveToGallery(file).onSuccess {
                showMessage("Saved to Movies/ProCutStudio")
            }.onFailure { err ->
                showMessage("Gallery save failed: ${err.localizedMessage}")
            }
        }
    }

    fun createShareIntent(file: File): Intent = exportEngine.createShareIntent(file)

    // --- App Settings & Cache ---

    fun setThemeMode(mode: StudioThemeMode) = viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    fun setPreviewQuality(q: PreviewQuality) = viewModelScope.launch {
        settingsRepo.setPreviewQuality(q)
        _currentProject.value?.let { previewController.updateComposition(it, q) }
    }
    fun setDefaultExportResolution(r: ExportResolution) = viewModelScope.launch { settingsRepo.setDefaultExportResolution(r) }
    fun setDefaultExportFps(fps: Int) = viewModelScope.launch { settingsRepo.setDefaultExportFps(fps) }
    fun setDefaultExportCodec(c: ExportCodec) = viewModelScope.launch { settingsRepo.setDefaultExportCodec(c) }
    fun setAutosaveEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutosaveEnabled(enabled) }
    fun setSnapEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setSnapEnabled(enabled) }

    fun clearThumbnailCache() {
        thumbnailCache.clearCache()
        _cacheSizeBytes.value = thumbnailCache.calculateCacheSizeBytes()
        showMessage("Thumbnail cache cleared")
    }

    fun refreshDiagnostics() {
        _capabilities.value = container.capabilitiesDetector.detect()
        _cacheSizeBytes.value = thumbnailCache.calculateCacheSizeBytes()
    }

    suspend fun exportProjectBackupJson(projectId: String): String? =
        projectRepo.exportBackupJson(projectId)

    fun importProjectBackupJson(raw: String) {
        viewModelScope.launch {
            projectRepo.importBackupJson(raw).onSuccess { imported ->
                showMessage("Imported project \"${imported.name}\"")
            }.onFailure {
                showMessage("Invalid project backup file")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        previewController.release()
    }
}
