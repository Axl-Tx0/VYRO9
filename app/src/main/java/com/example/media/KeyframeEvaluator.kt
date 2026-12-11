package com.example.media

import com.example.model.ClipTransform
import com.example.model.EasingCurve
import com.example.model.EffectType
import com.example.model.Keyframe
import com.example.model.KeyframeProperty
import com.example.model.TimelineClip
import com.example.model.TransitionType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

data class EvaluatedClipVisualState(
    val posX: Float,
    val posY: Float,
    val scale: Float,
    val rotationDeg: Float,
    val opacity: Float,
    val zoom: Float,
    val flashAlpha: Float = 0f,
    val glitchOffsetPx: Float = 0f,
    val shakeX: Float = 0f,
    val shakeY: Float = 0f,
    val blurRadius: Float = 0f,
    val vignetteIntensity: Float = 0f,
    val glowIntensity: Float = 0f,
    val grainIntensity: Float = 0f,
    val rgbSplitIntensity: Float = 0f,
    val lightLeakIntensity: Float = 0f,
    val lensFlareIntensity: Float = 0f,
    val sparkleIntensity: Float = 0f,
    val colorSaturation: Float = 1f,
    val colorContrast: Float = 1f,
    val colorWarmth: Float = 0f,
    val mirrorX: Boolean = false,
    val mirrorY: Boolean = false,
    val neonEdgeIntensity: Float = 0f,
    val auroraIntensity: Float = 0f,
    val vhsIntensity: Float = 0f,
    val pixelateIntensity: Float = 0f,
    val sepiaNoirIntensity: Float = 0f,
    val letterboxAmount: Float = 0f,
    val negativeInvert: Float = 0f
)

