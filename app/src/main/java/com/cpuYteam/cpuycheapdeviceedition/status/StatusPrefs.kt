package com.cpuYteam.cpuycheapdeviceedition.status

import android.content.Context

/**
 * Settings for the ongoing status notification — the counterpart to the iOS
 * `LiveActivitySettings` `@AppStorage` keys.
 */
object StatusPrefs {

    private const val FILE = "cpuy_status"

    const val KEY_ENABLED = "enabled"
    const val KEY_PINNED = "pinned"
    const val KEY_CHARGING = "charging"
    const val KEY_LOW_BATTERY = "low_battery"
    const val KEY_LOW_BATTERY_THRESHOLD = "low_battery_threshold"
    const val KEY_THERMAL = "thermal"
    const val KEY_POWER_SAVE = "power_save"

    data class Settings(
        /** Master switch: is the foreground service allowed to run at all. */
        val enabled: Boolean = false,
        /** Keep the notification up even when no condition is currently true. */
        val pinned: Boolean = true,
        val charging: Boolean = true,
        val lowBattery: Boolean = true,
        /** 0.05 … 0.50 */
        val lowBatteryThreshold: Float = 0.20f,
        val thermal: Boolean = true,
        val powerSave: Boolean = true,
    )

    fun load(context: Context): Settings {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return Settings(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            pinned = prefs.getBoolean(KEY_PINNED, true),
            charging = prefs.getBoolean(KEY_CHARGING, true),
            lowBattery = prefs.getBoolean(KEY_LOW_BATTERY, true),
            lowBatteryThreshold = prefs.getFloat(KEY_LOW_BATTERY_THRESHOLD, 0.20f),
            thermal = prefs.getBoolean(KEY_THERMAL, true),
            powerSave = prefs.getBoolean(KEY_POWER_SAVE, true),
        )
    }

    fun save(context: Context, settings: Settings) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().apply {
            putBoolean(KEY_ENABLED, settings.enabled)
            putBoolean(KEY_PINNED, settings.pinned)
            putBoolean(KEY_CHARGING, settings.charging)
            putBoolean(KEY_LOW_BATTERY, settings.lowBattery)
            putFloat(KEY_LOW_BATTERY_THRESHOLD, settings.lowBatteryThreshold)
            putBoolean(KEY_THERMAL, settings.thermal)
            putBoolean(KEY_POWER_SAVE, settings.powerSave)
        }.apply()
    }
}
