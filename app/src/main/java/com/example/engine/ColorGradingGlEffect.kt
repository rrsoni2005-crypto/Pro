package com.example.engine

import android.content.Context
import android.graphics.Matrix
import android.opengl.GLES20
import androidx.media3.common.C
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.MatrixTransformation
import com.example.domain.model.ColorAdjustments
import com.example.domain.model.FilterPreset
import com.example.domain.model.TransitionSpec
import com.example.domain.model.TransitionType
import kotlin.math.pow

@UnstableApi
class ColorGradingAndTransitionGlEffect(
    private val adjustments: ColorAdjustments,
    private val transitionIn: TransitionSpec,
    private val clipDurationUs: Long
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return ColorGradingShaderProgram(adjustments, transitionIn, clipDurationUs, useHdr)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return adjustments.isIdentity() &&
            (transitionIn.type == TransitionType.NONE ||
                transitionIn.type in setOf(
                    TransitionType.SLIDE_LEFT,
                    TransitionType.SLIDE_RIGHT,
                    TransitionType.SLIDE_UP,
                    TransitionType.SLIDE_DOWN,
                    TransitionType.ZOOM
                ))
    }
}

@UnstableApi
private class ColorGradingShaderProgram(
    private val adjustments: ColorAdjustments,
    private val transitionIn: TransitionSpec,
    private val clipDurationUs: Long,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private var glProgram: GlProgram? = null
    private var inputWidth = 1
    private var inputHeight = 1

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        this.inputWidth = inputWidth.coerceAtLeast(1)
        this.inputHeight = inputHeight.coerceAtLeast(1)
        if (glProgram == null) {
            try {
                glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER).apply {
                    setBufferAttribute(
                        "aFramePosition",
                        GlUtil.getNormalizedCoordinateBounds(),
                        GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
                    )
                }
            } catch (e: Exception) {
                throw VideoFrameProcessingException(e)
            }
        }
        return Size(this.inputWidth, this.inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatsUniform("uTexelSize", floatArrayOf(1f / inputWidth, 1f / inputHeight))

            val presetValues = resolvePresetValues(adjustments)
            program.setFloatUniform("uBrightness", presetValues.brightness)
            program.setFloatUniform("uContrast", presetValues.contrast)
            program.setFloatUniform("uSaturation", presetValues.saturation)
            program.setFloatUniform("uExposure", presetValues.exposure)
            program.setFloatUniform("uTemperature", presetValues.temperature)
            program.setFloatUniform("uTint", presetValues.tint)
            program.setFloatUniform("uHighlights", presetValues.highlights)
            program.setFloatUniform("uShadows", presetValues.shadows)
            program.setFloatUniform("uSharpen", presetValues.sharpen)
            program.setFloatUniform("uVignette", presetValues.vignette)
            program.setFloatUniform("uFade", presetValues.fade)
            program.setFloatUniform("uWarmthSepia", presetValues.sepia)

            // Transition progress (0.0 at start -> 1.0 at transition end)
            val transDurUs = (transitionIn.durationMs * 1000L).coerceAtMost(clipDurationUs / 2L).coerceAtLeast(1L)
            val progress = if (transitionIn.type != TransitionType.NONE && presentationTimeUs < transDurUs) {
                (presentationTimeUs.toFloat() / transDurUs.toFloat()).coerceIn(0f, 1f)
            } else {
                1f
            }
            val shaderTransMode = when (transitionIn.type) {
                TransitionType.FADE, TransitionType.DISSOLVE, TransitionType.CROSSFADE -> 1
                TransitionType.WIPE -> 2
                TransitionType.BLUR -> 3
                else -> 0
            }
            program.setIntUniform("uTransitionMode", shaderTransMode)
            program.setFloatUniform("uTransitionProgress", progress)

            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        super.release()
        try {
            glProgram?.delete()
            glProgram = null
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    private data class ResolvedGrading(
        val brightness: Float,
        val contrast: Float,
        val saturation: Float,
        val exposure: Float,
        val temperature: Float,
        val tint: Float,
        val highlights: Float,
        val shadows: Float,
        val sharpen: Float,
        val vignette: Float,
        val fade: Float,
        val sepia: Float
    )

    private fun resolvePresetValues(adj: ColorAdjustments): ResolvedGrading {
        val k = adj.intensity.coerceIn(0f, 1f)
        var pBright = 0f
        var pContrast = 0f
        var pSat = 0f
        var pTemp = 0f
        var pTint = 0f
        var pHigh = 0f
        var pShad = 0f
        var pVig = 0f
        var pFade = 0f
        var pSepia = 0f

        when (adj.preset) {
            FilterPreset.NONE -> Unit
            FilterPreset.CINEMATIC -> {
                pContrast = 0.22f * k; pSat = -0.10f * k; pTemp = -0.12f * k
                pShad = -0.15f * k; pVig = 0.35f * k; pFade = 0.08f * k
            }
            FilterPreset.WARM -> {
                pTemp = 0.38f * k; pSat = 0.14f * k; pBright = 0.04f * k
            }
            FilterPreset.COOL -> {
                pTemp = -0.36f * k; pTint = -0.08f * k; pContrast = 0.08f * k
            }
            FilterPreset.VINTAGE -> {
                pSepia = 0.45f * k; pFade = 0.22f * k; pContrast = -0.08f * k; pVig = 0.40f * k
            }
            FilterPreset.BLACK_AND_WHITE -> {
                pSat = -1.0f * k; pContrast = 0.20f * k
            }
            FilterPreset.NATURAL -> {
                pSat = 0.12f * k; pContrast = 0.08f * k; pHigh = 0.06f * k
            }
            FilterPreset.FILM -> {
                pFade = 0.16f * k; pContrast = 0.15f * k; pTemp = 0.10f * k; pSat = -0.06f * k
            }
            FilterPreset.DRAMATIC -> {
                pContrast = 0.38f * k; pShad = -0.25f * k; pHigh = 0.20f * k; pVig = 0.45f * k
            }
        }

        return ResolvedGrading(
            brightness = (adj.brightness * 0.45f + pBright * 0.45f).coerceIn(-0.9f, 0.9f),
            contrast = (adj.contrast + pContrast).coerceIn(-0.85f, 1.5f),
            saturation = (adj.saturation + pSat).coerceIn(-1.0f, 1.5f),
            exposure = (adj.exposure * 1.4f).coerceIn(-2.0f, 2.0f),
            temperature = (adj.temperature + pTemp).coerceIn(-1.0f, 1.0f),
            tint = (adj.tint + pTint).coerceIn(-1.0f, 1.0f),
            highlights = (adj.highlights + pHigh).coerceIn(-1.0f, 1.0f),
            shadows = (adj.shadows + pShad).coerceIn(-1.0f, 1.0f),
            sharpen = adj.sharpen.coerceIn(0f, 1f),
            vignette = (adj.vignette + pVig).coerceIn(0f, 1f),
            fade = (adj.fade + pFade).coerceIn(0f, 0.5f),
            sepia = pSepia.coerceIn(0f, 1f)
        )
    }

    companion object {
        private const val VERTEX_SHADER = """
            #version 100
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
              gl_Position = aFramePosition;
              vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
            }
        """

        private const val FRAGMENT_SHADER = """
            #version 100
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexelSize;
            uniform float uBrightness;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uExposure;
            uniform float uTemperature;
            uniform float uTint;
            uniform float uHighlights;
            uniform float uShadows;
            uniform float uSharpen;
            uniform float uVignette;
            uniform float uFade;
            uniform float uWarmthSepia;
            uniform int uTransitionMode;
            uniform float uTransitionProgress;
            varying vec2 vTexSamplingCoord;

            void main() {
              vec2 uv = vTexSamplingCoord;
              vec4 sampleColor = texture2D(uTexSampler, uv);
              vec3 rgb = sampleColor.rgb;

              // Blur transition (mode 3) or Sharpen
              if (uTransitionMode == 3 && uTransitionProgress < 0.999) {
                float radius = (1.0 - uTransitionProgress) * 6.0;
                vec3 sum = rgb * 0.25;
                sum += texture2D(uTexSampler, clamp(uv + vec2(radius * uTexelSize.x, 0.0), 0.0, 1.0)).rgb * 0.1875;
                sum += texture2D(uTexSampler, clamp(uv - vec2(radius * uTexelSize.x, 0.0), 0.0, 1.0)).rgb * 0.1875;
                sum += texture2D(uTexSampler, clamp(uv + vec2(0.0, radius * uTexelSize.y), 0.0, 1.0)).rgb * 0.1875;
                sum += texture2D(uTexSampler, clamp(uv - vec2(0.0, radius * uTexelSize.y), 0.0, 1.0)).rgb * 0.1875;
                rgb = mix(sum, rgb, uTransitionProgress);
              } else if (uSharpen > 0.001) {
                vec3 n = texture2D(uTexSampler, clamp(uv + vec2(0.0, uTexelSize.y), 0.0, 1.0)).rgb;
                vec3 s = texture2D(uTexSampler, clamp(uv - vec2(0.0, uTexelSize.y), 0.0, 1.0)).rgb;
                vec3 e = texture2D(uTexSampler, clamp(uv + vec2(uTexelSize.x, 0.0), 0.0, 1.0)).rgb;
                vec3 w = texture2D(uTexSampler, clamp(uv - vec2(uTexelSize.x, 0.0), 0.0, 1.0)).rgb;
                vec3 sharp = rgb * 5.0 - (n + s + e + w);
                rgb = mix(rgb, sharp, uSharpen * 0.55);
              }

              // Exposure
              rgb *= exp2(uExposure);

              // Temperature & Tint
              rgb.r += uTemperature * 0.12;
              rgb.b -= uTemperature * 0.12;
              rgb.g += uTint * 0.10;

              // Highlights & Shadows
              float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
              float shadowMask = clamp(1.0 - luma * 1.6, 0.0, 1.0);
              float highlightMask = clamp((luma - 0.35) * 1.5, 0.0, 1.0);
              rgb += rgb * (uShadows * 0.45 * shadowMask);
              rgb += rgb * (uHighlights * 0.40 * highlightMask);

              // Brightness & Contrast
              rgb += vec3(uBrightness);
              rgb = (rgb - 0.5) * (1.0 + uContrast) + 0.5;

              // Saturation
              float finalLuma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
              rgb = mix(vec3(finalLuma), rgb, 1.0 + uSaturation);

              // Vintage Sepia blend
              if (uWarmthSepia > 0.001) {
                vec3 sepia = vec3(
                  dot(rgb, vec3(0.393, 0.769, 0.189)),
                  dot(rgb, vec3(0.349, 0.686, 0.168)),
                  dot(rgb, vec3(0.272, 0.534, 0.131))
                );
                rgb = mix(rgb, sepia, uWarmthSepia);
              }

              // Fade black point lift
              rgb = mix(rgb, vec3(0.14, 0.14, 0.16) + rgb * 0.86, uFade);

              // Vignette
              if (uVignette > 0.001) {
                float dist = distance(uv, vec2(0.5, 0.5));
                float vig = smoothstep(0.85, 0.28, dist);
                rgb *= mix(1.0, vig, uVignette * 0.85);
              }

              // Fade/Dissolve/Crossfade (1) or Wipe (2)
              if (uTransitionMode == 1 && uTransitionProgress < 0.999) {
                rgb *= uTransitionProgress;
              } else if (uTransitionMode == 2 && uTransitionProgress < 0.999) {
                if (uv.x > uTransitionProgress) {
                  rgb = vec3(0.0);
                }
              }

              gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), sampleColor.a);
            }
        """
    }
}

@UnstableApi
class TransitionMatrixEffect(
    private val transition: TransitionSpec,
    private val clipDurationUs: Long
) : MatrixTransformation {

    override fun getMatrix(presentationTimeUs: Long): Matrix {
        val matrix = Matrix()
        val transUs = (transition.durationMs * 1000L).coerceAtMost(clipDurationUs / 2L).coerceAtLeast(1L)
        if (presentationTimeUs >= transUs) return matrix

        val rawT = (presentationTimeUs.toFloat() / transUs.toFloat()).coerceIn(0f, 1f)
        val eased = rawT * rawT * (3f - 2f * rawT)
        val inv = 1f - eased

        when (transition.type) {
            TransitionType.SLIDE_LEFT -> matrix.postTranslate(2f * inv, 0f)
            TransitionType.SLIDE_RIGHT -> matrix.postTranslate(-2f * inv, 0f)
            TransitionType.SLIDE_UP -> matrix.postTranslate(0f, -2f * inv)
            TransitionType.SLIDE_DOWN -> matrix.postTranslate(0f, 2f * inv)
            TransitionType.ZOOM -> {
                val scale = 0.5f + 0.5f * eased
                matrix.postScale(scale, scale)
            }
            else -> Unit
        }
        return matrix
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return transition.type !in setOf(
            TransitionType.SLIDE_LEFT,
            TransitionType.SLIDE_RIGHT,
            TransitionType.SLIDE_UP,
            TransitionType.SLIDE_DOWN,
            TransitionType.ZOOM
        )
    }
}
