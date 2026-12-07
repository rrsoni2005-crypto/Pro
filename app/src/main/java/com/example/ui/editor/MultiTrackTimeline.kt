package com.example.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.engine.TimelineEngine
import com.example.domain.model.ClipType
import com.example.domain.model.Project
import com.example.domain.model.TimelineClip
import com.example.domain.model.TimelineTrack
import com.example.domain.model.TrackType
import com.example.domain.model.TransitionType
import com.example.media.ThumbnailCacheManager
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.TrackAudioAccent
import com.example.ui.theme.TrackAudioColor
import com.example.ui.theme.TrackImageAccent
import com.example.ui.theme.TrackImageColor
import com.example.ui.theme.TrackOverlayAccent
import com.example.ui.theme.TrackOverlayColor
import com.example.ui.theme.TrackTextAccent
import com.example.ui.theme.TrackTextColor
import com.example.ui.theme.TrackVideoAccent
import com.example.ui.theme.TrackVideoColor
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
fun MultiTrackTimeline(
    project: Project,
    selectedClipId: String?,
    playheadMs: Long,
    timelineZoom: Float,
    thumbnailCache: ThumbnailCacheManager,
    onZoomChange: (Float) -> Unit,
    onSeek: (Long) -> Unit,
    onSelectClip: (String?) -> Unit,
    onTrimClipStart: (String, Long) -> Unit,
    onTrimClipEnd: (String, Long) -> Unit,
    onMoveClip: (String, Long) -> Unit,
    onAddTrack: (TrackType) -> Unit,
    onToggleTrackLock: (String) -> Unit,
    onToggleTrackHide: (String) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val pixelsPerSecond = 64f * timelineZoom.coerceIn(0.4f, 4.0f)
    val pxPerMs = with(density) { (pixelsPerSecond.dp.toPx()) / 1000f }
    val dpPerMs = pixelsPerSecond / 1000f

    val totalDurationMs = maxOf(TimelineEngine.totalDurationMs(project) + 8_000L, 20_000L)
    val timelineWidthDp = (totalDurationMs * dpPerMs).dp
    val headerWidthDp = 82.dp

    val horizontalScrollState = rememberScrollState()
    val verticalScrollState = rememberScrollState()
    var addTrackMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        // Timeline top control bar: Zoom & Add Track
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    Surface(
                        onClick = { addTrackMenuOpen = true },
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.testTag("add_track_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add Track", tint = StudioCyan, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Track", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                        }
                    }
                    DropdownMenu(expanded = addTrackMenuOpen, onDismissRequest = { addTrackMenuOpen = false }) {
                        TrackType.entries.forEach { type ->
                            DropdownMenuItem(
                                text = { Text("Add ${type.label} Track") },
                                onClick = {
                                    addTrackMenuOpen = false
                                    onAddTrack(type)
                                }
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onZoomChange((timelineZoom - 0.25f).coerceAtLeast(0.4f)) },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out timeline", modifier = Modifier.size(16.dp))
                }
                Text(
                    text = "${(timelineZoom * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = { onZoomChange((timelineZoom + 0.25f).coerceAtMost(4.0f)) },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in timeline", modifier = Modifier.size(16.dp))
                }
            }
        }

        // Ruler + Track Stack
        Row(modifier = Modifier.fillMaxSize()) {
            // Left Sticky Track Headers Column
            Column(
                modifier = Modifier
                    .width(headerWidthDp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .verticalScroll(verticalScrollState)
            ) {
                // Spacer matching ruler height
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Text("TRACKS", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                project.tracks.forEach { track ->
                    TrackHeaderCell(
                        track = track,
                        onToggleLock = { onToggleTrackLock(track.id) },
                        onToggleHide = { onToggleTrackHide(track.id) },
                        onToggleMute = { onToggleTrackMute(track.id) }
                    )
                }
            }

            // Right Scrollable Timeline Canvas + Tracks + Playhead Overlay
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(horizontalScrollState)
            ) {
                Column(
                    modifier = Modifier
                        .width(timelineWidthDp)
                        .verticalScroll(verticalScrollState)
                ) {
                    // Interactive Scrubbable Ruler
                    TimelineRuler(
                        totalDurationMs = totalDurationMs,
                        dpPerMs = dpPerMs,
                        pxPerMs = pxPerMs,
                        fps = project.frameRate,
                        onSeek = onSeek,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                    )

                    // Tracks
                    project.tracks.forEach { track ->
                        TrackLaneRow(
                            track = track,
                            selectedClipId = selectedClipId,
                            dpPerMs = dpPerMs,
                            pxPerMs = pxPerMs,
                            thumbnailCache = thumbnailCache,
                            onTapEmpty = { onSelectClip(null) },
                            onSelectClip = onSelectClip,
                            onTrimClipStart = onTrimClipStart,
                            onTrimClipEnd = onTrimClipEnd,
                            onMoveClip = onMoveClip
                        )
                    }
                }

                // Vertical Cyan Playhead across ruler and all tracks
                val playheadX = (playheadMs * dpPerMs).dp
                Box(
                    modifier = Modifier
                        .offset(x = playheadX - 1.dp)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(StudioCyan)
                )
                Box(
                    modifier = Modifier
                        .offset(x = playheadX - 7.dp, y = 2.dp)
                        .size(14.dp)
                        .background(StudioCyan, RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp, topStart = 2.dp, topEnd = 2.dp))
                )
            }
        }
    }
}

