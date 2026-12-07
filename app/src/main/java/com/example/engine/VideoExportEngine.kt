package com.example.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.R
import com.example.domain.engine.TimelineEngine
import com.example.domain.model.ExportSettings
import com.example.domain.model.Project
import com.example.media.MediaInspector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Running(
        val progressPercent: Int,
        val elapsedMs: Long,
        val estimatedRemainingMs: Long?
    ) : ExportUiState
    data class Completed(
        val outputFile: File,
        val fileSizeBytes: Long,
        val durationMs: Long,
        val savedToGalleryUri: Uri? = null
    ) : ExportUiState
    data class Failed(val message: String) : ExportUiState
    data object Cancelled : ExportUiState
}

@UnstableApi
class VideoExportEngine(
    private val context: Context,
    private val mediaInspector: MediaInspector
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeTransformer: Transformer? = null
    private var exportStartTimeMs: Long = 0L
    private var currentOutputFile: File? = null

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val progressHolder = ProgressHolder()

    private val progressRunnable = object : Runnable {
        override fun run() {
            val transformer = activeTransformer ?: return
            val state = transformer.getProgress(progressHolder)
            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                val pct = progressHolder.progress.coerceIn(0, 99)
                val elapsed = System.currentTimeMillis() - exportStartTimeMs
                val eta = if (pct >= 3) {
                    (elapsed * (100 - pct)) / pct
                } else {
                    null
                }
                _exportState.value = ExportUiState.Running(
                    progressPercent = pct,
                    elapsedMs = elapsed,
                    estimatedRemainingMs = eta
                )
            }
            if (_exportState.value is ExportUiState.Running) {
                mainHandler.postDelayed(this, 250L)
            }
        }
    }

    fun resetState() {
        _exportState.value = ExportUiState.Idle
    }

    fun startExport(project: Project, settings: ExportSettings) {
        val durationMs = TimelineEngine.totalDurationMs(project)
        if (durationMs <= 0L) {
            _exportState.value = ExportUiState.Failed("Timeline is empty. Add at least one video or image clip before exporting.")
            return
        }

        // Check estimated output size vs available storage
        val estimatedBytes = ((settings.videoBitrateMbps * 1_000_000f / 8f) * (durationMs / 1000f)).toLong() + 10_000_000L
        val availableBytes = StatFs(context.filesDir.absolutePath).availableBytes
        if (availableBytes in 1 until estimatedBytes) {
            val needMb = estimatedBytes / (1024 * 1024)
            val availMb = availableBytes / (1024 * 1024)
            _exportState.value = ExportUiState.Failed(
                "Insufficient storage: need ~$needMb MB, only $availMb MB available."
            )
            return
        }

        val (outW, outH) = CompositionBuilder.computeScaledDimensions(
            project.canvasWidth,
            project.canvasHeight,
            settings.resolution.shortSidePx
        )

        val buildResult = CompositionBuilder.buildForExport(
            context = context,
            project = project,
            outWidth = outW,
            outHeight = outH,
            targetFps = settings.fps,
            includeAudio = settings.includeAudio,
            mediaInspector = mediaInspector
        )

        val composition = buildResult.composition
        if (composition == null) {
            _exportState.value = ExportUiState.Failed(
                if (buildResult.missingMediaCount > 0) {
                    "Cannot export: ${buildResult.missingMediaCount} source media file(s) are missing or inaccessible."
                } else {
                    "No valid video or image clips available to export."
                }
            )
            return
        }

        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeName = project.name.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(32).ifBlank { "ProCut" }
        val outFile = File(exportsDir, "${safeName}_${System.currentTimeMillis()}.mp4")
        currentOutputFile = outFile

        val videoEncoderSettings = VideoEncoderSettings.Builder()
            .setBitrate((settings.videoBitrateMbps * 1_000_000f).toInt().coerceAtLeast(500_000))
            .build()

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(videoEncoderSettings)
            .setEnableFallback(true)
            .build()

        val videoMime = if (settings.codec.mimeType == MimeTypes.VIDEO_H265) {
            MimeTypes.VIDEO_H265
        } else {
            MimeTypes.VIDEO_H264
        }

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(videoMime)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoderFactory)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(comp: Composition, exportResult: ExportResult) {
                    mainHandler.removeCallbacks(progressRunnable)
                    activeTransformer = null
                    val finalSize = outFile.length()
                    _exportState.value = ExportUiState.Completed(
                        outputFile = outFile,
                        fileSizeBytes = finalSize,
                        durationMs = exportResult.durationMs.takeIf { it > 0L } ?: durationMs
                    )
                    postCompletionNotification(project.name, outFile.name)
                }

                override fun onError(
                    comp: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    mainHandler.removeCallbacks(progressRunnable)
                    activeTransformer = null
                    outFile.delete()
                    _exportState.value = ExportUiState.Failed(
                        exportException.localizedMessage
                            ?: "Hardware encoder rejected ${settings.resolution.label} @ ${settings.fps}fps. Try 1080p or H.264."
                    )
                }
            })
            .build()

        activeTransformer = transformer
        exportStartTimeMs = System.currentTimeMillis()
        _exportState.value = ExportUiState.Running(progressPercent = 0, elapsedMs = 0L, estimatedRemainingMs = null)

        try {
            transformer.start(composition, outFile.absolutePath)
            mainHandler.postDelayed(progressRunnable, 250L)
        } catch (t: Throwable) {
            activeTransformer = null
            _exportState.value = ExportUiState.Failed(t.localizedMessage ?: "Failed to start export")
        }
    }

    fun cancelExport() {
        mainHandler.removeCallbacks(progressRunnable)
        activeTransformer?.cancel()
        activeTransformer = null
        currentOutputFile?.delete()
        _exportState.value = ExportUiState.Cancelled
    }

    suspend fun saveToGallery(file: File): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ProCutStudio")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val uri = resolver.insert(collection, values)
                    ?: error("Failed to create MediaStore video entry")

                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(file).use { input ->
                        input.copyTo(out)
                    }
                } ?: error("Failed to open gallery output stream")

                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)

                val current = _exportState.value
                if (current is ExportUiState.Completed) {
                    _exportState.value = current.copy(savedToGalleryUri = uri)
                }
                uri
            } else {
                val moviesDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
                val dest = File(moviesDir, file.name)
                file.copyTo(dest, overwrite = true)
                MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf("video/mp4"), null)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
                val current = _exportState.value
                if (current is ExportUiState.Completed) {
                    _exportState.value = current.copy(savedToGalleryUri = uri)
                }
                uri
            }
        }
    }

    fun createShareIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun postCompletionNotification(projectName: String, fileName: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "procut_export_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Video Exports",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            nm.createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Export Complete")
            .setContentText("$projectName saved ($fileName)")
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(1001, notification) }
    }
}
