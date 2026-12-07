package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import com.example.domain.model.ClipType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

class ThumbnailCacheManager(private val context: Context) {

    private val cacheDir = File(context.cacheDir, "thumbnails").apply { mkdirs() }
    private val projectThumbsDir = File(context.filesDir, "project_thumbs").apply { mkdirs() }

    private val maxMemoryKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 12L).toInt().coerceIn(4096, 24576)
    private val memoryCache = object : LruCache<String, Bitmap>(maxMemoryKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    private val diskMutex = Mutex()

    suspend fun getThumbnail(
        uriString: String,
        clipType: ClipType,
        timeMs: Long = 0L,
        targetWidth: Int = 160,
        targetHeight: Int = 90
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (uriString.isBlank()) return@withContext null
        val quantizedMs = (timeMs / 250L) * 250L
        val key = sha256("${uriString}_${clipType.name}_${quantizedMs}_${targetWidth}x$targetHeight")

        memoryCache.get(key)?.let { return@withContext it }

        val diskFile = File(cacheDir, "$key.jpg")
        if (diskFile.exists()) {
            val decoded = runCatching { BitmapFactory.decodeFile(diskFile.absolutePath) }.getOrNull()
            if (decoded != null) {
                memoryCache.put(key, decoded)
                return@withContext decoded
            }
        }

        val generated = when (clipType) {
            ClipType.IMAGE, ClipType.OVERLAY -> decodeScaledImage(Uri.parse(uriString), targetWidth, targetHeight)
            ClipType.VIDEO -> extractVideoFrame(Uri.parse(uriString), quantizedMs, targetWidth, targetHeight)
            else -> null
        }

        if (generated != null) {
            memoryCache.put(key, generated)
            diskMutex.withLock {
                runCatching {
                    FileOutputStream(diskFile).use { out ->
                        generated.compress(Bitmap.CompressFormat.JPEG, 80, out)
                    }
                }
            }
        }
        generated
    }

    suspend fun saveProjectCoverThumbnail(
        projectId: String,
        uriString: String,
        clipType: ClipType
    ): String? = withContext(Dispatchers.IO) {
        val bmp = getThumbnail(uriString, clipType, timeMs = 500L, targetWidth = 480, targetHeight = 270)
            ?: return@withContext null
        val outFile = File(projectThumbsDir, "$projectId.jpg")
        val saved = runCatching {
            FileOutputStream(outFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            true
        }.getOrDefault(false)
        if (saved) outFile.absolutePath else null
    }

    private fun extractVideoFrame(uri: Uri, timeMs: Long, targetWidth: Int, targetHeight: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val timeUs = timeMs.coerceAtLeast(0L) * 1000L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetWidth,
                    targetHeight
                )
            } else {
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                frame?.let {
                    val scaled = Bitmap.createScaledBitmap(it, targetWidth, targetHeight, true)
                    if (scaled != it) it.recycle()
                    scaled
                }
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeScaledImage(uri: Uri, reqWidth: Int, reqHeight: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var inSampleSize = 1
            if (bounds.outHeight > reqHeight || bounds.outWidth > reqWidth) {
                val halfH = bounds.outHeight / 2
                val halfW = bounds.outWidth / 2
                while ((halfH / inSampleSize) >= reqHeight && (halfW / inSampleSize) >= reqWidth) {
                    inSampleSize *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
        }.getOrNull()
    }

    fun calculateCacheSizeBytes(): Long {
        return cacheDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun clearCache() {
        memoryCache.evictAll()
        cacheDir.listFiles()?.forEach { it.delete() }
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }.take(32)
    }
}
