package com.example.data.firebase

import androidx.annotation.Keep
import com.example.model.AppliedEffect
import com.example.model.AspectRatioPreset
import com.example.model.ClipTransform
import com.example.model.EasingCurve
import com.example.model.EffectType
import com.example.model.ExportFps
import com.example.model.ExportResolution
import com.example.model.Keyframe
import com.example.model.KeyframeProperty
import com.example.model.MaskType
import com.example.model.MediaType
import com.example.model.TextAnimationType
import com.example.model.TextStyleConfig
import com.example.model.TimelineClip
import com.example.model.TimelineTrack
import com.example.model.TrackType
import com.example.model.TransitionType
import com.example.model.VyroProject
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val theme: String = "NEBULA",
    val language: String = "es",
    val previewQuality: String = "AUTO",
    val autoSaveEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppReleaseDoc(
    @DocumentId val id: String = "",
    val latestVersionName: String = "1.0",
    val latestVersionCode: Long = 1L,
    val githubRepo: String = "",
    val downloadUrl: String = "",
    val releaseNotes: String = "",
    val forceUpdate: Boolean = false,
    val updatedByEmail: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProMemberDoc(
    @DocumentId val id: String = "",
    val email: String = "",
    val plan: String = "PRO",
    val active: Boolean = false,
    val grantedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VideoProjectDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "Nuevo proyecto",
    val aspectRatio: String = "16:9",
    val resolution: String = "1080p",
    val fps: Long = 30L,
    val durationMs: Long = 0L,
    val clipCount: Long = 0L,
    val templateTag: String? = null,
    val previewSummary: String? = null,
    val tracks: List<Map<String, Any>> = emptyList(),
    val settings: Map<String, Any> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): VyroProject {
        val parsedTracks = tracks.mapIndexed { idx, trackMap ->
            val trackId = trackMap["id"] as? String ?: "track_$idx"
            val trackName = trackMap["name"] as? String ?: "Pista ${idx + 1}"
            val trackType = enumByNameOrDefault(trackMap["type"] as? String, TrackType.VIDEO)
            val orderIdx = (trackMap["orderIndex"] as? Number)?.toInt() ?: idx
            val muted = trackMap["muted"] as? Boolean ?: false
            val visible = trackMap["visible"] as? Boolean ?: true
            val locked = trackMap["locked"] as? Boolean ?: false

            @Suppress("UNCHECKED_CAST")
            val rawClips = (trackMap["clips"] as? List<Map<String, Any?>>) ?: emptyList()
            val parsedClips = rawClips.mapIndexed { cIdx, cMap ->
                parseClipMap(cIdx, cMap)
            }
            TimelineTrack(
                id = trackId,
                name = trackName,
                type = trackType,
                orderIndex = orderIdx,
                muted = muted,
                visible = visible,
                locked = locked,
                clips = parsedClips
            )
        }.ifEmpty { VyroProject.defaultTracks() }

        val bpm = (settings["beatBpm"] as? Number)?.toInt() ?: 128
        val autoSave = settings["autoSave"] as? Boolean ?: true

        return VyroProject(
            id = id.ifBlank { "proj_${System.currentTimeMillis()}" },
            userId = userId,
            name = name.ifBlank { "Proyecto VYRO9" },
            aspectRatio = AspectRatioPreset.fromLabel(aspectRatio),
            resolution = ExportResolution.fromLabel(resolution),
            fps = ExportFps.fromInt(fps.toInt()),
            tracks = parsedTracks,
            beatBpm = bpm.coerceIn(40, 240),
            autoSaveEnabled = autoSave,
            templateTag = templateTag,
            createdAtMs = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
            updatedAtMs = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        )
    }

    companion object {
        private fun parseClipMap(idx: Int, map: Map<String, Any?>): TimelineClip {
            @Suppress("UNCHECKED_CAST")
            val transformMap = map["transform"] as? Map<String, Any?> ?: emptyMap()
            val transform = ClipTransform(
                posX = (transformMap["posX"] as? Number)?.toFloat() ?: 0f,
                posY = (transformMap["posY"] as? Number)?.toFloat() ?: 0f,
                scale = (transformMap["scale"] as? Number)?.toFloat() ?: 1f,
                rotationDeg = (transformMap["rotationDeg"] as? Number)?.toFloat() ?: 0f,
                opacity = (transformMap["opacity"] as? Number)?.toFloat() ?: 1f,
                zoom = (transformMap["zoom"] as? Number)?.toFloat() ?: 1f,
                cropLeft = (transformMap["cropLeft"] as? Number)?.toFloat() ?: 0f,
                cropTop = (transformMap["cropTop"] as? Number)?.toFloat() ?: 0f,
                cropRight = (transformMap["cropRight"] as? Number)?.toFloat() ?: 1f,
                cropBottom = (transformMap["cropBottom"] as? Number)?.toFloat() ?: 1f,
                chromaKeyEnabled = transformMap["chromaKeyEnabled"] as? Boolean ?: false,
                chromaTolerance = (transformMap["chromaTolerance"] as? Number)?.toFloat() ?: 0.35f,
                maskType = enumByNameOrDefault(transformMap["maskType"] as? String, MaskType.NONE)
            )

            @Suppress("UNCHECKED_CAST")
            val rawKeyframes = (map["keyframes"] as? List<Map<String, Any?>>) ?: emptyList()
            val keyframes = rawKeyframes.mapIndexed { kIdx, kMap ->
                Keyframe(
                    id = kMap["id"] as? String ?: "kf_$kIdx",
                    timeOffsetMs = (kMap["timeOffsetMs"] as? Number)?.toLong() ?: 0L,
                    property = enumByNameOrDefault(kMap["property"] as? String, KeyframeProperty.SCALE),
                    value = (kMap["value"] as? Number)?.toFloat() ?: 1f,
                    curve = enumByNameOrDefault(kMap["curve"] as? String, EasingCurve.EASE_IN_OUT)
                )
            }

            @Suppress("UNCHECKED_CAST")
            val rawEffects = (map["effects"] as? List<Map<String, Any?>>) ?: emptyList()
            val effects = rawEffects.mapIndexed { eIdx, eMap ->
                AppliedEffect(
                    id = eMap["id"] as? String ?: "ef_$eIdx",
                    type = enumByNameOrDefault(eMap["type"] as? String, EffectType.GLOW),
                    intensity = (eMap["intensity"] as? Number)?.toFloat() ?: 0.6f,
                    paramA = (eMap["paramA"] as? Number)?.toFloat() ?: 0.5f,
                    paramB = (eMap["paramB"] as? Number)?.toFloat() ?: 0.5f,
                    enabled = eMap["enabled"] as? Boolean ?: true
                )
            }

            @Suppress("UNCHECKED_CAST")
            val tMap = map["textConfig"] as? Map<String, Any?>
            val textConfig = tMap?.let {
                TextStyleConfig(
                    text = it["text"] as? String ?: "VYRO9",
                    fontFamilyId = it["fontFamilyId"] as? String ?: "space_grotesk",
                    fontSizeSp = (it["fontSizeSp"] as? Number)?.toFloat() ?: 28f,
                    colorHex = (it["colorHex"] as? Number)?.toLong() ?: 0xFFFFFFFF,
                    outlineColorHex = (it["outlineColorHex"] as? Number)?.toLong() ?: 0xFF000000,
                    outlineWidth = (it["outlineWidth"] as? Number)?.toFloat() ?: 2f,
                    hasShadow = it["hasShadow"] as? Boolean ?: true,
                    animIn = enumByNameOrDefault(it["animIn"] as? String, TextAnimationType.POP),
                    animOut = enumByNameOrDefault(it["animOut"] as? String, TextAnimationType.FADE),
                    bgColorHex = (it["bgColorHex"] as? Number)?.toLong() ?: 0x00000000L,
                    letterSpacingSp = (it["letterSpacingSp"] as? Number)?.toFloat() ?: 0f,
                    uppercase = it["uppercase"] as? Boolean ?: false
                )
            }

            return TimelineClip(
                id = map["id"] as? String ?: "clip_$idx",
                name = map["name"] as? String ?: "Clip",
                mediaUri = map["mediaUri"] as? String ?: "",
                mediaType = enumByNameOrDefault(map["mediaType"] as? String, MediaType.VIDEO),
                startMs = (map["startMs"] as? Number)?.toLong() ?: 0L,
                durationMs = (map["durationMs"] as? Number)?.toLong() ?: 5000L,
                trimStartMs = (map["trimStartMs"] as? Number)?.toLong() ?: 0L,
                trimEndMs = (map["trimEndMs"] as? Number)?.toLong() ?: 5000L,
                sourceDurationMs = (map["sourceDurationMs"] as? Number)?.toLong() ?: 5000L,
                speed = (map["speed"] as? Number)?.toFloat() ?: 1f,
                volume = (map["volume"] as? Number)?.toFloat() ?: 1f,
                muted = map["muted"] as? Boolean ?: false,
                fadeInMs = (map["fadeInMs"] as? Number)?.toLong() ?: 0L,
                fadeOutMs = (map["fadeOutMs"] as? Number)?.toLong() ?: 0L,
                transform = transform,
                keyframes = keyframes,
                effects = effects,
                transitionIn = enumByNameOrDefault(map["transitionIn"] as? String, TransitionType.NONE),
                transitionInDurationMs = (map["transitionInDurationMs"] as? Number)?.toLong() ?: 450L,
                transitionInIntensity = (map["transitionInIntensity"] as? Number)?.toFloat() ?: 0.8f,
                transitionOut = enumByNameOrDefault(map["transitionOut"] as? String, TransitionType.NONE),
                transitionOutDurationMs = (map["transitionOutDurationMs"] as? Number)?.toLong() ?: 450L,
                textConfig = textConfig
            )
        }

        fun toCreateMap(project: VyroProject, ownerUid: String): Map<String, Any> {
            val base = toMutableFields(project, ownerUid).toMutableMap()
            base["userId"] = ownerUid
            base["createdAt"] = FieldValue.serverTimestamp()
            base["updatedAt"] = FieldValue.serverTimestamp()
            return base
        }

        fun toUpdateMap(project: VyroProject, ownerUid: String): Map<String, Any> {
            val base = toMutableFields(project, ownerUid).toMutableMap()
            base["updatedAt"] = FieldValue.serverTimestamp()
            return base
        }

        private fun toMutableFields(project: VyroProject, ownerUid: String): Map<String, Any> {
            val tracksList = project.tracks.take(32).map { track ->
                mapOf(
                    "id" to track.id,
                    "name" to track.name.take(40),
                    "type" to track.type.name,
                    "orderIndex" to track.orderIndex,
                    "muted" to track.muted,
                    "visible" to track.visible,
                    "locked" to track.locked,
                    "clips" to track.clips.take(64).map { clip ->
                        val clipMap = mutableMapOf<String, Any>(
                            "id" to clip.id,
                            "name" to clip.name.take(60),
                            "mediaUri" to clip.mediaUri.take(400),
                            "mediaType" to clip.mediaType.name,
                            "startMs" to clip.startMs,
                            "durationMs" to clip.durationMs,
                            "trimStartMs" to clip.trimStartMs,
                            "trimEndMs" to clip.trimEndMs,
                            "sourceDurationMs" to clip.sourceDurationMs,
                            "speed" to clip.speed.toDouble(),
                            "volume" to clip.volume.toDouble(),
                            "muted" to clip.muted,
                            "fadeInMs" to clip.fadeInMs,
                            "fadeOutMs" to clip.fadeOutMs,
                            "transform" to mapOf(
                                "posX" to clip.transform.posX.toDouble(),
                                "posY" to clip.transform.posY.toDouble(),
                                "scale" to clip.transform.scale.toDouble(),
                                "rotationDeg" to clip.transform.rotationDeg.toDouble(),
                                "opacity" to clip.transform.opacity.toDouble(),
                                "zoom" to clip.transform.zoom.toDouble(),
                                "cropLeft" to clip.transform.cropLeft.toDouble(),
                                "cropTop" to clip.transform.cropTop.toDouble(),
                                "cropRight" to clip.transform.cropRight.toDouble(),
                                "cropBottom" to clip.transform.cropBottom.toDouble(),
                                "chromaKeyEnabled" to clip.transform.chromaKeyEnabled,
                                "chromaTolerance" to clip.transform.chromaTolerance.toDouble(),
                                "maskType" to clip.transform.maskType.name
                            ),
                            "keyframes" to clip.keyframes.take(30).map { kf ->
                                mapOf(
                                    "id" to kf.id,
                                    "timeOffsetMs" to kf.timeOffsetMs,
                                    "property" to kf.property.name,
                                    "value" to kf.value.toDouble(),
                                    "curve" to kf.curve.name
                                )
                            },
                            "effects" to clip.effects.take(15).map { ef ->
                                mapOf(
                                    "id" to ef.id,
                                    "type" to ef.type.name,
                                    "intensity" to ef.intensity.toDouble(),
                                    "paramA" to ef.paramA.toDouble(),
                                    "paramB" to ef.paramB.toDouble(),
                                    "enabled" to ef.enabled
                                )
                            },
                            "transitionIn" to clip.transitionIn.name,
                            "transitionInDurationMs" to clip.transitionInDurationMs,
                            "transitionInIntensity" to clip.transitionInIntensity.toDouble(),
                            "transitionOut" to clip.transitionOut.name,
                            "transitionOutDurationMs" to clip.transitionOutDurationMs
                        )
                        clip.textConfig?.let { tc ->
                            clipMap["textConfig"] = mapOf(
                                "text" to tc.text.take(200),
                                "fontFamilyId" to tc.fontFamilyId,
                                "fontSizeSp" to tc.fontSizeSp.toDouble(),
                                "colorHex" to tc.colorHex,
                                "outlineColorHex" to tc.outlineColorHex,
                                "outlineWidth" to tc.outlineWidth.toDouble(),
                                "hasShadow" to tc.hasShadow,
                                "animIn" to tc.animIn.name,
                                "animOut" to tc.animOut.name,
                                "bgColorHex" to tc.bgColorHex,
                                "letterSpacingSp" to tc.letterSpacingSp.toDouble(),
                                "uppercase" to tc.uppercase
                            )
                        }
                        clipMap
                    }
                )
            }

            val summary = "${project.totalClipCount} clips • ${project.tracks.size} pistas • ${project.beatBpm} BPM"
            val result = mutableMapOf<String, Any?>(
                "name" to project.name.trim().ifBlank { "Proyecto VYRO9" }.take(100),
                "aspectRatio" to project.aspectRatio.label,
                "resolution" to project.resolution.label,
                "fps" to project.fps.value,
                "durationMs" to project.totalDurationMs.coerceIn(0L, 86400000L),
                "clipCount" to project.totalClipCount.coerceIn(0, 500),
                "templateTag" to project.templateTag?.take(60),
                "previewSummary" to summary.take(200),
                "tracks" to tracksList,
                "settings" to mapOf(
                    "beatBpm" to project.beatBpm,
                    "autoSave" to project.autoSaveEnabled,
                    "ownerUid" to ownerUid
                )
            )
            @Suppress("UNCHECKED_CAST")
            return result.filterValues { it != null } as Map<String, Any>
        }
    }
}

private inline fun <reified T : Enum<T>> enumByNameOrDefault(raw: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == raw } ?: default
