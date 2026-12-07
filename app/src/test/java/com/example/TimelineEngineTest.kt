package com.example

import com.example.data.repository.ProjectSerializer
import com.example.domain.engine.HistoryManager
import com.example.domain.engine.KeyframeEvaluator
import com.example.domain.engine.TimelineEngine
import com.example.domain.model.CanvasAspectRatio
import com.example.domain.model.ClipType
import com.example.domain.model.ColorAdjustments
import com.example.domain.model.EasingType
import com.example.domain.model.FilterPreset
import com.example.domain.model.Keyframe
import com.example.domain.model.KeyframeProperty
import com.example.domain.model.TextProperties
import com.example.domain.model.TimelineClip
import com.example.domain.model.TrackType
import com.example.domain.model.TransitionSpec
import com.example.domain.model.TransitionType
import com.example.engine.CompositionBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineEngineTest {

    private fun sampleVideoClip(
        id: String = "clip1",
        startMs: Long = 0L,
        durationMs: Long = 5000L,
        sourceDurationMs: Long = 10000L
    ) = TimelineClip(
        id = id,
        trackId = "track_video_main",
        type = ClipType.VIDEO,
        startTimeMs = startMs,
        durationMs = durationMs,
        sourceUri = "content://media/video/1",
        sourceDisplayName = "clip_$id.mp4",
        sourceDurationMs = sourceDurationMs,
        sourceWidth = 1920,
        sourceHeight = 1080,
        trimStartMs = 0L,
        trimEndMs = durationMs
    )

    @Test
    fun `create project initializes tracks and aspect ratio dimensions`() {
        val proj = TimelineEngine.createNewProject("Travel Vlog", CanvasAspectRatio.RATIO_16_9, frameRate = 60)
        assertEquals(1920, proj.canvasWidth)
        assertEquals(1080, proj.canvasHeight)
        assertEquals(60, proj.frameRate)
        assertEquals(4, proj.tracks.size)
        assertTrue(proj.tracks.any { it.type == TrackType.VIDEO })
        assertTrue(proj.tracks.any { it.type == TrackType.AUDIO })
        assertTrue(proj.tracks.any { it.type == TrackType.TEXT })
        assertTrue(proj.tracks.any { it.type == TrackType.OVERLAY })
    }

    @Test
    fun `split clip at playhead creates two continuous clips and splits keyframes`() {
        var proj = TimelineEngine.createNewProject("Split Test")
        val clip = sampleVideoClip(id = "v1", startMs = 0L, durationMs = 6000L).copy(
            keyframes = listOf(
                Keyframe(timeOffsetMs = 1000L, property = KeyframeProperty.SCALE, value = 1.0f),
                Keyframe(timeOffsetMs = 5000L, property = KeyframeProperty.SCALE, value = 2.0f)
            )
        )
        proj = TimelineEngine.addClip(proj, clip)
        val split = TimelineEngine.splitClipAtPlayhead(proj, "v1", 2500L)

        val videoClips = split.tracks.first { it.type == TrackType.VIDEO }.clips
        assertEquals(2, videoClips.size)
        assertEquals(0L, videoClips[0].startTimeMs)
        assertEquals(2500L, videoClips[0].durationMs)
        assertEquals(2500L, videoClips[0].trimEndMs)
        assertEquals(1, videoClips[0].keyframes.size)

        assertEquals(2500L, videoClips[1].startTimeMs)
        assertEquals(3500L, videoClips[1].durationMs)
        assertEquals(2500L, videoClips[1].trimStartMs)
        assertEquals(6000L, videoClips[1].trimEndMs)
        assertEquals(1, videoClips[1].keyframes.size)
        assertEquals(2500L, videoClips[1].keyframes[0].timeOffsetMs)
    }

    @Test
    fun `trim start and trim end respect source bounds and minimum duration`() {
        var proj = TimelineEngine.createNewProject("Trim Test")
        proj = TimelineEngine.addClip(proj, sampleVideoClip(id = "v1", startMs = 0L, durationMs = 5000L, sourceDurationMs = 8000L))

        val trimmedStart = TimelineEngine.trimClipStart(proj, "v1", 1200L)
        val c1 = TimelineEngine.findClip(trimmedStart, "v1")!!
        assertEquals(1200L, c1.startTimeMs)
        assertEquals(3800L, c1.durationMs)
        assertEquals(1200L, c1.trimStartMs)

        val trimmedEnd = TimelineEngine.trimClipEnd(trimmedStart, "v1", 6000L)
        val c2 = TimelineEngine.findClip(trimmedEnd, "v1")!!
        assertEquals(6000L, c2.durationMs)
        assertEquals(7200L, c2.trimEndMs)
    }

    @Test
    fun `ripple delete shifts subsequent clips earlier while normal delete preserves positions`() {
        var proj = TimelineEngine.createNewProject("Delete Test")
        proj = TimelineEngine.addClip(proj, sampleVideoClip(id = "c1", startMs = 0L, durationMs = 2000L))
        proj = TimelineEngine.addClip(proj, sampleVideoClip(id = "c2", startMs = 2000L, durationMs = 3000L))
        proj = TimelineEngine.addClip(proj, sampleVideoClip(id = "c3", startMs = 5000L, durationMs = 2000L))

        val normalDel = TimelineEngine.deleteClip(proj, "c2", rippleDelete = false)
        assertEquals(5000L, TimelineEngine.findClip(normalDel, "c3")!!.startTimeMs)

        val rippleDel = TimelineEngine.deleteClip(proj, "c2", rippleDelete = true)
        assertEquals(2000L, TimelineEngine.findClip(rippleDel, "c3")!!.startTimeMs)
    }

    @Test
    fun `speed change adjusts clip duration proportionally`() {
        var proj = TimelineEngine.createNewProject("Speed Test")
        proj = TimelineEngine.addClip(proj, sampleVideoClip(id = "c1", startMs = 0L, durationMs = 4000L))
        val faster = TimelineEngine.setClipSpeed(proj, "c1", 2.0f)
        val clip = TimelineEngine.findClip(faster, "c1")!!
        assertEquals(2.0f, clip.speed, 0.001f)
        assertEquals(2000L, clip.durationMs)
    }

    @Test
    fun `move clip snaps to playhead within threshold`() {
        var proj = TimelineEngine.createNewProject("Snap Test")
        proj = TimelineEngine.addClip(proj, sampleVideoClip(id = "c1", startMs = 0L, durationMs = 2000L))
        val moved = TimelineEngine.moveClip(
            project = proj,
            clipId = "c1",
            requestedStartMs = 3920L,
            playheadMs = 4000L,
            snapEnabled = true,
            snapThresholdMs = 150L
        )
        assertEquals(4000L, TimelineEngine.findClip(moved, "c1")!!.startTimeMs)
    }

    @Test
    fun `keyframe evaluator interpolates linear and eased properties accurately`() {
        val kfs = listOf(
            Keyframe(timeOffsetMs = 0L, property = KeyframeProperty.OPACITY, value = 0f, easing = EasingType.LINEAR),
            Keyframe(timeOffsetMs = 1000L, property = KeyframeProperty.OPACITY, value = 1f, easing = EasingType.LINEAR),
            Keyframe(timeOffsetMs = 0L, property = KeyframeProperty.SCALE, value = 1f, easing = EasingType.EASE_IN_OUT),
            Keyframe(timeOffsetMs = 1000L, property = KeyframeProperty.SCALE, value = 3f, easing = EasingType.EASE_IN_OUT)
        )
        assertEquals(0.5f, KeyframeEvaluator.evaluateProperty(kfs, KeyframeProperty.OPACITY, 500L, 1f), 0.001f)
        assertEquals(2.0f, KeyframeEvaluator.evaluateProperty(kfs, KeyframeProperty.SCALE, 500L, 1f), 0.001f)
        assertEquals(0f, KeyframeEvaluator.evaluateProperty(kfs, KeyframeProperty.OPACITY, 0L, 1f), 0.001f)
        assertEquals(1f, KeyframeEvaluator.evaluateProperty(kfs, KeyframeProperty.OPACITY, 1500L, 1f), 0.001f)
    }

    @Test
    fun `history manager supports multi-step undo and redo`() {
        val history = HistoryManager<String>()
        var state = "v1"
        history.record(state, "edit 1")
        state = "v2"
        history.record(state, "edit 2")
        state = "v3"

        assertTrue(history.canUndo)
        state = history.undo(state)!!
        assertEquals("v2", state)
        state = history.undo(state)!!
        assertEquals("v1", state)
        assertFalse(history.canUndo)

        assertTrue(history.canRedo)
        state = history.redo(state)!!
        assertEquals("v2", state)
    }

    @Test
    fun `project serializer round-trips full editing state`() {
        var proj = TimelineEngine.createNewProject("Serialize Test", CanvasAspectRatio.RATIO_9_16)
        proj = TimelineEngine.addClip(
            proj,
            sampleVideoClip("v1").copy(
                colorAdjustments = ColorAdjustments(preset = FilterPreset.CINEMATIC, contrast = 0.25f),
                transitionIn = TransitionSpec(TransitionType.DISSOLVE, 750L)
            )
        )
        proj = TimelineEngine.addClip(
            proj,
            TimelineClip(
                id = "t1",
                trackId = "",
                type = ClipType.TEXT,
                startTimeMs = 500L,
                durationMs = 2500L,
                textProperties = TextProperties(text = "Title Card", fontSizeSp = 42f)
            )
        )
        val raw = ProjectSerializer.serialize(proj)
        val decoded = ProjectSerializer.deserialize(raw).getOrNull()
        assertNotNull(decoded)
        assertEquals(proj.id, decoded!!.id)
        assertEquals(FilterPreset.CINEMATIC, TimelineEngine.findClip(decoded, "v1")!!.colorAdjustments.preset)
        assertEquals("Title Card", TimelineEngine.findClip(decoded, "t1")!!.textProperties?.text)
    }

    @Test
    fun `scaled dimensions maintain even pixel alignment for encoders`() {
        val (w1, h1) = CompositionBuilder.computeScaledDimensions(1080, 1920, 720)
        assertEquals(0, w1 % 2)
        assertEquals(0, h1 % 2)
        assertEquals(720, w1)
        assertEquals(1280, h1)
    }
}
