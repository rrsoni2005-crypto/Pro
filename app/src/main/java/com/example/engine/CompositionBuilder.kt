package com.example.engine

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import com.example.domain.model.ClipType
import com.example.domain.model.Project
import com.example.domain.model.TimelineClip
import com.example.domain.model.TrackType
import com.example.media.MediaInspector
import kotlin.math.roundToInt

@UnstableApi
object CompositionBuilder {

    private class ConstantSpeedProvider(private val speedFactor: Float) : SpeedProvider {
        override fun getSpeed(timeUs: Long): Float = speedFactor
        override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
    }

    data class BuildResult(
        val composition: Composition?,
        val missingMediaCount: Int,
        val hasVisualContent: Boolean
    )

    fun buildForPreview(
        context: Context,
        project: Project,
        previewMaxShortSide: Int,
        mediaInspector: MediaInspector
    ): BuildResult {
        val (outW, outH) = computeScaledDimensions(
            project.canvasWidth,
            project.canvasHeight,
            previewMaxShortSide
        )
        return buildInternal(
            context = context,
            project = project,
            outWidth = outW,
            outHeight = outH,
            targetFps = project.frameRate,
            includeAudio = true,
            applyFrameDrop = false,
            mediaInspector = mediaInspector
        )
    }

    fun buildForExport(
        context: Context,
        project: Project,
        outWidth: Int,
        outHeight: Int,
        targetFps: Int,
        includeAudio: Boolean,
        mediaInspector: MediaInspector
    ): BuildResult {
        return buildInternal(
            context = context,
            project = project,
            outWidth = outWidth,
            outHeight = outHeight,
            targetFps = targetFps,
            includeAudio = includeAudio,
            applyFrameDrop = true,
            mediaInspector = mediaInspector
        )
    }

    fun computeScaledDimensions(canvasW: Int, canvasH: Int, shortSidePx: Int): Pair<Int, Int> {
        val safeW = canvasW.coerceAtLeast(16)
        val safeH = canvasH.coerceAtLeast(16)
        val scale = if (safeW <= safeH) {
            shortSidePx.toFloat() / safeW.toFloat()
        } else {
            shortSidePx.toFloat() / safeH.toFloat()
        }
        val rawW = (safeW * scale).roundToInt().coerceAtLeast(16)
        val rawH = (safeH * scale).roundToInt().coerceAtLeast(16)
        // Video encoders require even dimensions (multiple of 2 or 4)
        val evenW = rawW - (rawW % 2)
        val evenH = rawH - (rawH % 2)
        return evenW to evenH
    }

    private fun buildInternal(
        context: Context,
        project: Project,
        outWidth: Int,
        outHeight: Int,
        targetFps: Int,
        includeAudio: Boolean,
        applyFrameDrop: Boolean,
        mediaInspector: MediaInspector
    ): BuildResult {
        val sequences = mutableListOf<EditedMediaItemSequence>()
        var missingCount = 0

        // 1. Collect primary visual sequence (VIDEO + IMAGE tracks not hidden)
        val visualTracks = project.tracks.filter {
            !it.isHidden && (it.type == TrackType.VIDEO || it.type == TrackType.IMAGE)
        }
        val primaryVisualTrack = visualTracks.firstOrNull { it.clips.isNotEmpty() }

        var hasVisual = false
        if (primaryVisualTrack != null) {
            val seqBuilder = EditedMediaItemSequence.Builder(
                if (includeAudio) setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO) else setOf(C.TRACK_TYPE_VIDEO)
            )
            var cursorMs = 0L
            val sortedClips = primaryVisualTrack.clips.sortedBy { it.startTimeMs }

            for (clip in sortedClips) {
                if (clip.sourceUri.isBlank() || clip.isMissingSource || !mediaInspector.isUriAccessible(clip.sourceUri)) {
                    missingCount++
                    continue
                }
                if (clip.startTimeMs > cursorMs) {
                    seqBuilder.addGap((clip.startTimeMs - cursorMs) * 1000L)
                }
                val item = buildVisualEditedMediaItem(
                    clip = clip,
                    trackMuted = primaryVisualTrack.isMuted || !includeAudio,
                    outWidth = outWidth,
                    outHeight = outHeight,
                    targetFps = targetFps
                )
                seqBuilder.addItem(item)
                cursorMs = clip.endTimeMs
                hasVisual = true
            }

            if (hasVisual) {
                sequences.add(seqBuilder.build())
            }
        }

