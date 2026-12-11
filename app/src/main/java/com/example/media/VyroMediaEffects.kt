package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.opengl.GLES20
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.C
import androidx.media3.common.OverlaySettings
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.CanvasOverlay
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.StaticOverlaySettings
import com.example.R
import com.example.model.MaskType
import com.example.model.MediaType
import com.example.model.TextAnimationType
import com.example.model.TimelineClip
import com.example.model.TrackType
import com.example.model.VyroProject
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Real-time PCM 16-bit AudioProcessor applying per-clip volume, Fade In, and Fade Out
 * identically to preview playback during Media3 Transformer export.
 */
@UnstableApi
class VyroVolumeAndFadeAudioProcessor(
    private val clip: TimelineClip,
    private val trackMuted: Boolean = false
) : BaseAudioProcessor() {

    private var sampleRateHz = 44100
    private var channelCount = 2
    private var processedFrames: Long = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        sampleRateHz = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val bytesPerFrame = channelCount * 2
        val totalFramesInChunk = remaining / bytesPerFrame

        for (frame in 0 until totalFramesInChunk) {
            val localMs = ((processedFrames + frame) * 1000L) / sampleRateHz
            val gain = KeyframeEvaluator.evaluateAudioGainAt(clip, localMs, trackMuted)
            for (ch in 0 until channelCount) {
                val sample = inputBuffer.short
                val scaled = (sample * gain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                outputBuffer.putShort(scaled.toShort())
            }
        }
        // Handle any trailing odd bytes safely
        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }
        processedFrames += totalFramesInChunk
        outputBuffer.flip()
    }

    override fun onFlush() {
        processedFrames = 0L
    }

    override fun onReset() {
        processedFrames = 0L
    }
}

/**
 * Per-frame MatrixTransformation evaluating keyframes, shake, zoom pulses, mirror, and transitions
 * for each exported video/image clip.
 */
@UnstableApi
class VyroClipMatrixTransformation(
    private val clip: TimelineClip
) : MatrixTransformation {
    override fun getMatrix(presentationTimeUs: Long): Matrix {
        val timelineMs = clip.startMs + (presentationTimeUs / 1000L)
        val eval = KeyframeEvaluator.evaluateAt(clip, timelineMs)
        val matrix = Matrix()
        val sx = (eval.scale * eval.zoom).coerceIn(0.15f, 4.5f) * (if (eval.mirrorX) -1f else 1f)
        val sy = (eval.scale * eval.zoom).coerceIn(0.15f, 4.5f) * (if (eval.mirrorY) -1f else 1f)
        matrix.postScale(sx, sy)
        if (eval.rotationDeg != 0f) {
            matrix.postRotate(-eval.rotationDeg)
        }
        val tx = eval.posX * 0.9f + (eval.shakeX + eval.glitchOffsetPx * 0.4f) / 360f
        val ty = -eval.posY * 0.9f - (eval.shakeY / 360f)
        if (tx != 0f || ty != 0f) {
            matrix.postTranslate(tx, ty)
        }
        return matrix
    }
}

/**
 * Real OpenGL ES 2.0 Chroma Key shader effect removing green-screen backgrounds on video clips
 * during Media3 Transformer export (and ExoPlayer preview when attached).
 */
@UnstableApi
class VyroChromaKeyGlEffect(
    private val tolerance: Float
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return VyroChromaKeyShaderProgram(useHdr, tolerance)
    }
}

