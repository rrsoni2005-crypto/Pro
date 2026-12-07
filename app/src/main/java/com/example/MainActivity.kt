package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.domain.engine.TimelineEngine
import com.example.ui.editor.EditorScreen
import com.example.ui.navigation.AppRoute
import com.example.ui.screens.AppSettingsScreen
import com.example.ui.screens.AudioEditorScreen
import com.example.ui.screens.ExportProgressScreen
import com.example.ui.screens.ExportSettingsScreen
import com.example.ui.screens.FiltersScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MediaPickerScreen
import com.example.ui.screens.NewProjectScreen
import com.example.ui.screens.ProjectSettingsScreen
import com.example.ui.screens.TextEditorScreen
import com.example.ui.screens.TransitionsScreen
import com.example.ui.theme.ProCutStudioTheme
import com.example.ui.viewmodel.StudioViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@UnstableApi
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: StudioViewModel = viewModel()
            val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
            val recentProjects by viewModel.recentProjects.collectAsStateWithLifecycle()
            val pendingAutosave by viewModel.pendingAutosave.collectAsStateWithLifecycle()
            val currentProject by viewModel.currentProject.collectAsStateWithLifecycle()
            val selectedClip by viewModel.selectedClip.collectAsStateWithLifecycle()
            val undoRedoStatus by viewModel.undoRedoStatus.collectAsStateWithLifecycle()
            val timelineZoom by viewModel.timelineZoom.collectAsStateWithLifecycle()
            val inspectedMedia by viewModel.inspectedMedia.collectAsStateWithLifecycle()
            val isInspectingMedia by viewModel.isInspectingMedia.collectAsStateWithLifecycle()
            val player by viewModel.playerFlow.collectAsStateWithLifecycle()
            val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
            val playheadMs by viewModel.playheadMs.collectAsStateWithLifecycle()
            val totalDurationMs by viewModel.totalDurationMs.collectAsStateWithLifecycle()
            val previewError by viewModel.previewError.collectAsStateWithLifecycle()
            val exportState by viewModel.exportState.collectAsStateWithLifecycle()
            val capabilities by viewModel.capabilities.collectAsStateWithLifecycle()
            val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()
            val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

            val navController = rememberNavController()
            val snackbarHostState = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()

            LaunchedEffect(statusMessage) {
                statusMessage?.let { msg ->
                    snackbarHostState.showSnackbar(msg)
                    viewModel.clearStatusMessage()
                }
            }

            ProCutStudioTheme(themeMode = appSettings.themeMode) {
                Scaffold(
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
                ) { _ ->
                    NavHost(
                        navController = navController,
                        startDestination = AppRoute.Home,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable<AppRoute.Home> {
                            HomeScreen(
                                recentProjects = recentProjects,
                                pendingAutosave = pendingAutosave,
                                onNewProjectClick = {
                                    navController.navigate(AppRoute.NewProject())
                                },
                                onQuickImportClick = { mediaType ->
                                    navController.navigate(AppRoute.NewProject(quickImportType = mediaType))
                                },
                                onOpenProject = { id ->
                                    scope.launch {
                                        val proj = viewModel.openProject(id)
                                        if (proj != null) {
                                            withContext(Dispatchers.Main) {
                                                navController.navigate(AppRoute.Editor(proj.id))
                                            }
                                        }
                                    }
                                },
                                onRecoverAutosave = { id ->
                                    scope.launch {
                                        val proj = viewModel.recoverAutosave(id)
                                        if (proj != null) {
                                            withContext(Dispatchers.Main) {
                                                navController.navigate(AppRoute.Editor(proj.id))
                                            }
                                        }
                                    }
                                },
                                onDiscardAutosave = { id -> viewModel.discardAutosave(id) },
                                onRenameProject = { id, name -> viewModel.renameProject(id, name) },
                                onDuplicateProject = { id -> viewModel.duplicateProject(id) },
                                onDeleteProject = { id -> viewModel.deleteProject(id) },
                                onSettingsClick = {
                                    viewModel.refreshDiagnostics()
                                    navController.navigate(AppRoute.AppSettings)
                                }
                            )
                        }

                        composable<AppRoute.NewProject> { backStackEntry ->
                            val args = backStackEntry.toRoute<AppRoute.NewProject>()
                            NewProjectScreen(
                                defaultFps = appSettings.defaultExportFps,
                                quickImportType = args.quickImportType,
                                onBack = { navController.popBackStack() },
                                onCreateProject = { name, ratio, w, h, fps ->
                                    scope.launch {
                                        val proj = viewModel.createNewProject(name, ratio, w, h, fps)
                                        withContext(Dispatchers.Main) {
                                            navController.navigate(AppRoute.Editor(proj.id)) {
                                                popUpTo(AppRoute.Home)
                                            }
                                            if (args.quickImportType != null) {
                                                viewModel.clearInspectedMedia()
                                                navController.navigate(AppRoute.MediaPicker(initialTab = args.quickImportType))
                                            }
                                        }
                                    }
                                }
                            )
                        }

                        composable<AppRoute.MediaPicker> { backStackEntry ->
                            val args = backStackEntry.toRoute<AppRoute.MediaPicker>()
                            MediaPickerScreen(
                                initialTab = args.initialTab,
                                targetAsOverlay = args.targetAsOverlay,
                                inspectedMedia = inspectedMedia,
                                isInspecting = isInspectingMedia,
                                thumbnailCache = viewModel.thumbnailCache,
                                onInspectUris = { uris, clipType ->
                                    viewModel.inspectMediaUris(uris, clipType)
                                },
                                onAddAssetsToTimeline = { assets, asOverlay ->
                                    viewModel.addAssetsToTimeline(assets, asOverlay)
                                    viewModel.clearInspectedMedia()
                                    navController.popBackStack()
                                },
                                onBack = {
                                    viewModel.clearInspectedMedia()
                                    navController.popBackStack()
                                }
                            )
                        }

                        composable<AppRoute.Editor> {
                            val proj = currentProject
                            if (proj == null) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Loading project…")
                                }
                            } else {
                                EditorScreen(
                                    project = proj,
                                    selectedClip = selectedClip,
                                    player = player,
                                    isPlaying = isPlaying,
                                    playheadMs = playheadMs,
                                    totalDurationMs = totalDurationMs,
                                    previewError = previewError,
                                    undoRedoStatus = undoRedoStatus,
                                    timelineZoom = timelineZoom,
                                    appSettings = appSettings,
                                    thumbnailCache = viewModel.thumbnailCache,
                                    onBack = {
                                        viewModel.pausePreview()
                                        navController.popBackStack(AppRoute.Home, inclusive = false)
                                    },
                                    onSaveProject = { viewModel.saveCurrentProject() },
                                    onUndo = { viewModel.undo() },
                                    onRedo = { viewModel.redo() },
                                    onOpenProjectSettings = {
                                        viewModel.pausePreview()
                                        navController.navigate(AppRoute.ProjectSettings)
                                    },
                                    onOpenExportSettings = {
                                        viewModel.pausePreview()
                                        viewModel.refreshDiagnostics()
                                        navController.navigate(AppRoute.ExportSettings)
                                    },
                                    onTogglePlayPause = { viewModel.togglePlayPause() },
                                    onStepBackwardFrame = { viewModel.stepBackwardFrame() },
                                    onStepForwardFrame = { viewModel.stepForwardFrame() },
                                    onSeek = { viewModel.seekTo(it) },
                                    onZoomChange = { viewModel.setTimelineZoom(it) },
                                    onSelectClip = { viewModel.selectClip(it) },
                                    onTrimClipStart = { id, start -> viewModel.trimClipStart(id, start) },
                                    onTrimClipEnd = { id, dur -> viewModel.trimClipEnd(id, dur) },
                                    onMoveClip = { id, start -> viewModel.moveClip(id, null, start) },
                                    onSplitClip = { viewModel.splitSelectedClipAtPlayhead() },
                                    onDuplicateClip = { viewModel.duplicateSelectedClip() },
                                    onDeleteClip = { ripple -> viewModel.deleteSelectedClip(ripple) },
                                    onAddTrack = { viewModel.addTrack(it) },
                                    onToggleTrackLock = { viewModel.toggleTrackLock(it) },
                                    onToggleTrackHide = { viewModel.toggleTrackHide(it) },
                                    onToggleTrackMute = { viewModel.toggleTrackMute(it) },
                                    onOpenMediaPicker = { tab, asOverlay ->
                                        viewModel.pausePreview()
                                        viewModel.clearInspectedMedia()
                                        navController.navigate(AppRoute.MediaPicker(initialTab = tab, targetAsOverlay = asOverlay))
                                    },
                                    onOpenTextEditor = { clipId ->
                                        viewModel.pausePreview()
                                        navController.navigate(AppRoute.TextEditor(clipId))
                                    },
                                    onOpenAudioEditor = {
                                        viewModel.pausePreview()
                                        navController.navigate(AppRoute.AudioEditor)
                                    },
                                    onOpenFilters = { clipId ->
                                        navController.navigate(AppRoute.Filters(clipId))
                                    },
                                    onOpenTransitions = { clipId ->
                                        navController.navigate(AppRoute.Transitions(clipId))
                                    },
                                    onSetSpeed = { id, spd -> viewModel.setClipSpeed(id, spd) },
                                    onSetCrop = { id, preset, l, t, r, b -> viewModel.setClipCrop(id, preset, l, t, r, b) },
                                    onRotate = { id, d, exact -> viewModel.rotateClip(id, d, exact) },
                                    onFlipH = { id -> viewModel.flipClipHorizontal(id) },
                                    onFlipV = { id -> viewModel.flipClipVertical(id) },
                                    onUpdateAudio = { id, v, m, fi, fo -> viewModel.updateAudioSettings(id, v, m, fi, fo) },
                                    onUpdateTransform = { id, t -> viewModel.updateTransform2D(id, t) },
                                    onAddKeyframe = { id, off, prop, v, ease -> viewModel.addOrUpdateKeyframe(id, off, prop, v, ease) },
                                    onDeleteKeyframe = { id, kfId -> viewModel.deleteKeyframe(id, kfId) },
                                    onSetPreviewQuality = { viewModel.setPreviewQuality(it) },
                                    onSetSnapEnabled = { viewModel.setSnapEnabled(it) }
                                )
                            }
                        }

                        composable<AppRoute.TextEditor> { backStackEntry ->
                            val args = backStackEntry.toRoute<AppRoute.TextEditor>()
                            val proj = currentProject
                            val clip = if (proj != null && args.clipId != null) {
                                TimelineEngine.findClip(proj, args.clipId)
                            } else {
                                null
                            }
                            TextEditorScreen(
                                existingClip = clip,
                                defaultStartMs = playheadMs,
                                onBack = { navController.popBackStack() },
                                onSave = { clipId, props, startMs, durMs ->
                                    viewModel.addOrUpdateTextClip(clipId, props, startMs, durMs)
                                },
                                onDelete = { id ->
                                    viewModel.selectClip(id)
                                    viewModel.deleteSelectedClip(ripple = false)
                                }
                            )
                        }

                        composable<AppRoute.AudioEditor> {
                            val proj = currentProject
                            if (proj != null) {
                                AudioEditorScreen(
                                    project = proj,
                                    playheadMs = playheadMs,
                                    onBack = { navController.popBackStack() },
                                    onImportAudio = {
                                        viewModel.clearInspectedMedia()
                                        navController.navigate(AppRoute.MediaPicker(initialTab = "AUDIO"))
                                    },
                                    onUpdateAudio = { id, v, m, fi, fo -> viewModel.updateAudioSettings(id, v, m, fi, fo) },
                                    onMoveClip = { id, start -> viewModel.moveClip(id, null, start) },
                                    onSplitClip = { id ->
                                        viewModel.selectClip(id)
                                        viewModel.splitSelectedClipAtPlayhead()
                                    }
                                )
                            }
                        }

                        composable<AppRoute.Filters> { backStackEntry ->
                            val args = backStackEntry.toRoute<AppRoute.Filters>()
                            val proj = currentProject
                            val clip = proj?.let { TimelineEngine.findClip(it, args.clipId) }
                            if (clip != null) {
                                FiltersScreen(
                                    clip = clip,
                                    player = player,
                                    onBack = { navController.popBackStack() },
                                    onApply = { adj -> viewModel.updateColorAdjustments(clip.id, adj) }
                                )
                            }
                        }

                        composable<AppRoute.Transitions> { backStackEntry ->
                            val args = backStackEntry.toRoute<AppRoute.Transitions>()
                            val proj = currentProject
                            val clip = proj?.let { TimelineEngine.findClip(it, args.clipId) }
                            if (clip != null) {
                                TransitionsScreen(
                                    clip = clip,
                                    onBack = { navController.popBackStack() },
                                    onApply = { spec -> viewModel.updateTransition(clip.id, spec) }
                                )
                            }
                        }

                        composable<AppRoute.ExportSettings> {
                            val proj = currentProject
                            if (proj != null) {
                                ExportSettingsScreen(
                                    project = proj,
                                    capabilities = capabilities,
                                    onBack = { navController.popBackStack() },
                                    onStartExport = { settings ->
                                        viewModel.startExport(settings)
                                        navController.navigate(AppRoute.ExportProgress)
                                    }
                                )
                            }
                        }

                        composable<AppRoute.ExportProgress> {
                            ExportProgressScreen(
                                exportState = exportState,
                                onCancelExport = { viewModel.cancelExport() },
                                onSaveToGallery = { file -> viewModel.saveExportedToGallery(file) },
                                onCreateShareIntent = { file -> viewModel.createShareIntent(file) },
                                onDone = {
                                    viewModel.resetExportState()
                                    val poppedToEditor = navController.popBackStack(AppRoute.ExportSettings, inclusive = true)
                                    if (!poppedToEditor) navController.popBackStack()
                                }
                            )
                        }

                        composable<AppRoute.ProjectSettings> {
                            val proj = currentProject
                            if (proj != null) {
                                ProjectSettingsScreen(
                                    project = proj,
                                    onBack = { navController.popBackStack() },
                                    onSaveProjectSettings = { name, ratio, w, h, fps ->
                                        viewModel.updateProjectSettings(name, ratio, w, h, fps)
                                    },
                                    onExportBackupJson = { id -> viewModel.exportProjectBackupJson(id) }
                                )
                            }
                        }

                        composable<AppRoute.AppSettings> {
                            AppSettingsScreen(
                                settings = appSettings,
                                capabilities = capabilities,
                                cacheSizeBytes = cacheSizeBytes,
                                onBack = { navController.popBackStack() },
                                onSetThemeMode = { viewModel.setThemeMode(it) },
                                onSetPreviewQuality = { viewModel.setPreviewQuality(it) },
                                onSetDefaultRes = { viewModel.setDefaultExportResolution(it) },
                                onSetDefaultFps = { viewModel.setDefaultExportFps(it) },
                                onSetDefaultCodec = { viewModel.setDefaultExportCodec(it) },
                                onSetAutosave = { viewModel.setAutosaveEnabled(it) },
                                onSetSnap = { viewModel.setSnapEnabled(it) },
                                onClearCache = { viewModel.clearThumbnailCache() },
                                onImportBackupJson = { raw -> viewModel.importProjectBackupJson(raw) }
                            )
                        }
                    }
                }
            }
        }
    }
}
