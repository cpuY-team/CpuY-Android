package com.cpuYteam.cpuycheapdeviceedition.system

import android.content.Context
import com.cpuYteam.cpuycheapdeviceedition.R
import java.util.Locale

private const val GB = 1_073_741_824.0
private const val MB = 1_048_576.0

/**
 * Numbers are formatted in the *device's* locale, so French readers get "3,62" rather than "3.62",
 * and the unit itself comes from the string table because it changes too — GB is Go, MB is Mo.
 * Units that are identical in both languages (GHz, MHz, V, mA, °C, px) are still formatted with the
 * locale so the decimal separator stays consistent across the app.
 */

/**
 * "3.62 GB" / "812 MB" — mirrors the `String(format: "%.2f GB", …)` formatting the iOS app uses.
 *
 * @param zeroAsDash whether a zero should read as "—". That is right where zero means "the platform
 *   wouldn't say", and wrong where zero is the actual measurement: the /proc/meminfo breakdown
 *   legitimately reports 0 for Writeback on an idle device, and showing that as "—" implied the
 *   reading had failed when it had in fact succeeded.
 */
fun formatBytes(
    context: Context,
    bytes: Long,
    decimals: Int = 2,
    zeroAsDash: Boolean = true,
): String {
    if (bytes < 0L || (bytes == 0L && zeroAsDash)) return "—"
    return if (bytes >= GB) {
        context.getString(R.string.unit_gb, decimal(bytes / GB, decimals))
    } else {
        context.getString(R.string.unit_mb, decimal(bytes / MB, 0))
    }
}

fun formatGB(context: Context, bytes: Long, decimals: Int = 2): String =
    context.getString(R.string.unit_gb, decimal(bytes / GB, decimals))

fun formatFrequency(kHz: Long): String = when {
    kHz <= 0L -> "—"
    kHz >= 1_000_000L -> String.format(Locale.getDefault(), "%.2f GHz", kHz / 1_000_000.0)
    else -> String.format(Locale.getDefault(), "%d MHz", kHz / 1000)
}

fun formatMHz(mHz: Int): String = when {
    mHz <= 0 -> "—"
    mHz >= 1000 -> String.format(Locale.getDefault(), "%.2f GHz", mHz / 1000.0)
    else -> String.format(Locale.getDefault(), "%d MHz", mHz)
}

fun decimal(value: Double, decimals: Int = 2): String =
    String.format(Locale.getDefault(), "%.${decimals}f", value)

fun formatDecimal(value: Double, decimals: Int = 2): String = decimal(value, decimals)

/** "2d 4h 13m" — same shape as InfoView.uptimeText. */
fun formatDuration(context: Context, totalSeconds: Long): String {
    val days = totalSeconds / 86400
    val hours = (totalSeconds % 86400) / 3600
    val minutes = (totalSeconds % 3600) / 60
    return when {
        days > 0 -> context.getString(R.string.duration_dhm, days.toInt(), hours.toInt(), minutes.toInt())
        hours > 0 -> context.getString(R.string.duration_hm, hours.toInt(), minutes.toInt())
        else -> context.getString(R.string.duration_m, minutes.toInt())
    }
}
