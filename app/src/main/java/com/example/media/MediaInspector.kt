package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import com.example.model.MediaType
import com.example.model.TimelineClip
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAG = "MediaInspector"

data class InspectedMedia(
    val localUri: String,
    val displayName: String,
    val durationMs: Long,
    val thumbnailPath: String?,
    val waveformSamples: List<Float>,
    val beatMarkersMs: List<Long>,
    val estimatedBpm: Int,
    val hasExplicitTitle: Boolean = false
)

object MediaInspector {

    suspend fun importAndInspect(
        context: Context,
        sourceUri: Uri,
        mediaType: MediaType,
        fallbackName: String
    ): InspectedMedia = withContext(Dispatchers.IO) {
        val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
        val thumbDir = File(context.filesDir, "thumbs").apply { mkdirs() }

        val ext = when (mediaType) {
            MediaType.VIDEO -> "mp4"
            MediaType.IMAGE -> "jpg"
            MediaType.AUDIO -> "m4a"
            else -> "bin"
        }
        val destFile = File(mediaDir, "vyro_${UUID.randomUUID().toString().take(8)}.$ext")
        try {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Copy from URI failed, keeping original URI", e)
        }

        val resolvedUri = if (destFile.exists() && destFile.length() > 0L) {
            Uri.fromFile(destFile).toString()
        } else {
            sourceUri.toString()
        }

        val rawDisplayName = queryDisplayName(context, sourceUri)
        var metaTitle: String? = null
        var metaArtist: String? = null

        var durationMs = if (mediaType == MediaType.IMAGE) 5000L else 8000L
        var thumbPath: String? = null
        var waveform = emptyList<Float>()
        var beats = emptyList<Long>()
        var bpm = 128

        if (mediaType == MediaType.VIDEO) {
            val retriever = MediaMetadataRetriever()
            try {
                if (destFile.exists() && destFile.length() > 0L) {
                    retriever.setDataSource(destFile.absolutePath)
                } else {
                    retriever.setDataSource(context, sourceUri)
                }
                metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                durationMs = durStr?.toLongOrNull()?.coerceAtLeast(500L) ?: 8000L
                val bmp = retriever.getFrameAtTime(
                    (durationMs * 1000L) / 4L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
                if (bmp != null) {
                    val thumbFile = File(thumbDir, "thumb_${UUID.randomUUID().toString().take(8)}.jpg")
                    saveScaledBitmap(bmp, thumbFile, 480)
                    thumbPath = thumbFile.absolutePath
                }
            } catch (e: Exception) {
                Log.w(TAG, "Video metadata inspection failed", e)
            } finally {
                runCatching { retriever.release() }
            }
            val audioAnalysis = analyzeAudioStream(destFile.takeIf { it.exists() }, context, sourceUri, durationMs)
            waveform = audioAnalysis.first
            beats = audioAnalysis.second
            bpm = audioAnalysis.third
        } else if (mediaType == MediaType.IMAGE) {
            try {
                val thumbFile = File(thumbDir, "thumb_${UUID.randomUUID().toString().take(8)}.jpg")
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    val decoded = android.graphics.BitmapFactory.decodeStream(input)
                    if (decoded != null) {
                        saveScaledBitmap(decoded, thumbFile, 480)
                        thumbPath = thumbFile.absolutePath
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Image thumb failed", e)
            }
        } else if (mediaType == MediaType.AUDIO) {
            val retriever = MediaMetadataRetriever()
            try {
                if (destFile.exists() && destFile.length() > 0L) {
                    retriever.setDataSource(destFile.absolutePath)
                } else {
                    retriever.setDataSource(context, sourceUri)
                }
                metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                durationMs = durStr?.toLongOrNull()?.coerceAtLeast(1000L) ?: 15000L
            } catch (e: Exception) {
                Log.w(TAG, "Audio duration read failed", e)
            } finally {
                runCatching { retriever.release() }
            }
            val audioAnalysis = analyzeAudioStream(destFile.takeIf { it.exists() }, context, sourceUri, durationMs)
            waveform = audioAnalysis.first
            beats = audioAnalysis.second
            bpm = audioAnalysis.third
        }

        val (resolvedTitle, explicitTitle) = resolveAutoTitle(
            metaTitle = metaTitle,
            metaArtist = metaArtist,
            rawDisplayName = rawDisplayName,
            mediaType = mediaType,
            fallbackName = fallbackName
        )

        InspectedMedia(
            localUri = resolvedUri,
            displayName = resolvedTitle,
            durationMs = durationMs,
            thumbnailPath = thumbPath,
            waveformSamples = waveform,
            beatMarkersMs = beats,
            estimatedBpm = bpm,
            hasExplicitTitle = explicitTitle
        )
    }

    suspend fun peekMediaTitle(
        context: Context,
        sourceUri: Uri,
        mediaType: MediaType,
        fallbackName: String = if (mediaType == MediaType.AUDIO) "Canción" else "Video"
    ): Pair<String, Boolean> = withContext(Dispatchers.IO) {
        val rawDisplayName = queryDisplayName(context, sourceUri)
        var metaTitle: String? = null
        var metaArtist: String? = null
        if (mediaType == MediaType.AUDIO || mediaType == MediaType.VIDEO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, sourceUri)
                metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            } catch (_: Exception) {
            } finally {
                runCatching { retriever.release() }
            }
        }
        resolveAutoTitle(
            metaTitle = metaTitle,
            metaArtist = metaArtist,
            rawDisplayName = rawDisplayName,
            mediaType = mediaType,
            fallbackName = fallbackName
        )
    }