object KeyframeEvaluator {
    fun evaluateAt(clip: TimelineClip, timelinePositionMs: Long): EvaluatedClipVisualState {
        val localMs = (timelinePositionMs - clip.startMs).coerceIn(0L, clip.durationMs.coerceAtLeast(1L))
        val base = clip.transform

        var posX = interpolateProperty(clip.keyframes, KeyframeProperty.POS_X, localMs, base.posX)
        var posY = interpolateProperty(clip.keyframes, KeyframeProperty.POS_Y, localMs, base.posY)
        var scale = interpolateProperty(clip.keyframes, KeyframeProperty.SCALE, localMs, base.scale)
        var rotation = interpolateProperty(clip.keyframes, KeyframeProperty.ROTATION, localMs, base.rotationDeg)
        var opacity = interpolateProperty(clip.keyframes, KeyframeProperty.OPACITY, localMs, base.opacity)
        var zoom = interpolateProperty(clip.keyframes, KeyframeProperty.ZOOM, localMs, base.zoom)

        var flashAlpha = 0f
        var glitchOffset = 0f
        var blurRadius = 0f

        // Evaluate Transition In
        if (clip.transitionIn != TransitionType.NONE && localMs < clip.transitionInDurationMs && clip.transitionInDurationMs > 0) {
            val p = (localMs.toFloat() / clip.transitionInDurationMs.toFloat()).coerceIn(0f, 1f)
            val eased = applyEasing(p, EasingCurve.EASE_OUT)
            val intensity = clip.transitionInIntensity
            when (clip.transitionIn) {
                TransitionType.FADE_IN, TransitionType.CROSS_DISSOLVE -> opacity *= eased
                TransitionType.ZOOM_IN -> zoom *= (1f + (1f - eased) * 0.85f * intensity)
                TransitionType.ZOOM_OUT -> zoom *= (0.55f + eased * 0.45f)
                TransitionType.SLIDE -> posX += (1f - eased) * 0.9f * intensity
                TransitionType.SPIN -> rotation += (1f - eased) * 180f * intensity
                TransitionType.FLASH -> flashAlpha = maxOf(flashAlpha, (1f - eased) * 0.85f * intensity)
                TransitionType.GLITCH -> glitchOffset = maxOf(glitchOffset, (1f - eased) * 28f * intensity)
                TransitionType.MOTION_BLUR -> blurRadius = maxOf(blurRadius, (1f - eased) * 14f * intensity)
                TransitionType.FADE_OUT, TransitionType.NONE -> Unit
            }
        }

        // Evaluate Transition Out
        val remainingMs = clip.durationMs - localMs
        if (clip.transitionOut != TransitionType.NONE && remainingMs < clip.transitionOutDurationMs && clip.transitionOutDurationMs > 0) {
            val p = (remainingMs.toFloat() / clip.transitionOutDurationMs.toFloat()).coerceIn(0f, 1f)
            val eased = applyEasing(p, EasingCurve.EASE_IN)
            when (clip.transitionOut) {
                TransitionType.FADE_OUT, TransitionType.CROSS_DISSOLVE -> opacity *= eased
                TransitionType.ZOOM_OUT -> zoom *= (0.65f + eased * 0.35f)
                TransitionType.ZOOM_IN -> zoom *= (1f + (1f - eased) * 0.7f)
                TransitionType.SLIDE -> posX -= (1f - eased) * 0.9f
                TransitionType.SPIN -> rotation -= (1f - eased) * 180f
                TransitionType.FLASH -> flashAlpha = maxOf(flashAlpha, (1f - eased) * 0.8f)
                TransitionType.GLITCH -> glitchOffset = maxOf(glitchOffset, (1f - eased) * 24f)
                TransitionType.MOTION_BLUR -> blurRadius = maxOf(blurRadius, (1f - eased) * 12f)
                TransitionType.FADE_IN, TransitionType.NONE -> Unit
            }
        }

        // Evaluate Active Effects
        var shakeX = 0f
        var shakeY = 0f
        var vignette = 0f
        var glow = 0f
        var grain = 0f
        var rgbSplit = 0f
        var lightLeak = 0f
        var lensFlare = 0f
        var sparkle = 0f
        var saturation = 1f
        var contrast = 1f
        var warmth = 0f
        var mirrorX = false
        var mirrorY = false
        var neonEdge = 0f
        var aurora = 0f
        var vhs = 0f
        var pixelate = 0f
        var sepiaNoir = 0f
        var letterbox = 0f
        var negativeInvert = 0f

        val tSec = localMs / 1000f
        clip.effects.filter { it.enabled }.forEach { ef ->
            val i = ef.intensity.coerceIn(0f, 1f)
            when (ef.type) {
                EffectType.SHAKE -> {
                    val freq = 14f + ef.paramA * 22f
                    val amp = 18f * i * (0.4f + ef.paramB)
                    shakeX += sin(tSec * freq * 2f * PI.toFloat()) * amp
                    shakeY += cos(tSec * freq * 1.7f * PI.toFloat()) * amp * 0.75f
                }
                EffectType.ZOOM -> {
                    val pulse = 1f + 0.16f * i * (0.5f + 0.5f * sin(tSec * (2f + ef.paramB * 6f)))
                    zoom *= pulse
                }
                EffectType.VELOCITY -> {
                    val pulse = 1f + 0.22f * i * sin(tSec * (3f + ef.paramA * 5f)).pow(2)
                    zoom *= pulse
                }
                EffectType.CAMERA_MOVEMENT -> {
                    posX += sin(tSec * 1.5f) * 0.08f * i * (0.5f + ef.paramA)
                    posY += cos(tSec * 1.2f) * 0.05f * i * (0.5f + ef.paramB)
                }
                EffectType.SPIN_PULSE -> {
                    val speed = 2f + ef.paramA * 6f
                    val maxAngle = 14f + ef.paramB * 30f
                    rotation += sin(tSec * speed) * maxAngle * i
                }
                EffectType.MIRROR_FLIP -> {
                    if (ef.paramA >= 0.35f) mirrorX = !mirrorX
                    if (ef.paramB >= 0.65f) mirrorY = !mirrorY
                }
                EffectType.BOUNCE_DROP -> {
                    val freq = 3f + ef.paramA * 7f
                    val bounce = kotlin.math.abs(sin(tSec * freq * PI.toFloat()))
                    shakeY -= bounce * 26f * i * (0.4f + ef.paramB)
                    zoom *= (1f + bounce * 0.08f * i)
                }
                EffectType.MOTION_BLUR -> blurRadius = maxOf(blurRadius, 8f * i)
                EffectType.BLUR -> blurRadius = maxOf(blurRadius, 20f * i * (0.4f + ef.paramA))
                EffectType.GLOW -> glow = maxOf(glow, i)
                EffectType.FLASH -> {
                    val wave = ((sin(tSec * 8f) + 1f) * 0.5f).pow(3)
                    flashAlpha = maxOf(flashAlpha, wave * 0.65f * i)
                }
                EffectType.STROBE -> {
                    val hz = 6f + ef.paramA * 14f
                    val on = ((tSec * hz).toInt() % 2) == 0
                    if (on) flashAlpha = maxOf(flashAlpha, 0.45f * i * (0.4f + ef.paramB))
                }
                EffectType.NEON_EDGE -> neonEdge = maxOf(neonEdge, i)
                EffectType.AURORA_GLOW -> aurora = maxOf(aurora, i)
                EffectType.LIGHT_LEAKS -> lightLeak = maxOf(lightLeak, i)
                EffectType.LENS_FLARE -> lensFlare = maxOf(lensFlare, i)
                EffectType.SPARKLES -> sparkle = maxOf(sparkle, i)
                EffectType.RGB_SPLIT, EffectType.CHROMATIC_ABERRATION -> rgbSplit = maxOf(rgbSplit, i)
                EffectType.GLITCH, EffectType.DISTORTION -> {
                    val burst = if (((tSec * 9f).toInt() % 3) == 0) 1f else 0.25f
                    glitchOffset = maxOf(glitchOffset, 20f * i * burst)
                    rgbSplit = maxOf(rgbSplit, i * 0.7f)
                }
                EffectType.VHS_TAPE -> {
                    vhs = maxOf(vhs, i)
                    grain = maxOf(grain, i * 0.7f)
                    rgbSplit = maxOf(rgbSplit, i * 0.45f)
                }
                EffectType.PIXELATE -> pixelate = maxOf(pixelate, i)
                EffectType.MIRAGE_WAVE -> {
                    val spd = 4f + ef.paramB * 8f
                    shakeX += sin(tSec * spd) * 14f * i * (0.4f + ef.paramA)
                    blurRadius = maxOf(blurRadius, 3f * i)
                }
                EffectType.FILM_GRAIN -> grain = maxOf(grain, i)
                EffectType.VIGNETTE -> vignette = maxOf(vignette, i)
                EffectType.SHARPEN -> contrast += 0.28f * i
                EffectType.COLOR_GRADING -> {
                    saturation = 0.6f + ef.paramA * 1.1f * i + (1f - i) * 0.4f
                    warmth = (ef.paramB - 0.5f) * 2f * i
                    contrast += 0.12f * i
                }
                EffectType.SEPIA_NOIR -> {
                    sepiaNoir = maxOf(sepiaNoir, i)
                    saturation = (1f - i * 0.9f).coerceIn(0f, 1f)
                    contrast += 0.25f * ef.paramB * i
                }
                EffectType.LETTERBOX_239 -> {
                    letterbox = maxOf(letterbox, i * (0.6f + 0.4f * ef.paramA))
                    contrast += 0.15f * ef.paramB * i
                }
                EffectType.NEGATIVE_INVERT -> negativeInvert = maxOf(negativeInvert, i)
            }
        }

        return EvaluatedClipVisualState(
            posX = posX,
            posY = posY,
            scale = scale.coerceIn(0.1f, 5f),
            rotationDeg = rotation,
            opacity = opacity.coerceIn(0f, 1f),
            zoom = zoom.coerceIn(0.2f, 5f),
            flashAlpha = flashAlpha.coerceIn(0f, 1f),
            glitchOffsetPx = glitchOffset,
            shakeX = shakeX,
            shakeY = shakeY,
            blurRadius = blurRadius,
            vignetteIntensity = vignette,
            glowIntensity = glow,
            grainIntensity = grain,
            rgbSplitIntensity = rgbSplit,
            lightLeakIntensity = lightLeak,
            lensFlareIntensity = lensFlare,
            sparkleIntensity = sparkle,
            colorSaturation = saturation,
            colorContrast = contrast,
            colorWarmth = warmth,
            mirrorX = mirrorX,
            mirrorY = mirrorY,
            neonEdgeIntensity = neonEdge,
            auroraIntensity = aurora,
            vhsIntensity = vhs,
            pixelateIntensity = pixelate,
            sepiaNoirIntensity = sepiaNoir,
            letterboxAmount = letterbox,
            negativeInvert = negativeInvert
        )
    }

