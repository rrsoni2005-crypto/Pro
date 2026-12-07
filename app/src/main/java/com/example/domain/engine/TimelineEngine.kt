package com.example.domain.engine

import com.example.domain.model.CanvasAspectRatio
import com.example.domain.model.ClipType
import com.example.domain.model.EasingType
import com.example.domain.model.ExportSettings
import com.example.domain.model.Keyframe
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.Project
import com.example.domain.model.TimelineClip
import com.example.domain.model.TimelineTrack
import com.example.domain.model.TrackType
import com.example.domain.model.TransitionSpec
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

object TimelineEngine {

    const val MIN_CLIP_DURATION_MS = 200L
    const val DEFAULT_SNAP_THRESHOLD_MS = 180L

    fun createNewProject(
        name: String,
        aspectRatio: CanvasAspectRatio = CanvasAspectRatio.RATIO_9_16,
        customWidth: Int? = null,
        customHeight: Int? = null,
        frameRate: Int = 30,
        defaultExportSettings: ExportSettings = ExportSettings()
    ): Project {
        val (w, h) = if (aspectRatio == CanvasAspectRatio.CUSTOM && customWidth != null && customHeight != null) {
            (customWidth.coerceIn(240, 3840) and 1.inv()) to (customHeight.coerceIn(240, 3840) and 1.inv())
        } else {
            aspectRatio.dimensionsForHeight()
        }
        val tracks = listOf(
            TimelineTrack(
                id = "track_video_main",
                type = TrackType.VIDEO,
                index = 0,
                name = "V1 Main"
            ),
            TimelineTrack(
                id = "track_overlay_1",
                type = TrackType.OVERLAY,
                index = 1,
                name = "Overlay 1"
            ),
            TimelineTrack(
                id = "track_text_1",
                type = TrackType.TEXT,
                index = 2,
                name = "Text 1"
            ),
            TimelineTrack(
                id = "track_audio_1",
                type = TrackType.AUDIO,
                index = 3,
                name = "Audio 1"
            )
        )
        return Project(
            name = name.ifBlank { "Untitled Edit" },
            canvasAspectRatio = aspectRatio,
            canvasWidth = w,
            canvasHeight = h,
            frameRate = frameRate,
            tracks = tracks,
            exportSettings = defaultExportSettings.copy(fps = frameRate)
        )
    }

    fun totalDurationMs(project: Project): Long {
        return project.tracks
            .flatMap { it.clips }
            .maxOfOrNull { it.endTimeMs }
            ?: 0L
    }

    fun findClip(project: Project, clipId: String): TimelineClip? {
        return project.tracks.asSequence().flatMap { it.clips.asSequence() }.firstOrNull { it.id == clipId }
    }

    fun findTrack(project: Project, trackId: String): TimelineTrack? {
        return project.tracks.firstOrNull { it.id == trackId }
    }

    fun addTrack(project: Project, type: TrackType): Project {
        val countOfType = project.tracks.count { it.type == type } + 1
        val newTrack = TimelineTrack(
            type = type,
            index = project.tracks.size,
            name = "${type.label} $countOfType"
        )
        return project.copy(
            updatedAtMs = System.currentTimeMillis(),
            tracks = project.tracks + newTrack
        )
    }

    fun toggleTrackLock(project: Project, trackId: String): Project =
        updateTrack(project, trackId) { it.copy(isLocked = !it.isLocked) }

    fun toggleTrackHide(project: Project, trackId: String): Project =
        updateTrack(project, trackId) { it.copy(isHidden = !it.isHidden) }

    fun toggleTrackMute(project: Project, trackId: String): Project =
        updateTrack(project, trackId) { it.copy(isMuted = !it.isMuted) }

    private fun updateTrack(project: Project, trackId: String, transform: (TimelineTrack) -> TimelineTrack): Project {
        return project.copy(
            updatedAtMs = System.currentTimeMillis(),
            tracks = project.tracks.map { if (it.id == trackId) transform(it) else it }
        )
    }

    fun isTrackCompatibleWithClip(trackType: TrackType, clipType: ClipType): Boolean {
        return when (trackType) {
            TrackType.VIDEO -> clipType == ClipType.VIDEO || clipType == ClipType.IMAGE
            TrackType.IMAGE -> clipType == ClipType.IMAGE || clipType == ClipType.OVERLAY
            TrackType.AUDIO -> clipType == ClipType.AUDIO
            TrackType.TEXT -> clipType == ClipType.TEXT
            TrackType.OVERLAY -> clipType == ClipType.OVERLAY || clipType == ClipType.IMAGE
        }
    }