    fun resolveAutoTitle(
        metaTitle: String?,
        metaArtist: String?,
        rawDisplayName: String?,
        mediaType: MediaType,
        fallbackName: String
    ): Pair<String, Boolean> {
        val cleanMetaTitle = sanitizeTitleCandidate(metaTitle)
        val cleanMetaArtist = sanitizeTitleCandidate(metaArtist)
        val cleanFileTitle = sanitizeFileNameTitle(rawDisplayName)

        if (mediaType == MediaType.AUDIO) {
            if (cleanMetaTitle != null) {
                val combined = if (
                    cleanMetaArtist != null &&
                    !cleanMetaTitle.contains(cleanMetaArtist, ignoreCase = true)
                ) {
                    val candidate = "$cleanMetaTitle — $cleanMetaArtist"
                    if (candidate.length <= 60) candidate else cleanMetaTitle.take(60)
                } else {
                    cleanMetaTitle.take(60)
                }
                return combined to true
            }
            if (cleanFileTitle != null) {
                return cleanFileTitle.take(60) to true
            }
            return fallbackName to false
        }

        if (mediaType == MediaType.VIDEO) {
            if (cleanMetaTitle != null && !isGenericMediaTitle(cleanMetaTitle)) {
                return cleanMetaTitle.take(60) to true
            }
            if (cleanFileTitle != null) {
                return cleanFileTitle.take(60) to true
            }
            return fallbackName to false
        }

        if (cleanFileTitle != null) {
            return cleanFileTitle.take(60) to true
        }
        return fallbackName to false
    }

    private fun sanitizeFileNameTitle(raw: String?): String? {
        val base = raw.orEmpty()
            .substringAfterLast('/')
            .trim()
            .replace(
                Regex("\\.(mp4|mov|mkv|webm|3gp|avi|mp3|m4a|wav|aac|flac|ogg|opus|jpg|jpeg|png|webp|heic)$", RegexOption.IGNORE_CASE),
                ""
            )
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        return sanitizeTitleCandidate(base)
    }