@Composable
private fun TimelineRuler(
    totalDurationMs: Long,
    dpPerMs: Float,
    pxPerMs: Float,
    fps: Int,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val stepMs = when {
        dpPerMs > 0.14f -> 500L
        dpPerMs > 0.06f -> 1000L
        else -> 2000L
    }

    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface)
            .pointerInput(pxPerMs) {
                detectTapGestures { offset ->
                    val targetMs = (offset.x / pxPerMs).roundToLong().coerceAtLeast(0L)
                    onSeek(targetMs)
                }
            }
            .pointerInput(pxPerMs) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val targetMs = (change.position.x / pxPerMs).roundToLong().coerceAtLeast(0L)
                    onSeek(targetMs)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stepPx = stepMs * pxPerMs
            var t = 0L
            while (t <= totalDurationMs) {
                val x = t * pxPerMs
                val isMajor = t % (stepMs * 2L) == 0L
                val tickH = if (isMajor) size.height * 0.55f else size.height * 0.28f
                drawLine(
                    color = Color(0xFF556078),
                    start = Offset(x, size.height - tickH),
                    end = Offset(x, size.height),
                    strokeWidth = if (isMajor) 2f else 1f
                )
                t += stepMs
            }
        }
        // Timecode labels at major ticks
        var labelMs = 0L
        val labelInterval = stepMs * 2L
        while (labelMs <= totalDurationMs) {
            Text(
                text = TimelineEngine.formatTimecode(labelMs, fps),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.offset(x = (labelMs * dpPerMs + 3f).dp, y = 2.dp)
            )
            labelMs += labelInterval
        }
    }
}

