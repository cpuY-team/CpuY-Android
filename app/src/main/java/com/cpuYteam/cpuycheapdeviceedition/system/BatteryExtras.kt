package com.cpuYteam.cpuycheapdeviceedition.system

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build

/**
 * The battery figures that take more than reading the broadcast: designed capacity, what the cell
 * actually holds now, and how much of its original capacity is left.
 *
 * Kept apart from [SystemStats.battery] on purpose — that one is polled every couple of seconds by
 * three different callers, and none of this needs re-reading that often.
 */
object BatteryExtras {

    data class Extras(
        /** mAh the battery was built with, or null when the framework hides its PowerProfile. */
        val designCapacityMah: Int?,
        /** mAh the cell appears to hold at full charge now, extrapolated from the charge counter. */
        val estimatedCapacityMah: Int?,
        /** Milliseconds to a full charge, or null when not charging or not supported. */
        val chargeTimeRemainingMs: Long?,
    ) {
        /**
         * Remaining capacity as a percentage of design.
         *
         * Only meaningful above a moderate charge level: the extrapolation divides by the current
         * percentage, so at 4% a one-point rounding error moves the answer by a quarter.
         */
        fun healthPercent(currentLevel: Int): Int? {
            val design = designCapacityMah ?: return null
            val actual = estimatedCapacityMah ?: return null
            if (design <= 0 || currentLevel < 20) return null
            return (actual * 100f / design).toInt().coerceIn(0, 150)
        }
    }

    // Design capacity is a property of the hardware and never changes; the reflection behind it is
    // slow and may be blocked, so ask once per process.
    @Volatile
    private var cachedDesign: Int? = null

    @Volatile
    private var designQueried = false

    fun read(context: Context): Extras {
        val manager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

        val design = if (designQueried) cachedDesign else designCapacity(context).also {
            cachedDesign = it
            designQueried = true
        }

        // charge_counter is µAh remaining; scaling by the charge percentage extrapolates to full.
        val estimated = runCatching {
            val counter = manager?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) ?: 0L
            val percent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            if (counter > 0 && percent > 0) (counter / 1000f * 100f / percent).toInt() else null
        }.getOrNull()

        val chargeTime = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { manager?.computeChargeTimeRemaining() }.getOrNull()?.takeIf { it > 0 }
        } else {
            null
        }

        return Extras(design, estimated, chargeTime)
    }

    /**
     * `PowerProfile` is an internal framework class holding the values the OEM compiled in. There
     * is no public API for design capacity, and hidden-API restrictions can block this outright —
     * in which case the row is simply omitted rather than guessed at.
     */
    private fun designCapacity(context: Context): Int? = runCatching {
        val clazz = Class.forName("com.android.internal.os.PowerProfile")
        val instance = clazz.getConstructor(Context::class.java).newInstance(context)
        val capacity = clazz.getMethod("getBatteryCapacity").invoke(instance) as Double
        capacity.toInt().takeIf { it > 0 }
    }.getOrNull()
}
