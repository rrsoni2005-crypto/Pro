package com.example.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

class WaveformExtractor(private val context: Context) {

    suspend fun extractWaveform(
        uriString: String,
        targetBars: Int = 72
    ): List<Float> = withContext(Dispatchers.IO) {
        if (uriString.isBlank()) return@withContext emptyList()
        val uri = Uri.parse(uriString)
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null

        try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }

            if (audioTrackIndex < 0 || audioFormat == null) {
                return@withContext emptyList()
            }

            extractor.selectTrack(audioTrackIndex)
            val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                10_000_000L
            }.coerceAtLeast(100_000L)

            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return@withContext emptyList()
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()

            val peaks = FloatArray(targetBars)
            val stepUs = (durationUs / targetBars.coerceAtLeast(1)).coerceAtLeast(10_000L)
            val bufferInfo = MediaCodec.BufferInfo()
            val channelCount = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else {
                1
            }

            // Seek across targetBars windows so even huge files finish quickly in bounded memory
            for (bar in 0 until targetBars) {
                val seekUs = bar * stepUs
                extractor.seekTo(seekUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                codec.flush()

                var maxAmp = 0f
                var packetsFed = 0
                var framesDecoded = 0

                while (packetsFed < 4 && framesDecoded < 4) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                packetsFed = 4
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                                packetsFed++
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                    if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val step = max(1, channelCount * 4)
                            var idx = 0
                            while (idx < shortBuf.remaining()) {
                                val normalized = abs(shortBuf.get(idx).toInt()) / 32768f
                                if (normalized > maxAmp) maxAmp = normalized
                                idx += step
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        framesDecoded++
                    } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && packetsFed >= 2) {
                        break
                    }
                }
                peaks[bar] = maxAmp.coerceIn(0.05f, 1f)
            }

            // Normalize relative to clip's peak for clear visual dynamics
            val overallMax = peaks.maxOrNull()?.coerceAtLeast(0.1f) ?: 1f
            peaks.map { (it / overallMax).coerceIn(0.08f, 1f) }
        } catch (_: Throwable) {
            emptyList()
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }
}
