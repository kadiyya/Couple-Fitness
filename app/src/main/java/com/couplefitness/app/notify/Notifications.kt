package com.couplefitness.app.notify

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
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.couplefitness.app.MainActivity
import com.couplefitness.app.R
import com.couplefitness.app.data.AppState
import com.couplefitness.app.data.Store
import com.couplefitness.app.domain.*
import java.io.File
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** Decides the evening "streak in danger" reminder. Pure, for tests. */
object Reminders {
    fun message(s: AppState, now: LocalDateTime): String? {
        val p = s.profile ?: return null
        if (!s.notifications.reminders) return null
        if (now.hour != p.nicknameHour - 1) return null // the hour before nicknames are handed out
        val today = now.toLocalDate()
        val done = s.day(today).mainDone
        if (done.size >= Rules.MIN_TASKS_FOR_STREAK) return null
        val curse = curseFor(done, today, today.atTime(p.nicknameHour, 0), p.nicknameHour)
        val need = Rules.MIN_TASKS_FOR_STREAK - done.size
        val friends = s.friends.map { it.name to friendDone(it, today, now).size }.filter { it.second >= 2 }.sortedByDescending { it.second }.take(2)
        return buildString {
            append("Hâlâ ${done.size}/4'tesin! Saat ${p.nicknameHour}:00'da \"${displayName(p.name, curse)}\" olacaksın. ")
            append("Seriyi kurtarmak için $need görev daha.")
            if (friends.isNotEmpty()) append(" " + friends.joinToString(", ") { "${it.first} ${it.second}/4 yaptı" } + ".")
        }
    }
}

object Notifier {
    private const val CHANNEL_REMIND = "reminders"
    private const val CHANNEL_FRIENDS = "friends"

    fun createChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_REMIND, "Seri hatırlatmaları", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CHANNEL_FRIENDS, "Arkadaşlar", NotificationManager.IMPORTANCE_DEFAULT))
    }

    fun canPost(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun post(ctx: Context, id: Int, title: String, text: String, friends: Boolean) {
        if (!canPost(ctx)) return
        createChannels(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, if (friends) CHANNEL_FRIENDS else CHANNEL_REMIND)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(ctx).notify(id, n) } catch (_: SecurityException) {}
    }
}

/** Runs every 30 minutes; posts the evening reminder at most once a day. */
class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val state = Store(File(applicationContext.filesDir, "state.json")).load()
        val now = LocalDateTime.now()
        val prefs = applicationContext.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val today = now.toLocalDate().toString()
        if (prefs.getString("last", null) == today) return Result.success()
        val msg = Reminders.message(state, now) ?: return Result.success()
        Notifier.post(applicationContext, 1, "Seri tehlikede! 🔥", msg, friends = false)
        prefs.edit().putString("last", today).apply()
        return Result.success()
    }

    companion object {
        fun schedule(ctx: Context) {
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                "streak-reminder", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ReminderWorker>(30, TimeUnit.MINUTES).build(),
            )
        }
    }
}