@UnstableApi
private class VyroChromaKeyShaderProgram(
    useHdr: Boolean,
    tolerance: Float
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity= */ 1) {

    private val glProgram: GlProgram
    private val minDiff = ((1f - tolerance.coerceIn(0.1f, 0.85f)) * 0.38f).coerceIn(0.06f, 0.34f)

    init {
        val vertexShader = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
            }
        """.trimIndent()
        val fragmentShader = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform float uMinDiff;
            varying vec2 vTexSamplingCoord;
            void main() {
                vec4 color = texture2D(uTexSampler, vTexSamplingCoord);
                float maxRB = max(color.r, color.b);
                float greenExcess = color.g - maxRB;
                if (color.g > 0.22 && greenExcess > uMinDiff) {
                    gl_FragColor = vec4(0.0, 0.0, 0.0, 0.0);
                } else if (color.g > 0.20 && greenExcess > (uMinDiff * 0.65)) {
                    float alpha = clamp((uMinDiff - greenExcess) / (uMinDiff * 0.35), 0.0, 1.0);
                    gl_FragColor = vec4(color.r, min(color.g, maxRB + 0.04), color.b, color.a * alpha);
                } else {
                    gl_FragColor = color;
                }
            }
        """.trimIndent()
        try {
            glProgram = GlProgram(vertexShader, fragmentShader)
            glProgram.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            glProgram.setFloatUniform("uMinDiff", minDiff)
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        runCatching { glProgram.delete() }
    }
}

/**
 * Composition-level CanvasOverlay rendering:
 * 1) Active OVERLAY image/cutout/sticker clips at exact timestamps with transforms, crop, masks, & chroma key
 * 2) All 31 visual effect overlays (Glow, Flash, Light Leaks, Lens Flare, Sparkles, Neon Edge, Aurora,
 *    RGB Split, Glitch, VHS, Pixelate, Film Grain, Vignette, Sepia/Noir, Negative, Cinema Bars, Split Mask)
 *    from both base clips and global TrackType.EFFECT layers
 * 3) All TrackType.TEXT titles & subtitles with custom fonts, animations, colors, & shadows
 * 4) Bottom-left VYRO9 watermark when showWatermark == true
 */
