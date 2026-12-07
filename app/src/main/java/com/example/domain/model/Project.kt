package com.example.domain.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class CanvasAspectRatio(val label: String, val ratioWidth: Int, val ratioHeight: Int) {
    RATIO_9_16("9:16 Vertical", 9, 16),
    RATIO_16_9("16:9 Landscape", 16, 9),
    RATIO_1_1("1:1 Square", 1, 1),
    RATIO_4_5("4:5 Portrait", 4, 5),
    RATIO_4_3("4:3 Classic", 4, 3),
    CUSTOM("Custom", 16, 9);

    fun dimensionsForHeight(baseHeight: Int = 1080): Pair<Int, Int> {
        return when (this) {
            RATIO_9_16 -> 1080 to 1920
            RATIO_16_9 -> 1920 to 1080
            RATIO_1_1 -> 1080 to 1080
            RATIO_4_5 -> 1080 to 1350
            RATIO_4_3 -> 1440 to 1080
            CUSTOM -> {
                val w = (baseHeight * ratioWidth / ratioHeight.toFloat()).toInt()
                (w - (w % 2)) to (baseHeight - (baseHeight % 2))
            }
        }
    }
}

@Serializable
enum class ExportResolution(val label: String, val shortSidePx: Int) {
    RES_480P("480p SD", 480),
    RES_720P("720p HD", 720),
    RES_1080P("1080p Full HD", 1080),
    RES_1440P("1440p QHD", 1440),
    RES_4K("4K UHD", 2160)
}

@Serializable
enum class ExportCodec(val label: String, val mimeType: String) {
    H264("H.264 (AVC)", "video/avc"),
    H265("H.265 (HEVC)", "video/hevc")
}

@Serializable
enum class PreviewQuality(val label: String, val maxHeightPx: Int) {
    LOW("480p Fast", 480),
    BALANCED("720p Balanced", 720),
    HIGH("1080p Crisp", 1080)
}

@Serializable
data class ExportSettings(
    val resolution: ExportResolution = ExportResolution.RES_1080P,
    val fps: Int = 30,
    val codec: ExportCodec = ExportCodec.H264,
    val videoBitrateMbps: Float = 12f,
    val audioBitrateKbps: Int = 192,
    val includeAudio: Boolean = true
)

@Serializable
enum class TrackType(val label: String) {
    VIDEO("Video"),
    IMAGE("Image"),
    AUDIO("Audio"),
    TEXT("Text"),
    OVERLAY("Overlay")
}

@Serializable
enum class ClipType {
    VIDEO,
    IMAGE,
    AUDIO,
    TEXT,
    OVERLAY
}

@Serializable
enum class CropPreset(val label: String, val ratio: Float?) {
    FREE("Free", null),
    R_16_9("16:9", 16f / 9f),
    R_9_16("9:16", 9f / 16f),
    R_1_1("1:1", 1f),
    R_4_5("4:5", 4f / 5f),
    R_4_3("4:3", 4f / 3f)
}

@Serializable
enum class FilterPreset(val label: String) {
    NONE("Original"),
    CINEMATIC("Cinematic"),
    WARM("Warm"),
    COOL("Cool"),
    VINTAGE("Vintage"),
    BLACK_AND_WHITE("B&W"),
    NATURAL("Natural"),
    FILM("Film"),
    DRAMATIC("Dramatic")
}

@Serializable
data class ColorAdjustments(
    val preset: FilterPreset = FilterPreset.NONE,
    val intensity: Float = 1.0f,
    val brightness: Float = 0f,     // -1f..1f
    val contrast: Float = 0f,       // -1f..1f
    val saturation: Float = 0f,     // -1f..1f
    val exposure: Float = 0f,       // -1f..1f
    val temperature: Float = 0f,    // -1f..1f
    val tint: Float = 0f,           // -1f..1f
    val highlights: Float = 0f,     // -1f..1f
    val shadows: Float = 0f,        // -1f..1f
    val sharpen: Float = 0f,        // 0f..1f
    val vignette: Float = 0f,       // 0f..1f
    val fade: Float = 0f            // 0f..1f
) {
    fun isIdentity(): Boolean {
        return preset == FilterPreset.NONE &&
            brightness == 0f &&
            contrast == 0f &&
            saturation == 0f &&
            exposure == 0f &&
            temperature == 0f &&
            tint == 0f &&
            highlights == 0f &&
            shadows == 0f &&
            sharpen == 0f &&
            vignette == 0f &&
            fade == 0f
    }
}

@Serializable
enum class TransitionType(val label: String) {
    NONE("None"),
    FADE("Fade"),
    DISSOLVE("Dissolve"),
    CROSSFADE("Crossfade"),
    SLIDE_LEFT("Slide Left"),
    SLIDE_RIGHT("Slide Right"),
    SLIDE_UP("Slide Up"),
    SLIDE_DOWN("Slide Down"),
    ZOOM("Zoom"),
    WIPE("Wipe"),
    BLUR("Blur")
}

@Serializable
data class TransitionSpec(
    val type: TransitionType = TransitionType.NONE,
    val durationMs: Long = 500L
)

@Serializable
enum class EditorFont(val label: String) {
    SANS("Inter Clean"),
    DISPLAY("Space Grotesk"),
    MONO("JetBrains Mono"),
    SERIF("Editorial Serif"),
    BOLD_CONDENSED("Condensed Impact")
}

