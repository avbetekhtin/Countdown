package ru.countdown.tv

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.content.Context
import kotlinx.coroutines.cancel
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

class TvSleepTimerService : Service() {
    private val scope = CoroutineScope(Dispatchers.Default)
    private var timerJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startTimer(intent.getLongExtra(EXTRA_DURATION_MS, 0L))
            ACTION_CANCEL -> stopTimer()
            else -> {
                val left = remaining(this)
                if (left > 0) startTimer(left) else stopSelf()
            }
        }
        return START_STICKY
    }

    private fun startTimer(durationMs: Long) {
        if (durationMs <= 0) return
        timerJob?.cancel()
        val endAt = System.currentTimeMillis() + durationMs
        getSharedPreferences("timer", MODE_PRIVATE).edit().putLong("deadline", endAt).commit()
        startForeground(NOTIFICATION_ID, notification(durationMs))
        timerJob = scope.launch {
            while (isActive) {
                val remaining = endAt - System.currentTimeMillis()
                if (remaining <= 0) {
                    finishTimer()
                    break
                }
                updateNotification(remaining)
                sendBroadcast(Intent(ACTION_TICK).setPackage(packageName).putExtra(EXTRA_REMAINING_MS, remaining))
                delay(1000)
            }
        }
    }

    private fun finishTimer() {
        sendBroadcast(Intent(ACTION_FINISHED).setPackage(packageName))

        // A regular TV APK cannot terminate other apps or request a power-off.
        // Returning to the TV launcher is the closest allowed system action.
        runCatching {
            startActivity(Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }

        val policy = getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(this, TvDeviceAdminReceiver::class.java)
        try {
            if (policy.isAdminActive(admin)) policy.lockNow()
        } catch (_: SecurityException) {
            // Firmware may revoke or restrict device administration while the timer runs.
        }
        stopTimer()
    }

    private fun stopTimer() {
        getSharedPreferences("timer", MODE_PRIVATE).edit().remove("deadline").commit()
        timerJob?.cancel()
        timerJob = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun notification(remainingMs: Long): Notification = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
        .setContentTitle("Countdown TV активен")
        .setContentText(format(remainingMs))
        .setOngoing(true)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, TvMainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Остановить", PendingIntent.getService(this, 1, Intent(this, TvSleepTimerService::class.java).setAction(ACTION_CANCEL), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        .build()

    private fun updateNotification(remainingMs: Long) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(remainingMs))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Таймер сна TV", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "ru.countdown.tv.START"
        const val ACTION_CANCEL = "ru.countdown.tv.CANCEL"
        const val ACTION_TICK = "ru.countdown.tv.TICK"
        const val ACTION_FINISHED = "ru.countdown.tv.FINISHED"
        const val EXTRA_DURATION_MS = "duration_ms"
        const val EXTRA_REMAINING_MS = "remaining_ms"
        private const val CHANNEL_ID = "tv_sleep_timer"
        private const val NOTIFICATION_ID = 2001

        fun remaining(context: Context): Long =
            (context.getSharedPreferences("timer", MODE_PRIVATE).getLong("deadline", 0L) - System.currentTimeMillis()).coerceAtLeast(0L)

        fun format(ms: Long): String {
            val totalSeconds = (ms.coerceAtLeast(0) + 999) / 1_000
            val hours = totalSeconds / 3_600
            val minutes = (totalSeconds % 3_600) / 60
            val seconds = totalSeconds % 60
            return String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
        }
    }
}
