package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.engine.TimelineEngine
import com.example.domain.model.DeviceExportCapabilities
import com.example.domain.model.ExportCodec
import com.example.domain.model.ExportResolution
import com.example.domain.model.ExportSettings
import com.example.domain.model.Project
import com.example.engine.CompositionBuilder
import com.example.engine.ExportUiState
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioObsidian
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExportSettingsScreen(
    project: Project,
    capabilities: DeviceExportCapabilities,
    onBack: () -> Unit,
    onStartExport: (ExportSettings) -> Unit
) {
    var settings by remember(project.id) { mutableStateOf(project.exportSettings) }
    val durationMs = remember(project) { TimelineEngine.totalDurationMs(project) }
    val (outW, outH) = remember(project.canvasWidth, project.canvasHeight, settings.resolution) {
        CompositionBuilder.computeScaledDimensions(
            project.canvasWidth,
            project.canvasHeight,
            settings.resolution.shortSidePx
        )
    }

    val estSizeMb = remember(durationMs, settings.videoBitrateMbps, settings.audioBitrateKbps, settings.includeAudio) {
        val videoBytes = (settings.videoBitrateMbps * 1_000_000f / 8f) * (durationMs / 1000f)
        val audioBytes = if (settings.includeAudio) (settings.audioBitrateKbps * 1000f / 8f) * (durationMs / 1000f) else 0f
        ((videoBytes + audioBytes) / (1024f * 1024f)).coerceAtLeast(0.1f)
    }
    val freeMb = capabilities.availableStorageBytes / (1024L * 1024L)
    val fpsOptions = listOf(24, 25, 30, 50, 60)
    val audioBitrates = listOf(128, 192, 256, 320)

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
                title = {
                    Text("Export Settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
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
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = StudioEmerald.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, StudioEmerald.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = StudioEmerald)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.export_no_watermark),
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioEmerald
                            )
                            Text(
                                text = "Output: ${outW}×${outH} MP4 • Est. %.1f MB (Free: $freeMb MB)".format(estSizeMb),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Resolution Selection (Device-Capability Checked!)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("RESOLUTION", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExportResolution.entries.forEach { res ->
                            val supported = capabilities.isResolutionSupported(res)
                            val selected = settings.resolution == res
                            FilterChip(
                                selected = selected,
                                enabled = supported,
                                onClick = {
                                    val safeFps = if (capabilities.isFpsSupported(res, settings.fps)) settings.fps else 30
                                    val recBitrate = when (res) {
                                        ExportResolution.RES_480P -> 4f
                                        ExportResolution.RES_720P -> 8f
                                        ExportResolution.RES_1080P -> 14f
                                        ExportResolution.RES_1440P -> 24f
                                        ExportResolution.RES_4K -> 38f
                                    }
                                    settings = settings.copy(resolution = res, fps = safeFps, videoBitrateMbps = recBitrate)
                                },
                                label = {
                                    Text(if (supported) res.label else "${res.label} (Unsupported)")
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StudioCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = StudioCyan
                                )
                            )
                        }
                    }
                }

                // Frame Rate Selection
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("FRAME RATE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        fpsOptions.forEach { fps ->
                            val supported = capabilities.isFpsSupported(settings.resolution, fps)
                            FilterChip(
                                selected = settings.fps == fps,
                                enabled = supported,
                                onClick = { settings = settings.copy(fps = fps) },
                                label = { Text(if (supported) "$fps FPS" else "$fps (N/A)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StudioCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = StudioCyan
                                )
                            )
                        }
                    }
                }

                // Codec Selection
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("VIDEO CODEC (MP4)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExportCodec.entries.forEach { codec ->
                            val supported = codec == ExportCodec.H264 || capabilities.supportsHevc
                            FilterChip(
                                selected = settings.codec == codec,
                                enabled = supported,
                                onClick = { settings = settings.copy(codec = codec) },
                                label = { Text(if (supported) codec.label else "${codec.label} (N/A)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = StudioAmber.copy(alpha = 0.2f),
                                    selectedLabelColor = StudioAmber
                                )
                            )
                        }
                    }
                }

                // Video Bitrate
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("VIDEO BITRATE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${settings.videoBitrateMbps.roundToInt()} Mbps", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                    }
                    Slider(
                        value = settings.videoBitrateMbps,
                        onValueChange = { settings = settings.copy(videoBitrateMbps = it) },
                        valueRange = 2f..50f
                    )
                }

                // Audio AAC Settings
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Include AAC Audio", style = MaterialTheme.typography.titleSmall)
                        Text("Hardware mixed multi-track audio", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = settings.includeAudio,
                        onCheckedChange = { settings = settings.copy(includeAudio = it) }
                    )
                }

                if (settings.includeAudio) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        audioBitrates.forEach { kbps ->
                            FilterChip(
                                selected = settings.audioBitrateKbps == kbps,
                                onClick = { settings = settings.copy(audioBitrateKbps = kbps) },
                                label = { Text("$kbps kbps") }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = { onStartExport(settings) },
                    enabled = durationMs > 0L,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioObsidian),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("start_export_button")
                ) {
                    Icon(Icons.Default.MovieCreation, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (durationMs > 0L) "Export MP4 (${TimelineEngine.formatDurationReadable(durationMs)})" else "Timeline is Empty",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportProgressScreen(
    exportState: ExportUiState,
    onCancelExport: () -> Unit,
    onSaveToGallery: (File) -> Unit,
    onCreateShareIntent: (File) -> Intent,
    onDone: () -> Unit
) {
    val context = LocalContext.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Export Video", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                when (exportState) {
                    is ExportUiState.Running -> {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(140.dp)) {
                            CircularProgressIndicator(
                                progress = { exportState.progressPercent / 100f },
                                strokeWidth = 8.dp,
                                color = StudioCyan,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier.fillMaxSize()
                            )
                            Text(
                                text = "${exportState.progressPercent}%",
                                style = MaterialTheme.typography.headlineMedium,
                                color = StudioCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { exportState.progressPercent / 100f },
                            color = StudioCyan,
                            modifier = Modifier.fillMaxWidth()
                        )
                        val etaText = exportState.estimatedRemainingMs?.let {
                            "Est. remaining: ${TimelineEngine.formatDurationReadable(it)}"
                        } ?: "Preparing hardware encoder…"
                        Text(etaText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "Keep ProCut Studio open or active in background. Your project remains safely editable.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onCancelExport,
                            border = BorderStroke(1.dp, StudioCoral),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("cancel_export_button")
                        ) {
                            Text("Cancel Export", color = StudioCoral)
                        }
                    }

                    is ExportUiState.Completed -> {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Export Complete",
                            tint = StudioEmerald,
                            modifier = Modifier.size(72.dp)
                        )
                        Text(
                            text = "Export Complete!",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val sizeMb = "%.2f MB".format(exportState.fileSizeBytes / (1024f * 1024f))
                        Text(
                            text = "MP4 • $sizeMb • ${TimelineEngine.formatDurationReadable(exportState.durationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioCyan
                        )
                        Button(
                            onClick = { onSaveToGallery(exportState.outputFile) },
                            enabled = exportState.savedToGalleryUri == null,
                            colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioObsidian),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("save_to_gallery_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (exportState.savedToGalleryUri != null) "Saved to Gallery" else "Save to Gallery")
                        }
                        OutlinedButton(
                            onClick = {
                                val intent = onCreateShareIntent(exportState.outputFile)
                                context.startActivity(Intent.createChooser(intent, "Share Exported Video"))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("share_exported_video_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Share Video")
                        }
                        OutlinedButton(
                            onClick = onDone,
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Back to Editor")
                        }
                    }

                    is ExportUiState.Failed -> {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "Export Failed",
                            tint = StudioCoral,
                            modifier = Modifier.size(64.dp)
                        )
                        Text(
                            text = "Export Failed",
                            style = MaterialTheme.typography.headlineSmall,
                            color = StudioCoral
                        )
                        Text(
                            text = exportState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onDone,
                            colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioObsidian),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Back to Editor (Project Intact)")
                        }
                    }

                    ExportUiState.Cancelled, ExportUiState.Idle -> {
                        Text("Export cancelled. Your project edits were preserved.")
                        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                            Text("Return to Editor")
                        }
                    }
                }
            }
        }
    }
}
