package com.example.data.remote

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

const val ADMIN_EMAIL = "axeldelvalle737@gmail.com"
const val DEFAULT_GITHUB_REPO = "Axl-Tx0/VYRO9"

fun isAdminEmail(email: String?): Boolean =
    !email.isNullOrBlank() && email.trim().equals(ADMIN_EMAIL, ignoreCase = true)

data class UserRoleInfo(
    val email: String = "",
    val isAdmin: Boolean = false,
    val isPro: Boolean = false
) {
    val badgeLabel: String
        get() = when {
            isAdmin && isPro -> "ADMIN • PRO"
            isAdmin -> "ADMIN"
            isPro -> "PRO"
            else -> "GRATIS"
        }
}

fun resolveBaseUserRole(email: String?): UserRoleInfo {
    val clean = email.orEmpty().trim()
    val admin = isAdminEmail(clean)
    return UserRoleInfo(
        email = clean,
        isAdmin = admin,
        isPro = admin
    )
}

data class AppReleaseInfo(
    val latestVersionName: String = BuildConfig.VERSION_NAME,
    val latestVersionCode: Int = BuildConfig.VERSION_CODE,
    val githubRepo: String = DEFAULT_GITHUB_REPO,
    val downloadUrl: String = "https://github.com/$DEFAULT_GITHUB_REPO/releases/latest",
    val releaseNotes: String = "Versión inicial de VYRO9 Studio.",
    val forceUpdate: Boolean = false,
    val updatedByEmail: String = ADMIN_EMAIL,
    val source: String = "Local",
    val hasApkAsset: Boolean = false
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpToDate(val currentVersion: String, val checkedSource: String) : UpdateCheckState
    data class UpdateAvailable(val release: AppReleaseInfo, val installedVersion: String) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

class GitHubUpdateService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun fetchLatestGitHubRelease(repoSlug: String): Result<AppReleaseInfo> = withContext(Dispatchers.IO) {
        val normalized = normalizeRepoSlug(repoSlug)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Formato de repositorio inválido. Usa usuario/repositorio.")
            )

        val apiUrl = "https://api.github.com/repos/$normalized/releases/latest"
        val request = Request.Builder()
            .url(apiUrl)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "VYRO9-Studio-Android/${BuildConfig.VERSION_NAME}")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return@withContext Result.failure(
                        IllegalStateException("No se encontraron releases publicados en github.com/$normalized.")
                    )
                }
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("GitHub respondió con código ${response.code}.")
                    )
                }
                val rawBody = response.body?.string().orEmpty()
                val json = JSONObject(rawBody)
                if (json.optBoolean("draft", false)) {
                    return@withContext Result.failure(
                        IllegalStateException("El release más reciente en github.com/$normalized aún es un borrador (Draft).")
                    )
                }
                val tag = json.optString("tag_name", BuildConfig.VERSION_NAME).trim().removePrefix("v")
                val releaseName = json.optString("name", "")
                val htmlUrl = json.optString("html_url", "https://github.com/$normalized/releases/latest")
                val body = json.optString("body", "").ifBlank { "Actualización disponible en GitHub Releases." }

                val apkCandidates = mutableListOf<Pair<String, String>>()
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        val dl = asset.optString("browser_download_url", "")
                        if (name.endsWith(".apk", ignoreCase = true) && isTrustedGitHubUrl(dl)) {
                            apkCandidates += name to dl
                        }
                    }
                }
                val apkUrl = selectPreferredApkUrl(apkCandidates)

                val safeUrl = (apkUrl ?: htmlUrl).takeIf { isTrustedGitHubUrl(it) }
                    ?: "https://github.com/$normalized/releases/latest"
                val parsedBuildCode = parseBuildNumberFromText(releaseName)
                    ?: parseBuildNumberFromText(body)
                    ?: parseVersionCode(tag)

                Result.success(
                    AppReleaseInfo(
                        latestVersionName = tag.ifBlank { BuildConfig.VERSION_NAME },
                        latestVersionCode = parsedBuildCode.coerceAtLeast(1),
                        githubRepo = normalized,
                        downloadUrl = safeUrl,
                        releaseNotes = body.take(900),
                        forceUpdate = false,
                        source = "GitHub Releases",
                        hasApkAsset = apkUrl != null
                    )
                )
            }
        } catch (e: Exception) {
            Log.w("GitHubUpdate", "Failed checking GitHub release", e)
            Result.failure(e)
        }
    }

    companion object {
        fun normalizeRepoSlug(raw: String): String? {
            val cleaned = raw.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .trim('/')
            val parts = cleaned.split("/")
            if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) return null
            val ownerOk = parts[0].matches(Regex("^[a-zA-Z0-9_.-]+$"))
            val repoOk = parts[1].matches(Regex("^[a-zA-Z0-9_.-]+$"))
            return if (ownerOk && repoOk) "${parts[0]}/${parts[1]}" else null
        }

        fun buildBrandedApkFileName(versionName: String): String {
            val clean = versionName.trim()
                .replace(Regex("^(?:vyro9[-_ ]*)?[vV]?(?=\\d)"), "")
                .replace(Regex("[^a-zA-Z0-9._-]"), "")
                .trim('.')
            return if (clean.isNotBlank() && clean.any(Char::isDigit)) {
                "VYRO9-v$clean.apk"
            } else {
                "VYRO9.apk"
            }
        }

        fun isDirectApkUrl(url: String): Boolean {
            val withoutQuery = url.substringBefore('?').substringBefore('#').trim()
            return withoutQuery.endsWith(".apk", ignoreCase = true)
        }

        fun selectPreferredApkUrl(assets: List<Pair<String, String>>): String? {
            val trusted = assets.filter { (name, url) ->
                name.endsWith(".apk", ignoreCase = true) && isTrustedGitHubUrl(url)
            }
            if (trusted.isEmpty()) return null
            return trusted.firstOrNull { (name, _) ->
                name.contains("vyro9", ignoreCase = true) && !name.contains("debug", ignoreCase = true)
            }?.second
                ?: trusted.firstOrNull { (name, _) ->
                    !name.contains("debug", ignoreCase = true)
                }?.second
                ?: trusted.first().second
        }

        fun compareVersionNames(leftVersion: String, rightVersion: String): Int {
            val lParts = parseVersionParts(leftVersion)
            val rParts = parseVersionParts(rightVersion)
            if (lParts.isEmpty() || rParts.isEmpty()) return 0
            val maxLen = maxOf(lParts.size, rParts.size)
            for (i in 0 until maxLen) {
                val l = lParts.getOrElse(i) { 0 }
                val r = rParts.getOrElse(i) { 0 }
                if (l != r) return l.compareTo(r)
            }
            return 0
        }

        fun isUpdateAvailable(
            remoteVersionName: String,
            remoteVersionCode: Int,
            installedVersionName: String,
            installedVersionCode: Int,
            isGitHubSource: Boolean = false
        ): Boolean {
            val rParts = parseVersionParts(remoteVersionName)
            val iParts = parseVersionParts(installedVersionName)
            if (rParts.isNotEmpty() && iParts.isNotEmpty()) {
                val cmp = compareVersionNames(remoteVersionName, installedVersionName)
                if (cmp > 0) return true
                if (cmp < 0) return false
                // Equal semantic version (e.g. v1.0 == 1.0): trigger when build code is higher
                // from Admin Cloud or explicit CI Build # metadata.
                return if (isGitHubSource && remoteVersionCode >= 10000 && installedVersionCode < 10000) {
                    false
                } else {
                    remoteVersionCode > installedVersionCode
                }
            }
            return remoteVersionCode > installedVersionCode
        }

        fun parseBuildNumberFromText(text: String): Int? {
            if (text.isBlank()) return null
            val match = Regex("(?:Build\\s*#?\\s*)(\\d{1,6})", RegexOption.IGNORE_CASE)
                .find(text)
                ?.groupValues
                ?.getOrNull(1)
            return match?.toIntOrNull()?.takeIf { it in 1..999999 }
        }

        fun isTrustedGitHubUrl(url: String): Boolean =
            url.startsWith("https://github.com/") ||
                url.startsWith("https://objects.githubusercontent.com/") ||
                url.startsWith("https://release-assets.githubusercontent.com/")

        private fun parseVersionParts(raw: String): List<Int> {
            val cleaned = raw.trim()
            val dotted = Regex("(\\d+(?:\\.\\d+)+)").find(cleaned)?.groupValues?.get(1)
                ?: Regex("(\\d+)").find(cleaned)?.groupValues?.get(1)
                ?: return emptyList()
            return dotted.split(".").mapNotNull { it.toIntOrNull() }
        }

        private fun parseVersionCode(versionTag: String): Int {
            val nums = parseVersionParts(versionTag)
            if (nums.isEmpty()) return 1
            val major = nums.getOrElse(0) { 1 }
            val minor = nums.getOrElse(1) { 0 }
            val patch = nums.getOrElse(2) { 0 }
            return (major * 10000) + (minor * 100) + patch
        }
    }
}