    private fun sanitizeTitleCandidate(raw: String?): String? {
        val clean = raw.orEmpty()
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isBlank()) return null
        if (clean.equals("<unknown>", ignoreCase = true) ||
            clean.equals("unknown", ignoreCase = true) ||
            clean.equals("null", ignoreCase = true)
        ) {
            return null
        }
        if (Regex("^\\d+$").matches(clean)) return null
        if (isGenericMediaTitle(clean)) return null
        return clean
    }

    private fun isGenericMediaTitle(clean: String): Boolean =
        clean.equals("video", ignoreCase = true) ||
            clean.equals("audio", ignoreCase = true) ||
            clean.equals("image", ignoreCase = true) ||
            clean.equals("imagen", ignoreCase = true) ||
            clean.equals("clip", ignoreCase = true) ||
            clean.equals("canción", ignoreCase = true) ||
            clean.equals("cancion", ignoreCase = true) ||
            clean.equals("music", ignoreCase = true) ||
            clean.equals("música", ignoreCase = true)

    suspend fun extractFrameForFreeze(
        context: Context,
        clip: TimelineClip,
        timelinePositionMs: Long
    ): String? = withContext(Dispatchers.IO) {
        val localOffsetMs = ((timelinePositionMs - clip.startMs) * clip.speed).toLong() + clip.trimStartMs
        val thumbDir = File(context.filesDir, "freeze").apply { mkdirs() }
        val outFile = File(thumbDir, "freeze_${UUID.randomUUID().toString().take(8)}.png")
        val retriever = MediaMetadataRetriever()
        try {
            val uri = Uri.parse(clip.mediaUri)
            if (uri.scheme == "file" && uri.path != null) {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(context, uri)
            }
            val frame = retriever.getFrameAtTime(
                localOffsetMs.coerceAtLeast(0L) * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST
            ) ?: return@withContext null
            FileOutputStream(outFile).use { fos ->
                frame.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            Uri.fromFile(outFile).toString()
        } catch (e: Exception) {
            Log.e(TAG, "Freeze frame failed", e)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun extractKeyframesForAi(
        context: Context,
        clip: TimelineClip,
        count: Int = 3
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        if (clip.mediaType == MediaType.IMAGE && !clip.thumbnailPath.isNullOrBlank()) {
            val bmp = android.graphics.BitmapFactory.decodeFile(clip.thumbnailPath)
            return@withContext if (bmp != null) listOf(bmp) else emptyList()
        }
        if (clip.mediaUri.isBlank() || clip.mediaType != MediaType.VIDEO) return@withContext emptyList()
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            val uri = Uri.parse(clip.mediaUri)
            if (uri.scheme == "file" && uri.path != null) {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(context, uri)
            }
            val span = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(1000L)
            for (i in 0 until count) {
                val tUs = (clip.trimStartMs + (span * (i + 1)) / (count + 1)) * 1000L
                val raw = retriever.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (raw != null) {
                    val scaled = scaleBitmapMax(raw, 480)
                    frames.add(scaled)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed extracting frames for AI", e)
        } finally {
            runCatching { retriever.release() }
        }
        frames
    }

    /**
     * Extracts up to ~6 MB of playable audio (.m4a or .wav) from an AUDIO or VIDEO clip
     * so Gemini AI can transcribe real speech and analyze real music beats.
     */
    suspend fun extractAudioSnippetForAi(
        context: Context,
        clip: TimelineClip,
        maxBytes: Int = 5_500_000
    ): Pair<ByteArray, String>? = withContext(Dispatchers.IO) {
        if (clip.mediaUri.isBlank()) return@withContext null
        if (clip.mediaType != MediaType.AUDIO && clip.mediaType != MediaType.VIDEO) return@withContext null

        try {
            val uri = Uri.parse(clip.mediaUri)
            // Fast path for small standalone audio files
            if (clip.mediaType == MediaType.AUDIO && uri.scheme == "file" && uri.path != null) {
                val f = File(uri.path!!)
                if (f.exists() && f.length() in 1L..maxBytes.toLong()) {
                    val mime = when {
                        f.name.endsWith(".wav", ignoreCase = true) -> "audio/wav"
                        f.name.endsWith(".mp3", ignoreCase = true) -> "audio/mp3"
                        else -> "audio/mp4"
                    }
                    return@withContext f.readBytes() to mime
                }
            }

            // Extract just the audio track into a trimmed .m4a temp file via MediaExtractor + MediaMuxer
            val extractor = MediaExtractor()
            val tempOut = File(context.cacheDir, "ai_audio_${UUID.randomUUID().toString().take(8)}.m4a")
            var muxer: MediaMuxer? = null
            var muxerStarted = false
            try {
                if (uri.scheme == "file" && uri.path != null) {
                    extractor.setDataSource(uri.path!!)
                } else {
                    extractor.setDataSource(context, uri, null)
                }

                var audioTrackIdx = -1
                var audioFormat: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        audioTrackIdx = i
                        audioFormat = fmt
                        break
                    }
                }
                if (audioTrackIdx < 0 || audioFormat == null) return@withContext null

                extractor.selectTrack(audioTrackIdx)
                val startUs = clip.trimStartMs.coerceAtLeast(0L) * 1000L
                val endUs = (clip.trimStartMs + minOf(clip.durationMs, 90_000L)).coerceAtLeast(clip.trimStartMs + 1000L) * 1000L
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

                muxer = MediaMuxer(tempOut.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val outTrack = muxer.addTrack(audioFormat)
                muxer.start()
                muxerStarted = true

                val buffer = ByteBuffer.allocate(256 * 1024)
                val info = MediaCodec.BufferInfo()
                var writtenBytes = 0

                while (writtenBytes < maxBytes) {
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break
                    val sampleTime = extractor.sampleTime
                    if (sampleTime > endUs) break
                    info.offset = 0
                    info.size = sampleSize
                    info.presentationTimeUs = (sampleTime - startUs).coerceAtLeast(0L)
                    info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else 0
                    muxer.writeSampleData(outTrack, buffer, info)
                    writtenBytes += sampleSize
                    extractor.advance()
                }
                if (muxerStarted) {
                    muxer.stop()
                    muxerStarted = false
                }
                if (tempOut.exists() && tempOut.length() in 128L..maxBytes.toLong()) {
                    tempOut.readBytes() to "audio/mp4"
                } else null
            } finally {
                runCatching {
                    if (muxerStarted) muxer?.stop()
                    muxer?.release()
                }
                runCatching { extractor.release() }
                runCatching { tempOut.delete() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio extraction for AI skipped for ${clip.name}", e)
            null
        }
    }

    /**
     * Extracts real PCM audio waveform & detects beat energy peaks via MediaExtractor + MediaCodec.
     */
    private fun analyzeAudioStream(
        localFile: File?,
        context: Context,
        fallbackUri: Uri,
        durationMs: Long
    ): Triple<List<Float>, List<Long>, Int> {
        val extractor = MediaExtractor()
        val bucketCount = 72
        val bucketSums = DoubleArray(bucketCount)
        val bucketCounts = IntArray(bucketCount)
        try {
            if (localFile != null && localFile.exists()) {
                extractor.setDataSource(localFile.absolutePath)
            } else {
                extractor.setDataSource(context, fallbackUri, null)
            }
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex >= 0 && audioFormat != null) {
                extractor.selectTrack(audioTrackIndex)
                val mime = audioFormat.getString(MediaFormat.KEY_MIME)!!
                val codec = MediaCodec.createDecoderByType(mime)
                codec.configure(audioFormat, null, null, 0)
                codec.start()

                val bufferInfo = MediaCodec.BufferInfo()
                var sawInputEos = false
                var sawOutputEos = false
                var processedFrames = 0
                val maxDecodeIterations = 450

                while (!sawOutputEos && processedFrames < maxDecodeIterations) {
                    processedFrames++
                    if (!sawInputEos) {
                        val inIdx = codec.dequeueInputBuffer(5000)
                        if (inIdx >= 0) {
                            val buf = codec.getInputBuffer(inIdx)!!
                            val sampleSize = extractor.readSampleData(buf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 5000)
                    if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            val ptMs = (bufferInfo.presentationTimeUs / 1000L).coerceIn(0L, durationMs)
                            val bucket = ((ptMs.toFloat() / durationMs.coerceAtLeast(1L)) * (bucketCount - 1))
                                .toInt().coerceIn(0, bucketCount - 1)
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            var sumSq = 0.0
                            var samples = 0
                            val step = (shortBuf.remaining() / 24).coerceAtLeast(1)
                            while (shortBuf.remaining() > 0) {
                                val s = shortBuf.get().toDouble() / 32768.0
                                sumSq += s * s
                                samples++
                                if (shortBuf.remaining() >= step) {
                                    shortBuf.position(shortBuf.position() + step - 1)
                                } else break
                            }
                            if (samples > 0) {
                                bucketSums[bucket] += sqrt(sumSq / samples)
                                bucketCounts[bucket]++
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }
                }
                runCatching { codec.stop(); codec.release() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio PCM decode failed (using silent envelope fallback)", e)
        } finally {
            runCatching { extractor.release() }
        }

        val rawBars = (0 until bucketCount).map { i ->
            if (bucketCounts[i] > 0) (bucketSums[i] / bucketCounts[i]).toFloat() else 0f
        }
        val maxPeak = rawBars.maxOrNull()?.coerceAtLeast(0.01f) ?: 1f
        val normalized = if (rawBars.any { it > 0.001f }) {
            rawBars.map { (it / maxPeak).coerceIn(0.08f, 1f) }
        } else {
            // Video has no audio track
            List(bucketCount) { 0.12f }
        }

        // Detect rhythmic onset peaks
        val beats = mutableListOf<Long>()
        val avgEnergy = normalized.average().toFloat()
        val threshold = (avgEnergy * 1.25f).coerceAtLeast(0.45f)
        for (i in 1 until normalized.size - 1) {
            if (normalized[i] > threshold && normalized[i] >= normalized[i - 1] && normalized[i] >= normalized[i + 1]) {
                val beatMs = (i.toFloat() / bucketCount * durationMs).toLong()
                if (beats.isEmpty() || beatMs - beats.last() >= 280L) {
                    beats.add(beatMs)
                }
            }
        }
        val estimatedBpm = if (beats.size >= 3) {
            val intervals = beats.zipWithNext { a, b -> (b - a).toFloat() }
            val avgInterval = intervals.average().toFloat().coerceIn(300f, 1500f)
            (60_000f / avgInterval).toInt().coerceIn(70, 180)
        } else 128

        return Triple(normalized, beats, estimatedBpm)
    }

    /**
     * Generates a real, playable H.264 MP4 clip on-device via MediaCodec + MediaMuxer
     * so users can test editing, keyframes, AI analysis, and Media3 Transformer export even with an empty gallery.
     */
    suspend fun createStudioSampleVideo(
        context: Context,
        label: String,
        primaryHex: Int,
        secondaryHex: Int,
        durationMs: Long = 5000L
    ): InspectedMedia = withContext(Dispatchers.IO) {
        val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
        val thumbDir = File(context.filesDir, "thumbs").apply { mkdirs() }
        val outFile = File(mediaDir, "vyro_sample_${UUID.randomUUID().toString().take(8)}.mp4")
        val thumbFile = File(thumbDir, "thumb_${UUID.randomUUID().toString().take(8)}.jpg")

        val width = 640
        val height = 360
        val fps = 24
        val totalFrames = ((durationMs / 1000f) * fps).toInt().coerceAtLeast(24)

        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false
            val bufferInfo = MediaCodec.BufferInfo()

            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 44f
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }

            // Also render thumbnail frame
            val thumbBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val thumbCanvas = Canvas(thumbBmp)
            drawSampleFrame(thumbCanvas, width, height, 0.35f, label, primaryHex, secondaryHex, paint, textPaint)
            FileOutputStream(thumbFile).use { thumbBmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }

            for (frameIdx in 0 until totalFrames) {
                val canvas = surface.lockCanvas(null)
                try {
                    val progress = frameIdx.toFloat() / totalFrames.toFloat()
                    drawSampleFrame(canvas, width, height, progress, label, primaryHex, secondaryHex, paint, textPaint)
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }

                drainEncoder(encoder, muxer, bufferInfo, endOfStream = false, trackIndexHolder = { idx ->
                    if (idx >= 0) {
                        trackIndex = idx
                        muxerStarted = true
                    }
                    trackIndex
                }, isMuxerStarted = { muxerStarted })
            }

            encoder.signalEndOfInputStream()
            drainEncoder(encoder, muxer, bufferInfo, endOfStream = true, trackIndexHolder = { idx ->
                if (idx >= 0) {
                    trackIndex = idx
                    muxerStarted = true
                }
                trackIndex
            }, isMuxerStarted = { muxerStarted })

            if (muxerStarted) muxer.stop()
        } catch (e: Exception) {
            Log.e(TAG, "Sample MP4 synthesis failed", e)
        } finally {
            runCatching { encoder?.stop(); encoder?.release() }
            runCatching { muxer?.release() }
        }

        InspectedMedia(
            localUri = Uri.fromFile(outFile).toString(),
            displayName = label,
            durationMs = durationMs,
            thumbnailPath = thumbFile.takeIf { it.exists() }?.absolutePath,
            waveformSamples = List(48) { idx -> 0.25f + 0.65f * abs(sin(idx * 0.45f)) },
            beatMarkersMs = (0L until durationMs step 500L).toList(),
            estimatedBpm = 120
        )
    }

    /**
     * Synthesizes real WAV audio SFX (Whoosh, Bass Drop, Impact Hit) for the Audio Tool!
     */
    suspend fun createSynthesizedSfxWav(
        context: Context,
        sfxName: String,
        freqStart: Double,
        freqEnd: Double,
        durationMs: Long = 1400L
    ): InspectedMedia = withContext(Dispatchers.IO) {
        val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
        val outFile = File(mediaDir, "vyro_sfx_${UUID.randomUUID().toString().take(8)}.wav")
        val sampleRate = 44100
        val numSamples = ((sampleRate * durationMs) / 1000L).toInt()
        val pcmBytes = ByteArray(numSamples * 2)
        val waveform = mutableListOf<Float>()

        var phase = 0.0
        val bucketStep = (numSamples / 48).coerceAtLeast(1)
        var bucketMax = 0f

        for (i in 0 until numSamples) {
            val t = i.toDouble() / numSamples
            val freq = freqStart + (freqEnd - freqStart) * t
            val envelope = sin(PI * t).coerceAtLeast(0.0)
            phase += 2.0 * PI * freq / sampleRate
            val sample = (sin(phase) * envelope * 0.85 * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            pcmBytes[i * 2] = (sample and 0xFF).toByte()
            pcmBytes[i * 2 + 1] = ((sample ushr 8) and 0xFF).toByte()

            val norm = abs(sample.toFloat() / Short.MAX_VALUE)
            if (norm > bucketMax) bucketMax = norm
            if (i % bucketStep == 0) {
                waveform.add(bucketMax.coerceIn(0.1f, 1f))
                bucketMax = 0f
            }
        }

        FileOutputStream(outFile).use { fos ->
            fos.write(createWavHeader(pcmBytes.size, sampleRate, 1, 16))
            fos.write(pcmBytes)
        }

        InspectedMedia(
            localUri = Uri.fromFile(outFile).toString(),
            displayName = sfxName,
            durationMs = durationMs,
            thumbnailPath = null,
            waveformSamples = waveform,
            beatMarkersMs = listOf(0L, durationMs / 2),
            estimatedBpm = 128
        )
    }

    fun createSilentWav(context: Context, durationMs: Long): String {
        val gapDir = File(context.cacheDir, "gaps").apply { mkdirs() }
        val outFile = File(gapDir, "silent_${durationMs}_${UUID.randomUUID().toString().take(6)}.wav")
        val sampleRate = 16000
        val numSamples = ((durationMs.coerceAtLeast(100L) / 1000.0) * sampleRate).toInt().coerceAtLeast(1600)
        val dataSize = numSamples * 2
        val header = createWavHeader(dataSize, sampleRate, 1, 16)
        val chunk = ByteArray(4096)
        FileOutputStream(outFile).use { fos ->
            fos.write(header)
            var remaining = dataSize
            while (remaining > 0) {
                val writeLen = minOf(remaining, chunk.size)
                fos.write(chunk, 0, writeLen)
                remaining -= writeLen
            }
        }
        return Uri.fromFile(outFile).toString()
    }

    fun createGapBlackImage(context: Context, width: Int, height: Int): String {
        val gapDir = File(context.cacheDir, "gaps").apply { mkdirs() }
        val w = width.coerceIn(64, 1920) and 1.inv()
        val h = height.coerceIn(64, 1920) and 1.inv()
        val outFile = File(gapDir, "black_${w}x${h}.png")
        if (!outFile.exists()) {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.BLACK)
            FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
        }
        return Uri.fromFile(outFile).toString()
    }

    fun applyChromaKeyToBitmap(source: Bitmap, tolerance: Float): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val tol = tolerance.coerceIn(0.1f, 0.85f)
        val minGreenDiff = ((1f - tol) * 95f).toInt().coerceIn(18, 90)
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = Color.alpha(c)
            if (a == 0) continue
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val maxRb = maxOf(r, b)
            val greenExcess = g - maxRb
            if (g > 60 && greenExcess > minGreenDiff) {
                pixels[i] = Color.TRANSPARENT
            } else if (g > 55 && greenExcess > (minGreenDiff * 0.65f)) {
                val edgeFactor = ((minGreenDiff - greenExcess) / (minGreenDiff * 0.35f)).coerceIn(0f, 1f)
                val newA = (a * edgeFactor).toInt().coerceIn(0, 255)
                pixels[i] = Color.argb(newA, r, minOf(g, maxRb + 12), b)
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    suspend fun removeBackgroundOnDevice(
        context: Context,
        clip: TimelineClip,
        playheadMs: Long
    ): Result<InspectedMedia> = withContext(Dispatchers.IO) {
        try {
            val sourceBitmap: Bitmap? = when (clip.mediaType) {
                MediaType.IMAGE -> loadBitmapFromClip(context, clip, 1280)
                MediaType.VIDEO -> {
                    val uri = Uri.parse(clip.mediaUri)
                    val retriever = MediaMetadataRetriever()
                    try {
                        if (uri.scheme == "file" && uri.path != null) {
                            retriever.setDataSource(uri.path)
                        } else {
                            retriever.setDataSource(context, uri)
                        }
                        val localMs = ((playheadMs - clip.startMs) * clip.speed).toLong() + clip.trimStartMs
                        retriever.getFrameAtTime(
                            localMs.coerceAtLeast(0L) * 1000L,
                            MediaMetadataRetriever.OPTION_CLOSEST
                        )?.let { scaleBitmapMax(it, 1280) }
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
                else -> null
            }

            if (sourceBitmap == null) {
                return@withContext Result.failure(
                    IllegalStateException("No se pudo leer la imagen o fotograma seleccionado.")
                )
            }

            val options = SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                .build()
            val segmenter = Segmentation.getClient(options)
            val mask = try {
                segmenter.process(InputImage.fromBitmap(sourceBitmap, 0)).await()
            } finally {
                runCatching { segmenter.close() }
            }

            val maskWidth = mask.width
            val maskHeight = mask.height
            val maskBuffer = mask.buffer
            maskBuffer.rewind()

            val scaledSource = if (sourceBitmap.width != maskWidth || sourceBitmap.height != maskHeight) {
                Bitmap.createScaledBitmap(sourceBitmap, maskWidth, maskHeight, true)
            } else {
                sourceBitmap
            }

            val totalPixels = maskWidth * maskHeight
            val outPixels = IntArray(totalPixels)
            scaledSource.getPixels(outPixels, 0, maskWidth, 0, 0, maskWidth, maskHeight)

            var foregroundCount = 0
            for (i in 0 until totalPixels) {
                val conf = maskBuffer.getFloat()
                if (conf >= 0.65f) {
                    foregroundCount++
                } else if (conf >= 0.35f) {
                    foregroundCount++
                    val c = outPixels[i]
                    val alpha = ((conf - 0.35f) / 0.30f * Color.alpha(c)).toInt().coerceIn(0, 255)
                    outPixels[i] = Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c))
                } else {
                    outPixels[i] = Color.TRANSPARENT
                }
            }

            if (foregroundCount < (totalPixels * 0.015f)) {
                return@withContext Result.failure(
                    IllegalStateException("ML Kit no detectó una persona en primer plano; usa Chroma Key si el clip tiene fondo verde.")
                )
            }

            val cutoutBmp = Bitmap.createBitmap(outPixels, maskWidth, maskHeight, Bitmap.Config.ARGB_8888)
            val cutoutDir = File(context.filesDir, "cutouts").apply { mkdirs() }
            val thumbDir = File(context.filesDir, "thumbs").apply { mkdirs() }
            val outFile = File(cutoutDir, "cutout_${UUID.randomUUID().toString().take(8)}.png")
            val thumbFile = File(thumbDir, "thumb_${UUID.randomUUID().toString().take(8)}.png")

            FileOutputStream(outFile).use { cutoutBmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
            val thumbScaled = scaleBitmapMax(cutoutBmp, 480)
            FileOutputStream(thumbFile).use { thumbScaled.compress(Bitmap.CompressFormat.PNG, 90, it) }

            Result.success(
                InspectedMedia(
                    localUri = Uri.fromFile(outFile).toString(),
                    displayName = "Recorte • ${clip.name.take(22)}",
                    durationMs = clip.durationMs.coerceAtLeast(3000L),
                    thumbnailPath = thumbFile.absolutePath,
                    waveformSamples = emptyList(),
                    beatMarkersMs = emptyList(),
                    estimatedBpm = 128
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "ML Kit background removal failed", e)
            Result.failure(e)
        }
    }

    fun loadBitmapFromClip(context: Context, clip: TimelineClip, maxDim: Int = 1280): Bitmap? {
        return try {
            val uri = Uri.parse(clip.mediaUri)
            val raw = when {
                uri.scheme == "file" && uri.path != null && File(uri.path!!).exists() ->
                    android.graphics.BitmapFactory.decodeFile(uri.path)
                clip.mediaUri.isNotBlank() ->
                    context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) }
                !clip.thumbnailPath.isNullOrBlank() && File(clip.thumbnailPath).exists() ->
                    android.graphics.BitmapFactory.decodeFile(clip.thumbnailPath)
                else -> null
            }
            raw?.let { scaleBitmapMax(it, maxDim) }
        } catch (e: Exception) {
            Log.w(TAG, "Failed loading bitmap for clip ${clip.name}", e)
            null
        }
    }

    fun calculateCacheSizeMb(context: Context): Double {
        val dirs = listOf(
            File(context.filesDir, "media"),
            File(context.filesDir, "thumbs"),
            File(context.filesDir, "freeze"),
            File(context.filesDir, "cutouts"),
            File(context.filesDir, "exports")
        )
        val totalBytes = dirs.sumOf { dir ->
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
        return totalBytes / (1024.0 * 1024.0)
    }

    fun clearTempThumbsAndExports(context: Context) {
        File(context.filesDir, "thumbs").deleteRecursively()
        File(context.filesDir, "exports").deleteRecursively()
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    fun findMissingLocalMediaClipIds(project: com.example.model.VyroProject): Set<String> {
        val missing = mutableSetOf<String>()
        project.tracks.forEach { track ->
            track.clips.forEach { clip ->
                if ((clip.mediaType == MediaType.VIDEO || clip.mediaType == MediaType.IMAGE || clip.mediaType == MediaType.AUDIO) &&
                    clip.mediaUri.isNotBlank()
                ) {
                    val uri = Uri.parse(clip.mediaUri)
                    if (uri.scheme == "file" && uri.path != null && !File(uri.path!!).exists()) {
                        missing.add(clip.id)
                    } else if (clip.mediaUri.startsWith("vyrobundle://")) {
                        missing.add(clip.id)
                    }
                }
            }
        }
        return missing
    }

    fun pruneOrphanedMediaFiles(context: Context, allProjects: List<com.example.model.VyroProject>): Int {
        val referencedPaths = mutableSetOf<String>()
        allProjects.forEach { proj ->
            proj.tracks.forEach { track ->
                track.clips.forEach { clip ->
                    if (clip.mediaUri.isNotBlank()) {
                        val u = Uri.parse(clip.mediaUri)
                        if (u.scheme == "file" && u.path != null) referencedPaths.add(File(u.path!!).canonicalPath)
                    }
                    if (!clip.thumbnailPath.isNullOrBlank()) {
                        runCatching { referencedPaths.add(File(clip.thumbnailPath).canonicalPath) }
                    }
                }
            }
        }
        val managedDirs = listOf(
            File(context.filesDir, "media"),
            File(context.filesDir, "cutouts"),
            File(context.filesDir, "freeze"),
            File(context.filesDir, "thumbs")
        )
        val cutoffMs = System.currentTimeMillis() - 60_000L
        var removed = 0
        managedDirs.forEach { dir ->
            dir.listFiles()?.forEach { f ->
                val canon = runCatching { f.canonicalPath }.getOrNull() ?: f.absolutePath
                if (f.isFile && f.lastModified() < cutoffMs && canon !in referencedPaths) {
                    if (f.delete()) removed++
                }
            }
        }
        return removed
    }

    private fun drawSampleFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        progress: Float,
        label: String,
        primaryHex: Int,
        secondaryHex: Int,
        paint: Paint,
        textPaint: Paint
    ) {
        paint.shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(Color.rgb(10, 10, 18), primaryHex, secondaryHex),
            floatArrayOf(0f, 0.55f + 0.25f * sin(progress * 6.28f), 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = null

        // Moving geometric studio ring
        paint.color = Color.argb(120, 255, 255, 255)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5f
        val cx = width * (0.25f + 0.5f * progress)
        val cy = height * 0.5f + sin(progress * 12.56f) * 35f
        canvas.drawCircle(cx, cy, 62f, paint)
        paint.style = Paint.Style.FILL

        canvas.drawText(label, width / 2f, height * 0.52f, textPaint)
        textPaint.textSize = 20f
        canvas.drawText("VYRO9 STUDIO • ${(progress * 100).toInt()}%", width / 2f, height * 0.65f, textPaint)
        textPaint.textSize = 44f
    }

    private fun drainEncoder(
        encoder: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        trackIndexHolder: (Int) -> Int,
        isMuxerStarted: () -> Boolean
    ) {
        var currentTrack = trackIndexHolder(-1)
        var started = isMuxerStarted()
        while (true) {
            val outIdx = encoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
            if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) break
            } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (!started) {
                    currentTrack = muxer.addTrack(encoder.outputFormat)
                    muxer.start()
                    trackIndexHolder(currentTrack)
                    started = true
                }
            } else if (outIdx >= 0) {
                val encodedData = encoder.getOutputBuffer(outIdx) ?: continue
                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                    bufferInfo.size = 0
                }
                if (bufferInfo.size != 0 && started && currentTrack >= 0) {
                    encodedData.position(bufferInfo.offset)
                    encodedData.limit(bufferInfo.offset + bufferInfo.size)
                    muxer.writeSampleData(currentTrack, encodedData, bufferInfo)
                }
                encoder.releaseOutputBuffer(outIdx, false)
                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
        }
    }

    private fun createWavHeader(dataSize: Int, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val totalSize = dataSize + 36
        val byteRate = sampleRate * channels * bitsPerSample / 8
        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(totalSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1.toShort())
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort((channels * bitsPerSample / 8).toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray())
            putInt(dataSize)
        }.array()
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun saveScaledBitmap(bitmap: Bitmap, dest: File, maxDim: Int) {
        val scaled = scaleBitmapMax(bitmap, maxDim)
        FileOutputStream(dest).use { fos ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos)
        }
    }

    private fun scaleBitmapMax(bitmap: Bitmap, maxDim: Int): Bitmap {
        val ratio = minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height, 1f)
        val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return if (w == bitmap.width && h == bitmap.height) bitmap
        else Bitmap.createScaledBitmap(bitmap, w, h, true)
    }
}
