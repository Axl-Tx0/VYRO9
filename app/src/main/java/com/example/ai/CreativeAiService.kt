package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.EasingCurve
import com.example.model.EffectType
import com.example.model.KeyframeProperty
import com.example.model.TransitionType
import com.example.model.VyroProject
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "CreativeAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

enum class CreativeAiTaskType(val title: String, val subtitle: String) {
    AUTO_EDIT_INITIAL(
        "Edición Completa con IA (Iterativa)",
        "La IA edita tu video y tú le dices si está bien o qué mejorar"
    ),
    ANALYZE_HIGHLIGHTS(
        "Análisis y Momentos Destacados",
        "Detecta escenas clave, ritmo visual y puntos de impacto"
    ),
    BEAT_CUT_PROPOSAL(
        "Detección de Ritmo y Cortes",
        "Sincroniza cortes y cambios de velocidad al BPM musical"
    ),
    AUTO_SUBTITLES(
        "Subtítulos Automáticos",
        "Genera subtítulos cronometrados listos para la pista de texto"
    ),
    VIDEO_ENHANCE_AND_FX(
        "Mejora de Video, Efectos y Transiciones",
        "Propone color grading, nitidez, efectos, keyframes y transiciones"
    )
}

data class AiHighlightItem(
    val timestampMs: Long,
    val label: String,
    val score: Int
)