@Composable
private fun TrackHeaderCell(
    track: TimelineTrack,
    onToggleLock: () -> Unit,
    onToggleHide: () -> Unit,
    onToggleMute: () -> Unit
) {
    val accent = when (track.type) {
        TrackType.VIDEO -> TrackVideoAccent
        TrackType.IMAGE -> TrackImageAccent
        TrackType.AUDIO -> TrackAudioAccent
        TrackType.TEXT -> TrackTextAccent
        TrackType.OVERLAY -> TrackOverlayAccent
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = track.name,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                imageVector = if (track.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                contentDescription = "Lock track",
                tint = if (track.isLocked) StudioAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(16.dp)
                    .clickable(onClick = onToggleLock)
            )
            Icon(
                imageVector = if (track.isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                contentDescription = "Hide track",
                tint = if (track.isHidden) StudioCoral else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(16.dp)
                    .clickable(onClick = onToggleHide)
            )
            Icon(
                imageVector = if (track.isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                contentDescription = "Mute track",
                tint = if (track.isMuted) StudioCoral else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(16.dp)
                    .clickable(onClick = onToggleMute)
            )
        }
    }
}

@Composable
private fun TrackLaneRow(
    track: TimelineTrack,
    selectedClipId: String?,
    dpPerMs: Float,
    pxPerMs: Float,
    thumbnailCache: ThumbnailCacheManager,
    onTapEmpty: () -> Unit,
    onSelectClip: (String?) -> Unit,
    onTrimClipStart: (String, Long) -> Unit,
    onTrimClipEnd: (String, Long) -> Unit,
    onMoveClip: (String, Long) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(
                if (track.isHidden) MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.surfaceContainerLowest
            )
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            .clickable(onClick = onTapEmpty)
    ) {
        track.clips.forEach { clip ->
            TimelineClipItem(
                clip = clip,
                isSelected = clip.id == selectedClipId,
                isTrackLocked = track.isLocked,
                dpPerMs = dpPerMs,
                pxPerMs = pxPerMs,
                thumbnailCache = thumbnailCache,
                onSelect = { onSelectClip(clip.id) },
                onTrimStart = { newStart -> onTrimClipStart(clip.id, newStart) },
                onTrimEnd = { newDur -> onTrimClipEnd(clip.id, newDur) },
                onMove = { newStart -> onMoveClip(clip.id, newStart) }
            )
        }
    }
}

