package com.example.domain.engine

import com.example.domain.model.EasingType
import com.example.domain.model.Keyframe
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.TimelineClip
import com.example.domain.model.Transform2D

object KeyframeEvaluator {

    fun evaluateProperty(
        keyframes: List<Keyframe>,
        property: KeyframeProperty,
        timeOffsetMs: Long,
        defaultValue: Float
    ): Float {
        val matching = keyframes
            .filter { it.property == property }
            .sortedBy { it.timeOffsetMs }

        if (matching.isEmpty()) return defaultValue
        if (timeOffsetMs <= matching.first().timeOffsetMs) return matching.first().value
        if (timeOffsetMs >= matching.last().timeOffsetMs) return matching.last().value

        for (i in 0 until matching.size - 1) {
            val k0 = matching[i]
            val k1 = matching[i + 1]
            if (timeOffsetMs in k0.timeOffsetMs..k1.timeOffsetMs) {
                val span = (k1.timeOffsetMs - k0.timeOffsetMs).coerceAtLeast(1L)
                val rawT = ((timeOffsetMs - k0.timeOffsetMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                val easedT = when (k1.easing) {
                    EasingType.LINEAR -> rawT
                    EasingType.EASE_IN_OUT -> rawT * rawT * (3f - 2f * rawT)
                }
                return k0.value + (k1.value - k0.value) * easedT
            }
        }
        return defaultValue
    }

    fun evaluateTransformAt(clip: TimelineClip, timelineTimeMs: Long): Transform2D {
        val offsetMs = (timelineTimeMs - clip.startTimeMs).coerceIn(0L, clip.durationMs)
        val base = clip.transform
        return Transform2D(
            positionX = evaluateProperty(clip.keyframes, KeyframeProperty.POSITION_X, offsetMs, base.positionX),
            positionY = evaluateProperty(clip.keyframes, KeyframeProperty.POSITION_Y, offsetMs, base.positionY),
            scale = evaluateProperty(clip.keyframes, KeyframeProperty.SCALE, offsetMs, base.scale),
            rotation = evaluateProperty(clip.keyframes, KeyframeProperty.ROTATION, offsetMs, base.rotation),
            opacity = evaluateProperty(clip.keyframes, KeyframeProperty.OPACITY, offsetMs, base.opacity).coerceIn(0f, 1f),
            zIndex = base.zIndex
        )
    }

    fun evaluateVolumeAt(clip: TimelineClip, timelineTimeMs: Long): Float {
        if (clip.isMuted) return 0f
        val offsetMs = (timelineTimeMs - clip.startTimeMs).coerceIn(0L, clip.durationMs)
        var vol = evaluateProperty(clip.keyframes, KeyframeProperty.VOLUME, offsetMs, clip.volume)
        if (clip.fadeInMs > 0L && offsetMs < clip.fadeInMs) {
            vol *= (offsetMs.toFloat() / clip.fadeInMs.toFloat()).coerceIn(0f, 1f)
        }
        if (clip.fadeOutMs > 0L && offsetMs > clip.durationMs - clip.fadeOutMs) {
            val remaining = (clip.durationMs - offsetMs).coerceAtLeast(0L)
            vol *= (remaining.toFloat() / clip.fadeOutMs.toFloat()).coerceIn(0f, 1f)
        }
        return vol.coerceIn(0f, 2f)
    }
}
