package com.example.media

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.OverlaySettings
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Contrast
import androidx.media3.effect.Crop
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.GaussianBlur
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.common.VideoCompositorSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.R
import com.example.model.EffectType
import com.example.model.ExportFormat
import com.example.model.ExportFps
import com.example.model.ExportQuality
import com.example.model.ExportResolution
import com.example.model.MediaType
import com.example.model.TimelineClip
import com.example.model.TrackType
import com.example.model.VyroProject
import java.io.File
import java.io.FileInputStream

private const val TAG = "VideoExportEngine"
private const val CHANNEL_ID = "vyro9_export_channel"

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Exporting(val progressPercent: Int, val stageLabel: String) : ExportUiState
    data class Completed(
        val outputFilePath: String,
        val mediaStoreUri: Uri?,
        val fileSizeBytes: Long
    ) : ExportUiState
    data class Failed(val message: String) : ExportUiState
}

@androidx.annotation.OptIn(UnstableApi::class)
class VideoExportEngine(private val context: Context) {

    private var activeTransformer: Transformer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var progressRunnable: Runnable? = null

    fun startExport(
        project: VyroProject,
        fileName: String,
        resolution: ExportResolution,
        fps: ExportFps,
        quality: ExportQuality,
        format: ExportFormat,
        showWatermark: Boolean = false,
        accentColorInt: Int = 0xFFA855F7.toInt(),
        onStateUpdate: (ExportUiState) -> Unit
    ) {
        cancel()

        val baseClips = project.tracks
            .filter { it.visible && it.type == TrackType.VIDEO }
            .sortedBy { it.orderIndex }
            .flatMap { track -> track.clips.map { it to track.muted } }
            .filter { (c, _) -> c.mediaUri.isNotBlank() && (c.mediaType == MediaType.VIDEO || c.mediaType == MediaType.IMAGE) }
            .sortedBy { (c, _) -> c.startMs }

        val overlayClips = project.tracks
            .filter { it.visible && it.type == TrackType.OVERLAY }
            .sortedBy { it.orderIndex }
            .flatMap { track -> track.clips.map { it to track.muted } }
            .filter { (c, _) -> c.mediaUri.isNotBlank() && (c.mediaType == MediaType.VIDEO || c.mediaType == MediaType.IMAGE) }
            .sortedBy { (c, _) -> c.startMs }

        if (baseClips.isEmpty() && overlayClips.isEmpty()) {
            onStateUpdate(ExportUiState.Failed("Agrega al menos un video o imagen a la línea de tiempo antes de exportar."))
            return
        }

        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val sanitizedName = fileName.trim().ifBlank { "VYRO9_Export" }
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val outFile = File(exportDir, "${sanitizedName}_${System.currentTimeMillis()}.${format.extension}")

        val (targetW, targetH) = resolution.dimensionsFor(project.aspectRatio)
        val totalTimelineMs = project.totalDurationMs.coerceAtLeast(1000L)
        val gapImageUri = MediaInspector.createGapBlackImage(context, targetW, targetH)

        // 1. Build gap-padded Base Visual Sequence (guarding against intra-track overlaps)
        val baseVisualItems = mutableListOf<EditedMediaItem>()
        var cursorMs = 0L
        baseClips.forEach { (clip, trackMuted) ->
            if (clip.startMs + 40L < cursorMs) return@forEach
            if (clip.startMs > cursorMs + 40L) {
                baseVisualItems.add(buildGapVisualItem(gapImageUri, clip.startMs - cursorMs, targetW, targetH, fps))
                cursorMs = clip.startMs
            }
            baseVisualItems.add(buildEditedVisualItem(clip, trackMuted, targetW, targetH, fps))
            cursorMs = maxOf(cursorMs, clip.endMs)
        }
        if (baseVisualItems.isEmpty() || totalTimelineMs > cursorMs + 40L) {
            val tailDur = (totalTimelineMs - cursorMs).coerceAtLeast(500L)
            baseVisualItems.add(buildGapVisualItem(gapImageUri, tailDur, targetW, targetH, fps))
        }

        val sequences = mutableListOf<EditedMediaItemSequence>()
        sequences.add(EditedMediaItemSequence.withAudioAndVideoFrom(baseVisualItems))

        // 2. Per-track Overlay VIDEO sequences (up to 2 simultaneous video overlay tracks; Overlay IMAGES render in VyroCompositionCanvasOverlay)
        val overlayVideoTracks = project.tracks
            .filter { it.visible && it.type == TrackType.OVERLAY }
            .sortedBy { it.orderIndex }
            .mapNotNull { track ->
                val vClips = track.clips
                    .filter { it.mediaUri.isNotBlank() && it.mediaType == MediaType.VIDEO }
                    .sortedBy { it.startMs }
                if (vClips.isEmpty()) null else (track.muted to vClips)
            }
            .take(2)

        val overlayClipsByInputId = mutableMapOf<Int, List<TimelineClip>>()
        overlayVideoTracks.forEach { (trackMuted, vClips) ->
            val ovItems = mutableListOf<EditedMediaItem>()
            val acceptedClips = mutableListOf<TimelineClip>()
            var ovCursor = 0L
            vClips.forEach { clip ->
                if (clip.startMs + 40L < ovCursor) return@forEach
                if (clip.startMs > ovCursor + 40L) {
                    ovItems.add(buildGapVisualItem(gapImageUri, clip.startMs - ovCursor, targetW, targetH, fps))
                    ovCursor = clip.startMs
                }
                ovItems.add(buildEditedVisualItem(clip, trackMuted, targetW, targetH, fps))
                acceptedClips.add(clip)
                ovCursor = maxOf(ovCursor, clip.endMs)
            }
            if (totalTimelineMs > ovCursor + 40L) {
                ovItems.add(buildGapVisualItem(gapImageUri, totalTimelineMs - ovCursor, targetW, targetH, fps))
            }
            if (acceptedClips.isNotEmpty()) {
                val inputId = sequences.size
                overlayClipsByInputId[inputId] = acceptedClips
                sequences.add(EditedMediaItemSequence.withAudioAndVideoFrom(ovItems))
            }
        }

        // 3. Simultaneous Audio Tracks (each TrackType.AUDIO gets its own gap-padded EditedMediaItemSequence)
        val audioTracks = project.tracks
            .filter { !it.muted && it.type == TrackType.AUDIO }
        audioTracks.forEach { track ->
            val trackAudioClips = track.clips
                .filter { !it.muted && it.mediaUri.isNotBlank() && it.mediaType == MediaType.AUDIO }
                .sortedBy { it.startMs }
            if (trackAudioClips.isEmpty()) return@forEach

            val audioItems = mutableListOf<EditedMediaItem>()
            var audioCursorMs = 0L
            trackAudioClips.forEach { aClip ->
                if (aClip.startMs > audioCursorMs + 40L) {
                    val gapDur = aClip.startMs - audioCursorMs
                    val silentUri = MediaInspector.createSilentWav(context, gapDur)
                    val gapItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.parse(silentUri)))
                        .setRemoveVideo(true)
                        .build()
                    audioItems.add(gapItem)
                    audioCursorMs = aClip.startMs
                }

                val mediaItem = MediaItem.Builder()
                    .setUri(Uri.parse(aClip.mediaUri))
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(aClip.trimStartMs.coerceAtLeast(0L))
                            .setEndPositionMs(aClip.trimEndMs.coerceAtLeast(aClip.trimStartMs + 250L))
                            .build()
                    )
                    .build()