        // 2. Collect secondary audio sequences (AUDIO tracks not muted)
        if (includeAudio) {
            val audioTracks = project.tracks.filter { !it.isMuted && !it.isHidden && it.type == TrackType.AUDIO }
            for (track in audioTracks) {
                if (track.clips.isEmpty()) continue
                val audioSeqBuilder = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO))
                var cursorMs = 0L
                var addedAnyAudio = false
                for (clip in track.clips.sortedBy { it.startTimeMs }) {
                    if (clip.sourceUri.isBlank() || clip.isMissingSource || !mediaInspector.isUriAccessible(clip.sourceUri)) {
                        missingCount++
                        continue
                    }
                    if (clip.startTimeMs > cursorMs) {
                        audioSeqBuilder.addGap((clip.startTimeMs - cursorMs) * 1000L)
                    }
                    audioSeqBuilder.addItem(buildAudioEditedMediaItem(clip, track.isMuted))
                    cursorMs = clip.endTimeMs
                    addedAnyAudio = true
                }
                if (addedAnyAudio) {
                    sequences.add(audioSeqBuilder.build())
                }
            }
        }

        if (sequences.isEmpty() || !hasVisual) {
            return BuildResult(
                composition = null,
                missingMediaCount = missingCount,
                hasVisualContent = false
            )
        }

        val globalVideoEffects = mutableListOf<Effect>()
        TimedOverlayCompositor.buildOverlayEffect(context, project)?.let {
            globalVideoEffects.add(it)
        }
        if (applyFrameDrop) {
            globalVideoEffects.add(FrameDropEffect.createDefaultFrameDropEffect(targetFps.toFloat()))
        }

        val composition = Composition.Builder(sequences)
            .setEffects(Effects(emptyList(), globalVideoEffects))
            .build()

        return BuildResult(
            composition = composition,
            missingMediaCount = missingCount,
            hasVisualContent = true
        )
    }

    private fun buildVisualEditedMediaItem(
        clip: TimelineClip,
        trackMuted: Boolean,
        outWidth: Int,
        outHeight: Int,
        targetFps: Int
    ): EditedMediaItem {
        val mediaItemBuilder = MediaItem.Builder().setUri(clip.sourceUri)
        if (clip.type == ClipType.IMAGE) {
            mediaItemBuilder.setImageDurationMs(clip.durationMs.coerceAtLeast(200L))
        } else {
            val safeEnd = clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 200L)
            mediaItemBuilder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                    .setEndPositionMs(safeEnd)
                    .build()
            )
        }

        val videoEffects = mutableListOf<Effect>()

        if (clip.hasCustomCrop()) {
            val ndcLeft = -1f + 2f * clip.cropLeft.coerceIn(0f, 0.9f)
            val ndcRight = -1f + 2f * clip.cropRight.coerceIn(clip.cropLeft + 0.05f, 1f)
            val ndcTop = 1f - 2f * clip.cropTop.coerceIn(0f, 0.9f)
            val ndcBottom = 1f - 2f * clip.cropBottom.coerceIn(clip.cropTop + 0.05f, 1f)
            videoEffects.add(Crop(ndcLeft, ndcRight, ndcBottom, ndcTop))
        }

        if (clip.rotationDegrees != 0f || clip.flipHorizontal || clip.flipVertical) {
            val sx = if (clip.flipHorizontal) -1f else 1f
            val sy = if (clip.flipVertical) -1f else 1f
            videoEffects.add(
                ScaleAndRotateTransformation.Builder()
                    .setScale(sx, sy)
                    .setRotationDegrees(-clip.rotationDegrees)
                    .build()
            )
        }

        val clipDurUs = clip.durationMs * 1000L
        val colorAndTrans = ColorGradingAndTransitionGlEffect(
            adjustments = clip.colorAdjustments,
            transitionIn = clip.transitionIn,
            clipDurationUs = clipDurUs
        )
        if (!colorAndTrans.isNoOp(outWidth, outHeight)) {
            videoEffects.add(colorAndTrans)
        }

        val matrixTrans = TransitionMatrixEffect(clip.transitionIn, clipDurUs)
        if (!matrixTrans.isNoOp(outWidth, outHeight)) {
            videoEffects.add(matrixTrans)
        }

        // Fit inside project canvas aspect ratio without stretching
        videoEffects.add(
            Presentation.createForWidthAndHeight(
                outWidth,
                outHeight,
                Presentation.LAYOUT_SCALE_TO_FIT
            )
        )

        val audioProcessors = mutableListOf<AudioProcessor>()
        if (!trackMuted) {
            audioProcessors.add(VolumeAndFadeAudioProcessor(clip, trackMuted = false))
        }

        val builder = EditedMediaItem.Builder(mediaItemBuilder.build())
            .setEffects(Effects(audioProcessors, videoEffects))

        if (clip.type == ClipType.IMAGE) {
            builder.setFrameRate(targetFps)
        } else {
            builder.setDurationUs(clip.sourceDurationMs.coerceAtLeast(clip.trimEndMs) * 1000L)
            if (trackMuted || clip.isMuted) {
                builder.setRemoveAudio(true)
            }
            if (clip.speed != 1f) {
                builder.setSpeed(ConstantSpeedProvider(clip.speed))
            }
        }

        return builder.build()
    }

    private fun buildAudioEditedMediaItem(
        clip: TimelineClip,
        trackMuted: Boolean
    ): EditedMediaItem {
        val safeEnd = clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 200L)
        val mediaItem = MediaItem.Builder()
            .setUri(clip.sourceUri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                    .setEndPositionMs(safeEnd)
                    .build()
            )
            .build()

        val audioProcessor = VolumeAndFadeAudioProcessor(clip, trackMuted = trackMuted)
        val builder = EditedMediaItem.Builder(mediaItem)
            .setRemoveVideo(true)
            .setDurationUs(clip.sourceDurationMs.coerceAtLeast(safeEnd) * 1000L)
            .setEffects(Effects(listOf(audioProcessor), emptyList()))

        if (clip.speed != 1f) {
            builder.setSpeed(ConstantSpeedProvider(clip.speed))
        }

        return builder.build()
    }
}
