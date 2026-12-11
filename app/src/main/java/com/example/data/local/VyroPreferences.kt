package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.data.remote.DEFAULT_GITHUB_REPO
import com.example.model.ExportFps
import com.example.model.ExportResolution
import com.example.model.PreviewQuality
import com.example.model.VyroThemeType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vyroDataStore: DataStore<Preferences> by preferencesDataStore(name = "vyro9_prefs")

data class VyroUserSettings(
    val theme: VyroThemeType = VyroThemeType.NEBULA,
    val languageCode: String = "es",
    val previewQuality: PreviewQuality = PreviewQuality.AUTO,
    val videoProxyEnabled: Boolean = true,
    val autoSaveEnabled: Boolean = true,
    val defaultResolution: ExportResolution = ExportResolution.RES_1080P,
    val defaultFps: ExportFps = ExportFps.FPS_30,
    val cloudSyncEnabled: Boolean = true,
    val githubRepo: String = DEFAULT_GITHUB_REPO,
    val customVersionLabel: String = BuildConfig.VERSION_NAME
)

class VyroPreferences(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val LANGUAGE = stringPreferencesKey("language")
        val PREVIEW_QUALITY = stringPreferencesKey("preview_quality")
        val VIDEO_PROXY = booleanPreferencesKey("video_proxy")
        val AUTO_SAVE = booleanPreferencesKey("auto_save")
        val DEFAULT_RES = stringPreferencesKey("default_res")
        val DEFAULT_FPS = intPreferencesKey("default_fps")
        val CLOUD_SYNC = booleanPreferencesKey("cloud_sync")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val CUSTOM_VERSION = stringPreferencesKey("custom_version")
    }

    val settingsFlow: Flow<VyroUserSettings> = context.vyroDataStore.data.map { prefs ->
        VyroUserSettings(
            theme = VyroThemeType.fromId(prefs[Keys.THEME]),
            languageCode = prefs[Keys.LANGUAGE] ?: "es",
            previewQuality = PreviewQuality.fromId(prefs[Keys.PREVIEW_QUALITY]),
            videoProxyEnabled = prefs[Keys.VIDEO_PROXY] ?: true,
            autoSaveEnabled = prefs[Keys.AUTO_SAVE] ?: true,
            defaultResolution = ExportResolution.fromLabel(prefs[Keys.DEFAULT_RES]),
            defaultFps = ExportFps.fromInt(prefs[Keys.DEFAULT_FPS]),
            cloudSyncEnabled = prefs[Keys.CLOUD_SYNC] ?: true,
            githubRepo = prefs[Keys.GITHUB_REPO]
                ?.takeUnless { it.equals("axeldelvalle737/VYRO9", ignoreCase = true) }
                ?: DEFAULT_GITHUB_REPO,
            customVersionLabel = prefs[Keys.CUSTOM_VERSION] ?: BuildConfig.VERSION_NAME
        )
    }

    suspend fun setTheme(theme: VyroThemeType) {
        context.vyroDataStore.edit { it[Keys.THEME] = theme.id }
    }

    suspend fun setLanguage(languageCode: String) {
        context.vyroDataStore.edit { it[Keys.LANGUAGE] = languageCode }
    }

    suspend fun setPreviewQuality(quality: PreviewQuality) {
        context.vyroDataStore.edit { it[Keys.PREVIEW_QUALITY] = quality.id }
    }

    suspend fun setVideoProxyEnabled(enabled: Boolean) {
        context.vyroDataStore.edit { it[Keys.VIDEO_PROXY] = enabled }
    }

    suspend fun setAutoSaveEnabled(enabled: Boolean) {
        context.vyroDataStore.edit { it[Keys.AUTO_SAVE] = enabled }
    }

    suspend fun setDefaultResolution(res: ExportResolution) {
        context.vyroDataStore.edit { it[Keys.DEFAULT_RES] = res.label }
    }

    suspend fun setDefaultFps(fps: ExportFps) {
        context.vyroDataStore.edit { it[Keys.DEFAULT_FPS] = fps.value }
    }

    suspend fun setCloudSyncEnabled(enabled: Boolean) {
        context.vyroDataStore.edit { it[Keys.CLOUD_SYNC] = enabled }
    }

    suspend fun setGithubRepo(repoSlug: String) {
        context.vyroDataStore.edit { it[Keys.GITHUB_REPO] = repoSlug }
    }

    suspend fun setCustomVersionLabel(version: String) {
        context.vyroDataStore.edit { it[Keys.CUSTOM_VERSION] = version }
    }
}
