package ru.countdown.tv

import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

class TvMainActivity : ComponentActivity() {
    private var remainingMs by mutableLongStateOf(0L)
    private var running by mutableStateOf(false)
    private var adminEnabled by mutableStateOf(false)
    private var message by mutableStateOf("")
    private val events = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                TvSleepTimerService.ACTION_TICK -> {
                    remainingMs = intent.getLongExtra(TvSleepTimerService.EXTRA_REMAINING_MS, 0L)
                    running = true
                }
                TvSleepTimerService.ACTION_FINISHED -> {
                    remainingMs = 0L
                    running = false
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ContextCompat.registerReceiver(this, events, IntentFilter().apply {
            addAction(TvSleepTimerService.ACTION_TICK)
            addAction(TvSleepTimerService.ACTION_FINISHED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent { TvTheme { TvCountdownScreen() } }
    }

    override fun onResume() {
        super.onResume()
        adminEnabled = getSystemService(DevicePolicyManager::class.java)
            .isAdminActive(ComponentName(this, TvDeviceAdminReceiver::class.java))
        remainingMs = TvSleepTimerService.remaining(this)
        running = remainingMs > 0
    }

    override fun onDestroy() {
        unregisterReceiver(events)
        super.onDestroy()
    }

    private fun startTimer(hours: Int, minutes: Int, seconds: Int) {
        val duration = (hours * 3_600L + minutes * 60L + seconds) * 1_000L
        if (duration <= 0) return
        remainingMs = duration
        running = true
        ContextCompat.startForegroundService(this, Intent(this, TvSleepTimerService::class.java).apply {
            action = TvSleepTimerService.ACTION_START
            putExtra(TvSleepTimerService.EXTRA_DURATION_MS, duration)
        })
    }

    private fun cancelTimer() {
        startService(Intent(this, TvSleepTimerService::class.java).setAction(TvSleepTimerService.ACTION_CANCEL))
        running = false
        remainingMs = 0L
    }

    private fun requestAdmin() {
        val component = ComponentName(this, TvDeviceAdminReceiver::class.java)
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_DEVICE_ADMIN)) {
            message = "Этот ТВ не поддерживает блокировку приложением. Таймер только завершит отсчёт."
            return
        }
        try {
            startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component))
        } catch (_: ActivityNotFoundException) {
            message = "На этом ТВ нет экрана выдачи разрешения. Автоблокировка недоступна."
        }

    }

    @Composable
    private fun TvCountdownScreen() {
        var hours by rememberSaveable { mutableStateOf(0) }
        var minutes by rememberSaveable { mutableStateOf(30) }
        var seconds by rememberSaveable { mutableStateOf(0) }
        val shown = if (running) TvSleepTimerService.format(remainingMs)
        else String.format("%02d:%02d:%02d", hours, minutes, seconds)

        LaunchedEffect(Unit) {
            while (true) {
                remainingMs = TvSleepTimerService.remaining(this@TvMainActivity)
                running = remainingMs > 0
                kotlinx.coroutines.delay(250)
            }
        }
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF10111A)) {
            Column(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.SpaceEvenly) {
                Text("COUNTDOWN TV", color = Color(0xFFA9AAFF), fontSize = 20.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Таймер сна", color = Color.White, fontSize = 30.sp)
                        Text(shown, color = Color.White, fontSize = 58.sp, fontWeight = FontWeight.Light)
                    }
                    if (!running) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvTimeUnit("Часы", hours, 0..99) { hours = (hours + it).coerceIn(0, 99) }
                        TvTimeUnit("Минуты", minutes, 0..59) { minutes = (minutes + it).coerceIn(0, 59) }
                        TvTimeUnit("Секунды", seconds, 0..59) { seconds = (seconds + it).coerceIn(0, 59) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    TvAction(if (running) "Остановить" else "Запустить таймер") {
                        if (running) cancelTimer() else startTimer(hours, minutes, seconds)
                    }
                    if (!adminEnabled) TvAction("Разрешить блокировку", ::requestAdmin)
                }
                Text(if (message.isNotBlank()) message else if (adminEnabled)
                    "Блокировка включена. После запуска можно вернуться к просмотру кнопкой Home."
                    else "Автоблокировка выключена. Без разрешения завершится только отсчёт.",
                    color = Color(0xFFBFC0CE), fontSize = 15.sp)
                Text("Пульт: стрелки — выбор, OK — действие. Часы, минуты и секунды задаются отдельно.",
                    color = Color(0xFF8D8E9E), fontSize = 14.sp)
            }
        }
    }

    @Composable
    private fun TvAction(label: String, onClick: () -> Unit) {
        var focused by remember { mutableStateOf(false) }
        Button(onClick = onClick,
            modifier = Modifier.onFocusChanged { focused = it.isFocused }
                .border(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(28.dp)),
            colors = ButtonDefaults.buttonColors(containerColor = if (focused) Color(0xFF7777FF) else Color(0xFF34354D))) {
            Text(label, fontSize = 18.sp, color = Color.White)
        }
    }

    @Composable
    private fun TvTimeUnit(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = Color(0xFFBFC0CE), fontSize = 18.sp)
            TvAdjustButton("+") { if (value < range.last) onChange(1) }
            Text(String.format("%02d", value), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Medium)
            TvAdjustButton("−") { if (value > range.first) onChange(-1) }
        }
    }

    @Composable
    private fun TvAdjustButton(label: String, onClick: () -> Unit) {
        TvAction(label, onClick)
    }
}

@Composable
private fun TvTheme(content: @Composable () -> Unit) {
    MaterialTheme(content = content)
}
