package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.engine.TimelineEngine
import com.example.domain.model.ClipType
import com.example.domain.model.Project
import com.example.domain.model.TimelineClip
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.TrackAudioAccent
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioEditorScreen(
    project: Project,
    playheadMs: Long,
    onBack: () -> Unit,
    onImportAudio: () -> Unit,
    onUpdateAudio: (String, Float, Boolean, Long, Long) -> Unit,
    onMoveClip: (String, Long) -> Unit,
    onSplitClip: (String) -> Unit
) {
    val audioClips = project.tracks.flatMap { track ->
        track.clips.filter { it.type == ClipType.AUDIO || it.type == ClipType.VIDEO }
    }.sortedBy { it.startTimeMs }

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
                    Text("Audio Mixer & Tracks", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onImportAudio,
                            colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioObsidian),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("import_music_button")
                        ) {
                            Icon(Icons.Default.LibraryMusic, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Music")
                        }
                        OutlinedButton(
                            onClick = onImportAudio,
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = StudioAmber)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("SFX / Voice")
                        }
                    }
                }

                if (audioClips.isEmpty()) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.GraphicEq, contentDescription = null, tint = StudioCyan)
                                Text("No Audio Streams in Project", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Import MP3, WAV, AAC, M4A, FLAC tracks or add video clips to mix audio with anti-clipping protection.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(audioClips, key = { it.id }) { clip ->
                        AudioMixerClipCard(
                            clip = clip,
                            playheadMs = playheadMs,
                            onUpdateAudio = onUpdateAudio,
                            onNudgeSync = { deltaMs ->
                                onMoveClip(clip.id, (clip.startTimeMs + deltaMs).coerceAtLeast(0L))
                            },
                            onSplit = { onSplitClip(clip.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioMixerClipCard(
    clip: TimelineClip,
    playheadMs: Long,
    onUpdateAudio: (String, Float, Boolean, Long, Long) -> Unit,
    onNudgeSync: (Long) -> Unit,
    onSplit: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = clip.sourceDisplayName.ifBlank { clip.type.name },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${clip.type.name} • Start ${TimelineEngine.formatDurationReadable(clip.startTimeMs)} • Dur ${TimelineEngine.formatDurationReadable(clip.durationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (clip.isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        contentDescription = "Mute",
                        tint = if (clip.isMuted) StudioCoral else StudioCyan
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Switch(
                        checked = !clip.isMuted,
                        onCheckedChange = { unmuted ->
                            onUpdateAudio(clip.id, clip.volume, !unmuted, clip.fadeInMs, clip.fadeOutMs)
                        }
                    )
                }
            }

            // Real Extracted PCM Waveform Visualization
            val bars = if (clip.waveformPeaks.isNotEmpty()) clip.waveformPeaks else List(48) { 0.2f }
            Canvas(modifier = Modifier.fillMaxWidth().height(42.dp)) {
                val barW = size.width / bars.size.coerceAtLeast(1)
                val midY = size.height / 2f
                bars.forEachIndexed { idx, amp ->
                    val h = (amp * size.height * 0.9f).coerceAtLeast(3f)
                    drawLine(
                        color = if (clip.isMuted) StudioCoral.copy(alpha = 0.35f) else TrackAudioAccent,
                        start = Offset(idx * barW + barW / 2f, midY - h / 2f),
                        end = Offset(idx * barW + barW / 2f, midY + h / 2f),
                        strokeWidth = (barW * 0.6f).coerceIn(2f, 5f)
                    )
                }
            }

            // Volume & Fades
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Volume", style = MaterialTheme.typography.bodySmall)
                Text("${(clip.volume * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
            }
            Slider(
                value = clip.volume,
                onValueChange = { onUpdateAudio(clip.id, it, clip.isMuted, clip.fadeInMs, clip.fadeOutMs) },
                valueRange = 0f..2f
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Fade In (${"%.1f".format(clip.fadeInMs / 1000f)}s)", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = clip.fadeInMs / 1000f,
                        onValueChange = { onUpdateAudio(clip.id, clip.volume, clip.isMuted, (it * 1000).toLong(), clip.fadeOutMs) },
                        valueRange = 0f..5f
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Fade Out (${"%.1f".format(clip.fadeOutMs / 1000f)}s)", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = clip.fadeOutMs / 1000f,
                        onValueChange = { onUpdateAudio(clip.id, clip.volume, clip.isMuted, clip.fadeInMs, (it * 1000).toLong()) },
                        valueRange = 0f..5f
                    )
                }
            }

            // Sync & Split controls
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { onNudgeSync(-100L) }, modifier = Modifier.weight(1f)) {
                    Text("-0.1s Sync")
                }
                OutlinedButton(onClick = { onNudgeSync(100L) }, modifier = Modifier.weight(1f)) {
                    Text("+0.1s Sync")
                }
                OutlinedButton(
                    onClick = onSplit,
                    enabled = playheadMs in (clip.startTimeMs + 200L)..(clip.endTimeMs - 200L),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                    Text("Split")
                }
            }
        }
    }
}
