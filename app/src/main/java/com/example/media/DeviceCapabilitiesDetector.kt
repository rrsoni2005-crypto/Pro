package com.example.media

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.StatFs
import com.example.domain.model.DeviceExportCapabilities

class DeviceCapabilitiesDetector(private val context: Context) {

    fun detect(): DeviceExportCapabilities {
        val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val encoders = codecList.codecInfos.filter { it.isEncoder }

        var maxW = 1920
        var maxH = 1080
        var supportsHevc = false
        var supports4k = false
        var supports1440p = false
        var supports60At1080p = false
        var supports60At4k = false

        for (info in encoders) {
            for (type in info.supportedTypes) {
                val isAvc = type.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true)
                val isHevc = type.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true)
                if (!isAvc && !isHevc) continue

                if (isHevc) supportsHevc = true

                val caps = runCatching { info.getCapabilitiesForType(type) }.getOrNull() ?: continue
                val videoCaps = caps.videoCapabilities ?: continue

                maxW = maxOf(maxW, videoCaps.supportedWidths.upper)
                maxH = maxOf(maxH, videoCaps.supportedHeights.upper)

                if (checkSizeAndRate(videoCaps, 2560, 1440, 30.0)) {
                    supports1440p = true
                }
                if (checkSizeAndRate(videoCaps, 3840, 2160, 30.0)) {
                    supports4k = true
                }
                if (checkSizeAndRate(videoCaps, 1920, 1080, 60.0)) {
                    supports60At1080p = true
                }
                if (checkSizeAndRate(videoCaps, 3840, 2160, 60.0)) {
                    supports60At4k = true
                }
            }
        }

        val statFs = StatFs(context.filesDir.absolutePath)
        val availableBytes = statFs.availableBytes

        return DeviceExportCapabilities(
            maxWidth = maxW,
            maxHeight = maxH,
            supportsHevc = supportsHevc,
            supports4k = supports4k,
            supports1440p = supports1440p,
            supports60FpsAt1080p = supports60At1080p,
            supports60FpsAt4k = supports60At4k,
            availableStorageBytes = availableBytes
        )
    }

    private fun checkSizeAndRate(
        videoCaps: MediaCodecInfo.VideoCapabilities,
        w: Int,
        h: Int,
        fps: Double
    ): Boolean {
        return runCatching {
            videoCaps.areSizeAndRateSupported(w, h, fps) || videoCaps.areSizeAndRateSupported(h, w, fps)
        }.getOrDefault(false)
    }
}
