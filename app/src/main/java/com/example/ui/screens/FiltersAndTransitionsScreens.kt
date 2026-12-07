package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import com.example.domain.model.ColorAdjustments
import com.example.domain.model.FilterPreset
import com.example.domain.model.TimelineClip
import com.example.domain.model.TransitionSpec
import com.example.domain.model.TransitionType
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioObsidian

@UnstableApi
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FiltersScreen(
    clip: TimelineClip,
    player: Player?,
    onBack: () -> Unit,
    onApply: (ColorAdjustments) -> Unit
) {
    var adj by remember(clip.id) { mutableStateOf(clip.colorAdjustments) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Filters & Color Grade", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { adj = ColorAdjustments(); onApply(adj) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reset")
                    }
                    Button(
                        onClick = { onApply(adj); onBack() },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioObsidian),
                        modifier = Modifier.padding(end = 8.dp).testTag("apply_filter_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Done")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (player != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        PlayerSurface(
                            player = player,
                            surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                            modifier = Modifier.aspectRatio(16f / 9f)
                        )
                    }
                }

                Text("FILTER PRESETS (OPEN-GL SHADER)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = adj.preset == preset,
                            onClick = {
                                adj = adj.copy(preset = preset)
                                onApply(adj)
                            },
                            label = { Text(preset.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioAmber.copy(alpha = 0.22f),
                                selectedLabelColor = StudioAmber
                            )
                        )
                    }
                }

                AdjustmentSlider("Preset Intensity", adj.intensity, 0f..1f) {
                    adj = adj.copy(intensity = it); onApply(adj)
                }
                AdjustmentSlider("Brightness", adj.brightness, -1f..1f) {
                    adj = adj.copy(brightness = it); onApply(adj)
                }
                AdjustmentSlider("Contrast", adj.contrast, -1f..1f) {
                    adj = adj.copy(contrast = it); onApply(adj)
                }
                AdjustmentSlider("Saturation", adj.saturation, -1f..1f) {
                    adj = adj.copy(saturation = it); onApply(adj)
                }
                AdjustmentSlider("Exposure", adj.exposure, -1f..1f) {
                    adj = adj.copy(exposure = it); onApply(adj)
                }
                AdjustmentSlider("Temperature", adj.temperature, -1f..1f) {
                    adj = adj.copy(temperature = it); onApply(adj)
                }
                AdjustmentSlider("Tint", adj.tint, -1f..1f) {
                    adj = adj.copy(tint = it); onApply(adj)
                }
                AdjustmentSlider("Highlights", adj.highlights, -1f..1f) {
                    adj = adj.copy(highlights = it); onApply(adj)
                }
                AdjustmentSlider("Shadows", adj.shadows, -1f..1f) {
                    adj = adj.copy(shadows = it); onApply(adj)
                }
                AdjustmentSlider("Sharpen", adj.sharpen, 0f..1f) {
                    adj = adj.copy(sharpen = it); onApply(adj)
                }
                AdjustmentSlider("Vignette", adj.vignette, 0f..1f) {
                    adj = adj.copy(vignette = it); onApply(adj)
                }
                AdjustmentSlider("Fade", adj.fade, 0f..1f) {
                    adj = adj.copy(fade = it); onApply(adj)
                }
            }
        }
    }
}

@Composable
private fun AdjustmentSlider(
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransitionsScreen(
    clip: TimelineClip,
    onBack: () -> Unit,
    onApply: (TransitionSpec) -> Unit
) {
    var selectedType by remember(clip.id) { mutableStateOf(clip.transitionIn.type) }
    var durationSec by remember(clip.id) { mutableFloatStateOf(clip.transitionIn.durationMs / 1000f) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Clip Transitions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Applied to clip entry (${clip.sourceDisplayName.ifBlank { "Clip" }})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TransitionType.entries.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(t.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioCyan.copy(alpha = 0.22f),
                                selectedLabelColor = StudioCyan
                            )
                        )
                    }
                }

                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Transition Duration", style = MaterialTheme.typography.bodySmall)
                        Text("${"%.2f".format(durationSec)}s", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                    }
                    Slider(value = durationSec, onValueChange = { durationSec = it }, valueRange = 0.2f..3.0f)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            onApply(TransitionSpec(TransitionType.NONE, 500L))
                            onBack()
                        },
                        border = BorderStroke(1.dp, StudioCoral),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Remove", color = StudioCoral)
                    }
                    Button(
                        onClick = {
                            onApply(TransitionSpec(selectedType, (durationSec * 1000f).toLong()))
                            onBack()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioObsidian),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("apply_transition_button")
                    ) {
                        Text("Apply Transition")
                    }
                }
            }
        }
    }
}
