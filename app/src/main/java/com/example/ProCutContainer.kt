package com.example

import android.content.Context
import androidx.media3.common.util.UnstableApi
import com.example.data.local.ProCutDatabase
import com.example.data.repository.ProjectRepository
import com.example.data.settings.AppSettingsRepository
import com.example.engine.VideoExportEngine
import com.example.engine.VideoPreviewController
import com.example.media.DeviceCapabilitiesDetector
import com.example.media.MediaInspector
import com.example.media.ThumbnailCacheManager
import com.example.media.WaveformExtractor

@UnstableApi
class ProCutContainer private constructor(context: Context) {
    private val appContext = context.applicationContext

    val database: ProCutDatabase by lazy { ProCutDatabase.getInstance(appContext) }
    val projectRepository: ProjectRepository by lazy { ProjectRepository(database.projectDao()) }
    val settingsRepository: AppSettingsRepository by lazy { AppSettingsRepository(appContext) }
    val mediaInspector: MediaInspector by lazy { MediaInspector(appContext) }
    val thumbnailCache: ThumbnailCacheManager by lazy { ThumbnailCacheManager(appContext) }
    val waveformExtractor: WaveformExtractor by lazy { WaveformExtractor(appContext) }
    val capabilitiesDetector: DeviceCapabilitiesDetector by lazy { DeviceCapabilitiesDetector(appContext) }
    val previewController: VideoPreviewController by lazy { VideoPreviewController(appContext, mediaInspector) }
    val exportEngine: VideoExportEngine by lazy { VideoExportEngine(appContext, mediaInspector) }

    companion object {
        @Volatile
        private var instance: ProCutContainer? = null

        fun get(context: Context): ProCutContainer {
            return instance ?: synchronized(this) {
                instance ?: ProCutContainer(context).also { instance = it }
            }
        }
    }
}