    fun addClip(
        project: Project,
        clip: TimelineClip,
        preferredTrackId: String? = null,
        atTimeMs: Long? = null
    ): Project {
        val targetTrack = preferredTrackId?.let { id ->
            project.tracks.firstOrNull { it.id == id && !it.isLocked && isTrackCompatibleWithClip(it.type, clip.type) }
        } ?: project.tracks.firstOrNull { !it.isLocked && isTrackCompatibleWithClip(it.type, clip.type) }

        val updatedProject = if (targetTrack == null) {
            val trackType = when (clip.type) {
                ClipType.VIDEO -> TrackType.VIDEO
                ClipType.IMAGE -> TrackType.VIDEO
                ClipType.AUDIO -> TrackType.AUDIO
                ClipType.TEXT -> TrackType.TEXT
                ClipType.OVERLAY -> TrackType.OVERLAY
            }
            addTrack(project, trackType)
        } else {
            project
        }

        val resolvedTrack = preferredTrackId?.let { id ->
            updatedProject.tracks.firstOrNull { it.id == id && !it.isLocked && isTrackCompatibleWithClip(it.type, clip.type) }
        } ?: updatedProject.tracks.firstOrNull { !it.isLocked && isTrackCompatibleWithClip(it.type, clip.type) }
            ?: return updatedProject

        val startMs = if (atTimeMs != null) {
            atTimeMs.coerceAtLeast(0L)
        } else {
            resolvedTrack.clips.maxOfOrNull { it.endTimeMs } ?: 0L
        }

        val placedClip = clip.copy(
            trackId = resolvedTrack.id,
            startTimeMs = resolveNonOverlappingStart(resolvedTrack.clips, startMs, clip.durationMs, excludeId = null)
        )

        return updatedProject.copy(
            updatedAtMs = System.currentTimeMillis(),
            tracks = updatedProject.tracks.map { track ->
                if (track.id == resolvedTrack.id) {
                    track.copy(clips = (track.clips + placedClip).sortedBy { it.startTimeMs })
                } else {
                    track
                }
            }
        )
    }

    private fun resolveNonOverlappingStart(
        existingClips: List<TimelineClip>,
        desiredStartMs: Long,
        durationMs: Long,
        excludeId: String?
    ): Long {
        val sorted = existingClips.filter { it.id != excludeId }.sortedBy { it.startTimeMs }
        var candidate = desiredStartMs.coerceAtLeast(0L)
        for (other in sorted) {
            val candidateEnd = candidate + durationMs
            if (candidate < other.endTimeMs && candidateEnd > other.startTimeMs) {
                candidate = other.endTimeMs
            }
        }
        return candidate
    }

    fun trimClipStart(project: Project, clipId: String, newStartTimeMs: Long): Project {
        val clip = findClip(project, clipId) ?: return project
        val track = findTrack(project, clip.trackId) ?: return project
        if (track.isLocked) return project

        val maxStartMs = clip.endTimeMs - MIN_CLIP_DURATION_MS
        val prevClipEnd = track.clips
            .filter { it.id != clip.id && it.endTimeMs <= clip.startTimeMs }
            .maxOfOrNull { it.endTimeMs } ?: 0L

        var clampedStart = newStartTimeMs.coerceIn(prevClipEnd, maxStartMs)
        val deltaTimelineMs = clampedStart - clip.startTimeMs
        val deltaSourceMs = (deltaTimelineMs * clip.speed).roundToLong()

        val newTrimStartMs = if (clip.type == ClipType.VIDEO || clip.type == ClipType.AUDIO) {
            val clampedSourceStart = (clip.trimStartMs + deltaSourceMs).coerceIn(0L, clip.trimEndMs - (MIN_CLIP_DURATION_MS * clip.speed).roundToLong())
            val actualTimelineDelta = ((clampedSourceStart - clip.trimStartMs) / clip.speed).roundToLong()
            clampedStart = (clip.startTimeMs + actualTimelineDelta).coerceIn(prevClipEnd, maxStartMs)
            clampedSourceStart
        } else {
            clip.trimStartMs
        }

        val newDurationMs = (clip.endTimeMs - clampedStart).coerceAtLeast(MIN_CLIP_DURATION_MS)
        val actualShift = clampedStart - clip.startTimeMs
        val adjustedKeyframes = clip.keyframes.mapNotNull { kf ->
            val shiftedOffset = kf.timeOffsetMs - actualShift
            if (shiftedOffset in 0L..newDurationMs) kf.copy(timeOffsetMs = shiftedOffset) else null
        }

        return updateClip(project, clipId) {
            it.copy(
                startTimeMs = clampedStart,
                durationMs = newDurationMs,
                trimStartMs = newTrimStartMs,
                keyframes = adjustedKeyframes
            )
        }
    }