                val audioProcessors = mutableListOf<AudioProcessor>()
                if (aClip.speed != 1f) {
                    audioProcessors.add(SonicAudioProcessor().apply { setSpeed(aClip.speed.coerceIn(0.25f, 4f)) })
                }
                audioProcessors.add(VyroVolumeAndFadeAudioProcessor(aClip, track.muted))

                val editedAudio = EditedMediaItem.Builder(mediaItem)
                    .setRemoveVideo(true)
                    .setEffects(Effects(audioProcessors, emptyList()))
                    .build()
                audioItems.add(editedAudio)
                audioCursorMs = maxOf(audioCursorMs, aClip.endMs)
            }
            if (audioItems.isNotEmpty()) {
                sequences.add(EditedMediaItemSequence.withAudioFrom(audioItems))
            }
        }

        // 4. Composition-level Overlay (OVERLAY images, all 31 visual effects + EFFECT layers, TEXT tracks, & VYRO9 watermark)
        val compositionOverlay = VyroCompositionCanvasOverlay(
            context = context,
            project = project,
            accentColorInt = accentColorInt,
            showWatermark = showWatermark
        )
        val compositionBuilder = Composition.Builder(sequences)
            .setEffects(Effects(emptyList(), listOf(OverlayEffect(listOf(compositionOverlay)))))

        if (overlayClipsByInputId.isNotEmpty()) {
            compositionBuilder.setVideoCompositorSettings(object : VideoCompositorSettings {
                override fun getOutputSize(inputSizes: List<androidx.media3.common.util.Size>): androidx.media3.common.util.Size {
                    return androidx.media3.common.util.Size(targetW, targetH)
                }

                override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
                    if (inputId == 0) {
                        return StaticOverlaySettings.Builder().build()
                    }
                    val timelineMs = presentationTimeUs / 1000L
                    val trackClips = overlayClipsByInputId[inputId].orEmpty()
                    val activeOv = trackClips.firstOrNull { timelineMs in it.startMs..it.endMs }
                    return if (activeOv != null) {
                        val eval = KeyframeEvaluator.evaluateAt(activeOv, timelineMs)
                        StaticOverlaySettings.Builder()
                            .setAlphaScale(eval.opacity.coerceIn(0f, 1f))
                            .setBackgroundFrameAnchor(eval.posX * 0.9f, -eval.posY * 0.9f)
                            .setOverlayFrameAnchor(0f, 0f)
                            .build()
                    } else {
                        StaticOverlaySettings.Builder().setAlphaScale(0f).build()
                    }
                }
            })
        }

        val composition = compositionBuilder.build()
        onStateUpdate(ExportUiState.Exporting(0, "Inicializando motor Media3 (${resolution.label} • ${fps.value} FPS • ${quality.bitrateMbps} Mbps)..."))

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder()
                    .setBitrate(quality.bitrateMbps * 1_000_000)
                    .build()
            )
            .build()

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(format.mimeType)
            .setEncoderFactory(encoderFactory)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(comp: Composition, result: ExportResult) {
                    stopProgressPolling()
                    if (!outFile.exists() || outFile.length() <= 0L) {
                        onStateUpdate(ExportUiState.Failed("El archivo exportado está vacío o corrupto."))
                        return
                    }
                    val galleryUri = saveToMediaStoreMovies(outFile, sanitizedName, format.mimeType, format.extension)
                    sendExportNotification(sanitizedName, format.extension)
                    onStateUpdate(
                        ExportUiState.Completed(
                            outputFilePath = outFile.absolutePath,
                            mediaStoreUri = galleryUri,
                            fileSizeBytes = outFile.length()
                        )
                    )
                }

                override fun onError(
                    comp: Composition,
                    result: ExportResult,
                    exception: ExportException
                ) {
                    stopProgressPolling()
                    Log.e(TAG, "Transformer export error", exception)
                    outFile.delete()
                    onStateUpdate(
                        ExportUiState.Failed(
                            exception.localizedMessage ?: "Error al codificar el video con Media3 Transformer."
                        )
                    )
                }
            })
            .build()

        activeTransformer = transformer
        try {
            transformer.start(composition, outFile.absolutePath)
            startProgressPolling(transformer, onStateUpdate)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start Transformer", e)
            onStateUpdate(ExportUiState.Failed(e.localizedMessage ?: "No se pudo iniciar el renderizado."))
        }
    }

    private fun buildGapVisualItem(
        gapImageUri: String,
        durationMs: Long,
        targetW: Int,
        targetH: Int,
        fps: ExportFps
    ): EditedMediaItem {
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(gapImageUri))
            .setImageDurationMs(durationMs.coerceAtLeast(100L))
            .build()
        return EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(true)
            .setFrameRate(fps.value)
            .setEffects(
                Effects(
                    emptyList(),
                    listOf(Presentation.createForWidthAndHeight(targetW, targetH, Presentation.LAYOUT_SCALE_TO_FIT))
                )
            )
            .build()
    }

    private fun buildEditedVisualItem(
        clip: TimelineClip,
        trackMuted: Boolean,
        targetW: Int,
        targetH: Int,
        fps: ExportFps
    ): EditedMediaItem {
        val builder = MediaItem.Builder().setUri(Uri.parse(clip.mediaUri))
        if (clip.mediaType == MediaType.IMAGE) {
            builder.setImageDurationMs(clip.durationMs.coerceAtLeast(500L))
        } else {
            builder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                    .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 250L))
                    .build()
            )
        }

        val videoEffects = mutableListOf<Effect>()
        val tf = clip.transform
        if (tf.cropLeft > 0.005f || tf.cropTop > 0.005f || tf.cropRight < 0.995f || tf.cropBottom < 0.995f) {
            val ndcLeft = (-1f + tf.cropLeft.coerceIn(0f, 0.85f) * 2f).coerceIn(-1f, 0.8f)
            val ndcRight = (-1f + tf.cropRight.coerceIn(0.15f, 1f) * 2f).coerceIn(ndcLeft + 0.1f, 1f)
            val ndcTop = (1f - tf.cropTop.coerceIn(0f, 0.85f) * 2f).coerceIn(-0.8f, 1f)
            val ndcBottom = (1f - tf.cropBottom.coerceIn(0.15f, 1f) * 2f).coerceIn(-1f, ndcTop - 0.1f)
            videoEffects.add(Crop(ndcLeft, ndcRight, ndcBottom, ndcTop))
        }

        if (tf.chromaKeyEnabled) {
            videoEffects.add(VyroChromaKeyGlEffect(tf.chromaTolerance))
        }

        videoEffects.add(VyroClipMatrixTransformation(clip))

        clip.effects.filter { it.enabled }.forEach { ef ->
            when (ef.type) {
                EffectType.SHARPEN -> videoEffects.add(Contrast(0.20f * ef.intensity))
                EffectType.COLOR_GRADING -> {
                    val warm = (ef.paramB - 0.5f) * 0.4f * ef.intensity
                    videoEffects.add(
                        RgbAdjustment.Builder()
                            .setRedScale((1f + warm).coerceIn(0.6f, 1.5f))
                            .setBlueScale((1f - warm).coerceIn(0.6f, 1.5f))
                            .build()
                    )
                    videoEffects.add(Contrast(0.12f * ef.intensity))
                }
                EffectType.SEPIA_NOIR -> {
                    videoEffects.add(
                        RgbAdjustment.Builder()
                            .setRedScale(1f + 0.18f * ef.intensity)
                            .setGreenScale(1f + 0.04f * ef.intensity)
                            .setBlueScale((1f - 0.28f * ef.intensity).coerceAtLeast(0.4f))
                            .build()
                    )
                    videoEffects.add(Contrast(0.24f * ef.intensity))
                }
                EffectType.BLUR -> {
                    val sigma = (14f * ef.intensity * (0.4f + ef.paramA)).coerceIn(0.5f, 16f)
                    videoEffects.add(GaussianBlur(sigma))
                }
                EffectType.MOTION_BLUR -> {
                    val sigma = (6f * ef.intensity).coerceIn(0.5f, 10f)
                    videoEffects.add(GaussianBlur(sigma))
                }
                EffectType.LETTERBOX_239 -> {
                    videoEffects.add(Contrast(0.15f * ef.intensity))
                }
                EffectType.MIRROR_FLIP -> {
                    val sx = if (ef.paramA >= 0.35f) -1f else 1f
                    val sy = if (ef.paramB >= 0.65f) -1f else 1f
                    videoEffects.add(
                        ScaleAndRotateTransformation.Builder()
                            .setScale(sx, sy)
                            .build()
                    )
                }
                EffectType.WHIP_PAN -> {
                    val sigma = (8f * ef.intensity).coerceIn(0.5f, 12f)
                    videoEffects.add(GaussianBlur(sigma))
                }
                EffectType.HALATION -> {
                    videoEffects.add(
                        RgbAdjustment.Builder()
                            .setRedScale(1f + 0.14f * ef.intensity)
                            .setBlueScale((1f - 0.1f * ef.intensity).coerceAtLeast(0.6f))
                            .build()
                    )
                }
                EffectType.OLD_FILM -> {
                    videoEffects.add(
                        RgbAdjustment.Builder()
                            .setRedScale(1f + 0.12f * ef.intensity)
                            .setGreenScale(1f + 0.04f * ef.intensity)
                            .setBlueScale((1f - 0.22f * ef.intensity).coerceAtLeast(0.45f))
                            .build()
                    )
                    videoEffects.add(Contrast(0.18f * ef.intensity))
                }
                EffectType.THERMAL -> {
                    videoEffects.add(Contrast(0.24f * ef.intensity))
                }
                EffectType.DUOTONE -> {
                    val warm = (ef.paramA - 0.5f) * 0.35f * ef.intensity
                    videoEffects.add(
                        RgbAdjustment.Builder()
                            .setRedScale((1f + warm).coerceIn(0.65f, 1.45f))
                            .setBlueScale((1f - warm).coerceIn(0.65f, 1.45f))
                            .build()
                    )
                }
                else -> Unit
            }
        }

        if (clip.mediaType == MediaType.VIDEO) {
            videoEffects.add(FrameDropEffect.createDefaultFrameDropEffect(fps.value.toFloat()))
        }

        videoEffects.add(
            Presentation.createForWidthAndHeight(
                targetW,
                targetH,
                Presentation.LAYOUT_SCALE_TO_FIT
            )
        )

        val audioProcessors = mutableListOf<AudioProcessor>()
        val removeAudio = trackMuted || clip.muted || clip.mediaType == MediaType.IMAGE
        if (!removeAudio) {
            if (clip.speed != 1f) {
                audioProcessors.add(SonicAudioProcessor().apply { setSpeed(clip.speed.coerceIn(0.25f, 4f)) })
            }
            audioProcessors.add(VyroVolumeAndFadeAudioProcessor(clip, trackMuted))
        }

        val itemBuilder = EditedMediaItem.Builder(builder.build())
            .setRemoveAudio(removeAudio)
            .setEffects(Effects(audioProcessors, videoEffects))
        if (clip.mediaType == MediaType.IMAGE) {
            itemBuilder.setFrameRate(fps.value)
        }
        return itemBuilder.build()
    }

    fun cancel() {
        stopProgressPolling()
        runCatching { activeTransformer?.cancel() }
        activeTransformer = null
    }

    private fun startProgressPolling(
        transformer: Transformer,
        onStateUpdate: (ExportUiState) -> Unit
    ) {
        val holder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                val state = transformer.getProgress(holder)
                when (state) {
                    Transformer.PROGRESS_STATE_AVAILABLE -> {
                        val pct = holder.progress.coerceIn(0, 99)
                        onStateUpdate(ExportUiState.Exporting(pct, "Renderizando fotogramas ($pct%)..."))
                        mainHandler.postDelayed(this, 250L)
                    }
                    Transformer.PROGRESS_STATE_WAITING_FOR_AVAILABILITY -> {
                        onStateUpdate(ExportUiState.Exporting(5, "Preparando códecs de hardware..."))
                        mainHandler.postDelayed(this, 300L)
                    }
                    else -> Unit
                }
            }
        }
        progressRunnable = runnable
        mainHandler.post(runnable)
    }

    private fun stopProgressPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    private fun saveToMediaStoreMovies(
        sourceFile: File,
        title: String,
        mimeType: String,
        extension: String
    ): Uri? {
        return try {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "$title.$extension")
                put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/VYRO9")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (e: Exception) {
            Log.w(TAG, "MediaStore copy failed; internal file remains available", e)
            null
        }
    }

    private fun sendExportNotification(fileName: String, extension: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Exportaciones VYRO9",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            manager.createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("VYRO9 • Exportación completada")
            .setContentText("Tu video '$fileName.$extension' está listo en Películas/VYRO9.")
            .setAutoCancel(true)
            .build()
        manager.notify(9001, notification)
    }
}
