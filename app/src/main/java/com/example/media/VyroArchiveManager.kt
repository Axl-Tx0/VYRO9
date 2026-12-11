package com.example.media

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.local.VyroProjectSerializer
import com.example.model.MediaType
import com.example.model.VyroProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val TAG = "VyroArchiveManager"
private const val ENTRY_PROJECT_JSON = "project.json"

object VyroArchiveManager {

    /**
     * Exports a portable .vyro9 ZIP bundle containing project.json plus all local media,
     * cutouts, freeze frames, and thumbnails so projects transfer intact across devices.
     */
    suspend fun writeProjectBundle(
        project: VyroProject,
        outputStream: OutputStream
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val pathRemap = mutableMapOf<String, String>()
            val bundledFiles = mutableListOf<Pair<String, File>>()

            val updatedTracks = project.tracks.map { track ->
                track.copy(
                    clips = track.clips.map { clip ->
                        var newUri = clip.mediaUri
                        if (clip.mediaUri.isNotBlank()) {
                            val srcFile = resolveLocalFile(clip.mediaUri)
                            if (srcFile != null && srcFile.exists() && srcFile.length() > 0L) {
                                val entryName = pathRemap.getOrPut(srcFile.absolutePath) {
                                    "assets/${srcFile.name}"
                                        .let { base ->
                                            if (bundledFiles.any { it.first == base }) {
                                                "assets/${UUID.randomUUID().toString().take(6)}_${srcFile.name}"
                                            } else base
                                        }
                                }
                                if (bundledFiles.none { it.first == entryName }) {
                                    bundledFiles.add(entryName to srcFile)
                                }
                                newUri = "vyrobundle://$entryName"
                            }
                        }

                        var newThumb = clip.thumbnailPath
                        if (!clip.thumbnailPath.isNullOrBlank()) {
                            val thumbFile = File(clip.thumbnailPath)
                            if (thumbFile.exists() && thumbFile.length() > 0L) {
                                val entryName = pathRemap.getOrPut(thumbFile.absolutePath) {
                                    "thumbs/${thumbFile.name}"
                                }
                                if (bundledFiles.none { it.first == entryName }) {
                                    bundledFiles.add(entryName to thumbFile)
                                }
                                newThumb = "vyrobundle://$entryName"
                            }
                        }

                        clip.copy(mediaUri = newUri, thumbnailPath = newThumb)
                    }
                )
            }

            val portableProject = project.copy(tracks = updatedTracks)
            val jsonBytes = VyroProjectSerializer.toJson(portableProject).toByteArray(Charsets.UTF_8)

            ZipOutputStream(outputStream).use { zip ->
                zip.putNextEntry(ZipEntry(ENTRY_PROJECT_JSON))
                zip.write(jsonBytes)
                zip.closeEntry()

                bundledFiles.forEach { (entryName, file) ->
                    runCatching {
                        zip.putNextEntry(ZipEntry(entryName))
                        FileInputStream(file).use { fis -> fis.copyTo(zip) }
                        zip.closeEntry()
                    }.onFailure { e ->
                        Log.w(TAG, "Skipped bundling file ${file.name}", e)
                    }
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed writing .vyro9 bundle", e)
            Result.failure(e)
        }
    }

    /**
     * Reads either a portable .vyro9 ZIP bundle OR a legacy plain JSON .vyro9 file.
     */
    suspend fun readProjectBundle(
        context: Context,
        inputStream: InputStream
    ): VyroProject? = withContext(Dispatchers.IO) {
        try {
            val buffered = BufferedInputStream(inputStream)
            buffered.mark(8)
            val header = ByteArray(4)
            val readCount = buffered.read(header)
            buffered.reset()

            val isZip = readCount >= 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()
            if (!isZip) {
                val rawJson = buffered.bufferedReader().use { it.readText() }
                return@withContext VyroProjectSerializer.fromJson(rawJson)
            }

            val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
            val thumbDir = File(context.filesDir, "thumbs").apply { mkdirs() }
            val extractedPaths = mutableMapOf<String, File>()
            var projectJson: String? = null

            ZipInputStream(buffered).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val safeEntryName = entry.name.replace("..", "")
                        if (safeEntryName == ENTRY_PROJECT_JSON) {
                            val baos = ByteArrayOutputStream()
                            zip.copyTo(baos)
                            projectJson = baos.toString(Charsets.UTF_8.name())
                        } else if (safeEntryName.startsWith("assets/") || safeEntryName.startsWith("thumbs/")) {
                            val destFolder = if (safeEntryName.startsWith("thumbs/")) thumbDir else mediaDir
                            val baseFileName = File(safeEntryName).name.ifBlank { "asset_${UUID.randomUUID().toString().take(8)}" }
                            val destFile = File(destFolder, "imp_${UUID.randomUUID().toString().take(6)}_$baseFileName")
                            FileOutputStream(destFile).use { fos -> zip.copyTo(fos) }
                            extractedPaths["vyrobundle://$safeEntryName"] = destFile
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }

            val parsed = projectJson?.let { VyroProjectSerializer.fromJson(it) } ?: return@withContext null
            val restoredTracks = parsed.tracks.map { track ->
                track.copy(
                    clips = track.clips.map { clip ->
                        val restoredMedia = extractedPaths[clip.mediaUri]?.let { Uri.fromFile(it).toString() }
                            ?: clip.mediaUri
                        val restoredThumb = clip.thumbnailPath?.let { path ->
                            extractedPaths[path]?.absolutePath ?: path
                        }
                        clip.copy(mediaUri = restoredMedia, thumbnailPath = restoredThumb)
                    }
                )
            }
            parsed.copy(tracks = restoredTracks)
        } catch (e: Exception) {
            Log.e(TAG, "Failed reading .vyro9 bundle", e)
            null
        }
    }

    private fun resolveLocalFile(uriString: String): File? {
        return try {
            if (uriString.startsWith("file:/")) {
                File(java.net.URI.create(uriString))
            } else {
                File(uriString).takeIf { it.exists() }
            }
        } catch (_: Exception) {
            null
        }
    }
}