@UnstableApi
class VyroCompositionCanvasOverlay(
    private val context: Context,
    private val project: VyroProject,
    private val accentColorInt: Int,
    private val showWatermark: Boolean
) : CanvasOverlay(/* useInputFrameDimensions= */ true) {

    private val boldTypefaceCache = HashMap<String, Typeface>(24)
    private val reusablePath = Path()
    private val reusableRectF = RectF()
    private val reusableSrcRect = Rect()

    private data class CachedLayoutKey(
        val text: String,
        val fontId: String,
        val textSizePx: Int,
        val maxWidth: Int,
        val letterSpacingBucket: Int
    )

    private val staticLayoutCache = object : android.util.LruCache<CachedLayoutKey, Pair<StaticLayout, TextPaint>>(24) {}

    private fun resolveBoldTypeface(fontId: String): Typeface {
        return boldTypefaceCache.getOrPut(fontId) {
            val base = com.example.ui.theme.VyroFontCatalog.resolveAndroidTypeface(context, fontId)
            Typeface.create(base, Typeface.BOLD)
        }
    }

    private val overlayBitmaps: Map<String, Bitmap> by lazy {
        val loaded = mutableMapOf<String, Bitmap>()
        project.tracks
            .filter { it.visible && it.type == TrackType.OVERLAY }
            .flatMap { it.clips }
            .filter { it.mediaType == MediaType.IMAGE && it.mediaUri.isNotBlank() }
            .forEach { clip ->
                MediaInspector.loadBitmapFromClip(context, clip, 1280)?.let { raw ->
                    val processed = if (clip.transform.chromaKeyEnabled) {
                        MediaInspector.applyChromaKeyToBitmap(raw, clip.transform.chromaTolerance)
                    } else raw
                    loaded[clip.id] = processed
                }
            }
        loaded
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)

    override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
        return StaticOverlaySettings.Builder().build()
    }

    override fun onDraw(canvas: Canvas, presentationTimeUs: Long) {
        val timelineMs = presentationTimeUs / 1000L
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        // 1. Render active OVERLAY image clips
        val overlayClips = project.tracks
            .filter { it.visible && it.type == TrackType.OVERLAY }
            .sortedBy { it.orderIndex }
            .flatMap { it.clips }
            .filter { timelineMs in it.startMs..it.endMs && it.mediaType == MediaType.IMAGE }

        overlayClips.forEach { ovClip ->
            val bmp = overlayBitmaps[ovClip.id] ?: return@forEach
            val eval = KeyframeEvaluator.evaluateAt(ovClip, timelineMs)
            drawBitmapClipOnCanvas(canvas, bmp, ovClip, eval, w, h)
        }

        // 2. Render composite visual effects (active VIDEO clip + global EFFECT layers)
        val activeVideoClip = project.tracks
            .filter { it.visible && it.type == TrackType.VIDEO }
            .flatMap { it.clips }
            .firstOrNull { timelineMs in it.startMs..it.endMs }

        val activeEffectLayers = project.tracks
            .filter { it.visible && it.type == TrackType.EFFECT }
            .flatMap { it.clips }
            .filter { timelineMs in it.startMs..it.endMs }

        val baseState = activeVideoClip?.let { KeyframeEvaluator.evaluateAt(it, timelineMs) }
            ?: EvaluatedClipVisualState(0f, 0f, 1f, 0f, 1f, 1f)
        val eval = KeyframeEvaluator.mergeWithEffectLayers(baseState, activeEffectLayers, timelineMs)

        drawVisualEffectsOnCanvas(canvas, eval, activeVideoClip?.transform?.maskType ?: MaskType.NONE, timelineMs, w, h)

        // 3. Render active TEXT clips (titles & subtitles)
        val activeTextClips = project.tracks
            .filter { it.visible && it.type == TrackType.TEXT }
            .flatMap { it.clips }
            .filter { timelineMs in it.startMs..it.endMs && it.textConfig != null }

        activeTextClips.forEach { tClip ->
            drawTextClipOnCanvas(canvas, tClip, timelineMs, w, h)
        }

        // 4. Render bottom-left VYRO9 watermark for Free users
        if (showWatermark) {
            drawWatermarkOnCanvas(canvas, w, h)
        }
    }

    private fun drawBitmapClipOnCanvas(
        canvas: Canvas,
        bmp: Bitmap,
        clip: TimelineClip,
        eval: EvaluatedClipVisualState,
        w: Float,
        h: Float
    ) {
        val tf = clip.transform
        reusableSrcRect.set(
            (tf.cropLeft.coerceIn(0f, 0.85f) * bmp.width).toInt(),
            (tf.cropTop.coerceIn(0f, 0.85f) * bmp.height).toInt(),
            (tf.cropRight.coerceIn(0.15f, 1f) * bmp.width).toInt().coerceAtLeast(1),
            (tf.cropBottom.coerceIn(0.15f, 1f) * bmp.height).toInt().coerceAtLeast(1)
        )
        if (reusableSrcRect.width() <= 1 || reusableSrcRect.height() <= 1) return

        val aspect = reusableSrcRect.width().toFloat() / reusableSrcRect.height().toFloat()
        val drawW: Float
        val drawH: Float
        if (w / h > aspect) {
            drawH = h
            drawW = h * aspect
        } else {
            drawW = w
            drawH = w / aspect
        }

        canvas.save()
        val cx = w / 2f + eval.posX * w * 0.45f + eval.shakeX
        val cy = h / 2f + eval.posY * h * 0.45f + eval.shakeY
        canvas.translate(cx, cy)
        val totalScale = eval.scale * eval.zoom
        canvas.scale(
            totalScale * (if (eval.mirrorX) -1f else 1f),
            totalScale * (if (eval.mirrorY) -1f else 1f)
        )
        if (eval.rotationDeg != 0f) {
            canvas.rotate(eval.rotationDeg)
        }
        reusableRectF.set(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f)
        applyMaskClipPath(canvas, tf.maskType, reusableRectF)
        paint.reset()
        paint.isAntiAlias = true
        paint.isFilterBitmap = true
        paint.alpha = (eval.opacity.coerceIn(0f, 1f) * 255).toInt()
        canvas.drawBitmap(bmp, reusableSrcRect, reusableRectF, paint)
        canvas.restore()
    }

    private fun applyMaskClipPath(canvas: Canvas, maskType: MaskType, rect: RectF) {
        when (maskType) {
            MaskType.CIRCLE -> {
                reusablePath.reset()
                reusablePath.fillType = Path.FillType.WINDING
                reusablePath.addCircle(rect.centerX(), rect.centerY(), minOf(rect.width(), rect.height()) / 2f, Path.Direction.CW)
                canvas.clipPath(reusablePath)
            }
            MaskType.RECTANGLE -> {
                val r = minOf(rect.width(), rect.height()) * 0.08f
                reusablePath.reset()
                reusablePath.fillType = Path.FillType.WINDING
                reusablePath.addRoundRect(rect, r, r, Path.Direction.CW)
                canvas.clipPath(reusablePath)
            }
            MaskType.SPLIT_H -> {
                canvas.clipRect(rect.left, rect.top + rect.height() * 0.22f, rect.right, rect.bottom - rect.height() * 0.22f)
            }
            else -> Unit
        }
    }

    private fun drawVisualEffectsOnCanvas(
        canvas: Canvas,
        eval: EvaluatedClipVisualState,
        maskType: MaskType,
        timelineMs: Long,
        w: Float,
        h: Float
    ) {
        paint.reset()
        paint.isAntiAlias = true

        if (eval.glowIntensity > 0.02f) {
            paint.shader = RadialGradient(
                w / 2f, h / 2f, maxOf(w, h) * 0.65f,
                intArrayOf(
                    Color.argb((0.28f * eval.glowIntensity * 255).toInt(), Color.red(accentColorInt), Color.green(accentColorInt), Color.blue(accentColorInt)),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }

        if (eval.halationIntensity > 0.02f) {
            paint.shader = RadialGradient(
                w * 0.5f, h * 0.45f, maxOf(w, h) * 0.7f,
                intArrayOf(
                    Color.argb((0.22f * eval.halationIntensity * 255).toInt(), 255, 110, 64),
                    Color.argb((0.18f * eval.halationIntensity * 255).toInt(), 255, 64, 32),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }

        if (eval.duotoneIntensity > 0.02f) {
            val (cStart, cEnd) = when {
                eval.duotonePaletteParam < 0.33f -> Color.rgb(0, 229, 255) to Color.rgb(236, 72, 153)
                eval.duotonePaletteParam < 0.66f -> Color.rgb(245, 158, 11) to Color.rgb(124, 58, 237)
                else -> Color.rgb(16, 185, 129) to Color.rgb(30, 58, 138)
            }
            val a1 = (0.36f * eval.duotoneIntensity * 255).toInt().coerceIn(0, 255)
            val a2 = (0.38f * eval.duotoneIntensity * 255).toInt().coerceIn(0, 255)
            paint.shader = LinearGradient(
                0f, 0f, w, h,
                Color.argb(a1, Color.red(cStart), Color.green(cStart), Color.blue(cStart)),
                Color.argb(a2, Color.red(cEnd), Color.green(cEnd), Color.blue(cEnd)),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }

        if (eval.thermalIntensity > 0.02f) {
            val a = (0.34f * eval.thermalIntensity * 255).toInt().coerceIn(0, 255)
            paint.shader = LinearGradient(
                0f, h, w, 0f,
                intArrayOf(
                    Color.argb(a, 29, 78, 216),
                    Color.argb(a, 192, 38, 211),
                    Color.argb(a, 249, 115, 22),
                    Color.argb(a, 250, 204, 21)
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }

        if (eval.lightLeakIntensity > 0.02f) {
            paint.shader = LinearGradient(
                0f, 0f, w * 0.7f, h * 0.6f,
                intArrayOf(
                    Color.argb((0.42f * eval.lightLeakIntensity * 255).toInt(), 255, 122, 24),
                    Color.argb((0.18f * eval.lightLeakIntensity * 255).toInt(), 175, 0, 45),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }

        if (eval.prismRaysIntensity > 0.02f) {
            val a = (0.28f * eval.prismRaysIntensity * 255).toInt().coerceIn(0, 255)
            paint.shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb(a, 244, 63, 94),
                    Color.argb(a, 250, 204, 21),
                    Color.argb(a, 56, 189, 248),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }

        if (eval.lensFlareIntensity > 0.02f) {
            val cx = w * 0.76f
            val cy = h * 0.24f
            val radius = minOf(w, h) * 0.45f
            paint.shader = RadialGradient(
                cx, cy, radius,
                intArrayOf(
                    Color.argb((0.75f * eval.lensFlareIntensity * 255).toInt(), 255, 255, 255),
                    Color.argb((0.35f * eval.lensFlareIntensity * 255).toInt(), Color.red(accentColorInt), Color.green(accentColorInt), Color.blue(accentColorInt)),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, radius, paint)
            paint.shader = null
        }

        if (eval.rgbSplitIntensity > 0.02f || eval.glitchOffsetPx > 1f) {
            val bandH = h * 0.06f
            val yPos = ((timelineMs / 70L) % 9) * (h / 9f)
            val a = (0.28f * maxOf(eval.rgbSplitIntensity, 0.4f) * 255).toInt().coerceIn(0, 255)
            paint.color = Color.argb(a, 0, 255, 255)
            canvas.drawRect(0f, yPos, w, yPos + bandH, paint)
            paint.color = Color.argb(a, 255, 0, 85)
            canvas.drawRect(0f, yPos + bandH * 0.4f, w, yPos + bandH * 1.1f, paint)
        }

        if (eval.sparkleIntensity > 0.02f) {
            val count = (14 * eval.sparkleIntensity).toInt().coerceAtLeast(2)
            paint.color = Color.argb((0.75f * eval.sparkleIntensity * 255).toInt(), 255, 255, 255)
            for (i in 0 until count) {
                val sx = ((i * 137 + timelineMs / 120) % 100) / 100f * w
                val sy = ((i * 251 + timelineMs / 180) % 100) / 100f * h
                canvas.drawCircle(sx, sy, (w * 0.005f).coerceAtLeast(3f), paint)
            }
        }

        if (eval.rainIntensity > 0.02f) {
            val drops = (28 * eval.rainIntensity).toInt().coerceAtLeast(8)
            paint.color = Color.argb((0.42f * eval.rainIntensity * 255).toInt(), 210, 235, 255)
            paint.strokeWidth = (w * 0.0022f).coerceIn(1.5f, 3f)
            val tick = timelineMs / 16L
            for (i in 0 until drops) {
                val rx = ((i * 193 + tick * 7) % 1000) / 1000f * w
                val ry = ((i * 317 + tick * 23) % 1000) / 1000f * h
                canvas.drawLine(rx, ry, rx - w * 0.015f, ry + h * 0.055f, paint)
            }
        }

        if (eval.snowIntensity > 0.02f) {
            val flakes = (26 * eval.snowIntensity).toInt().coerceAtLeast(8)
            paint.color = Color.argb((0.78f * eval.snowIntensity * 255).toInt(), 255, 255, 255)
            val tick = timelineMs / 30L
            for (i in 0 until flakes) {
                val sx = ((i * 223 + tick * 3) % 1000) / 1000f * w
                val sy = ((i * 409 + tick * 7) % 1000) / 1000f * h
                val r = (w * 0.0035f).coerceAtLeast(2.2f) * if (i % 3 == 0) 1.6f else 1f
                canvas.drawCircle(sx, sy, r, paint)
            }
        }

        if (eval.auroraIntensity > 0.02f) {
            paint.shader = LinearGradient(
                0f, h * 0.2f, w, h * 0.85f,
                intArrayOf(
                    Color.argb((0.28f * eval.auroraIntensity * 255).toInt(), 34, 211, 238),
                    Color.argb((0.24f * eval.auroraIntensity * 255).toInt(), 168, 85, 247),
                    Color.argb((0.22f * eval.auroraIntensity * 255).toInt(), 52, 211, 153)
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }

        if (eval.vhsIntensity > 0.02f || eval.crtScanlinesIntensity > 0.02f) {
            val scanAlpha = maxOf(eval.vhsIntensity * 0.35f, eval.crtScanlinesIntensity * 0.42f)
            val step = if (eval.crtScanlinesIntensity > eval.vhsIntensity) 6f else 8f
            paint.color = Color.argb((scanAlpha * 255).toInt().coerceIn(0, 255), 0, 0, 0)
            paint.strokeWidth = 2f
            var y = ((timelineMs / 30L) % 8).toFloat()
            while (y < h) {
                canvas.drawLine(0f, y, w, y, paint)
                y += step
            }
        }

        if (eval.oldFilmIntensity > 0.02f) {
            val flickerAlpha = if (((timelineMs / 85L) % 5L) == 0L) 0.14f else 0.03f
            paint.color = Color.argb((flickerAlpha * eval.oldFilmIntensity * 255).toInt(), 255, 244, 214)
            canvas.drawRect(0f, 0f, w, h, paint)
            val scratchCount = (3 * eval.oldFilmIntensity).toInt().coerceAtLeast(1)
            paint.color = Color.argb((0.35f * eval.oldFilmIntensity * 255).toInt(), 255, 255, 255)
            paint.strokeWidth = 1.6f
            for (s in 0 until scratchCount) {
                val sx = ((s * 331 + (timelineMs / 90L) * 73) % 100) / 100f * w
                canvas.drawLine(sx, 0f, sx, h, paint)
            }
        }

        if (eval.pixelateIntensity > 0.02f) {
            val cell = 18f + 24f * eval.pixelateIntensity
            paint.color = Color.argb((0.16f * eval.pixelateIntensity * 255).toInt(), 0, 0, 0)
            paint.strokeWidth = 1.5f
            var x = 0f
            while (x < w) {
                canvas.drawLine(x, 0f, x, h, paint)
                x += cell
            }
            var y = 0f
            while (y < h) {
                canvas.drawLine(0f, y, w, y, paint)
                y += cell
            }
        }

        if (eval.grainIntensity > 0.02f) {
            val dots = (90 * eval.grainIntensity).toInt().coerceAtLeast(15)
            paint.color = Color.argb((0.20f * eval.grainIntensity * 255).toInt(), 255, 255, 255)
            for (i in 0 until dots) {
                val gx = ((i * 313 + timelineMs * 17) % 1000) / 1000f * w
                val gy = ((i * 577 + timelineMs * 29) % 1000) / 1000f * h
                canvas.drawRect(gx, gy, gx + 2.5f, gy + 2.5f, paint)
            }
        }

        if (eval.sepiaNoirIntensity > 0.02f) {
            paint.color = Color.argb((0.28f * eval.sepiaNoirIntensity * 255).toInt(), 112, 66, 20)
            canvas.drawRect(0f, 0f, w, h, paint)
        }

        if (eval.negativeInvert > 0.02f) {
            paint.color = Color.argb((eval.negativeInvert.coerceIn(0f, 1f) * 255).toInt(), 255, 255, 255)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                paint.blendMode = BlendMode.DIFFERENCE
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.blendMode = null
            } else {
                paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.XOR)
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.xfermode = null
            }
        }

        if (eval.neonEdgeIntensity > 0.02f) {
            strokePaint.color = Color.argb(
                (0.88f * eval.neonEdgeIntensity * 255).toInt(),
                Color.red(accentColorInt),
                Color.green(accentColorInt),
                Color.blue(accentColorInt)
            )
            strokePaint.strokeWidth = 10f * eval.neonEdgeIntensity + 3f
            canvas.drawRect(0f, 0f, w, h, strokePaint)
        }

        if (eval.lightSweepProgress in 0f..1f) {
            val sweepX = (eval.lightSweepProgress * 1.4f - 0.2f) * w
            val sweepW = w * 0.26f
            paint.shader = LinearGradient(
                sweepX - sweepW, 0f, sweepX + sweepW, h,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb(185, 255, 255, 255),
                    Color.argb(110, Color.red(accentColorInt), Color.green(accentColorInt), Color.blue(accentColorInt)),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }

        if (eval.vignetteIntensity > 0.02f) {
            paint.shader = RadialGradient(
                w / 2f, h / 2f, maxOf(w, h) * 0.72f,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb((0.84f * eval.vignetteIntensity * 255).toInt(), 0, 0, 0)
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }

        if (eval.flashAlpha > 0.02f) {
            paint.color = Color.argb((eval.flashAlpha.coerceIn(0f, 1f) * 255).toInt(), 255, 255, 255)
            canvas.drawRect(0f, 0f, w, h, paint)
        }

        // Geometric wipe transition masks (API 24+ safe)
        if (eval.wipeHorizontalProgress < 0.999f) {
            val openW = (w * eval.wipeHorizontalProgress.coerceIn(0f, 1f))
            val margin = (w - openW) / 2f
            paint.color = Color.BLACK
            if (margin > 0.5f) {
                canvas.drawRect(0f, 0f, margin, h, paint)
                canvas.drawRect(w - margin, 0f, w, h, paint)
            }
        }
        if (eval.wipeCircleProgress < 0.999f) {
            val maxRadius = kotlin.math.hypot((w / 2f).toDouble(), (h / 2f).toDouble()).toFloat()
            val radius = (maxRadius * eval.wipeCircleProgress.coerceIn(0f, 1f)).coerceAtLeast(1f)
            reusablePath.reset()
            reusablePath.fillType = Path.FillType.EVEN_ODD
            reusablePath.addRect(0f, 0f, w, h, Path.Direction.CW)
            reusablePath.addCircle(w / 2f, h / 2f, radius, Path.Direction.CW)
            paint.color = Color.BLACK
            canvas.drawPath(reusablePath, paint)
        }

        if (maskType == MaskType.CINEMA_BARS || maskType == MaskType.SPLIT_H || eval.letterboxAmount > 0.05f) {
            val barFactor = when {
                maskType == MaskType.SPLIT_H -> 0.22f
                maskType == MaskType.CINEMA_BARS -> 0.12f
                else -> 0.13f * eval.letterboxAmount.coerceIn(0f, 1f)
            }
            val barH = h * barFactor
            paint.color = Color.BLACK
            canvas.drawRect(0f, 0f, w, barH, paint)
            canvas.drawRect(0f, h - barH, w, h, paint)
        }
    }

    private fun drawTextClipOnCanvas(
        canvas: Canvas,
        tClip: TimelineClip,
        timelineMs: Long,
        w: Float,
        h: Float
    ) {
        val tc = tClip.textConfig ?: return
        val localMs = (timelineMs - tClip.startMs).coerceAtLeast(0L)
        val animProgress = (localMs / 450f).coerceIn(0f, 1f)

        val alphaFrac = when (tc.animIn) {
            TextAnimationType.FADE -> animProgress
            else -> tClip.transform.opacity
        }.coerceIn(0f, 1f)

        val yShiftPx = when (tc.animIn) {
            TextAnimationType.SLIDE_UP -> (1f - animProgress) * (h * 0.08f)
            else -> 0f
        }
        val scaleAnim = when (tc.animIn) {
            TextAnimationType.POP -> 0.65f + 0.35f * animProgress
            else -> 1f
        }
        val rawBaseText = if (tc.uppercase) tc.text.uppercase() else tc.text
        val shownText = if (tc.animIn == TextAnimationType.TYPEWRITER && localMs < 1400L) {
            val chars = (rawBaseText.length * (localMs / 1400f)).toInt().coerceIn(1, rawBaseText.length)
            rawBaseText.take(chars)
        } else rawBaseText

        if (shownText.isBlank()) return

        val scaleRatio = (minOf(w, h) / 720f).coerceAtLeast(0.75f)
        val targetTextSize = tc.fontSizeSp * 1.45f * scaleRatio
        val maxTextW = (w * 0.88f).toInt().coerceAtLeast(100)
        val spacingEm = tc.letterSpacingSp * 0.04f
        val layoutKey = CachedLayoutKey(
            text = shownText,
            fontId = tc.fontFamilyId,
            textSizePx = targetTextSize.roundToInt(),
            maxWidth = maxTextW,
            letterSpacingBucket = (spacingEm * 100).roundToInt()
        )

        val (staticLayout, cachedPaint) = staticLayoutCache.get(layoutKey) ?: run {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = resolveBoldTypeface(tc.fontFamilyId)
                textSize = targetTextSize
                letterSpacing = spacingEm
            }
            val layout = StaticLayout.Builder
                .obtain(shownText, 0, shownText.length, tp, maxTextW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
            (layout to tp).also { staticLayoutCache.put(layoutKey, it) }
        }

        cachedPaint.color = tc.colorHex.toInt()
        cachedPaint.alpha = (alphaFrac * 255).toInt()
        if (tc.hasShadow) {
            cachedPaint.setShadowLayer(
                tc.outlineWidth * 2.5f * scaleRatio,
                2.5f * scaleRatio,
                2.5f * scaleRatio,
                tc.outlineColorHex.toInt()
            )
        } else {
            cachedPaint.clearShadowLayer()
        }

        canvas.save()
        val cx = w / 2f + tClip.transform.posX * w * 0.42f
        val cy = h / 2f + tClip.transform.posY * h * 0.42f + yShiftPx
        canvas.translate(cx, cy)
        val totalScale = scaleAnim * tClip.transform.scale
        canvas.scale(totalScale, totalScale)
        if (tClip.transform.rotationDeg != 0f) {
            canvas.rotate(tClip.transform.rotationDeg)
        }

        // Caption background pill if non-transparent
        val bgColorInt = tc.bgColorHex.toInt()
        if (Color.alpha(bgColorInt) > 0) {
            var maxLineW = 0f
            for (line in 0 until staticLayout.lineCount) {
                maxLineW = maxOf(maxLineW, staticLayout.getLineWidth(line))
            }
            val padX = 18f * scaleRatio
            val padY = 10f * scaleRatio
            reusableRectF.set(
                -maxLineW / 2f - padX,
                -staticLayout.height / 2f - padY,
                maxLineW / 2f + padX,
                staticLayout.height / 2f + padY
            )
            paint.reset()
            paint.isAntiAlias = true
            paint.color = bgColorInt
            paint.alpha = (Color.alpha(bgColorInt) * alphaFrac).toInt().coerceIn(0, 255)
            val corner = 12f * scaleRatio
            canvas.drawRoundRect(reusableRectF, corner, corner, paint)
        }

        canvas.translate(-maxTextW / 2f, -staticLayout.height / 2f)
        staticLayout.draw(canvas)
        canvas.restore()
    }

    private fun drawWatermarkOnCanvas(canvas: Canvas, w: Float, h: Float) {
        val textPx = (w * 0.032f).coerceIn(22f, 58f)
        textPaint.reset()
        textPaint.isAntiAlias = true
        textPaint.color = Color.WHITE
        textPaint.textSize = textPx
        textPaint.typeface = resolveBoldTypeface("space_grotesk")
        textPaint.letterSpacing = 0.14f
        textPaint.setShadowLayer(4f, 1.5f, 1.5f, Color.argb(210, 0, 0, 0))

        val label = "VYRO9"
        val textW = textPaint.measureText(label)
        val padX = textPx * 0.55f
        val padY = textPx * 0.35f
        val boxW = textW + padX * 2
        val boxH = textPx + padY * 2

        val marginX = w * 0.04f
        val marginY = h * 0.045f
        val left = marginX
        val bottom = h - marginY
        val top = bottom - boxH
        reusableRectF.set(left, top, left + boxW, bottom)
        val radius = boxH * 0.28f

        paint.reset()
        paint.isAntiAlias = true
        paint.color = Color.argb(128, 8, 8, 14)
        canvas.drawRoundRect(reusableRectF, radius, radius, paint)

        strokePaint.color = Color.argb(95, 255, 255, 255)
        strokePaint.strokeWidth = 2f
        canvas.drawRoundRect(reusableRectF, radius, radius, strokePaint)

        val baselineY = reusableRectF.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, left + padX, baselineY, textPaint)
    }
}
