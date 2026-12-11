package com.example.model

object TemplatesCatalog {
    val allTemplates: List<VyroTemplate> = listOf(
        VyroTemplate(
            id = "tpl_trend_chibi",
            title = "Neon Soul Edit",
            subtitle = "Estilo vertical tendencia con Glow violeta y keyframes suaves",
            category = TemplateCategory.TRENDING,
            aspectRatio = AspectRatioPreset.RATIO_9_16,
            fps = ExportFps.FPS_60,
            bpm = 128,
            durationLabel = "00:15",
            badgeText = "FREE",
            accentHex = 0xFF8B5CF6,
            secondaryHex = 0xFF312E81,
            effects = listOf(
                AppliedEffect(type = EffectType.GLOW, intensity = 0.60f),
                AppliedEffect(type = EffectType.AURORA_GLOW, intensity = 0.45f)
            ),
            transition = TransitionType.FADE_IN,
            titleOverlay = "",
            sampleVelocityKeyframes = true,
            isPro = false
        ),
        VyroTemplate(
            id = "tpl_trend_cyber_car",
            title = "Cyber Drift Night",
            subtitle = "Auto neón con Chromatic Aberration, Glow y Shake rítmico",
            category = TemplateCategory.TRENDING,
            aspectRatio = AspectRatioPreset.RATIO_9_16,
            fps = ExportFps.FPS_60,
            bpm = 142,
            durationLabel = "00:18",
            badgeText = "PRO",
            accentHex = 0xFFD946EF,
            secondaryHex = 0xFF1D4ED8,
            effects = listOf(
                AppliedEffect(type = EffectType.NEON_EDGE, intensity = 0.70f),
                AppliedEffect(type = EffectType.RGB_SPLIT, intensity = 0.55f),
                AppliedEffect(type = EffectType.SHAKE, intensity = 0.40f)
            ),
            transition = TransitionType.FLASH,
            titleOverlay = "CYBER",
            sampleVelocityKeyframes = true,
            isPro = true
        ),
        VyroTemplate(
            id = "tpl_trend_v_intro",
            title = "VYRO Neon V Intro",
            subtitle = "Emblema prismático con Destellos, Lens Flare y Zoom Drop",
            category = TemplateCategory.TRENDING,
            aspectRatio = AspectRatioPreset.RATIO_9_16,
            fps = ExportFps.FPS_60,
            bpm = 134,
            durationLabel = "00:12",
            badgeText = "PRO",
            accentHex = 0xFFA855F7,
            secondaryHex = 0xFFEC4899,
            effects = listOf(
                AppliedEffect(type = EffectType.LENS_FLARE, intensity = 0.72f),
                AppliedEffect(type = EffectType.GLOW, intensity = 0.78f),
                AppliedEffect(type = EffectType.VELOCITY, intensity = 0.65f)
            ),
            transition = TransitionType.ZOOM_IN,
            titleOverlay = "V",
            sampleVelocityKeyframes = true,
            isPro = true
        ),
        VyroTemplate(
            id = "tpl_trend_sunset_cinema",
            title = "Golden Horizon",
            subtitle = "Luz cálida anamórfica con Light Leaks y Vignette fílmica",
            category = TemplateCategory.TRENDING,
            aspectRatio = AspectRatioPreset.RATIO_9_16,
            fps = ExportFps.FPS_24,
            bpm = 96,
            durationLabel = "00:22",
            badgeText = "PRO",
            accentHex = 0xFFF97316,
            secondaryHex = 0xFF7C2D12,
            effects = listOf(
                AppliedEffect(type = EffectType.LIGHT_LEAKS, intensity = 0.78f),
                AppliedEffect(type = EffectType.VIGNETTE, intensity = 0.55f),
                AppliedEffect(type = EffectType.COLOR_GRADING, intensity = 0.65f)
            ),
            transition = TransitionType.CROSS_DISSOLVE,
            titleOverlay = "",
            isPro = true
        ),
        VyroTemplate(
            id = "tpl_trend_dark_edit",
            title = "Dark Aesthetic EDIT",
            subtitle = "Tipografía impactante EDIT con Flash, Grain y Bounce Drop",
            category = TemplateCategory.TRENDING,
            aspectRatio = AspectRatioPreset.RATIO_9_16,
            fps = ExportFps.FPS_60,
            bpm = 138,
            durationLabel = "00:16",
            badgeText = "PRO",
            accentHex = 0xFF64748B,
            secondaryHex = 0xFF0F172A,
            effects = listOf(
                AppliedEffect(type = EffectType.FILM_GRAIN, intensity = 0.52f),
                AppliedEffect(type = EffectType.FLASH, intensity = 0.55f),
                AppliedEffect(type = EffectType.SHARPEN, intensity = 0.72f)
            ),
            transition = TransitionType.FLASH,
            titleOverlay = "EDIT",
            sampleVelocityKeyframes = true,
            isPro = true
        ),
        VyroTemplate(
            id = "tpl_trend_neon_street",
            title = "Tokyo Cyberpunk Walk",
            subtitle = "Reflejos azul eléctrico + magenta con Motion Blur cinematográfico",
            category = TemplateCategory.TRENDING,
            aspectRatio = AspectRatioPreset.RATIO_9_16,
            fps = ExportFps.FPS_60,
            bpm = 126,
            durationLabel = "00:20",
            badgeText = "PRO",
            accentHex = 0xFF3B82F6,
            secondaryHex = 0xFF9333EA,
            effects = listOf(
                AppliedEffect(type = EffectType.MOTION_BLUR, intensity = 0.58f),
                AppliedEffect(type = EffectType.COLOR_GRADING, intensity = 0.68f),
                AppliedEffect(type = EffectType.GLOW, intensity = 0.50f)
            ),
            transition = TransitionType.SLIDE,
            titleOverlay = "",
            isPro = true
        ),
        VyroTemplate(
            id = "tpl_amv_shonen",
            title = "Shonen Overdrive AMV",
            subtitle = "Cortes al beat 148 BPM, Glow + Shake + Flash",
            category = TemplateCategory.AMV,
            aspectRatio = AspectRatioPreset.RATIO_16_9,
            fps = ExportFps.FPS_60,
            bpm = 148,
            durationLabel = "00:30",
            badgeText = "AMV",
            accentHex = 0xFF8B5CF6,
            secondaryHex = 0xFFEC4899,
            effects = listOf(
                AppliedEffect(type = EffectType.GLOW, intensity = 0.72f),
                AppliedEffect(type = EffectType.SHAKE, intensity = 0.45f),
                AppliedEffect(type = EffectType.CHROMATIC_ABERRATION, intensity = 0.35f)
            ),
            transition = TransitionType.FLASH,
            titleOverlay = "OVERDRIVE",
            sampleVelocityKeyframes = true,
            isPro = false
        ),
        VyroTemplate(
            id = "tpl_velocity_pulse",
            title = "Anime Velocity Sync",
            subtitle = "Curvas Velocity AMV + Zoom Snap + RGB Split",
            category = TemplateCategory.VELOCITY,
            aspectRatio = AspectRatioPreset.RATIO_9_16,
            fps = ExportFps.FPS_60,
            bpm = 136,
            durationLabel = "00:15",
            badgeText = "60 FPS",
            accentHex = 0xFF00D4FF,
            secondaryHex = 0xFF2563EB,
            effects = listOf(
                AppliedEffect(type = EffectType.VELOCITY, intensity = 0.85f),
                AppliedEffect(type = EffectType.RGB_SPLIT, intensity = 0.55f),
                AppliedEffect(type = EffectType.MOTION_BLUR, intensity = 0.60f)
            ),
            transition = TransitionType.ZOOM_IN,
            titleOverlay = "VELOCITY",
            sampleVelocityKeyframes = true,
            isPro = true
        ),
        VyroTemplate(
            id = "tpl_cinema_noir",
            title = "Anamorphic Cinema",
            subtitle = "Color Grading fílmico, Vignette, Film Grain 24 FPS",
            category = TemplateCategory.CINEMATIC,
            aspectRatio = AspectRatioPreset.RATIO_16_9,
            fps = ExportFps.FPS_24,
            bpm = 92,
            durationLabel = "00:45",
            badgeText = "24 FPS",
            accentHex = 0xFFF59E0B,
            secondaryHex = 0xFF78350F,
            effects = listOf(
                AppliedEffect(type = EffectType.COLOR_GRADING, intensity = 0.75f, paramA = 0.65f, paramB = 0.35f),
                AppliedEffect(type = EffectType.VIGNETTE, intensity = 0.65f),
                AppliedEffect(type = EffectType.FILM_GRAIN, intensity = 0.40f)
            ),
            transition = TransitionType.CROSS_DISSOLVE,
            titleOverlay = "DIRECTOR'S CUT",
            isPro = true
        ),
        VyroTemplate(
            id = "tpl_trailer_series",
            title = "Trailer Épico Serie",
            subtitle = "Títulos con sombra, Light Leaks y Flash dramático",
            category = TemplateCategory.MOVIES_SERIES,
            aspectRatio = AspectRatioPreset.RATIO_16_9,
            fps = ExportFps.FPS_24,
            bpm = 110,
            durationLabel = "00:40",
            badgeText = "4K",
            accentHex = 0xFFEF4444,
            secondaryHex = 0xFF7F1D1D,
            effects = listOf(
                AppliedEffect(type = EffectType.LIGHT_LEAKS, intensity = 0.55f),
                AppliedEffect(type = EffectType.SHARPEN, intensity = 0.60f),
                AppliedEffect(type = EffectType.VIGNETTE, intensity = 0.50f)
            ),
            transition = TransitionType.FADE_IN,
            titleOverlay = "PRÓXIMAMENTE",
            isPro = false
        ),
        VyroTemplate(
            id = "tpl_gaming_clutch",
            title = "Clutch Montage Glitch",
            subtitle = "Glitch + Destellos + Shake al impacto",
            category = TemplateCategory.GAMING,
            aspectRatio = AspectRatioPreset.RATIO_16_9,
            fps = ExportFps.FPS_60,
            bpm = 140,
            durationLabel = "00:25",
            badgeText = "GAMING",
            accentHex = 0xFF10B981,
            secondaryHex = 0xFF047857,
            effects = listOf(
                AppliedEffect(type = EffectType.GLITCH, intensity = 0.68f),
                AppliedEffect(type = EffectType.SPARKLES, intensity = 0.45f),
                AppliedEffect(type = EffectType.SHAKE, intensity = 0.52f)
            ),
            transition = TransitionType.GLITCH,
            titleOverlay = "CLUTCH",
            isPro = false
        ),
        VyroTemplate(
            id = "tpl_tiktok_viral",
            title = "Reels Beat Sync",
            subtitle = "Vertical 9:16 dinámico con Spin & Subtítulos Pop",
            category = TemplateCategory.SOCIAL,
            aspectRatio = AspectRatioPreset.RATIO_9_16,
            fps = ExportFps.FPS_60,
            bpm = 124,
            durationLabel = "00:18",
            badgeText = "REELS",
            accentHex = 0xFFA855F7,
            secondaryHex = 0xFF3B82F6,
            effects = listOf(
                AppliedEffect(type = EffectType.ZOOM, intensity = 0.55f),
                AppliedEffect(type = EffectType.LENS_FLARE, intensity = 0.40f),
                AppliedEffect(type = EffectType.COLOR_GRADING, intensity = 0.55f)
            ),
            transition = TransitionType.SPIN,
            titleOverlay = "EDIT",
            isPro = false
        ),
        VyroTemplate(
            id = "tpl_yt_shorts_fast",
            title = "Reels Hook Pro",
            subtitle = "Entrada rápida Slide + Sharpen + Motion Blur",
            category = TemplateCategory.SOCIAL,
            aspectRatio = AspectRatioPreset.RATIO_9_16,
            fps = ExportFps.FPS_60,
            bpm = 130,
            durationLabel = "00:20",
            badgeText = "PRO",
            accentHex = 0xFFFF3B5C,
            secondaryHex = 0xFF991B1B,
            effects = listOf(
                AppliedEffect(type = EffectType.SHARPEN, intensity = 0.70f),
                AppliedEffect(type = EffectType.MOTION_BLUR, intensity = 0.45f)
            ),
            transition = TransitionType.SLIDE,
            titleOverlay = "MIRA ESTO",
            isPro = true
        ),
        VyroTemplate(
            id = "tpl_intro_chrome",
            title = "Intro Studio Chrome",
            subtitle = "Blur suave + Glow metálico + Fade elegante",
            category = TemplateCategory.INTROS,
            aspectRatio = AspectRatioPreset.RATIO_16_9,
            fps = ExportFps.FPS_30,
            bpm = 100,
            durationLabel = "00:10",
            badgeText = "INTRO",
            accentHex = 0xFFE4E4E7,
            secondaryHex = 0xFF52525B,
            effects = listOf(
                AppliedEffect(type = EffectType.GLOW, intensity = 0.50f),
                AppliedEffect(type = EffectType.VIGNETTE, intensity = 0.40f)
            ),
            transition = TransitionType.FADE_IN,
            titleOverlay = "VYRO9 STUDIO",
            isPro = false
        ),
        VyroTemplate(
            id = "tpl_intro_pulse",
            title = "Intro Pulse 3D",
            subtitle = "Entrada 3D con Borde Neón y Spin rítmico",
            category = TemplateCategory.INTROS,
            aspectRatio = AspectRatioPreset.RATIO_16_9,
            fps = ExportFps.FPS_60,
            bpm = 132,
            durationLabel = "00:08",
            badgeText = "PRO",
            accentHex = 0xFF00D4FF,
            secondaryHex = 0xFF1E3A8A,
            effects = listOf(
                AppliedEffect(type = EffectType.NEON_EDGE, intensity = 0.75f),
                AppliedEffect(type = EffectType.SPIN_PULSE, intensity = 0.50f)
            ),
            transition = TransitionType.SPIN,
            titleOverlay = "INTRO",
            isPro = true
        )
    )
}
