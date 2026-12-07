package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.OverlaySettings
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextureOverlay
import com.example.R
import com.example.domain.engine.KeyframeEvaluator
import com.example.domain.model.ClipType
import com.example.domain.model.EditorFont
import com.example.domain.model.Project
import com.example.domain.model.TextAlignMode
import com.example.domain.model.TextAnimation
import com.example.domain.model.TextProperties
import com.example.domain.model.TimelineClip
import com.example.domain.model.TrackType

@UnstableApi
object TimedOverlayCompositor {

    fun buildOverlayEffect(context: Context, project: Project): OverlayEffect? {
        val overlayClips = project.tracks
            .filter { !it.isHidden && (it.type == TrackType.TEXT || it.type == TrackType.OVERLAY || it.type == TrackType.IMAGE) }
            .flatMap { track ->
                track.clips.filter { clip ->
                    clip.type == ClipType.TEXT || clip.type == ClipType.OVERLAY
                }
            }
            .sortedBy { it.transform.zIndex }

        if (overlayClips.isEmpty()) return null

        val overlays = mutableListOf<TextureOverlay>()
        for (clip in overlayClips) {
            when (clip.type) {
                ClipType.TEXT -> {
                    clip.textProperties?.let { props ->
                        overlays.add(TimedTextOverlay(context, clip, props, project.canvasWidth, project.canvasHeight))
                    }
                }
                ClipType.OVERLAY -> {
                    val bmp = loadOverlayBitmap(context, clip)
                    if (bmp != null) {
                        overlays.add(TimedImageOverlay(clip, bmp))
                    }
                }
                else -> Unit
            }
        }

        return if (overlays.isEmpty()) null else OverlayEffect(overlays)
    }

    private fun loadOverlayBitmap(context: Context, clip: TimelineClip): Bitmap? {
        if (clip.sourceUri.isBlank()) return null
        return runCatching {
            val uri = Uri.parse(clip.sourceUri)
            val raw = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: return null

            val cropW = ((clip.cropRight - clip.cropLeft).coerceIn(0.05f, 1f) * raw.width).toInt().coerceAtLeast(1)
            val cropH = ((clip.cropBottom - clip.cropTop).coerceIn(0.05f, 1f) * raw.height).toInt().coerceAtLeast(1)
            val cropX = (clip.cropLeft.coerceIn(0f, 0.95f) * raw.width).toInt().coerceIn(0, raw.width - cropW)
            val cropY = (clip.cropTop.coerceIn(0f, 0.95f) * raw.height).toInt().coerceIn(0, raw.height - cropH)

            val matrix = Matrix().apply {
                val sx = if (clip.flipHorizontal) -1f else 1f
                val sy = if (clip.flipVertical) -1f else 1f
                postScale(sx, sy)
                if (clip.rotationDegrees != 0f) {
                    postRotate(clip.rotationDegrees)
                }
            }
            val maxDim = 1080f
            val downscale = minOf(1f, maxDim / maxOf(cropW, cropH).toFloat())
            matrix.postScale(downscale, downscale)

            Bitmap.createBitmap(raw, cropX, cropY, cropW, cropH, matrix, true).also {
                if (it != raw) raw.recycle()
            }
        }.getOrNull()
    }
}

