package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import com.example.data.settings.AppSettings
import com.example.domain.engine.TimelineEngine
import com.example.domain.model.ClipType
import com.example.domain.model.CropPreset
import com.example.domain.model.EasingType
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.PreviewQuality
import com.example.domain.model.Project
import com.example.domain.model.TimelineClip
import com.example.domain.model.TrackType
import com.example.domain.model.Transform2D
import com.example.media.ThumbnailCacheManager
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioObsidian
import com.example.ui.viewmodel.UndoRedoStatus

private data class EditorActionTool(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color = Color.White,
    val onClick: () -> Unit
)

@UnstableApi
@Composable
fun EditorScreen(
    project: Project,
    selectedClip: TimelineClip?,
    player: Player?,
    isPlaying: Boolean,
    playheadMs: Long,
    totalDurationMs: Long,
    previewError: String?,
    undoRedoStatus: UndoRedoStatus,
    timelineZoom: Float,
    appSettings: AppSettings,
    thumbnailCache: ThumbnailCacheManager,
    onBack: () -> Unit,
    onSaveProject: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenProjectSettings: () -> Unit,
    onOpenExportSettings: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStepBackwardFrame: () -> Unit,
    onStepForwardFrame: () -> Unit,
    onSeek: (Long) -> Unit,
    onZoomChange: (Float) -> Unit,
    onSelectClip: (String?) -> Unit,
    onTrimClipStart: (String, Long) -> Unit,
    onTrimClipEnd: (String, Long) -> Unit,
    onMoveClip: (String, Long) -> Unit,
    onSplitClip: () -> Unit,
    onDuplicateClip: () -> Unit,
    onDeleteClip: (Boolean) -> Unit,
    onAddTrack: (TrackType) -> Unit,
    onToggleTrackLock: (String) -> Unit,
    onToggleTrackHide: (String) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onOpenMediaPicker: (String, Boolean) -> Unit,
    onOpenTextEditor: (String?) -> Unit,
    onOpenAudioEditor: () -> Unit,
    onOpenFilters: (String) -> Unit,
    onOpenTransitions: (String) -> Unit,
    onSetSpeed: (String, Float) -> Unit,
    onSetCrop: (String, CropPreset, Float, Float, Float, Float) -> Unit,
    onRotate: (String, Float, Float?) -> Unit,
    onFlipH: (String) -> Unit,
    onFlipV: (String) -> Unit,
    onUpdateAudio: (String, Float, Boolean, Long, Long) -> Unit,
    onUpdateTransform: (String, Transform2D) -> Unit,
    onAddKeyframe: (String, Long, KeyframeProperty, Float, EasingType) -> Unit,
    onDeleteKeyframe: (String, String) -> Unit,
    onSetPreviewQuality: (PreviewQuality) -> Unit,
    onSetSnapEnabled: (Boolean) -> Unit
) {
    var activeSheet by remember { mutableStateOf<EditorSheetType?>(null) }
    var stageSize by remember { mutableStateOf(IntSize(1, 1)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. TOP TOOLBAR
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    onSaveProject()
                    onBack()
                },
                modifier = Modifier.testTag("editor_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Home")
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            ) {
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${project.canvasWidth}×${project.canvasHeight} • ${project.frameRate}fps",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onUndo,
                enabled = undoRedoStatus.canUndo,
                modifier = Modifier.testTag("undo_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "Undo",
                    tint = if (undoRedoStatus.canUndo) Color.White else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                )
            }

            IconButton(
                onClick = onRedo,
                enabled = undoRedoStatus.canRedo,
                modifier = Modifier.testTag("redo_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Redo,
                    contentDescription = "Redo",
                    tint = if (undoRedoStatus.canRedo) Color.White else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                )
            }

            IconButton(
                onClick = { activeSheet = EditorSheetType.PREVIEW_SETTINGS },
                modifier = Modifier.testTag("preview_settings_button")
            ) {
                Icon(Icons.Default.Tune, contentDescription = "Preview Settings")
            }

            Button(
                onClick = onOpenExportSettings,
                colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioObsidian),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(34.dp)
                    .testTag("editor_export_button")
            ) {
                Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Export", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }

        // 2. VIDEO PREVIEW AREA (aspect-ratio-accurate stage + playback transport)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.42f)
                .background(Color.Black)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            val canvasRatio = (project.canvasWidth.toFloat() / project.canvasHeight.coerceAtLeast(1).toFloat())
                .coerceIn(0.35f, 2.5f)

            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(canvasRatio, matchHeightConstraintsFirst = true)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF06070A))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                    .onSizeChanged { stageSize = it }
                    .let { base ->
                        if (selectedClip != null && (selectedClip.type == ClipType.TEXT || selectedClip.type == ClipType.OVERLAY)) {
                            base.pointerInput(selectedClip.id, stageSize) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val dx = (dragAmount.x / stageSize.width.coerceAtLeast(1)) * 2f
                                    val dy = -(dragAmount.y / stageSize.height.coerceAtLeast(1)) * 2f
                                    val next = selectedClip.transform.copy(
                                        positionX = (selectedClip.transform.positionX + dx).coerceIn(-1f, 1f),
                                        positionY = (selectedClip.transform.positionY + dy).coerceIn(-1f, 1f)
                                    )
                                    onUpdateTransform(selectedClip.id, next)
                                }
                            }
                        } else {
                            base
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (player != null) {
                    PlayerSurface(
                        player = player,
                        surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            Icons.Default.Movie,
                            contentDescription = null,
                            tint = StudioCyan.copy(alpha = 0.6f),
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = previewError ?: "Import a video or image to begin editing",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (previewError != null) StudioCoral else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Preview Resolution Badge
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "${appSettings.previewQuality.maxHeightPx}p",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        color = StudioCyan,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Playback Transport Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = TimelineEngine.formatTimecode(playheadMs, project.frameRate),
                style = MaterialTheme.typography.labelSmall,
                color = StudioCyan,
                modifier = Modifier.testTag("current_timestamp_text")
            )

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = onStepBackwardFrame,
                    modifier = Modifier.size(36.dp).testTag("prev_frame_button")
                ) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous frame")
                }

                Surface(
                    onClick = onTogglePlayPause,
                    shape = CircleShape,
                    color = StudioCyan,
                    modifier = Modifier.size(34.dp).testTag("play_pause_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = StudioObsidian,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onStepForwardFrame,
                    modifier = Modifier.size(36.dp).testTag("next_frame_button")
                ) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next frame")
                }
            }

            Text(
                text = TimelineEngine.formatTimecode(totalDurationMs, project.frameRate),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 3. MULTI-TRACK TIMELINE
        MultiTrackTimeline(
            project = project,
            selectedClipId = selectedClip?.id,
            playheadMs = playheadMs,
            timelineZoom = timelineZoom,
            thumbnailCache = thumbnailCache,
            onZoomChange = onZoomChange,
            onSeek = onSeek,
            onSelectClip = onSelectClip,
            onTrimClipStart = onTrimClipStart,
            onTrimClipEnd = onTrimClipEnd,
            onMoveClip = { clipId, newStart -> onMoveClip(clipId, newStart) },
            onAddTrack = onAddTrack,
            onToggleTrackLock = onToggleTrackLock,
            onToggleTrackHide = onToggleTrackHide,
            onToggleTrackMute = onToggleTrackMute,
            modifier = Modifier.weight(0.42f)
        )

        // 4. CONTEXT-SENSITIVE BOTTOM TOOLBAR
        val tools = remember(selectedClip) {
            buildContextTools(
                selectedClip = selectedClip,
                onOpenMediaPicker = onOpenMediaPicker,
                onOpenTextEditor = onOpenTextEditor,
                onOpenAudioEditor = onOpenAudioEditor,
                onOpenFilters = onOpenFilters,
                onOpenTransitions = onOpenTransitions,
                onOpenProjectSettings = onOpenProjectSettings,
                onSplitClip = onSplitClip,
                onDuplicateClip = onDuplicateClip,
                onDeleteClip = onDeleteClip,
                onOpenSheet = { activeSheet = it }
            )
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
        ) {
            LazyRow(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(tools, key = { it.id }) { tool ->
                    Surface(
                        onClick = tool.onClick,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("tool_${tool.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(tool.icon, contentDescription = tool.label, tint = tool.tint, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(tool.label, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }

    activeSheet?.let { sheet ->
        EditorToolBottomSheet(
            sheetType = sheet,
            clip = selectedClip,
            playheadMs = playheadMs,
            currentPreviewQuality = appSettings.previewQuality,
            snapEnabled = appSettings.snapToClipsEnabled,
            onDismiss = { activeSheet = null },
            onSetSpeed = onSetSpeed,
            onSetCrop = onSetCrop,
            onRotate = onRotate,
            onFlipH = onFlipH,
            onFlipV = onFlipV,
            onUpdateAudio = onUpdateAudio,
            onUpdateTransform = onUpdateTransform,
            onAddKeyframe = onAddKeyframe,
            onDeleteKeyframe = onDeleteKeyframe,
            onSeek = onSeek,
            onSetPreviewQuality = onSetPreviewQuality,
            onSetSnapEnabled = onSetSnapEnabled
        )
    }
}

private fun buildContextTools(
    selectedClip: TimelineClip?,
    onOpenMediaPicker: (String, Boolean) -> Unit,
    onOpenTextEditor: (String?) -> Unit,
    onOpenAudioEditor: () -> Unit,
    onOpenFilters: (String) -> Unit,
    onOpenTransitions: (String) -> Unit,
    onOpenProjectSettings: () -> Unit,
    onSplitClip: () -> Unit,
    onDuplicateClip: () -> Unit,
    onDeleteClip: (Boolean) -> Unit,
    onOpenSheet: (EditorSheetType) -> Unit
): List<EditorActionTool> {
    if (selectedClip == null) {
        return listOf(
            EditorActionTool("import_media", "Add Media", Icons.Default.LibraryAdd, StudioCyan) {
                onOpenMediaPicker("VIDEO", false)
            },
            EditorActionTool("add_text", "Add Text", Icons.Default.TextFields, StudioAmber) {
                onOpenTextEditor(null)
            },
            EditorActionTool("add_overlay", "Overlay", Icons.Default.AddPhotoAlternate, Color(0xFFA78BFA)) {
                onOpenMediaPicker("IMAGE", true)
            },
            EditorActionTool("audio_mix", "Audio", Icons.Default.GraphicEq, Color(0xFF38BDF8)) {
                onOpenAudioEditor()
            },
            EditorActionTool("canvas_ratio", "Canvas", Icons.Default.AspectRatio) {
                onOpenProjectSettings()
            }
        )
    }

    return when (selectedClip.type) {
        ClipType.VIDEO, ClipType.IMAGE -> listOf(
            EditorActionTool("split", "Split", Icons.Default.ContentCut, StudioCyan, onSplitClip),
            EditorActionTool("speed", "Speed", Icons.Default.Speed) { onOpenSheet(EditorSheetType.SPEED) },
            EditorActionTool("volume", "Volume", Icons.Default.VolumeUp) { onOpenSheet(EditorSheetType.VOLUME) },
            EditorActionTool("filters", "Filters", Icons.Default.AutoFixHigh, StudioAmber) { onOpenFilters(selectedClip.id) },
            EditorActionTool("transitions", "Transition", Icons.Default.CompareArrows, StudioCyan) { onOpenTransitions(selectedClip.id) },
            EditorActionTool("crop", "Crop", Icons.Default.Crop) { onOpenSheet(EditorSheetType.CROP) },
            EditorActionTool("rotate", "Rotate/Flip", Icons.Default.RotateRight) { onOpenSheet(EditorSheetType.ROTATE_FLIP) },
            EditorActionTool("keyframes", "Keyframes", Icons.Default.Diamond, StudioAmber) { onOpenSheet(EditorSheetType.KEYFRAMES) },
            EditorActionTool("duplicate", "Duplicate", Icons.Default.ContentCopy, onClick = onDuplicateClip),
            EditorActionTool("delete", "Delete", Icons.Default.Delete, StudioCoral) { onDeleteClip(false) },
            EditorActionTool("ripple_delete", "Ripple Del", Icons.Default.DeleteSweep, StudioCoral) { onDeleteClip(true) }
        )

        ClipType.AUDIO -> listOf(
            EditorActionTool("split", "Split", Icons.Default.ContentCut, StudioCyan, onSplitClip),
            EditorActionTool("audio_workspace", "Mixer", Icons.Default.GraphicEq, StudioAmber, onOpenAudioEditor),
            EditorActionTool("volume", "Vol/Fades", Icons.Default.VolumeUp) { onOpenSheet(EditorSheetType.VOLUME) },
            EditorActionTool("speed", "Speed", Icons.Default.Speed) { onOpenSheet(EditorSheetType.SPEED) },
            EditorActionTool("keyframes", "Keyframes", Icons.Default.Diamond, StudioAmber) { onOpenSheet(EditorSheetType.KEYFRAMES) },
            EditorActionTool("duplicate", "Duplicate", Icons.Default.ContentCopy, onClick = onDuplicateClip),
            EditorActionTool("delete", "Delete", Icons.Default.Delete, StudioCoral) { onDeleteClip(false) },
            EditorActionTool("ripple_delete", "Ripple Del", Icons.Default.DeleteSweep, StudioCoral) { onDeleteClip(true) }
        )

        ClipType.TEXT -> listOf(
            EditorActionTool("edit_text", "Edit Text", Icons.Default.Edit, StudioAmber) { onOpenTextEditor(selectedClip.id) },
            EditorActionTool("split", "Split", Icons.Default.ContentCut, StudioCyan, onSplitClip),
            EditorActionTool("transform", "Transform", Icons.Default.Layers) { onOpenSheet(EditorSheetType.TRANSFORM) },
            EditorActionTool("keyframes", "Keyframes", Icons.Default.Diamond, StudioAmber) { onOpenSheet(EditorSheetType.KEYFRAMES) },
            EditorActionTool("duplicate", "Duplicate", Icons.Default.ContentCopy, onClick = onDuplicateClip),
            EditorActionTool("delete", "Delete", Icons.Default.Delete, StudioCoral) { onDeleteClip(false) }
        )

        ClipType.OVERLAY -> listOf(
            EditorActionTool("transform", "Transform", Icons.Default.Layers, Color(0xFFA78BFA)) { onOpenSheet(EditorSheetType.TRANSFORM) },
            EditorActionTool("crop", "Crop", Icons.Default.Crop) { onOpenSheet(EditorSheetType.CROP) },
            EditorActionTool("rotate", "Rotate/Flip", Icons.Default.RotateRight) { onOpenSheet(EditorSheetType.ROTATE_FLIP) },
            EditorActionTool("split", "Split", Icons.Default.ContentCut, StudioCyan, onSplitClip),
            EditorActionTool("keyframes", "Keyframes", Icons.Default.Diamond, StudioAmber) { onOpenSheet(EditorSheetType.KEYFRAMES) },
            EditorActionTool("duplicate", "Duplicate", Icons.Default.ContentCopy, onClick = onDuplicateClip),
            EditorActionTool("delete", "Delete", Icons.Default.Delete, StudioCoral) { onDeleteClip(false) }
        )
    }
}
