package com.example.tyuiuclient

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.util.concurrent.TimeUnit

class ScheduleCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = AppPrefs(applicationContext)
        if (!prefs.isLoggedIn) return Result.success()

        val login = prefs.login.trim()
        val password = prefs.password
        val group = prefs.group.trim()
        if (login.isBlank() || password.isBlank() || group.isBlank()) {
            return Result.success()
        }

        val accId = AppPrefs.normalizeAccountId(login)
        val perAccountCache = scheduleCacheFileForAccount(applicationContext, accId)
        val mainCache = File(applicationContext.filesDir, "schedule_cache.xlsx")
        val existingCache = when {
            perAccountCache.exists() -> perAccountCache
            mainCache.exists() -> mainCache
            else -> null
        }

        val oldSchedule = existingCache?.let { file ->
            runCatching { XlsxScheduleParser.parse(file.readBytes(), group) }.getOrNull()
        }.orEmpty()

        return try {
            val client = TyuiuClient()
            val res = client.fetchLatestScheduleXlsx(login, password, group)
            val newSchedule = XlsxScheduleParser.parse(res.xlsxBytes, group)

            // Сохраняем свежий файл в оба кэша
            mainCache.writeBytes(res.xlsxBytes)
            perAccountCache.writeBytes(res.xlsxBytes)
            prefs.scheduleTitle = res.scheduleTitle

            // Если старого кэша ещё не было — просто сохраняем и молчим
            if (oldSchedule.isEmpty()) return Result.success()

            val allChanges = ScheduleDiffEngine.compute(oldSchedule, newSchedule)
            if (allChanges.isEmpty()) return Result.success()

            // Сохраняем полный diff для баннера внутри приложения
            val diffData = ScheduleDiffData(System.currentTimeMillis(), allChanges)
            ScheduleDiffStorage.save(applicationContext, diffData)

            // Уведомляем только если затронута выбранная подгруппа
            val subFilter = prefs.getSubgroupFilter(accId)
            val relevantChanges = allChanges.filter { ch ->
                subFilter == "all" || ch.subgroup == "all" || ch.subgroup == subFilter
            }
            if (relevantChanges.isNotEmpty()) {
                showChangesNotification(relevantChanges)
            }

            Result.success()
        } catch (e: Exception) {
            // Если сервер ТИУ временно «спит» — пробуем ещё раз позже, но не бесконечно
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }

    private fun shortDayName(dayName: String): Pair<Int, String> =
        when (dayName.trim().uppercase()) {
            "ПОНЕДЕЛЬНИК" -> 1 to "Пн"
            "ВТОРНИК" -> 2 to "Вт"
            "СРЕДА" -> 3 to "Ср"
            "ЧЕТВЕРГ" -> 4 to "Чт"
            "ПЯТНИЦА" -> 5 to "Пт"
            "СУББОТА" -> 6 to "Сб"
            "ВОСКРЕСЕНЬЕ" -> 7 to "Вс"
            else -> 99 to dayName.trim().take(3)
        }

    private fun showChangesNotification(changes: List<LessonChange>) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Изменения расписания",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Уведомления об изменениях в расписании ТИУ"
            }
            manager.createNotificationChannel(channel)
        }

        val added = changes.count { it.type == LessonDiffType.ADDED }
        val changed = changes.count { it.type == LessonDiffType.CHANGED }
        val removed = changes.count { it.type == LessonDiffType.REMOVED }

        val summary = buildList {
            if (added > 0) add("+$added доб.")
            if (changed > 0) add("~$changed изм.")
            if (removed > 0) add("-$removed убр.")
        }.joinToString(", ")

        val daysText = changes
            .map { shortDayName(it.dayName) }
            .distinctBy { it.second }
            .sortedBy { it.first }
            .joinToString(", ") { it.second }

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentTitle("Пары изменились: $summary")
            .setContentText("Дни: $daysText")
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        manager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val WORK_NAME = "tyuiu_schedule_check"
        private const val CHANNEL_ID = "schedule_changes"
        private const val NOTIFICATION_ID = 13128

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<ScheduleCheckWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}