    private fun interpolateProperty(
        keyframes: List<Keyframe>,
        property: KeyframeProperty,
        localMs: Long,
        fallback: Float
    ): Float {
        val matching = keyframes
            .filter { it.property == property }
            .sortedBy { it.timeOffsetMs }
        if (matching.isEmpty()) return fallback
        if (localMs <= matching.first().timeOffsetMs) return matching.first().value
        if (localMs >= matching.last().timeOffsetMs) return matching.last().value

        for (i in 0 until matching.size - 1) {
            val a = matching[i]
            val b = matching[i + 1]
            if (localMs in a.timeOffsetMs..b.timeOffsetMs) {
                val span = (b.timeOffsetMs - a.timeOffsetMs).coerceAtLeast(1L)
                val rawT = (localMs - a.timeOffsetMs).toFloat() / span.toFloat()
                val easedT = applyEasing(rawT, b.curve)
                return a.value + (b.value - a.value) * easedT
            }
        }
        return fallback
    }

    fun applyEasing(t: Float, curve: EasingCurve): Float {
        val x = t.coerceIn(0f, 1f)
        return when (curve) {
            EasingCurve.LINEAR -> x
            EasingCurve.EASE_IN -> x * x * x
            EasingCurve.EASE_OUT -> 1f - (1f - x).pow(3)
            EasingCurve.EASE_IN_OUT -> if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
            EasingCurve.VELOCITY_SNAP -> {
                // Fast initial spike with smooth settle for AMV velocity curves
                if (x < 0.25f) {
                    (x / 0.25f).pow(0.45f) * 0.72f
                } else {
                    0.72f + 0.28f * ((x - 0.25f) / 0.75f).pow(1.6f)
                }
            }
        }
    }