    fun trimClipEnd(project: Project, clipId: String, newDurationMs: Long): Project {
        val clip = findClip(project, clipId) ?: return project
        val track = findTrack(project, clip.trackId) ?: return project
        if (track.isLocked) return project

        val nextClipStart = track.clips
            .filter { it.id != clip.id && it.startTimeMs >= clip.endTimeMs }
            .minOfOrNull { it.startTimeMs } ?: Long.MAX_VALUE

        val maxDurationByNeighbor = if (nextClipStart == Long.MAX_VALUE) Long.MAX_VALUE else (nextClipStart - clip.startTimeMs)
        val maxDurationBySource = if (clip.type == ClipType.VIDEO || clip.type == ClipType.AUDIO) {
            (((clip.sourceDurationMs - clip.trimStartMs).coerceAtLeast(MIN_CLIP_DURATION_MS)) / clip.speed).roundToLong()
        } else {
            3_600_000L
        }

        val clampedDuration = newDurationMs
            .coerceAtLeast(MIN_CLIP_DURATION_MS)
            .coerceAtMost(minOf(maxDurationByNeighbor, maxDurationBySource).coerceAtLeast(MIN_CLIP_DURATION_MS))

        val newTrimEndMs = if (clip.type == ClipType.VIDEO || clip.type == ClipType.AUDIO) {
            (clip.trimStartMs + (clampedDuration * clip.speed).roundToLong()).coerceAtMost(clip.sourceDurationMs)
        } else {
            clip.trimStartMs + clampedDuration
        }

        val adjustedKeyframes = clip.keyframes.filter { it.timeOffsetMs <= clampedDuration }

        return updateClip(project, clipId) {
            it.copy(
                durationMs = clampedDuration,
                trimEndMs = newTrimEndMs,
                keyframes = adjustedKeyframes
            )
        }
    }

    fun splitClipAtPlayhead(project: Project, clipId: String, playheadMs: Long): Project {
        val clip = findClip(project, clipId) ?: return project
        val track = findTrack(project, clip.trackId) ?: return project
        if (track.isLocked) return project

        val splitOffsetMs = playheadMs - clip.startTimeMs
        if (splitOffsetMs < MIN_CLIP_DURATION_MS || clip.durationMs - splitOffsetMs < MIN_CLIP_DURATION_MS) {
            return project
        }

        val sourceSplitDeltaMs = (splitOffsetMs * clip.speed).roundToLong()
        val splitSourceMs = (clip.trimStartMs + sourceSplitDeltaMs).coerceIn(clip.trimStartMs, clip.trimEndMs)

        val leftKeyframes = clip.keyframes.filter { it.timeOffsetMs <= splitOffsetMs }
        val rightKeyframes = clip.keyframes
            .filter { it.timeOffsetMs >= splitOffsetMs }
            .map { it.copy(id = UUID.randomUUID().toString(), timeOffsetMs = it.timeOffsetMs - splitOffsetMs) }

        val leftClip = clip.copy(
            durationMs = splitOffsetMs,
            trimEndMs = splitSourceMs,
            fadeOutMs = 0L,
            keyframes = leftKeyframes
        )
        val rightClip = clip.copy(
            id = UUID.randomUUID().toString(),
            startTimeMs = playheadMs,
            durationMs = clip.durationMs - splitOffsetMs,
            trimStartMs = splitSourceMs,
            fadeInMs = 0L,
            transitionIn = TransitionSpec(),
            keyframes = rightKeyframes
        )

        return project.copy(
            updatedAtMs = System.currentTimeMillis(),
            tracks = project.tracks.map { t ->
                if (t.id == track.id) {
                    val replaced = t.clips.flatMap { c ->
                        if (c.id == clip.id) listOf(leftClip, rightClip) else listOf(c)
                    }.sortedBy { it.startTimeMs }
                    t.copy(clips = replaced)
                } else {
                    t
                }
            }
        )
    }