@Composable
private fun TimelineClipItem(
    clip: TimelineClip,
    isSelected: Boolean,
    isTrackLocked: Boolean,
    dpPerMs: Float,
    pxPerMs: Float,
    thumbnailCache: ThumbnailCacheManager,
    onSelect: () -> Unit,
    onTrimStart: (Long) -> Unit,
    onTrimEnd: (Long) -> Unit,
    onMove: (Long) -> Unit
) {
    val bgColor = when (clip.type) {
        ClipType.VIDEO -> TrackVideoColor
        ClipType.IMAGE -> TrackImageColor
        ClipType.AUDIO -> TrackAudioColor
        ClipType.TEXT -> TrackTextColor
        ClipType.OVERLAY -> TrackOverlayColor
    }
    val accentColor = when (clip.type) {
        ClipType.VIDEO -> TrackVideoAccent
        ClipType.IMAGE -> TrackImageAccent
        ClipType.AUDIO -> TrackAudioAccent
        ClipType.TEXT -> TrackTextAccent
        ClipType.OVERLAY -> TrackOverlayAccent
    }

    var dragOffsetPx by remember(clip.id, clip.startTimeMs) { mutableFloatStateOf(0f) }
    val widthDp = (clip.durationMs * dpPerMs).coerceAtLeast(28f).dp
    val xDp = (clip.startTimeMs * dpPerMs).dp

    var thumb by remember(clip.id, clip.sourceUri, clip.trimStartMs) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(clip.id, clip.sourceUri, clip.trimStartMs) {
        if ((clip.type == ClipType.VIDEO || clip.type == ClipType.IMAGE || clip.type == ClipType.OVERLAY) &&
            clip.sourceUri.isNotBlank() && !clip.isMissingSource
        ) {
            thumb = thumbnailCache.getThumbnail(clip.sourceUri, clip.type, clip.trimStartMs, 140, 80)
        }
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) Color.White else accentColor.copy(alpha = 0.6f)
        ),
        modifier = Modifier
            .offset(x = xDp)
            .offset { IntOffset(dragOffsetPx.roundToInt(), 0) }
            .padding(vertical = 4.dp)
            .width(widthDp)
            .fillMaxHeight()
            .testTag("timeline_clip_${clip.id}")
            .clickable(onClick = onSelect)
            .pointerInput(clip.id, isTrackLocked, pxPerMs) {
                if (!isTrackLocked) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val deltaMs = (dragOffsetPx / pxPerMs).roundToLong()
                            dragOffsetPx = 0f
                            if (deltaMs != 0L) {
                                onMove((clip.startTimeMs + deltaMs).coerceAtLeast(0L))
                            }
                        },
                        onDragCancel = { dragOffsetPx = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragOffsetPx += dragAmount
                        }
                    )
                }
            }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Visual thumbnail or waveform
            if (thumb != null) {
                Image(
                    bitmap = thumb!!.asImageBitmap(),
                    contentDescription = clip.sourceDisplayName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alpha = 0.45f
                )
            } else if (clip.type == ClipType.AUDIO && clip.waveformPeaks.isNotEmpty()) {
                Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 10.dp)) {
                    val bars = clip.waveformPeaks
                    val barW = (size.width / bars.size.coerceAtLeast(1)).coerceAtLeast(2f)
                    val midY = size.height / 2f
                    bars.forEachIndexed { idx, amp ->
                        val h = (amp * size.height * 0.9f).coerceAtLeast(2f)
                        drawLine(
                            color = TrackAudioAccent.copy(alpha = 0.75f),
                            start = Offset(idx * barW + barW / 2f, midY - h / 2f),
                            end = Offset(idx * barW + barW / 2f, midY + h / 2f),
                            strokeWidth = (barW * 0.65f).coerceIn(1.5f, 4f)
                        )
                    }
                }
            }

            // Clip label + badges
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isSelected) 16.dp else 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (clip.isMissingSource) {
                    Icon(Icons.Default.Warning, contentDescription = "Missing source", tint = StudioCoral, modifier = Modifier.size(13.dp))
                }
                if (clip.transitionIn.type != TransitionType.NONE) {
                    Surface(color = StudioAmber, shape = RoundedCornerShape(3.dp)) {
                        Text(
                            text = "TR",
                            fontSize = 8.sp,
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 3.dp)
                        )
                    }
                }
                Text(
                    text = clip.textProperties?.text ?: clip.sourceDisplayName.ifBlank { clip.type.name },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (clip.speed != 1f) {
                    Text(
                        text = "${clip.speed}x",
                        fontSize = 9.sp,
                        color = StudioCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Keyframe diamond markers along bottom
            if (clip.keyframes.isNotEmpty()) {
                Canvas(modifier = Modifier.fillMaxWidth().height(10.dp).align(Alignment.BottomCenter)) {
                    clip.keyframes.forEach { kf ->
                        val frac = (kf.timeOffsetMs.toFloat() / clip.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        val cx = frac * size.width
                        val cy = size.height / 2f
                        val r = 4f
                        val path = Path().apply {
                            moveTo(cx, cy - r)
                            lineTo(cx + r, cy)
                            lineTo(cx, cy + r)
                            lineTo(cx - r, cy)
                            close()
                        }
                        drawPath(path, color = StudioAmber)
                    }
                }
            }

            // Left & Right Trim Handles when selected
            if (isSelected && !isTrackLocked) {
                var leftDragPx by remember { mutableFloatStateOf(0f) }
                var rightDragPx by remember { mutableFloatStateOf(0f) }

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(14.dp)
                        .fillMaxHeight()
                        .background(Color.White)
                        .testTag("trim_start_handle")
                        .pointerInput(clip.id, pxPerMs) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    val deltaMs = (leftDragPx / pxPerMs).roundToLong()
                                    leftDragPx = 0f
                                    if (deltaMs != 0L) onTrimStart(clip.startTimeMs + deltaMs)
                                },
                                onDragCancel = { leftDragPx = 0f },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    leftDragPx += dragAmount
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(modifier = Modifier.width(2.dp).height(18.dp).background(Color.Black))
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(14.dp)
                        .fillMaxHeight()
                        .background(Color.White)
                        .testTag("trim_end_handle")
                        .pointerInput(clip.id, pxPerMs) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    val deltaMs = (rightDragPx / pxPerMs).roundToLong()
                                    rightDragPx = 0f
                                    if (deltaMs != 0L) onTrimEnd(clip.durationMs + deltaMs)
                                },
                                onDragCancel = { rightDragPx = 0f },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    rightDragPx += dragAmount
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(modifier = Modifier.width(2.dp).height(18.dp).background(Color.Black))
                }
            }
        }
    }
}