    fun mergeWithEffectLayers(
        base: EvaluatedClipVisualState,
        activeEffectLayerClips: List<TimelineClip>,
        timelinePositionMs: Long
    ): EvaluatedClipVisualState {
        if (activeEffectLayerClips.isEmpty()) return base
        var merged = base
        activeEffectLayerClips.forEach { layerClip ->
            val layerEval = evaluateAt(layerClip, timelinePositionMs)
            merged = merged.copy(
                shakeX = merged.shakeX + layerEval.shakeX,
                shakeY = merged.shakeY + layerEval.shakeY,
                zoom = merged.zoom * layerEval.zoom,
                flashAlpha = maxOf(merged.flashAlpha, layerEval.flashAlpha),
                glitchOffsetPx = maxOf(merged.glitchOffsetPx, layerEval.glitchOffsetPx),
                blurRadius = maxOf(merged.blurRadius, layerEval.blurRadius),
                vignetteIntensity = maxOf(merged.vignetteIntensity, layerEval.vignetteIntensity),
                glowIntensity = maxOf(merged.glowIntensity, layerEval.glowIntensity),
                grainIntensity = maxOf(merged.grainIntensity, layerEval.grainIntensity),
                rgbSplitIntensity = maxOf(merged.rgbSplitIntensity, layerEval.rgbSplitIntensity),
                lightLeakIntensity = maxOf(merged.lightLeakIntensity, layerEval.lightLeakIntensity),
                lensFlareIntensity = maxOf(merged.lensFlareIntensity, layerEval.lensFlareIntensity),
                sparkleIntensity = maxOf(merged.sparkleIntensity, layerEval.sparkleIntensity),
                mirrorX = merged.mirrorX || layerEval.mirrorX,
                mirrorY = merged.mirrorY || layerEval.mirrorY,
                neonEdgeIntensity = maxOf(merged.neonEdgeIntensity, layerEval.neonEdgeIntensity),
                auroraIntensity = maxOf(merged.auroraIntensity, layerEval.auroraIntensity),
                vhsIntensity = maxOf(merged.vhsIntensity, layerEval.vhsIntensity),
                pixelateIntensity = maxOf(merged.pixelateIntensity, layerEval.pixelateIntensity),
                sepiaNoirIntensity = maxOf(merged.sepiaNoirIntensity, layerEval.sepiaNoirIntensity),
                letterboxAmount = maxOf(merged.letterboxAmount, layerEval.letterboxAmount),
                negativeInvert = maxOf(merged.negativeInvert, layerEval.negativeInvert)
            )
        }
        return merged
    }

    fun evaluateAudioGainAt(
        clip: TimelineClip,
        localPositionMs: Long,
        trackMuted: Boolean = false
    ): Float {
        if (trackMuted || clip.muted || clip.volume <= 0.001f) return 0f
        val dur = clip.durationMs.coerceAtLeast(1L)
        val local = localPositionMs.coerceIn(0L, dur)
        var fadeFactor = 1f
        if (clip.fadeInMs > 0L && local < clip.fadeInMs) {
            fadeFactor *= (local.toFloat() / clip.fadeInMs.toFloat()).coerceIn(0f, 1f)
        }
        val remaining = dur - local
        if (clip.fadeOutMs > 0L && remaining < clip.fadeOutMs) {
            fadeFactor *= (remaining.toFloat() / clip.fadeOutMs.toFloat()).coerceIn(0f, 1f)
        }
        return (clip.volume * fadeFactor).coerceIn(0f, 1.5f)
    }
}