data class AiSubtitleSegment(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class AiEffectRecommendation(
    val effectName: String,
    val intensity: Float,
    val transitionName: String,
    val reason: String
)

data class AiKeyframeRecommendation(
    val timeOffsetMs: Long,
    val propertyName: String,
    val value: Float,
    val curveName: String
)

data class AiEditPlan(
    val taskType: CreativeAiTaskType,
    val summary: String,
    val suggestedBpm: Int,
    val suggestedSpeed: Float,
    val highlights: List<AiHighlightItem>,
    val cutTimestampsMs: List<Long>,
    val subtitles: List<AiSubtitleSegment>,
    val recommendedEffects: List<AiEffectRecommendation>,
    val recommendedKeyframes: List<AiKeyframeRecommendation>,
    val titleBannerText: String,
    val revisionNumber: Int = 1,
    val isApproved: Boolean = false,
    val feedbackHistory: List<String> = emptyList()
)

class CreativeAiService {

    private val aiEditPlanSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Resumen profesional en español explicando exactamente qué editó o mejoró la IA"),
            "suggestedBpm" to Schema.integer(description = "BPM estimado o sugerido entre 70 y 180"),
            "suggestedSpeed" to Schema.double(description = "Factor de velocidad recomendado, ej. 1.0 o 1.25"),
            "titleBannerText" to Schema.string(description = "Texto corto de título sugerido para el video"),
            "highlights" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "timestampMs" to Schema.integer(description = "Tiempo en milisegundos"),
                        "label" to Schema.string(description = "Descripción del momento destacado"),
                        "score" to Schema.integer(description = "Puntuación de impacto 1 a 100")
                    )
                ),
                description = "Lista de momentos destacados"
            ),
            "cutTimestampsMs" to Schema.array(
                items = Schema.integer(),
                description = "Lista ordenada de marcas de tiempo en ms donde dividir o cortar"
            ),
            "subtitles" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(description = "Inicio en ms"),
                        "endMs" to Schema.integer(description = "Fin en ms"),
                        "text" to Schema.string(description = "Texto del subtítulo")
                    )
                ),
                description = "Subtítulos cronometrados"
            ),
            "recommendedEffects" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "effectName" to Schema.enumeration(
                            values = EffectType.entries.map { it.name },
                            description = "Nombre exacto del efecto VYRO9"
                        ),
                        "intensity" to Schema.double(description = "Intensidad de 0.1 a 1.0"),
                        "transitionName" to Schema.enumeration(
                            values = TransitionType.entries.map { it.name },
                            description = "Transición recomendada"
                        ),
                        "reason" to Schema.string(description = "Breve justificación creativa")
                    )
                ),
                description = "Efectos y transiciones recomendados"
            ),
            "recommendedKeyframes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "timeOffsetMs" to Schema.integer(description = "Desplazamiento en ms dentro del clip"),
                        "propertyName" to Schema.enumeration(
                            values = KeyframeProperty.entries.map { it.name },
                            description = "Propiedad animable del keyframe"
                        ),
                        "value" to Schema.double(description = "Valor objetivo dentro del rango válido de la propiedad"),
                        "curveName" to Schema.enumeration(
                            values = EasingCurve.entries.map { it.name },
                            description = "Curva de interpolación"
                        )
                    )
                ),
                description = "Keyframes animados propuestos"
            )
        )
    )

    private fun structuredConfig(level: ThinkingLevel, schema: Schema = aiEditPlanSchema) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = structuredConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun generateCreativePlan(
        taskType: CreativeAiTaskType,
        project: VyroProject,
        keyframes: List<Bitmap>,
        creativeDirectionPrompt: String,
        audioClips: List<Pair<ByteArray, String>> = emptyList(),
        previousPlan: AiEditPlan? = null,
        userFeedback: String? = null,
        onStreamChunk: (String) -> Unit = {}
    ): AiEditPlan {
        val totalDuration = project.totalDurationMs.coerceAtLeast(8000L)
        val clipSummary = project.tracks.joinToString("\n") { track ->
            val clipsDesc = track.clips.joinToString(", ") { clip ->
                val effNames = clip.effects.joinToString("+") { it.type.name }
                "${clip.name} (${clip.mediaType.name}, inicio=${clip.startMs}ms, dur=${clip.durationMs}ms, fx=[$effNames], beats=${clip.beatMarkersMs.take(8)})"
            }
            "- Pista ${track.name} (${track.type.name}): ${clipsDesc.ifBlank { "vacía" }}"
        }

        val instruction = buildString {
            appendLine("Eres el director y editor de video IA CREATIVA de VYRO9.")
            appendLine("Tarea solicitada: ${taskType.title} — ${taskType.subtitle}.")
            appendLine("Proyecto: '${project.name}', Aspecto: ${project.aspectRatio.label}, FPS: ${project.fps.value}, Duración total: ${totalDuration}ms, BPM base: ${project.beatBpm}.")
            appendLine("Estructura actual de pistas:")
            appendLine(clipSummary)
            if (audioClips.isNotEmpty()) {
                appendLine("Se adjuntaron ${audioClips.size} pista(s) de audio reales del proyecto: escucha el habla para transcribir subtítulos exactos (startMs/endMs) y detecta los golpes de ritmo/drops reales para sugerir cutTimestampsMs y suggestedBpm.")
            }
            if (creativeDirectionPrompt.isNotBlank()) {
                appendLine("Indicaciones iniciales del creador: $creativeDirectionPrompt")
            }
            if (previousPlan != null && !userFeedback.isNullOrBlank()) {
                appendLine()
                appendLine("MODO REVISIÓN ITERATIVA (Revisión #${previousPlan.revisionNumber + 1}):")
                appendLine("Propuesta anterior: resumen='${previousPlan.summary}', BPM=${previousPlan.suggestedBpm}, velocidad=${previousPlan.suggestedSpeed}, efectos=${previousPlan.recommendedEffects.joinToString { it.effectName }}, subtítulos=${previousPlan.subtitles.size}, cortes=${previousPlan.cutTimestampsMs}.")
                appendLine("Crítica / solicitud de mejora del usuario: \"$userFeedback\"")
                appendLine("Ajusta, mejora o agrega exactamente lo que pidió el usuario conservando lo positivo de la versión anterior y explica los cambios en summary.")
            }
            appendLine("Genera valores coherentes dentro de 0..${totalDuration}ms en español. El JSON debe seguir exactamente el esquema.")
        }

        val inputContent: Content = content {
            keyframes.take(6).forEach { bmp ->
                image(bmp)
            }
            var remainingAudioBytes = 11_000_000
            audioClips.forEach { (bytes, mime) ->
                if (bytes.isNotEmpty() && bytes.size <= remainingAudioBytes) {
                    inlineData(bytes, mime)
                    remainingAudioBytes -= bytes.size
                }
            }
            text(instruction)
        }

        val rawJson = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onStreamChunk(buffer.toString())
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("El modelo devolvió una respuesta vacía.")
        }

        val json = JSONObject(rawJson)
        val summary = json.optString("summary", "Plan creativo generado para ${project.name}.")
        val bpm = json.optInt("suggestedBpm", project.beatBpm).coerceIn(70, 180)
        val speed = json.optDouble("suggestedSpeed", 1.0).toFloat().coerceIn(0.5f, 2.5f)
        val banner = json.optString("titleBannerText", project.name.uppercase().take(24))

        val highlights = mutableListOf<AiHighlightItem>()
        json.optJSONArray("highlights")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                highlights.add(
                    AiHighlightItem(
                        timestampMs = obj.optLong("timestampMs", 0L).coerceIn(0L, totalDuration),
                        label = obj.optString("label", "Momento clave ${i + 1}"),
                        score = obj.optInt("score", 85).coerceIn(1, 100)
                    )
                )
            }
        }

        val cuts = mutableListOf<Long>()
        json.optJSONArray("cutTimestampsMs")?.let { arr ->
            for (i in 0 until arr.length()) {
                val t = arr.optLong(i, -1L)
                if (t in 250L until totalDuration) cuts.add(t)
            }
        }

        val subtitles = mutableListOf<AiSubtitleSegment>()
        json.optJSONArray("subtitles")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val start = obj.optLong("startMs", i * 2000L).coerceAtLeast(0L)
                val end = obj.optLong("endMs", start + 1800L).coerceAtLeast(start + 500L)
                val txt = obj.optString("text", "")
                if (txt.isNotBlank()) {
                    subtitles.add(AiSubtitleSegment(start, end, txt))
                }
            }
        }

        val effects = mutableListOf<AiEffectRecommendation>()
        json.optJSONArray("recommendedEffects")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                effects.add(
                    AiEffectRecommendation(
                        effectName = obj.optString("effectName", EffectType.GLOW.name),
                        intensity = obj.optDouble("intensity", 0.65).toFloat().coerceIn(0.1f, 1f),
                        transitionName = obj.optString("transitionName", TransitionType.FLASH.name),
                        reason = obj.optString("reason", "Mejora visual sugerida")
                    )
                )
            }
        }

        val recKeyframes = mutableListOf<AiKeyframeRecommendation>()
        json.optJSONArray("recommendedKeyframes")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                recKeyframes.add(
                    AiKeyframeRecommendation(
                        timeOffsetMs = obj.optLong("timeOffsetMs", i * 1000L).coerceIn(0L, totalDuration),
                        propertyName = obj.optString("propertyName", KeyframeProperty.ZOOM.name),
                        value = obj.optDouble("value", 1.15).toFloat(),
                        curveName = obj.optString("curveName", EasingCurve.EASE_IN_OUT.name)
                    )
                )
            }
        }

        val newHistory = if (!userFeedback.isNullOrBlank()) {
            (previousPlan?.feedbackHistory.orEmpty() + userFeedback.trim()).takeLast(8)
        } else emptyList()

        return AiEditPlan(
            taskType = taskType,
            summary = summary,
            suggestedBpm = bpm,
            suggestedSpeed = speed,
            highlights = highlights,
            cutTimestampsMs = cuts.distinct().sorted(),
            subtitles = subtitles,
            recommendedEffects = effects,
            recommendedKeyframes = recKeyframes,
            titleBannerText = banner,
            revisionNumber = (previousPlan?.revisionNumber ?: 0) + 1,
            isApproved = false,
            feedbackHistory = newHistory
        )
    }
}
