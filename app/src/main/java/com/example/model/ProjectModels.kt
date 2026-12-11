package com.example.model

import com.squareup.moshi.JsonClass
import java.util.UUID

enum class AspectRatioPreset(
    val label: String,
    val ratioFloat: Float,
    val widthMultiplier: Int,
    val heightMultiplier: Int
) {
    RATIO_16_9("16:9", 16f / 9f, 16, 9),
    RATIO_9_16("9:16", 9f / 16f, 9, 16),
    RATIO_1_1("1:1", 1f, 1, 1),
    RATIO_4_5("4:5", 4f / 5f, 4, 5);

    companion object {
        fun fromLabel(label: String?): AspectRatioPreset =
            entries.firstOrNull { it.label == label } ?: RATIO_16_9
    }
}

enum class ExportResolution(
    val label: String,
    val badge: String,
    val shortSidePx: Int
) {
    RES_720P("720p", "HD", 720),
    RES_1080P("1080p", "FHD", 1080),
    RES_2K("2K", "QHD", 1440),
    RES_4K("4K", "UHD", 2160);

    fun dimensionsFor(aspectRatio: AspectRatioPreset): Pair<Int, Int> {
        val (w, h) = when (aspectRatio) {
            AspectRatioPreset.RATIO_16_9 -> (shortSidePx * 16 / 9) to shortSidePx
            AspectRatioPreset.RATIO_9_16 -> shortSidePx to (shortSidePx * 16 / 9)
            AspectRatioPreset.RATIO_1_1 -> shortSidePx to shortSidePx
            AspectRatioPreset.RATIO_4_5 -> shortSidePx to (shortSidePx * 5 / 4)
        }
        // Hardware encoders require even dimensions
        return (w and 1.inv()) to (h and 1.inv())
    }

    companion object {
        fun fromLabel(label: String?): ExportResolution =
            entries.firstOrNull { it.label == label } ?: RES_1080P
    }
}

enum class ExportFps(val value: Int) {
    FPS_24(24),
    FPS_30(30),
    FPS_60(60);

    companion object {
        fun fromInt(fps: Int?): ExportFps =
            entries.firstOrNull { it.value == fps } ?: FPS_30
    }
}

enum class ExportQuality(val label: String, val bitrateMbps: Int) {
    LOW("Baja (Rápida)", 4),
    MEDIUM("Media", 8),
    HIGH("Alta (Recomendada)", 16),
    MAX("Máxima (Studio)", 28)
}

enum class ExportFormat(val label: String, val mimeType: String, val extension: String) {
    MP4_H264("MP4 (H.264)", "video/avc", "mp4"),
    MP4_HEVC("MP4 (HEVC)", "video/hevc", "mp4")
}

enum class PreviewQuality(val id: String, val label: String) {
    AUTO("AUTO", "Automática"),
    LOW("LOW", "Rendimiento (Proxy)"),
    HIGH("HIGH", "Alta calidad");