@Serializable
enum class TextAlignMode(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

@Serializable
enum class TextAnimation(val label: String) {
    NONE("None"),
    FADE_IN("Fade In"),
    FADE_OUT("Fade Out"),
    SLIDE_IN("Slide In"),
    SLIDE_OUT("Slide Out"),
    ZOOM_IN("Zoom In"),
    ZOOM_OUT("Zoom Out"),
    TYPEWRITER("Typewriter"),
    POP_UP("Pop Up")
}

@Serializable
data class TextProperties(
    val text: String = "New Title",
    val font: EditorFont = EditorFont.DISPLAY,
    val fontSizeSp: Float = 36f,
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val textColorArgb: Long = 0xFFFFFFFFL,
    val backgroundColorArgb: Long = 0x00000000L,
    val outlineColorArgb: Long = 0xFF000000L,
    val outlineWidthPx: Float = 2f,
    val shadowColorArgb: Long = 0x99000000L,
    val shadowRadiusPx: Float = 6f,
    val alignment: TextAlignMode = TextAlignMode.CENTER,
    val letterSpacing: Float = 0.02f,
    val lineHeightMultiplier: Float = 1.2f,
    val animationIn: TextAnimation = TextAnimation.FADE_IN,
    val animationOut: TextAnimation = TextAnimation.FADE_OUT,
    val animationDurationMs: Long = 450L
)

@Serializable
data class Transform2D(
    val positionX: Float = 0f,  // Normalized -1f..1f relative to center
    val positionY: Float = 0f,  // Normalized -1f..1f relative to center
    val scale: Float = 1f,      // 0.1f..5f
    val rotation: Float = 0f,   // Degrees
    val opacity: Float = 1f,    // 0f..1f
    val zIndex: Int = 0
)

@Serializable
enum class KeyframeProperty(val label: String, val min: Float, val max: Float) {
    POSITION_X("Position X", -1f, 1f),
    POSITION_Y("Position Y", -1f, 1f),
    SCALE("Scale", 0.1f, 4f),
    ROTATION("Rotation", -360f, 360f),
    OPACITY("Opacity", 0f, 1f),
    VOLUME("Volume", 0f, 2f)
}

@Serializable
enum class EasingType(val label: String) {
    LINEAR("Linear"),
    EASE_IN_OUT("Smooth Ease")
}

@Serializable
data class Keyframe(
    val id: String = UUID.randomUUID().toString(),
    val timeOffsetMs: Long,
    val property: KeyframeProperty,
    val value: Float,
    val easing: EasingType = EasingType.EASE_IN_OUT
)

@Serializable
data class TimelineClip(
    val id: String = UUID.randomUUID().toString(),
    val trackId: String,
    val type: ClipType,
    val startTimeMs: Long,
    val durationMs: Long,
    val sourceUri: String = "",
    val sourceDisplayName: String = "",
    val sourceDurationMs: Long = durationMs,
    val sourceWidth: Int = 0,
    val sourceHeight: Int = 0,
    val sourceFrameRate: Float = 30f,
    val sourceSizeBytes: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = durationMs,
    val isMissingSource: Boolean = false,
    val speed: Float = 1f,
    val rotationDegrees: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropPreset: CropPreset = CropPreset.FREE,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val colorAdjustments: ColorAdjustments = ColorAdjustments(),
    val transitionIn: TransitionSpec = TransitionSpec(),
    val textProperties: TextProperties? = null,
    val transform: Transform2D = Transform2D(),
    val keyframes: List<Keyframe> = emptyList(),
    val audioCategory: String = "Music", // Music, SFX, Voice
    val waveformPeaks: List<Float> = emptyList()
) {
    val endTimeMs: Long get() = startTimeMs + durationMs

    fun hasCustomCrop(): Boolean =
        cropLeft > 0.001f || cropTop > 0.001f || cropRight < 0.999f || cropBottom < 0.999f
}

@Serializable
data class TimelineTrack(
    val id: String = UUID.randomUUID().toString(),
    val type: TrackType,
    val index: Int,
    val name: String,
    val isLocked: Boolean = false,
    val isHidden: Boolean = false,
    val isMuted: Boolean = false,
    val clips: List<TimelineClip> = emptyList()
)

@Serializable
data class Project(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val canvasAspectRatio: CanvasAspectRatio = CanvasAspectRatio.RATIO_9_16,
    val canvasWidth: Int = 1080,
    val canvasHeight: Int = 1920,
    val frameRate: Int = 30,
    val tracks: List<TimelineTrack> = emptyList(),
    val exportSettings: ExportSettings = ExportSettings(),
    val thumbnailPath: String? = null
)

data class MediaAssetMetadata(
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val clipType: ClipType,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val frameRate: Float,
    val sizeBytes: Long,
    val isSupported: Boolean,
    val errorReason: String? = null
)

data class DeviceExportCapabilities(
    val maxWidth: Int,
    val maxHeight: Int,
    val supportsHevc: Boolean,
    val supports4k: Boolean,
    val supports1440p: Boolean,
    val supports60FpsAt1080p: Boolean,
    val supports60FpsAt4k: Boolean,
    val availableStorageBytes: Long
) {
    fun isResolutionSupported(res: ExportResolution): Boolean = when (res) {
        ExportResolution.RES_480P, ExportResolution.RES_720P, ExportResolution.RES_1080P -> true
        ExportResolution.RES_1440P -> supports1440p
        ExportResolution.RES_4K -> supports4k
    }

    fun isFpsSupported(res: ExportResolution, fps: Int): Boolean = when {
        fps <= 30 -> isResolutionSupported(res)
        res == ExportResolution.RES_4K -> supports4k && supports60FpsAt4k
        res == ExportResolution.RES_1440P -> supports1440p && supports60FpsAt1080p
        else -> supports60FpsAt1080p
    }
}
