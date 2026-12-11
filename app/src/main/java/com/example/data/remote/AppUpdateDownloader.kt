package com.example.data.remote

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.widget.Toast

object AppUpdateDownloader {
    fun downloadOrOpenRelease(context: Context, release: AppReleaseInfo) {
        val safeUrl = release.downloadUrl.takeIf { GitHubUpdateService.isTrustedGitHubUrl(it) }
            ?: "https://github.com/${release.githubRepo}/releases/latest"

        val brandedFileName = GitHubUpdateService.buildBrandedApkFileName(release.latestVersionName)

        if (GitHubUpdateService.isDirectApkUrl(safeUrl)) {
            val enqueued = runCatching {
                val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                    ?: return@runCatching false
                val cleanVersion = release.latestVersionName.trim().removePrefix("v").ifBlank { "1.0" }
                val request = DownloadManager.Request(Uri.parse(safeUrl))
                    .setTitle(brandedFileName)
                    .setDescription("Actualización VYRO9 Studio v$cleanVersion")
                    .setMimeType("application/vnd.android.package-archive")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setAllowedOverMetered(true)
                    .setAllowedOverRoaming(true)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, brandedFileName)
                } else {
                    request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, brandedFileName)
                }

                manager.enqueue(request)
                true
            }.getOrDefault(false)

            if (enqueued) {
                Toast.makeText(
                    context,
                    "Descargando $brandedFileName en Descargas...",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
        }

        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "No se pudo abrir el enlace de actualización", Toast.LENGTH_SHORT).show()
        }
    }
}
