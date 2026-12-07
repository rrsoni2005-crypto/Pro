package com.example.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.engine.KeyframeEvaluator
import com.example.domain.engine.TimelineEngine
import com.example.domain.model.CropPreset
import com.example.domain.model.EasingType
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.PreviewQuality
import com.example.domain.model.TimelineClip
import com.example.domain.model.Transform2D
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioObsidian
import kotlin.math.roundToInt

enum class EditorSheetType {
    SPEED,
    CROP,
    ROTATE_FLIP,
    VOLUME,
    TRANSFORM,
    KEYFRAMES,
    PREVIEW_SETTINGS
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorToolBottomSheet(
    sheetType: EditorSheetType,
    clip: TimelineClip?,
    playheadMs: Long,
    currentPreviewQuality: PreviewQuality,
    snapEnabled: Boolean,
    onDismiss: () -> Unit,
    onSetSpeed: (String, Float) -> Unit,
    onSetCrop: (String, CropPreset, Float, Float, Float, Float) -> Unit,
    onRotate: (String, Float, Float?) -> Unit,
    onFlipH: (String) -> Unit,
    onFlipV: (String) -> Unit,
    onUpdateAudio: (String, Float, Boolean, Long, Long) -> Unit,
    onUpdateTransform: (String, Transform2D) -> Unit,
    onAddKeyframe: (String, Long, KeyframeProperty, Float, EasingType) -> Unit,
    onDeleteKeyframe: (String, String) -> Unit,
    onSeek: (Long) -> Unit,
    onSetPreviewQuality: (PreviewQuality) -> Unit,
    onSetSnapEnabled: (Boolean) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (sheetType) {
                EditorSheetType.SPEED -> if (clip != null) {
                    Text("Playback Speed", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val speeds = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        speeds.forEach { spd ->
                            FilterChip(
                                selected = clip.speed == spd,
                                onClick = { onSetSpeed(clip.id, spd) },
                                label = { Text("${spd}x") }
                            )
                        }
                    }
                    Text(
                        text = "Applies pitch-corrected Sonic audio speed and frame-rate retiming to both preview and exported MP4.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                EditorSheetType.CROP -> if (clip != null) {
                    var preset by remember(clip.id) { mutableStateOf(clip.cropPreset) }
                    var left by remember(clip.id) { mutableFloatStateOf(clip.cropLeft) }
                    var top by remember(clip.id) { mutableFloatStateOf(clip.cropTop) }
                    var right by remember(clip.id) { mutableFloatStateOf(clip.cropRight) }
                    var bottom by remember(clip.id) { mutableFloatStateOf(clip.cropBottom) }

                    Text("Crop Clip", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CropPreset.entries.forEach { p ->
                            FilterChip(
                                selected = preset == p,
                                onClick = {
                                    preset = p
                                    if (p.ratio != null && clip.sourceWidth > 0 && clip.sourceHeight > 0) {
                                        val srcRatio = clip.sourceWidth.toFloat() / clip.sourceHeight.toFloat()
                                        if (srcRatio > p.ratio) {
                                            val newW = (p.ratio / srcRatio).coerceIn(0.2f, 1f)
                                            left = (1f - newW) / 2f
                                            right = 1f - left
                                            top = 0f
                                            bottom = 1f
                                        } else {
                                            val newH = (srcRatio / p.ratio).coerceIn(0.2f, 1f)
                                            top = (1f - newH) / 2f
                                            bottom = 1f - top
                                            left = 0f
                                            right = 1f
                                        }
                                    } else if (p == CropPreset.FREE) {
                                        left = 0f; top = 0f; right = 1f; bottom = 1f
                                    }
                                },
                                label = { Text(p.label) }
                            )
                        }
                    }
                    LabeledSlider("Left Edge", left, 0f..0.45f) { left = it }
                    LabeledSlider("Right Edge", right, 0.55f..1f) { right = it }
                    LabeledSlider("Top Edge", top, 0f..0.45f) { top = it }
                    LabeledSlider("Bottom Edge", bottom, 0.55f..1f) { bottom = it }

                    Button(
                        onClick = {
                            onSetCrop(clip.id, preset, left, top, right, bottom)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioObsidian),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Apply Crop") }
                }

                EditorSheetType.ROTATE_FLIP -> if (clip != null) {
                    Text("Rotate & Flip", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0f, 90f, 180f, 270f).forEach { deg ->
                            FilterChip(
                                selected = clip.rotationDegrees.roundToInt() == deg.toInt(),
                                onClick = { onRotate(clip.id, 0f, deg) },
                                label = { Text("${deg.toInt()}°") }
                            )
                        }
                    }
                    LabeledSlider("Manual Angle (${clip.rotationDegrees.roundToInt()}°)", clip.rotationDegrees, 0f..359f) {
                        onRotate(clip.id, 0f, it)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { onRotate(clip.id, 90f, null) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.RotateRight, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("+90°")
                        }
                        OutlinedButton(onClick = { onFlipH(clip.id) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Flip, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (clip.flipHorizontal) "Flipped H" else "Flip H")
                        }
                        OutlinedButton(onClick = { onFlipV(clip.id) }, modifier = Modifier.weight(1f)) {
                            Text(if (clip.flipVertical) "Flipped V" else "Flip V")
                        }
                    }
                }

                EditorSheetType.VOLUME -> if (clip != null) {
                    var vol by remember(clip.id) { mutableFloatStateOf(clip.volume) }
                    var muted by remember(clip.id) { mutableStateOf(clip.isMuted) }
                    var fadeIn by remember(clip.id) { mutableFloatStateOf(clip.fadeInMs / 1000f) }
                    var fadeOut by remember(clip.id) { mutableFloatStateOf(clip.fadeOutMs / 1000f) }

                    Text("Clip Audio & Fades", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Mute Clip")
                        Switch(checked = muted, onCheckedChange = { muted = it })
                    }
                    LabeledSlider("Volume (${(vol * 100).roundToInt()}%)", vol, 0f..2f) { vol = it }
                    LabeledSlider("Fade In (${"%.1f".format(fadeIn)}s)", fadeIn, 0f..5f) { fadeIn = it }
                    LabeledSlider("Fade Out (${"%.1f".format(fadeOut)}s)", fadeOut, 0f..5f) { fadeOut = it }
                    Button(
                        onClick = {
                            onUpdateAudio(clip.id, vol, muted, (fadeIn * 1000).toLong(), (fadeOut * 1000).toLong())
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioObsidian),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Apply Audio") }
                }

                EditorSheetType.TRANSFORM -> if (clip != null) {
                    var t by remember(clip.id) { mutableStateOf(clip.transform) }
                    Text("Overlay Transform & Opacity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    LabeledSlider("Position X", t.positionX, -1f..1f) { t = t.copy(positionX = it) }
                    LabeledSlider("Position Y", t.positionY, -1f..1f) { t = t.copy(positionY = it) }
                    LabeledSlider("Scale (${"%.2f".format(t.scale)}x)", t.scale, 0.2f..3f) { t = t.copy(scale = it) }
                    LabeledSlider("Rotation (${t.rotation.roundToInt()}°)", t.rotation, -180f..180f) { t = t.copy(rotation = it) }
                    LabeledSlider("Opacity (${(t.opacity * 100).roundToInt()}%)", t.opacity, 0f..1f) { t = t.copy(opacity = it) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Layer Order (Z-Index: ${t.zIndex})")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { t = t.copy(zIndex = (t.zIndex - 1).coerceAtLeast(0)) }) { Text("Back") }
                            OutlinedButton(onClick = { t = t.copy(zIndex = t.zIndex + 1) }) { Text("Front") }
                        }
                    }
                    Button(
                        onClick = {
                            onUpdateTransform(clip.id, t)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioObsidian),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Apply Transform") }
                }

                EditorSheetType.KEYFRAMES -> if (clip != null) {
                    val clipOffsetMs = (playheadMs - clip.startTimeMs).coerceIn(0L, clip.durationMs)
                    var selectedProp by remember { mutableStateOf(KeyframeProperty.SCALE) }
                    var selectedEasing by remember { mutableStateOf(EasingType.EASE_IN_OUT) }
                    val currentEval = KeyframeEvaluator.evaluateProperty(
                        clip.keyframes,
                        selectedProp,
                        clipOffsetMs,
                        when (selectedProp) {
                            KeyframeProperty.POSITION_X -> clip.transform.positionX
                            KeyframeProperty.POSITION_Y -> clip.transform.positionY
                            KeyframeProperty.SCALE -> clip.transform.scale
                            KeyframeProperty.ROTATION -> clip.transform.rotation
                            KeyframeProperty.OPACITY -> clip.transform.opacity
                            KeyframeProperty.VOLUME -> clip.volume
                        }
                    )
                    var keyValue by remember(selectedProp, clipOffsetMs) { mutableFloatStateOf(currentEval) }

                    Text("Keyframes @ ${TimelineEngine.formatDurationReadable(clipOffsetMs)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        KeyframeProperty.entries.forEach { prop ->
                            FilterChip(
                                selected = selectedProp == prop,
                                onClick = { selectedProp = prop },
                                label = { Text(prop.label) }
                            )
                        }
                    }
                    LabeledSlider("${selectedProp.label}: ${"%.2f".format(keyValue)}", keyValue, selectedProp.min..selectedProp.max) {
                        keyValue = it
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EasingType.entries.forEach { e ->
                            FilterChip(
                                selected = selectedEasing == e,
                                onClick = { selectedEasing = e },
                                label = { Text(e.label) }
                            )
                        }
                    }
                    Button(
                        onClick = { onAddKeyframe(clip.id, clipOffsetMs, selectedProp, keyValue, selectedEasing) },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = StudioObsidian),
                        modifier = Modifier.fillMaxWidth().testTag("add_keyframe_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Set Keyframe Here")
                    }
                    if (clip.keyframes.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Active Keyframes (${clip.keyframes.size})", style = MaterialTheme.typography.labelMedium)
                        clip.keyframes.forEach { kf ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${kf.property.label} = ${"%.2f".format(kf.value)} @ ${TimelineEngine.formatDurationReadable(kf.timeOffsetMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(onClick = { onSeek(clip.startTimeMs + kf.timeOffsetMs) }) {
                                    Text("Jump")
                                }
                                IconButton(onClick = { onDeleteKeyframe(clip.id, kf.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete keyframe", tint = StudioCoral)
                                }
                            }
                        }
                    }
                }

                EditorSheetType.PREVIEW_SETTINGS -> {
                    Text("Preview & Timeline Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Preview Resolution", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PreviewQuality.entries.forEach { q ->
                            FilterChip(
                                selected = currentPreviewQuality == q,
                                onClick = { onSetPreviewQuality(q) },
                                label = { Text(q.label) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Magnetic Clip Snapping")
                        Switch(checked = snapEnabled, onCheckedChange = onSetSnapEnabled)
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text("%.2f".format(value), style = MaterialTheme.typography.labelSmall, color = StudioCyan)
        }
        Slider(value = value.coerceIn(range), onValueChange = onValueChange, valueRange = range)
    }
}