@UnstableApi
private class TimedTextOverlay(
    private val context: Context,
    private val clip: TimelineClip,
    private val props: TextProperties,
    private val canvasWidth: Int,
    private val canvasHeight: Int
) : BitmapOverlay() {

    private val emptyBitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
    private var cachedBitmap: Bitmap? = null
    private var cachedCharCount: Int = -1

    private val typeface: Typeface by lazy { resolveTypeface(context, props) }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val timeMs = presentationTimeUs / 1000L
        if (timeMs < clip.startTimeMs || timeMs >= clip.endTimeMs) {
            return emptyBitmap
        }
        val elapsedMs = timeMs - clip.startTimeMs
        val targetChars = if (props.animationIn == TextAnimation.TYPEWRITER && props.animationDurationMs > 0L) {
            val t = (elapsedMs.toFloat() / props.animationDurationMs.toFloat()).coerceIn(0f, 1f)
            (props.text.length * t).toInt().coerceIn(1, props.text.length.coerceAtLeast(1))
        } else {
            props.text.length
        }

        if (cachedBitmap == null || cachedCharCount != targetChars) {
            cachedCharCount = targetChars
            cachedBitmap = renderTextBitmap(props.text.take(targetChars))
        }
        return cachedBitmap ?: emptyBitmap
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        val timeMs = presentationTimeUs / 1000L
        if (timeMs < clip.startTimeMs || timeMs >= clip.endTimeMs) {
            return StaticOverlaySettings.Builder().setAlphaScale(0f).build()
        }

        val transform = KeyframeEvaluator.evaluateTransformAt(clip, timeMs)
        val elapsedMs = (timeMs - clip.startTimeMs).toFloat()
        val remainingMs = (clip.endTimeMs - timeMs).toFloat()
        val animDur = props.animationDurationMs.coerceAtLeast(100L).toFloat()

        var animAlpha = 1f
        var animScale = 1f
        var animOffsetX = 0f
        var animOffsetY = 0f

        if (elapsedMs < animDur) {
            val t = (elapsedMs / animDur).coerceIn(0f, 1f)
            val eased = t * t * (3f - 2f * t)
            when (props.animationIn) {
                TextAnimation.FADE_IN -> animAlpha = eased
                TextAnimation.SLIDE_IN -> animOffsetX = -(1f - eased) * 0.5f
                TextAnimation.ZOOM_IN -> animScale = 0.4f + 0.6f * eased
                TextAnimation.POP_UP -> {
                    animScale = if (t < 0.7f) (t / 0.7f) * 1.12f else 1.12f - ((t - 0.7f) / 0.3f) * 0.12f
                    animAlpha = (t * 2f).coerceIn(0f, 1f)
                }
                else -> Unit
            }
        }
        if (remainingMs < animDur) {
            val t = (remainingMs / animDur).coerceIn(0f, 1f)
            val eased = t * t * (3f - 2f * t)
            when (props.animationOut) {
                TextAnimation.FADE_OUT -> animAlpha *= eased
                TextAnimation.SLIDE_OUT -> animOffsetX += (1f - eased) * 0.5f
                TextAnimation.ZOOM_OUT -> animScale *= (0.4f + 0.6f * eased)
                else -> Unit
            }
        }

        return StaticOverlaySettings.Builder()
            .setAlphaScale((transform.opacity * animAlpha).coerceIn(0f, 1f))
            .setBackgroundFrameAnchor(
                (transform.positionX + animOffsetX).coerceIn(-1f, 1f),
                (transform.positionY + animOffsetY).coerceIn(-1f, 1f)
            )
            .setScale(transform.scale * animScale, transform.scale * animScale)
            .setRotationDegrees(-transform.rotation)
            .build()
    }

    private fun renderTextBitmap(displayText: String): Bitmap {
        val safeText = displayText.ifEmpty { " " }
        val scaleFactor = (minOf(canvasWidth, canvasHeight) / 400f).coerceIn(1f, 4f)
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = props.textColorArgb.toInt()
            textSize = props.fontSizeSp * scaleFactor
            typeface = this@TimedTextOverlay.typeface
            isUnderlineText = props.isUnderline
            letterSpacing = props.letterSpacing
            if (props.shadowRadiusPx > 0f) {
                setShadowLayer(
                    props.shadowRadiusPx * scaleFactor * 0.5f,
                    0f,
                    2f * scaleFactor,
                    props.shadowColorArgb.toInt()
                )
            }
        }

        val maxWidth = (canvasWidth * 0.85f).toInt().coerceAtLeast(120)
        val align = when (props.alignment) {
            TextAlignMode.LEFT -> Layout.Alignment.ALIGN_NORMAL
            TextAlignMode.CENTER -> Layout.Alignment.ALIGN_CENTER
            TextAlignMode.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }

        val layout = StaticLayout.Builder.obtain(safeText, 0, safeText.length, textPaint, maxWidth)
            .setAlignment(align)
            .setLineSpacing(0f, props.lineHeightMultiplier)
            .setIncludePad(true)
            .build()

        var maxLineW = 0f
        for (i in 0 until layout.lineCount) {
            maxLineW = maxOf(maxLineW, layout.getLineWidth(i))
        }

        val padX = (24f * scaleFactor).toInt()
        val padY = (16f * scaleFactor).toInt()
        val bmpW = (maxLineW.toInt() + padX * 2).coerceIn(48, canvasWidth)
        val bmpH = (layout.height + padY * 2).coerceIn(48, canvasHeight)

        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgAlpha = (props.backgroundColorArgb ushr 24) and 0xFF
        if (bgAlpha > 0L) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = props.backgroundColorArgb.toInt()
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(
                RectF(0f, 0f, bmpW.toFloat(), bmpH.toFloat()),
                12f * scaleFactor,
                12f * scaleFactor,
                bgPaint
            )
        }

        canvas.save()
        val translateX = when (props.alignment) {
            TextAlignMode.LEFT -> padX.toFloat()
            TextAlignMode.CENTER -> (bmpW - maxWidth) / 2f
            TextAlignMode.RIGHT -> bmpW - padX.toFloat() - maxWidth
        }
        canvas.translate(translateX, padY.toFloat())

        if (props.outlineWidthPx > 0f) {
            val strokePaint = TextPaint(textPaint).apply {
                style = Paint.Style.STROKE
                strokeWidth = props.outlineWidthPx * scaleFactor
                color = props.outlineColorArgb.toInt()
                clearShadowLayer()
            }
            val strokeLayout = StaticLayout.Builder.obtain(safeText, 0, safeText.length, strokePaint, maxWidth)
                .setAlignment(align)
                .setLineSpacing(0f, props.lineHeightMultiplier)
                .setIncludePad(true)
                .build()
            strokeLayout.draw(canvas)
        }

        layout.draw(canvas)
        canvas.restore()
        return bitmap
    }

    private fun resolveTypeface(context: Context, props: TextProperties): Typeface {
        val base = when (props.font) {
            EditorFont.SANS -> ResourcesCompat.getFont(context, R.font.inter) ?: Typeface.SANS_SERIF
            EditorFont.DISPLAY -> ResourcesCompat.getFont(context, R.font.space_grotesk) ?: Typeface.SANS_SERIF
            EditorFont.MONO -> ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
            EditorFont.SERIF -> Typeface.SERIF
            EditorFont.BOLD_CONDENSED -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
        }
        val style = when {
            props.isBold && props.isItalic -> Typeface.BOLD_ITALIC
            props.isBold -> Typeface.BOLD
            props.isItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        return Typeface.create(base, style)
    }
}

@UnstableApi
private class TimedImageOverlay(
    private val clip: TimelineClip,
    private val bitmap: Bitmap
) : BitmapOverlay() {

    private val emptyBitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val timeMs = presentationTimeUs / 1000L
        return if (timeMs in clip.startTimeMs until clip.endTimeMs) bitmap else emptyBitmap
    }

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        val timeMs = presentationTimeUs / 1000L
        if (timeMs !in clip.startTimeMs until clip.endTimeMs) {
            return StaticOverlaySettings.Builder().setAlphaScale(0f).build()
        }
        val t = KeyframeEvaluator.evaluateTransformAt(clip, timeMs)
        return StaticOverlaySettings.Builder()
            .setAlphaScale(t.opacity)
            .setBackgroundFrameAnchor(t.positionX, t.positionY)
            .setScale(t.scale, t.scale)
            .setRotationDegrees(-t.rotation)
            .build()
    }
}
