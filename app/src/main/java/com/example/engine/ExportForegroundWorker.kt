package com.example.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.ProCutContainer
import com.example.R
import kotlinx.coroutines.delay

class ExportForegroundWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val container = ProCutContainer.get(applicationContext)
        setForeground(createForegroundInfo(0))

        while (!isStopped) {
            when (val state = container.exportEngine.exportState.value) {
                is ExportUiState.Running -> {
                    setForeground(createForegroundInfo(state.progressPercent))
                    delay(400L)
                }
                is ExportUiState.Completed -> return Result.success()
                is ExportUiState.Cancelled,
                is ExportUiState.Failed,
                ExportUiState.Idle -> return Result.success()
            }
        }
        return Result.success()
    }

    private fun createForegroundInfo(progress: Int): ForegroundInfo {
        val channelId = "procut_export_progress"
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Video Export Progress",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("ProCut Studio")
            .setContentText("Exporting video ($progress%)")
            .setProgress(100, progress, progress == 0)
            .setOngoing(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                1002,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(1002, notification)
        }
    }
}