    fun moveClip(
        project: Project,
        clipId: String,
        targetTrackId: String? = null,
        requestedStartMs: Long,
        playheadMs: Long? = null,
        snapEnabled: Boolean = true,
        snapThresholdMs: Long = DEFAULT_SNAP_THRESHOLD_MS
    ): Project {
        val clip = findClip(project, clipId) ?: return project
        val sourceTrack = findTrack(project, clip.trackId) ?: return project
        if (sourceTrack.isLocked) return project

        val destTrack = targetTrackId?.let { id ->
            findTrack(project, id)?.takeIf { !it.isLocked && isTrackCompatibleWithClip(it.type, clip.type) }
        } ?: sourceTrack

        var snappedStart = requestedStartMs.coerceAtLeast(0L)
        if (snapEnabled) {
            val snapPoints = findSnapPoints(project, excludeClipId = clip.id, playheadMs = playheadMs)
            var bestDelta = snapThresholdMs + 1L
            var bestTarget = snappedStart
            for (pt in snapPoints) {
                val startDist = abs(snappedStart - pt)
                if (startDist < bestDelta) {
                    bestDelta = startDist
                    bestTarget = pt
                }
                val endDist = abs((snappedStart + clip.durationMs) - pt)
                if (endDist < bestDelta) {
                    bestDelta = endDist
                    bestTarget = (pt - clip.durationMs).coerceAtLeast(0L)
                }
            }
            if (bestDelta <= snapThresholdMs) {
                snappedStart = bestTarget
            }
        }

        val finalStart = resolveNonOverlappingStart(
            existingClips = destTrack.clips,
            desiredStartMs = snappedStart,
            durationMs = clip.durationMs,
            excludeId = clip.id
        )

        val movedClip = clip.copy(trackId = destTrack.id, startTimeMs = finalStart)

        return project.copy(
            updatedAtMs = System.currentTimeMillis(),
            tracks = project.tracks.map { track ->
                when (track.id) {
                    sourceTrack.id if destTrack.id == sourceTrack.id -> {
                        track.copy(clips = track.clips.map { if (it.id == clipId) movedClip else it }.sortedBy { it.startTimeMs })
                    }
                    sourceTrack.id -> {
                        track.copy(clips = track.clips.filterNot { it.id == clipId })
                    }
                    destTrack.id -> {
                        track.copy(clips = (track.clips + movedClip).sortedBy { it.startTimeMs })
                    }
                    else -> track
                }
            }
        )
    }

    fun duplicateClip(project: Project, clipId: String): Project {
        val clip = findClip(project, clipId) ?: return project
        val track = findTrack(project, clip.trackId) ?: return project
        if (track.isLocked) return project

        val copyClip = clip.copy(
            id = UUID.randomUUID().toString(),
            startTimeMs = clip.endTimeMs,
            transitionIn = TransitionSpec(),
            keyframes = clip.keyframes.map { it.copy(id = UUID.randomUUID().toString()) }
        )
        return addClip(project, copyClip, preferredTrackId = track.id, atTimeMs = clip.endTimeMs)
    }

    fun deleteClip(project: Project, clipId: String, rippleDelete: Boolean = false): Project {
        val clip = findClip(project, clipId) ?: return project
        val track = findTrack(project, clip.trackId) ?: return project
        if (track.isLocked) return project

        return project.copy(
            updatedAtMs = System.currentTimeMillis(),
            tracks = project.tracks.map { t ->
                if (t.id == track.id) {
                    val remaining = t.clips.filterNot { it.id == clipId }
                    val updated = if (rippleDelete) {
                        remaining.map { other ->
                            if (other.startTimeMs >= clip.endTimeMs) {
                                other.copy(startTimeMs = (other.startTimeMs - clip.durationMs).coerceAtLeast(0L))
                            } else {
                                other
                            }
                        }
                    } else {
                        remaining
                    }
                    t.copy(clips = updated.sortedBy { it.startTimeMs })
                } else {
                    t
                }
            }
        )
    }

    fun setClipSpeed(project: Project, clipId: String, newSpeed: Float): Project {
        val clip = findClip(project, clipId) ?: return project
        val track = findTrack(project, clip.trackId) ?: return project
        if (track.isLocked) return project
        val clampedSpeed = newSpeed.coerceIn(0.25f, 4.0f)

        val sourceSpan = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(MIN_CLIP_DURATION_MS)
        val newDuration = (sourceSpan / clampedSpeed).roundToLong().coerceAtLeast(MIN_CLIP_DURATION_MS)
        val ratio = newDuration.toFloat() / clip.durationMs.coerceAtLeast(1L).toFloat()

        val nextClipStart = track.clips
            .filter { it.id != clip.id && it.startTimeMs >= clip.endTimeMs }
            .minOfOrNull { it.startTimeMs }
        val delta = newDuration - clip.durationMs

        return project.copy(
            updatedAtMs = System.currentTimeMillis(),
            tracks = project.tracks.map { t ->
                if (t.id == track.id) {
                    t.copy(clips = t.clips.map { c ->
                        when {
                            c.id == clipId -> c.copy(
                                speed = clampedSpeed,
                                durationMs = newDuration,
                                keyframes = c.keyframes.map { kf ->
                                    kf.copy(timeOffsetMs = (kf.timeOffsetMs * ratio).roundToLong().coerceIn(0L, newDuration))
                                }
                            )
                            nextClipStart != null && c.startTimeMs >= nextClipStart && delta != 0L -> {
                                c.copy(startTimeMs = (c.startTimeMs + delta).coerceAtLeast(0L))
                            }
                            else -> c
                        }
                    })
                } else {
                    t
                }
            }
        )
    }

