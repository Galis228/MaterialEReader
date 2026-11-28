package io.github.galis228.materialereader.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.galis228.materialereader.MainActivity
import io.github.galis228.materialereader.R
import io.github.galis228.materialereader.data.Library
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps the app alive while the AI reads a book, so minimizing the app doesn't stop it:
 * a foreground service with a progress notification («Стоп» in it) and a CPU wake lock.
 * It stops by itself once no book is being read.
 */
class IntelService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watch: Job? = null
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val repo = IntelRepo.get(this)
        if (intent?.action == ACTION_STOP) {
            repo.progress.value.filterValues { it.running }.keys.forEach { repo.cancel(it) }
            finish(); return START_NOT_STICKY
        }
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        runCatching { ServiceCompat.startForeground(this, ID, build("ИИ читает книгу…", 0, 0, null), type) }
            .onFailure { stopSelf(); return START_NOT_STICKY }
        if (wake == null) wake = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MaterialEReader:intel").apply { setReferenceCounted(false); acquire(6 * 3_600_000L) }
        if (watch == null) watch = scope.launch {
            repo.progress.collect { all ->
                val running = all.filterValues { it.running }
                if (running.isEmpty()) { finish(); return@collect }
                val (id, p) = running.entries.first()
                val title = Library.get(this@IntelService).entry(id)?.title ?: "книгу"
                val text = when {
                    p.paused != null -> p.paused
                    running.size > 1 -> "И ещё книг: ${running.size - 1}"
                    else -> "Часть ${p.done + 1} из ${p.total}"
                }
                getSystemService(NotificationManager::class.java).notify(ID, build("ИИ читает «$title»", p.done, p.total, text))
            }
        }
        return START_NOT_STICKY
    }

    private fun finish() {
        watch?.cancel(); watch = null
        wake?.let { if (it.isHeld) it.release() }; wake = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Android 15 limits such services to 6 hours a day: stop cleanly when time is up. */
    override fun onTimeout(startId: Int, fgsType: Int) { finish() }

    override fun onDestroy() { scope.cancel(); wake?.let { if (it.isHeld) it.release() }; super.onDestroy() }

    private fun build(title: String, done: Int, total: Int, text: String?): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "ИИ читает книгу", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, IntelService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_book).setContentTitle(title).setContentText(text)
            .setProgress(total, done, total == 0).setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setContentIntent(open).addAction(0, "Стоп", stop)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val CHANNEL = "intel"
        private const val ID = 4401
        private const val ACTION_STOP = "stop"
        /** Call when a book starts being read. Safe to call often. */
        fun start(ctx: Context) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, IntelService::class.java)) }
        }
    }
}
