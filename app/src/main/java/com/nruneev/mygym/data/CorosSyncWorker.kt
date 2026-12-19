package com.nruneev.mygym.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.Constraints
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nruneev.mygym.MainActivity
import java.util.concurrent.TimeUnit

class CorosSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!CorosAuthManager.isConnected(applicationContext)) return Result.success()
        return try {
            val dao = AppDatabase.get(applicationContext).workoutDao()
            val result = CorosSyncManager.syncLastMonth(
                applicationContext,
                dao,
                daysBack = 29
            )
            val metrics = CorosMetricsSync.sync(applicationContext, dao)
            applicationContext.getSharedPreferences("coros_metrics", Context.MODE_PRIVATE)
                .edit().putLong("last_sync", metrics.syncedAt).apply()
            val hasErrors = result.unavailable > 0 || metrics.errors.isNotEmpty()
            showNotification(
                if (hasErrors) "Синхронизация COROS завершена с ошибками" else "Синхронизация COROS завершена",
                "Тренировки: +${result.imported}, уже было: ${result.alreadyPresent}; показателей обновлено: ${metrics.saved}; ошибок: ${result.unavailable + metrics.errors.size}"
            )
            Result.success()
        } catch (e: Exception) {
            showNotification("Не удалось синхронизировать COROS", e.message ?: "Проверь подключение и авторизацию")
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    private fun showNotification(title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Синхронизация COROS", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val intent = Intent(applicationContext, MainActivity::class.java)
        val pending = PendingIntent.getActivity(applicationContext, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val CHANNEL_ID = "coros_sync"
        private const val NOTIFICATION_ID = 4102
        private const val UNIQUE_WORK = "coros_daily_sync"
        private const val APP_OPEN_WORK = "coros_app_open_sync"

        fun syncOnAppOpen(context: Context) {
            if (!CorosAuthManager.isConnected(context)) return
            val request = androidx.work.OneTimeWorkRequestBuilder<CorosSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                APP_OPEN_WORK, androidx.work.ExistingWorkPolicy.KEEP, request
            )
        }

        fun schedule(context: Context) {
            if (!CorosAuthManager.isConnected(context)) return
            val request = PeriodicWorkRequestBuilder<CorosSyncWorker>(24, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK, ExistingPeriodicWorkPolicy.UPDATE, request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK)
        }
    }
}
