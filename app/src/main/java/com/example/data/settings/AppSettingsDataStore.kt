package com.example.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.ExportCodec
import com.example.domain.model.ExportResolution
import com.example.domain.model.PreviewQuality
import com.example.ui.theme.StudioThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "procut_settings")

data class AppSettings(
    val themeMode: StudioThemeMode = StudioThemeMode.OBSIDIAN_STUDIO,
    val previewQuality: PreviewQuality = PreviewQuality.BALANCED,
    val defaultExportResolution: ExportResolution = ExportResolution.RES_1080P,
    val defaultExportFps: Int = 30,
    val defaultExportCodec: ExportCodec = ExportCodec.H264,
    val autosaveEnabled: Boolean = true,
    val snapToClipsEnabled: Boolean = true,
    val localOnlyPrivacyAck: Boolean = true
)

class AppSettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PREVIEW_QUALITY = stringPreferencesKey("preview_quality")
        val DEFAULT_EXPORT_RES = stringPreferencesKey("default_export_res")
        val DEFAULT_EXPORT_FPS = intPreferencesKey("default_export_fps")
        val DEFAULT_EXPORT_CODEC = stringPreferencesKey("default_export_codec")
        val AUTOSAVE_ENABLED = booleanPreferencesKey("autosave_enabled")
        val SNAP_ENABLED = booleanPreferencesKey("snap_enabled")
        val LOCAL_PRIVACY_ACK = booleanPreferencesKey("local_privacy_ack")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                StudioThemeMode.entries.firstOrNull { it.name == name }
            } ?: StudioThemeMode.OBSIDIAN_STUDIO,
            previewQuality = prefs[Keys.PREVIEW_QUALITY]?.let { name ->
                PreviewQuality.entries.firstOrNull { it.name == name }
            } ?: PreviewQuality.BALANCED,
            defaultExportResolution = prefs[Keys.DEFAULT_EXPORT_RES]?.let { name ->
                ExportResolution.entries.firstOrNull { it.name == name }
            } ?: ExportResolution.RES_1080P,
            defaultExportFps = prefs[Keys.DEFAULT_EXPORT_FPS] ?: 30,
            defaultExportCodec = prefs[Keys.DEFAULT_EXPORT_CODEC]?.let { name ->
                ExportCodec.entries.firstOrNull { it.name == name }
            } ?: ExportCodec.H264,
            autosaveEnabled = prefs[Keys.AUTOSAVE_ENABLED] ?: true,
            snapToClipsEnabled = prefs[Keys.SNAP_ENABLED] ?: true,
            localOnlyPrivacyAck = prefs[Keys.LOCAL_PRIVACY_ACK] ?: true
        )
    }

    suspend fun setThemeMode(mode: StudioThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setPreviewQuality(quality: PreviewQuality) {
        context.dataStore.edit { it[Keys.PREVIEW_QUALITY] = quality.name }
    }

    suspend fun setDefaultExportResolution(res: ExportResolution) {
        context.dataStore.edit { it[Keys.DEFAULT_EXPORT_RES] = res.name }
    }

    suspend fun setDefaultExportFps(fps: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_EXPORT_FPS] = fps }
    }

    suspend fun setDefaultExportCodec(codec: ExportCodec) {
        context.dataStore.edit { it[Keys.DEFAULT_EXPORT_CODEC] = codec.name }
    }

    suspend fun setAutosaveEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTOSAVE_ENABLED] = enabled }
    }

    suspend fun setSnapEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SNAP_ENABLED] = enabled }
    }
}