    fun updateClip(project: Project, clipId: String, transform: (TimelineClip) -> TimelineClip): Project {
        return project.copy(
            updatedAtMs = System.currentTimeMillis(),
            tracks = project.tracks.map { track ->
                track.copy(
                    clips = track.clips.map { clip ->
                        if (clip.id == clipId) transform(clip) else clip
                    }
                )
            }
        )
    }

    fun addOrUpdateKeyframe(
        project: Project,
        clipId: String,
        timeOffsetMs: Long,
        property: KeyframeProperty,
        value: Float,
        easing: EasingType = EasingType.EASE_IN_OUT
    ): Project {
        return updateClip(project, clipId) { clip ->
            val clampedOffset = timeOffsetMs.coerceIn(0L, clip.durationMs)
            val toleranceMs = 40L
            val existingIdx = clip.keyframes.indexOfFirst {
                it.property == property && abs(it.timeOffsetMs - clampedOffset) <= toleranceMs
            }
            val updated = if (existingIdx >= 0) {
                clip.keyframes.toMutableList().apply {
                    this[existingIdx] = this[existingIdx].copy(
                        timeOffsetMs = clampedOffset,
                        value = value.coerceIn(property.min, property.max),
                        easing = easing
                    )
                }
            } else {
                clip.keyframes + Keyframe(
                    timeOffsetMs = clampedOffset,
                    property = property,
                    value = value.coerceIn(property.min, property.max),
                    easing = easing
                )
            }
            clip.copy(keyframes = updated.sortedBy { it.timeOffsetMs })
        }
    }

    fun deleteKeyframe(project: Project, clipId: String, keyframeId: String): Project {
        return updateClip(project, clipId) { clip ->
            clip.copy(keyframes = clip.keyframes.filterNot { it.id == keyframeId })
        }
    }

    fun moveKeyframe(project: Project, clipId: String, keyframeId: String, newTimeOffsetMs: Long): Project {
        return updateClip(project, clipId) { clip ->
            val clamped = newTimeOffsetMs.coerceIn(0L, clip.durationMs)
            clip.copy(
                keyframes = clip.keyframes.map {
                    if (it.id == keyframeId) it.copy(timeOffsetMs = clamped) else it
                }.sortedBy { it.timeOffsetMs }
            )
        }
    }

    fun findSnapPoints(project: Project, excludeClipId: String?, playheadMs: Long?): List<Long> {
        val points = mutableSetOf(0L)
        if (playheadMs != null && playheadMs >= 0L) points.add(playheadMs)
        project.tracks.forEach { track ->
            track.clips.forEach { clip ->
                if (clip.id != excludeClipId) {
                    points.add(clip.startTimeMs)
                    points.add(clip.endTimeMs)
                }
            }
        }
        return points.sorted()
    }

    fun activeClipsAt(project: Project, timeMs: Long): List<TimelineClip> {
        return project.tracks
            .filter { !it.isHidden }
            .flatMap { it.clips }
            .filter { timeMs in it.startTimeMs until it.endTimeMs }
    }

    fun formatTimecode(ms: Long, fps: Int = 30): String {
        val clamped = ms.coerceAtLeast(0L)
        val totalSeconds = clamped / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        val millisRemainder = clamped % 1000L
        val frame = ((millisRemainder * fps.coerceAtLeast(1)) / 1000L).coerceIn(0L, (fps - 1).toLong().coerceAtLeast(0L))
        return "%02d:%02d:%02d".format(minutes, seconds, frame)
    }

    fun formatDurationReadable(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val totalSeconds = clamped / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        val tenths = (clamped % 1000L) / 100L
        return if (minutes > 0) {
            "%d:%02d.%d".format(minutes, seconds, tenths)
        } else {
            "%d.%ds".format(seconds, tenths)
        }
    }
}
