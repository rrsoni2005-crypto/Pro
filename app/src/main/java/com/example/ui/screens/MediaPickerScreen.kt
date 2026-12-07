package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.engine.TimelineEngine
import com.example.domain.model.ClipType
import com.example.domain.model.MediaAssetMetadata
import com.example.media.ThumbnailCacheManager
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioObsidian

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaPickerScreen(
    initialTab: String,
    targetAsOverlay: Boolean,
    inspectedMedia: List<MediaAssetMetadata>,
    isInspecting: Boolean,
    thumbnailCache: ThumbnailCacheManager,
    onInspectUris: (List<android.net.Uri>, ClipType) -> Unit,
    onAddAssetsToTimeline: (List<MediaAssetMetadata>, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val tabs = listOf("Video", "Images", "Audio")
    var selectedTab by remember {
        mutableIntStateOf(
            when (initialTab.uppercase()) {
                "IMAGE", "IMAGES", "OVERLAY" -> 1
                "AUDIO" -> 2
                else -> 0
            }
        )
    }

    val expectedType = when (selectedTab) {
        1 -> if (targetAsOverlay) ClipType.OVERLAY else ClipType.IMAGE
        2 -> ClipType.AUDIO
        else -> ClipType.VIDEO
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) onInspectUris(uris, expectedType)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onInspectUris(uris, expectedType)
    }

    val validCount = inspectedMedia.count { it.isSupported }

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
                    Text(
                        text = if (targetAsOverlay) "Import Image / Overlay" else "Media Picker",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 4.dp,
                modifier = Modifier.navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$validCount ready to import",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { onAddAssetsToTimeline(inspectedMedia, targetAsOverlay) },
                        enabled = validCount > 0 && !isInspecting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioCyan,
                            contentColor = StudioObsidian
                        ),
                        modifier = Modifier.testTag("add_media_to_timeline_button")
                    ) {
                        Text("Add to Timeline ($validCount)")
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            ) {
                TabRow(selectedTabIndex = selectedTab) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(title) }
                        )
                    }
                }

                // Import Source Buttons (Gallery Photo Picker + SAF Document Picker)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (selectedTab != 2) {
                        Button(
                            onClick = {
                                val mediaType = if (selectedTab == 0) {
                                    ActivityResultContracts.PickVisualMedia.VideoOnly
                                } else {
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                }
                                photoPickerLauncher.launch(PickVisualMediaRequest(mediaType))
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StudioCyan,
                                contentColor = StudioObsidian
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pick_from_gallery_button")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Gallery")
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val mimeFilters = when (selectedTab) {
                                0 -> arrayOf("video/*")
                                1 -> arrayOf("image/*")
                                else -> arrayOf("audio/*", "application/ogg")
                            }
                            filePickerLauncher.launch(mimeFilters)
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pick_from_files_button")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = StudioAmber)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Files (SAF)")
                    }
                }

                if (isInspecting) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = StudioCyan)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Inspecting media metadata…")
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (inspectedMedia.isEmpty() && !isInspecting) {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = when (selectedTab) {
                                            0 -> "Supported Video: MP4, MOV, MKV, WEBM"
                                            1 -> "Supported Images: JPG, JPEG, PNG, WEBP"
                                            else -> "Supported Audio: MP3, WAV, AAC, M4A, FLAC"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Media references stay linked directly to your device storage without unnecessary copying.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(inspectedMedia, key = { it.uri }) { asset ->
                            InspectedMediaCard(asset = asset, thumbnailCache = thumbnailCache)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectedMediaCard(
    asset: MediaAssetMetadata,
    thumbnailCache: ThumbnailCacheManager
) {
    var thumb by remember(asset.uri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(asset.uri, asset.isSupported) {
        if (asset.isSupported && asset.clipType != ClipType.AUDIO) {
            thumb = thumbnailCache.getThumbnail(asset.uri, asset.clipType, timeMs = 200L, targetWidth = 180, targetHeight = 100)
        }
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (asset.isSupported) MaterialTheme.colorScheme.outlineVariant else StudioCoral.copy(alpha = 0.6f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 88.dp, height = 56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb!!.asImageBitmap(),
                        contentDescription = asset.displayName,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else if (asset.clipType == ClipType.AUDIO) {
                    Icon(Icons.Default.AudioFile, contentDescription = null, tint = StudioAmber)
                } else {
                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = StudioCoral)
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = asset.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                if (asset.isSupported) {
                    val sizeMb = "%.1f MB".format(asset.sizeBytes / (1024f * 1024f))
                    val specs = buildList {
                        if (asset.clipType != ClipType.IMAGE && asset.durationMs > 0L) {
                            add(TimelineEngine.formatDurationReadable(asset.durationMs))
                        }
                        if (asset.width > 0 && asset.height > 0) {
                            add("${asset.width}×${asset.height}")
                        }
                        if (asset.clipType == ClipType.VIDEO && asset.frameRate > 0f) {
                            add("${asset.frameRate.toInt()} fps")
                        }
                        if (asset.sizeBytes > 0L) add(sizeMb)
                    }.joinToString(" • ")
                    Text(
                        text = specs,
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan
                    )
                } else {
                    Text(
                        text = asset.errorReason ?: "Unsupported media",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioCoral
                    )
                }
            }

            Icon(
                imageVector = if (asset.isSupported) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = if (asset.isSupported) StudioEmerald else StudioCoral,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