    companion object {
        fun fromId(id: String?): PreviewQuality =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class TrackType(val label: String) {
    VIDEO("Video"),
    OVERLAY("Superposición"),
    TEXT("Texto"),
    AUDIO("Audio"),
    EFFECT("Efectos")
}

enum class MediaType {
    VIDEO,
    IMAGE,
    AUDIO,
    TEXT,
    EFFECT_LAYER
}

enum class EasingCurve(val label: String) {
    LINEAR("Lineal"),
    EASE_IN("Entrada suave"),
    EASE_OUT("Salida suave"),
    EASE_IN_OUT("Curva S"),
    VELOCITY_SNAP("Velocity AMV")
}

enum class KeyframeProperty(val label: String, val defaultVal: Float, val minVal: Float, val maxVal: Float) {
    POS_X("Posición X", 0f, -1f, 1f),
    POS_Y("Posición Y", 0f, -1f, 1f),
    SCALE("Escala", 1f, 0.2f, 3.0f),
    ROTATION("Rotación", 0f, -360f, 360f),
    OPACITY("Opacidad", 1f, 0f, 1f),
    ZOOM("Zoom", 1f, 0.5f, 3.0f)
}

@JsonClass(generateAdapter = true)
data class Keyframe(
    val id: String = UUID.randomUUID().toString().take(8),
    val timeOffsetMs: Long = 0L,
    val property: KeyframeProperty = KeyframeProperty.SCALE,
    val value: Float = 1f,
    val curve: EasingCurve = EasingCurve.EASE_IN_OUT
)

enum class EffectCategory(val label: String) {
    MOVEMENT("Movimiento"),
    LIGHTING("Iluminación"),
    DISTORTION("Distorsión"),
    CINEMATIC("Cinematográficos")
}

enum class EffectType(val label: String, val category: EffectCategory, val paramALabel: String, val paramBLabel: String) {
    // Movimiento
    SHAKE("Shake", EffectCategory.MOVEMENT, "Frecuencia", "Amplitud"),
    ZOOM("Zoom", EffectCategory.MOVEMENT, "Factor", "Pulso"),
    MOTION_BLUR("Motion Blur", EffectCategory.MOVEMENT, "Ángulo", "Arrastre"),
    VELOCITY("Velocity", EffectCategory.MOVEMENT, "Pico", "Suavizado"),
    CAMERA_MOVEMENT("Camera Movement", EffectCategory.MOVEMENT, "Paneo", "Inclinación"),
    SPIN_PULSE("Giro rítmico", EffectCategory.MOVEMENT, "Velocidad", "Ángulo"),
    MIRROR_FLIP("Espejo / Flip", EffectCategory.MOVEMENT, "Horizontal", "Vertical"),
    BOUNCE_DROP("Rebote Drop", EffectCategory.MOVEMENT, "Frecuencia", "Altura"),
    HEARTBEAT("Latido", EffectCategory.MOVEMENT, "Ritmo", "Pulso"),
    WHIP_PAN("Barrido rápido", EffectCategory.MOVEMENT, "Dirección", "Velocidad"),
    // Iluminación
    GLOW("Glow", EffectCategory.LIGHTING, "Radio", "Umbral"),
    FLASH("Flash", EffectCategory.LIGHTING, "Destello", "Caída"),
    LIGHT_LEAKS("Light Leaks", EffectCategory.LIGHTING, "Calidez", "Velocidad"),
    LENS_FLARE("Lens Flare", EffectCategory.LIGHTING, "Posición", "Brillo"),
    SPARKLES("Destellos", EffectCategory.LIGHTING, "Densidad", "Centelleo"),
    NEON_EDGE("Borde Neón", EffectCategory.LIGHTING, "Grosor", "Brillo"),
    STROBE("Estrobo", EffectCategory.LIGHTING, "Frecuencia", "Contraste"),
    AURORA_GLOW("Aurora", EffectCategory.LIGHTING, "Matiz", "Flujo"),
    PRISM_RAYS("Rayos prisma", EffectCategory.LIGHTING, "Ángulo", "Brillo"),
    RAIN_OVERLAY("Lluvia cine", EffectCategory.LIGHTING, "Densidad", "Velocidad"),
    SNOW_PARTICLES("Nieve suave", EffectCategory.LIGHTING, "Copos", "Brisa"),
    // Distorsión
    RGB_SPLIT("RGB Split", EffectCategory.DISTORTION, "Separación", "Ángulo"),
    GLITCH("Glitch", EffectCategory.DISTORTION, "Bloques", "Frecuencia"),
    CHROMATIC_ABERRATION("Chromatic Aberration", EffectCategory.DISTORTION, "Desfase", "Borde"),
    DISTORTION("Distorsión", EffectCategory.DISTORTION, "Onda", "Turbulencia"),
    VHS_TAPE("VHS Retro", EffectCategory.DISTORTION, "Líneas", "Ruido"),
    PIXELATE("Pixelado", EffectCategory.DISTORTION, "Bloque", "Mezcla"),
    MIRAGE_WAVE("Onda Espejismo", EffectCategory.DISTORTION, "Amplitud", "Velocidad"),
    THERMAL("Mapa térmico", EffectCategory.DISTORTION, "Calor", "Contraste"),
    SCANLINES_CRT("CRT Retro", EffectCategory.DISTORTION, "Rejilla", "Curvatura"),
    // Cinematográficos
    BLUR("Blur", EffectCategory.CINEMATIC, "Radio", "Suavizado"),
    FILM_GRAIN("Film Grain", EffectCategory.CINEMATIC, "Tamaño", "Contraste"),
    VIGNETTE("Vignette", EffectCategory.CINEMATIC, "Cierre", "Suavizado"),
    SHARPEN("Sharpen", EffectCategory.CINEMATIC, "Nitidez", "Detalle"),
    COLOR_GRADING("Color Grading", EffectCategory.CINEMATIC, "Saturación", "Temperatura"),
    SEPIA_NOIR("Noir / Sepia", EffectCategory.CINEMATIC, "Tono Sepia", "Contraste"),
    LETTERBOX_239("Cine 2.39:1", EffectCategory.CINEMATIC, "Apertura", "Contraste"),
    NEGATIVE_INVERT("Negativo", EffectCategory.CINEMATIC, "Mezcla", "Brillo"),
    HALATION("Halación 35mm", EffectCategory.CINEMATIC, "Radio", "Calidez"),
    DUOTONE("Duotono", EffectCategory.CINEMATIC, "Paleta", "Mezcla"),
    OLD_FILM("Película antigua", EffectCategory.CINEMATIC, "Rayas", "Parpadeo")
}

@JsonClass(generateAdapter = true)
data class AppliedEffect(
    val id: String = UUID.randomUUID().toString().take(8),
    val type: EffectType = EffectType.GLOW,
    val intensity: Float = 0.65f,
    val paramA: Float = 0.5f,
    val paramB: Float = 0.5f,
    val enabled: Boolean = true
)

enum class TransitionType(val label: String) {
    NONE("Ninguna"),
    FADE_IN("Fade In"),
    FADE_OUT("Fade Out"),
    CROSS_DISSOLVE("Cross Dissolve"),
    BLUR_DISSOLVE("Disolver Blur"),
    ZOOM_IN("Zoom In"),
    ZOOM_OUT("Zoom Out"),
    MOTION_BLUR("Motion Blur"),
    FLASH("Flash"),
    GLITCH("Glitch"),
    SLIDE("Slide"),
    SLIDE_LEFT("Slide Izquierda"),
    SLIDE_RIGHT("Slide Derecha"),
    SLIDE_UP("Slide Arriba"),
    SLIDE_DOWN("Slide Abajo"),
    WIPE_HORIZONTAL("Cortina Horizontal"),
    WIPE_CIRCLE("Iris Circular"),
    SPIN("Spin"),
    ROTATE_ZOOM("Giro + Zoom"),
    SHAKE_IMPACT("Impacto Shake"),
    LIGHT_SWEEP("Barrido Luz")
}

enum class TextAnimationType(val label: String) {
    NONE("Ninguna"),
    FADE("Fade"),
    SLIDE_UP("Deslizar arriba"),
    POP("Pop elástico"),
    TYPEWRITER("Máquina de escribir"),
    GLITCH("Glitch")
}

enum class MaskType(val label: String) {
    NONE("Sin máscara"),
    CIRCLE("Círculo"),
    RECTANGLE("Rectángulo"),
    SPLIT_H("División horizontal"),
    CINEMA_BARS("Barras cine 2.39:1")
}

@JsonClass(generateAdapter = true)
data class TextStyleConfig(
    val text: String = "VYRO9 Studio",
    val fontFamilyId: String = "space_grotesk",
    val fontSizeSp: Float = 28f,
    val colorHex: Long = 0xFFFFFFFF,
    val outlineColorHex: Long = 0xFF000000,
    val outlineWidth: Float = 2f,
    val hasShadow: Boolean = true,
    val animIn: TextAnimationType = TextAnimationType.POP,
    val animOut: TextAnimationType = TextAnimationType.FADE,
    val bgColorHex: Long = 0x00000000,
    val letterSpacingSp: Float = 0f,
    val uppercase: Boolean = false
)

@JsonClass(generateAdapter = true)
data class ClipTransform(
    val posX: Float = 0f,
    val posY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val zoom: Float = 1f,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val chromaKeyEnabled: Boolean = false,
    val chromaTolerance: Float = 0.35f,
    val maskType: MaskType = MaskType.NONE
)

@JsonClass(generateAdapter = true)
data class TimelineClip(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String = "Clip",
    val mediaUri: String = "",
    val mediaType: MediaType = MediaType.VIDEO,
    val startMs: Long = 0L,
    val durationMs: Long = 5000L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 5000L,
    val sourceDurationMs: Long = 5000L,
    val speed: Float = 1f,
    val volume: Float = 1f,
    val muted: Boolean = false,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val transform: ClipTransform = ClipTransform(),
    val keyframes: List<Keyframe> = emptyList(),
    val effects: List<AppliedEffect> = emptyList(),
    val transitionIn: TransitionType = TransitionType.NONE,
    val transitionInDurationMs: Long = 450L,
    val transitionInIntensity: Float = 0.8f,
    val transitionOut: TransitionType = TransitionType.NONE,
    val transitionOutDurationMs: Long = 450L,
    val textConfig: TextStyleConfig? = null,
    val waveformSamples: List<Float> = emptyList(),
    val beatMarkersMs: List<Long> = emptyList(),
    val thumbnailPath: String? = null
) {
    val endMs: Long get() = startMs + durationMs
}

@JsonClass(generateAdapter = true)
data class TimelineTrack(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String = "Video",
    val type: TrackType = TrackType.VIDEO,
    val orderIndex: Int = 0,
    val muted: Boolean = false,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val clips: List<TimelineClip> = emptyList()
)

@JsonClass(generateAdapter = true)
data class VyroProject(
    val id: String = "proj_${UUID.randomUUID().toString().replace("-", "").take(12)}",
    val userId: String = "",
    val name: String = "Nuevo proyecto",
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.RATIO_16_9,
    val resolution: ExportResolution = ExportResolution.RES_1080P,
    val fps: ExportFps = ExportFps.FPS_30,
    val tracks: List<TimelineTrack> = defaultTracks(),
    val beatBpm: Int = 128,
    val autoSaveEnabled: Boolean = true,
    val templateTag: String? = null,
    val isAutoTitle: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val totalDurationMs: Long
        get() = tracks.flatMap { it.clips }.maxOfOrNull { it.endMs } ?: 0L

    val totalClipCount: Int
        get() = tracks.sumOf { it.clips.size }

    val primaryThumbnailPath: String?
        get() = tracks
            .firstOrNull { it.type == TrackType.VIDEO }
            ?.clips
            ?.firstOrNull { !it.thumbnailPath.isNullOrBlank() }
            ?.thumbnailPath

    val detectedMediaTitle: String?
        get() {
            val audioTitle = tracks
                .firstOrNull { it.type == TrackType.AUDIO }
                ?.clips
                ?.firstOrNull { it.mediaType == MediaType.AUDIO && it.name.isNotBlank() && !isGenericMediaLabel(it.name) }
                ?.name
            val videoTitle = tracks
                .firstOrNull { it.type == TrackType.VIDEO }
                ?.clips
                ?.firstOrNull { it.mediaType == MediaType.VIDEO && it.name.isNotBlank() && !isGenericMediaLabel(it.name) }
                ?.name
            return audioTitle ?: videoTitle
        }

    companion object {
        fun isPlaceholderTitle(raw: String): Boolean {
            val clean = raw.trim()
            return clean.isBlank() ||
                clean.equals("Nuevo proyecto", ignoreCase = true) ||
                clean.equals("Proyecto VYRO9", ignoreCase = true) ||
                clean.equals("Edición rápida", ignoreCase = true) ||
                clean.equals("Mi Edit VYRO9", ignoreCase = true) ||
                clean.equals("Sin título", ignoreCase = true)
        }

        fun isGenericMediaLabel(raw: String): Boolean {
            val clean = raw.trim()
            return clean.isBlank() ||
                clean.equals("Video", ignoreCase = true) ||
                clean.equals("Clip", ignoreCase = true) ||
                clean.equals("Audio", ignoreCase = true) ||
                clean.equals("Canción", ignoreCase = true) ||
                clean.equals("Foto", ignoreCase = true) ||
                clean.equals("Imagen", ignoreCase = true) ||
                clean.equals("Escena Studio", ignoreCase = true)
        }

        fun defaultTracks(): List<TimelineTrack> = listOf(
            TimelineTrack(id = "track_v1", name = "Video 1", type = TrackType.VIDEO, orderIndex = 0),
            TimelineTrack(id = "track_ov1", name = "Superposición", type = TrackType.OVERLAY, orderIndex = 1),
            TimelineTrack(id = "track_a1", name = "Audio 1", type = TrackType.AUDIO, orderIndex = 2),
            TimelineTrack(id = "track_t1", name = "Texto 1", type = TrackType.TEXT, orderIndex = 3),
            TimelineTrack(id = "track_e1", name = "Efectos 1", type = TrackType.EFFECT, orderIndex = 4)
        )
    }
}

enum class TemplateCategory(val label: String) {
    TRENDING("Tendencia"),
    AMV("AMV"),
    SOCIAL("Reels"),
    INTROS("Intros"),
    VELOCITY("Velocity"),
    CINEMATIC("Cine"),
    MOVIES_SERIES("Series"),
    GAMING("Gaming")
}

data class VyroTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: TemplateCategory,
    val aspectRatio: AspectRatioPreset,
    val fps: ExportFps,
    val bpm: Int,
    val durationLabel: String,
    val badgeText: String,
    val accentHex: Long,
    val secondaryHex: Long,
    val effects: List<AppliedEffect>,
    val transition: TransitionType,
    val titleOverlay: String,
    val sampleVelocityKeyframes: Boolean = false,
    val isPro: Boolean = false
)
