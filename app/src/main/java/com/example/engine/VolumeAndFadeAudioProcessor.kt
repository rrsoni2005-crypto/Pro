package com.example.engine

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.domain.engine.KeyframeEvaluator
import com.example.domain.model.TimelineClip
import java.nio.ByteBuffer
import kotlin.math.tanh

@UnstableApi
class VolumeAndFadeAudioProcessor(
    private val clip: TimelineClip,
    private val trackMuted: Boolean
) : BaseAudioProcessor() {

    private var processedFrames: Long = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!supported) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun isActive(): Boolean {
        return super.isActive() && (
            trackMuted ||
                clip.isMuted ||
                clip.volume != 1f ||
                clip.fadeInMs > 0L ||
                clip.fadeOutMs > 0L ||
                clip.keyframes.isNotEmpty()
            )
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outBuffer = replaceOutputBuffer(remaining)
        val bytesPerFrame = inputAudioFormat.bytesPerFrame.coerceAtLeast(1)
        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val frameCount = remaining / bytesPerFrame

        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            for (frame in 0 until frameCount) {
                val timeOffsetMs = ((processedFrames + frame) * 1000L) / sampleRate
                val gain = if (trackMuted) 0f else KeyframeEvaluator.evaluateVolumeAt(clip, clip.startTimeMs + timeOffsetMs)
                for (ch in 0 until channels) {
                    val sample = inputBuffer.short.toFloat() / 32768f
                    val scaled = softLimit(sample * gain)
                    val pcm = (scaled * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                    outBuffer.putShort(pcm)
                }
            }
        } else if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
            for (frame in 0 until frameCount) {
                val timeOffsetMs = ((processedFrames + frame) * 1000L) / sampleRate
                val gain = if (trackMuted) 0f else KeyframeEvaluator.evaluateVolumeAt(clip, clip.startTimeMs + timeOffsetMs)
                for (ch in 0 until channels) {
                    val sample = inputBuffer.float
                    val scaled = softLimit(sample * gain)
                    outBuffer.putFloat(scaled)
                }
            }
        }

        processedFrames += frameCount
        outBuffer.flip()
    }

    override fun onFlush() {
        processedFrames = 0L
    }

    override fun onReset() {
        processedFrames = 0L
    }

    private fun softLimit(x: Float): Float {
        return if (x > 0.9f || x < -0.9f) {
            tanh(x.toDouble()).toFloat()
        } else {
            x
        }
    }
}
