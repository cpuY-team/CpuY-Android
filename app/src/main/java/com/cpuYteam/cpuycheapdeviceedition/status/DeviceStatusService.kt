package com.cpuYteam.cpuycheapdeviceedition.status

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.cpuYteam.cpuycheapdeviceedition.MainActivity
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.system.HistoryStore
import com.cpuYteam.cpuycheapdeviceedition.system.SocIdentity
import com.cpuYteam.cpuycheapdeviceedition.system.SystemStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The Android counterpart to the iOS Live Activity.
 *
 * iOS can push a Live Activity onto the Lock Screen and Dynamic Island for a while and let the
 * system take it away again. Android's equivalent is a foreground service with an ongoing
 * notification: it stays until the user turns it off, so the condition toggles decide what the
 * notification *says* and when it's allowed to make a sound, rather than whether it exists.
 */
class DeviceStatusService : Service() {

    companion object {
        const val ACTION_STOP = "com.cpuYteam.cpuycheapdeviceedition.STOP_STATUS"

        private const val CHANNEL_STATUS = "device_status"
        private const val CHANNEL_ALERTS = "device_alerts"
        private const val NOTIFICATION_ID = 1001
        private const val ALERT_ID = 1002
        private const val REFRESH_INTERVAL_MS = 10_000L

        fun start(context: Context) {
            val intent = Intent(context, DeviceStatusService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DeviceStatusService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null

    // One-shot alert latches, so a sustained condition only interrupts the user once.
    private var alertedLowBattery = false
    private var alertedThermal = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refresh()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannels()
        // API 34+ requires an explicit export flag; these are protected system broadcasts.
        ContextCompat.registerReceiver(
            this,
            batteryReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
                addAction(Intent.ACTION_BATTERY_LOW)
                addAction(Intent.ACTION_BATTERY_OKAY)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            StatusPrefs.save(this, StatusPrefs.load(this).copy(enabled = false))
            stopSelf()
            return START_NOT_STICKY
        }

        startInForeground()

        if (loop == null) {
            loop = scope.launch {
                while (isActive) {
                    refresh()
                    // The service is the only thing running when the phone is in a pocket, so this
                    // is what keeps the History charts unbroken overnight. The store's own interval
                    // check means most of these calls do nothing.
                    runCatching { HistoryStore.record(this@DeviceStatusService) }
                    delay(REFRESH_INTERVAL_MS)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        loop?.cancel()
        loop = null
        scope.cancel()
        runCatching { unregisterReceiver(batteryReceiver) }
        super.onDestroy()
    }

    private fun startInForeground() {
        val notification = buildNotification()
        // From API 34 a foreground service must declare its type at start time.
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    /**
     * From Android 13 posting a notification needs a runtime grant. The settings screen asks for it
     * before starting the service, but the user can revoke it from system settings at any time, so
     * every post is gated on the current state rather than on what was granted at start-up.
     *
     * The check is written inline at each call site rather than extracted into a helper: lint's
     * data-flow analysis only recognises the guard when it sits in the same function as the
     * `notify()` call it protects.
     */
    private fun refresh() {
        // The SDK guard matters: below API 33 the platform doesn't know this permission, and
        // checking for it would report DENIED and silence the notification on Android 7.1–12.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val notification = buildNotification()
        runCatching {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
        }
        maybeAlert()
    }

    /** Everything currently true, in the order the iOS widget leads with them. */
    private fun activeReasons(): List<String> {
        val settings = StatusPrefs.load(this)
        val battery = SystemStats.battery(this)
        val thermal = SystemStats.thermal(this)

        return buildList {
            if (settings.charging && battery.isCharging) add(getString(R.string.reason_charging))
            if (settings.lowBattery && !battery.isCharging &&
                battery.percent in 0..(settings.lowBatteryThreshold * 100).toInt()
            ) {
                add(getString(R.string.reason_low_battery))
            }
            if (settings.thermal &&
                thermal in listOf(
                    SystemStats.Thermal.SEVERE,
                    SystemStats.Thermal.CRITICAL,
                    SystemStats.Thermal.EMERGENCY,
                    SystemStats.Thermal.SHUTDOWN,
                )
            ) {
                add(getString(R.string.reason_running_hot))
            }
            if (settings.powerSave && battery.powerSaveMode) add(getString(R.string.reason_battery_saver))
        }
    }

    private fun buildNotification(): android.app.Notification {
        val battery = SystemStats.battery(this)
        val memory = SystemStats.memory(this)
        val thermal = SystemStats.thermal(this)
        val reasons = activeReasons()

        val title = getString(
            R.string.notif_title,
            if (battery.percent < 0) "—" else "${battery.percent}%",
            reasons.firstOrNull() ?: battery.stateText,
        )

        val detail = buildString {
            append(getString(R.string.notif_ram, memory.usedText, memory.totalText))
            if (thermal != SystemStats.Thermal.UNKNOWN) {
                append(" · ${SystemStats.thermalText(this@DeviceStatusService, thermal)}")
            }
            if (reasons.size > 1) {
                append(" · ${reasons.drop(1).joinToString(", ")}")
            }
        }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, DeviceStatusService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_cpuy)
            .setContentTitle(title)
            .setContentText(detail)
            .setSubText(SocIdentity.current(this).name)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.notif_stop), stopIntent)
            .build()
    }

    /**
     * Thermal and low battery are the only conditions allowed to make a sound, matching the iOS
     * behaviour — and each only once until the condition clears.
     */
    private fun maybeAlert() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val settings = StatusPrefs.load(this)
        val battery = SystemStats.battery(this)
        val thermal = SystemStats.thermal(this)

        val criticalBattery = settings.lowBattery && !battery.isCharging &&
            battery.percent in 0..10
        val criticalThermal = settings.thermal &&
            (thermal == SystemStats.Thermal.CRITICAL ||
                thermal == SystemStats.Thermal.EMERGENCY ||
                thermal == SystemStats.Thermal.SHUTDOWN)

        if (!criticalBattery) alertedLowBattery = false
        if (!criticalThermal) alertedThermal = false

        val message = when {
            criticalThermal && !alertedThermal -> {
                alertedThermal = true
                getString(
                    R.string.alert_thermal,
                    SocIdentity.current(this).name,
                    SystemStats.thermalText(this, thermal),
                )
            }

            criticalBattery && !alertedLowBattery -> {
                alertedLowBattery = true
                getString(R.string.alert_low_battery, battery.percent)
            }

            else -> return
        }

        runCatching {
            NotificationManagerCompat.from(this).notify(
                ALERT_ID,
                NotificationCompat.Builder(this, CHANNEL_ALERTS)
                    .setSmallIcon(R.drawable.ic_stat_cpuy)
                    .setContentTitle(getString(R.string.app_name))
                    .setContentText(message)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .build(),
            )
        }
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_STATUS,
                getString(R.string.notif_channel_status_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notif_channel_status_desc)
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ALERTS,
                getString(R.string.notif_channel_alerts_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = getString(R.string.notif_channel_alerts_desc)
            },
        )
    }
}
