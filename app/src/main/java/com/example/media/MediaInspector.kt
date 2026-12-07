package com.example.media

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.example.domain.model.ClipType
import com.example.domain.model.MediaAssetMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaInspector(private val context: Context) {

    private val supportedVideoExtensions = setOf("mp4", "mov", "mkv", "webm", "3gp", "m4v", "ts")
    private val supportedImageExtensions = setOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "heif")
    private val supportedAudioExtensions = setOf("mp3", "wav", "aac", "m4a", "flac", "ogg", "opus")

    fun takePersistablePermissionIfPossible(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    fun isUriAccessible(uriString: String): Boolean {
        if (uriString.isBlank()) return true // e.g., Text clip
        return runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
    }

    suspend fun inspect(uri: Uri, expectedType: ClipType? = null): MediaAssetMetadata = withContext(Dispatchers.IO) {
        takePersistablePermissionIfPossible(uri)

        val resolver = context.contentResolver
        var displayName = "Media Clip"
        var sizeBytes = 0L

        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }

        val mimeType = resolver.getType(uri)
            ?: MimeTypeMap.getFileExtensionFromUrl(uri.toString())
                ?.lowercase()
                ?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
            ?: ""

        val ext = displayName.substringAfterLast('.', "").lowercase()

        val detectedType = when {
            mimeType.startsWith("video/") || ext in supportedVideoExtensions -> ClipType.VIDEO
            mimeType.startsWith("image/") || ext in supportedImageExtensions -> ClipType.IMAGE
            mimeType.startsWith("audio/") || ext in supportedAudioExtensions -> ClipType.AUDIO
            expectedType != null -> expectedType
            else -> ClipType.VIDEO
        }

        val isFormatSupported = when (detectedType) {
            ClipType.VIDEO -> mimeType.startsWith("video/") || ext in supportedVideoExtensions || ext.isEmpty()
            ClipType.IMAGE, ClipType.OVERLAY -> mimeType.startsWith("image/") || ext in supportedImageExtensions || ext.isEmpty()
            ClipType.AUDIO -> mimeType.startsWith("audio/") || ext in supportedAudioExtensions || ext.isEmpty()
            ClipType.TEXT -> true
        }

        if (!isFormatSupported) {
            return@withContext MediaAssetMetadata(
                uri = uri.toString(),
                displayName = displayName,
                mimeType = mimeType,
                clipType = detectedType,
                durationMs = 0L,
                width = 0,
                height = 0,
                frameRate = 0f,
                sizeBytes = sizeBytes,
                isSupported = false,
                errorReason = "Unsupported format ($ext / $mimeType)"
            )
        }

        when (detectedType) {
            ClipType.IMAGE, ClipType.OVERLAY -> inspectImage(uri, displayName, mimeType, sizeBytes, expectedType ?: ClipType.IMAGE)
            ClipType.AUDIO -> inspectAudio(uri, displayName, mimeType, sizeBytes)
            ClipType.VIDEO -> inspectVideo(uri, displayName, mimeType, sizeBytes)
            ClipType.TEXT -> MediaAssetMetadata(
                uri = uri.toString(),
                displayName = displayName,
                mimeType = "text/plain",
                clipType = ClipType.TEXT,
                durationMs = 3000L,
                width = 0,
                height = 0,
                frameRate = 30f,
                sizeBytes = 0L,
                isSupported = true
            )
        }
    }

    private fun inspectImage(
        uri: Uri,
        displayName: String,
        mimeType: String,
        sizeBytes: Long,
        clipType: ClipType
    ): MediaAssetMetadata {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val decoded = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }
            options.outWidth > 0 && options.outHeight > 0
        }.getOrDefault(false)

        return if (decoded) {
            MediaAssetMetadata(
                uri = uri.toString(),
                displayName = displayName,
                mimeType = mimeType,
                clipType = clipType,
                durationMs = 4000L,
                width = options.outWidth,
                height = options.outHeight,
                frameRate = 30f,
                sizeBytes = sizeBytes,
                isSupported = true
            )
        } else {
            MediaAssetMetadata(
                uri = uri.toString(),
                displayName = displayName,
                mimeType = mimeType,
                clipType = clipType,
                durationMs = 0L,
                width = 0,
                height = 0,
                frameRate = 0f,
                sizeBytes = sizeBytes,
                isSupported = false,
                errorReason = "Unable to decode image"
            )
        }
    }

    private fun inspectVideo(
        uri: Uri,
        displayName: String,
        mimeType: String,
        sizeBytes: Long
    ): MediaAssetMetadata {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val (width, height) = if (rotation == 90 || rotation == 270) rawH to rawW else rawW to rawH

            var fps = 30f
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                val frameCount = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toFloatOrNull()
                if (frameCount != null && durationMs > 0L) {
                    fps = ((frameCount * 1000f) / durationMs.toFloat()).coerceIn(1f, 240f)
                }
            }

            // Refine FPS via MediaExtractor if available
            runCatching {
                val extractor = MediaExtractor()
                extractor.setDataSource(context, uri, null)
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val trackMime = format.getString(MediaFormat.KEY_MIME) ?: ""
                    if (trackMime.startsWith("video/") && format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        fps = format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat()
                        break
                    }
                }
                extractor.release()
            }

            if (durationMs <= 0L || width <= 0 || height <= 0) {
                MediaAssetMetadata(
                    uri = uri.toString(),
                    displayName = displayName,
                    mimeType = mimeType,
                    clipType = ClipType.VIDEO,
                    durationMs = 0L,
                    width = width,
                    height = height,
                    frameRate = fps,
                    sizeBytes = sizeBytes,
                    isSupported = false,
                    errorReason = "Corrupted or unsupported video stream"
                )
            } else {
                MediaAssetMetadata(
                    uri = uri.toString(),
                    displayName = displayName,
                    mimeType = mimeType,
                    clipType = ClipType.VIDEO,
                    durationMs = durationMs,
                    width = width,
                    height = height,
                    frameRate = fps,
                    sizeBytes = sizeBytes,
                    isSupported = true
                )
            }
        } catch (t: Throwable) {
            MediaAssetMetadata(
                uri = uri.toString(),
                displayName = displayName,
                mimeType = mimeType,
                clipType = ClipType.VIDEO,
                durationMs = 0L,
                width = 0,
                height = 0,
                frameRate = 0f,
                sizeBytes = sizeBytes,
                isSupported = false,
                errorReason = t.localizedMessage ?: "Failed to read video file"
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun inspectAudio(
        uri: Uri,
        displayName: String,
        mimeType: String,
        sizeBytes: Long
    ): MediaAssetMetadata {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (durationMs <= 0L) {
                MediaAssetMetadata(
                    uri = uri.toString(),
                    displayName = displayName,
                    mimeType = mimeType,
                    clipType = ClipType.AUDIO,
                    durationMs = 0L,
                    width = 0,
                    height = 0,
                    frameRate = 0f,
                    sizeBytes = sizeBytes,
                    isSupported = false,
                    errorReason = "Audio duration could not be determined"
                )
            } else {
                MediaAssetMetadata(
                    uri = uri.toString(),
                    displayName = displayName,
                    mimeType = mimeType,
                    clipType = ClipType.AUDIO,
                    durationMs = durationMs,
                    width = 0,
                    height = 0,
                    frameRate = 0f,
                    sizeBytes = sizeBytes,
                    isSupported = true
                )
            }
        } catch (t: Throwable) {
            MediaAssetMetadata(
                uri = uri.toString(),
                displayName = displayName,
                mimeType = mimeType,
                clipType = ClipType.AUDIO,
                durationMs = 0L,
                width = 0,
                height = 0,
                frameRate = 0f,
                sizeBytes = sizeBytes,
                isSupported = false,
                errorReason = t.localizedMessage ?: "Failed to read audio file"
            )
        } finally {
            runCatching { retriever.release() }
        }
    }
}
