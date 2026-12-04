package com.cpuYteam.cpuycheapdeviceedition.system

import android.app.Activity
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager
import com.cpuYteam.cpuycheapdeviceedition.R
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Display metrics — the counterpart to the iOS `ScreenView` (`UIScreen.main`). */
object DisplayInfo {

    data class Info(
        val widthPx: Int,
        val heightPx: Int,
        val densityDpi: Int,
        val density: Float,
        val xdpi: Float,
        val ydpi: Float,
        val refreshRateHz: Float,
        val supportedRefreshRates: List<Float>,
        val hdrTypes: List<String>,
        val brightnessPercent: Int?,
        val diagonalInches: Double,
        val diagonalText: String,
        val wideColorGamut: Boolean,
        /** Every mode the panel offers, as "1080 × 2400 @ 60 Hz". */
        val modes: List<String>,
    ) {
        val resolutionText: String get() = "$widthPx × $heightPx"

        val densityBucket: String
            get() = when {
                densityDpi <= DisplayMetrics.DENSITY_LOW -> "ldpi"
                densityDpi <= DisplayMetrics.DENSITY_MEDIUM -> "mdpi"
                densityDpi <= DisplayMetrics.DENSITY_HIGH -> "hdpi"
                densityDpi <= DisplayMetrics.DENSITY_XHIGH -> "xhdpi"
                densityDpi <= DisplayMetrics.DENSITY_XXHIGH -> "xxhdpi"
                else -> "xxxhdpi"
            }

        val refreshRateText: String
            get() = String.format(Locale.getDefault(), "%.0f Hz", refreshRateHz)

        val supportedRefreshText: String
            get() = supportedRefreshRates
                .takeIf { it.isNotEmpty() }
                ?.joinToString(", ") { String.format(Locale.getDefault(), "%.0f Hz", it) }
                ?: refreshRateText

        val ppi: Int get() = ((xdpi + ydpi) / 2f).roundToInt()
    }

    @Suppress("DEPRECATION")
    fun info(context: Context): Info {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val display: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display
        } else {
            wm.defaultDisplay
        }

        val metrics = DisplayMetrics()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Real bounds, including the area behind system bars.
            val bounds = wm.maximumWindowMetrics.bounds
            metrics.widthPixels = bounds.width()
            metrics.heightPixels = bounds.height()
            metrics.densityDpi = context.resources.configuration.densityDpi
            metrics.density = context.resources.displayMetrics.density
            metrics.xdpi = context.resources.displayMetrics.xdpi
            metrics.ydpi = context.resources.displayMetrics.ydpi
        } else {
            display?.getRealMetrics(metrics)
        }

        val hdrTypes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            display?.hdrCapabilities?.supportedHdrTypes?.map { hdrName(context, it) } ?: emptyList()
        } else {
            emptyList()
        }

        val supported = display?.supportedModes
            ?.map { it.refreshRate }
            ?.distinctBy { it.roundToInt() }
            ?.sortedDescending()
            ?: emptyList()

        val widthInches = if (metrics.xdpi > 0) metrics.widthPixels / metrics.xdpi else 0f
        val heightInches = if (metrics.ydpi > 0) metrics.heightPixels / metrics.ydpi else 0f
        val diagonal = if (widthInches > 0 && heightInches > 0) {
            sqrt((widthInches * widthInches + heightInches * heightInches).toDouble())
        } else {
            0.0
        }

        return Info(
            widthPx = metrics.widthPixels,
            heightPx = metrics.heightPixels,
            densityDpi = metrics.densityDpi,
            density = metrics.density,
            xdpi = metrics.xdpi,
            ydpi = metrics.ydpi,
            refreshRateHz = display?.refreshRate ?: 60f,
            supportedRefreshRates = supported,
            hdrTypes = hdrTypes,
            brightnessPercent = brightnessPercent(context),
            diagonalInches = diagonal,
            wideColorGamut = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { context.resources.configuration.isScreenWideColorGamut }.getOrDefault(false)
            } else {
                false
            },
            modes = display?.supportedModes?.map {
                "${it.physicalWidth} × ${it.physicalHeight} @ " +
                    String.format(Locale.getDefault(), "%.0f Hz", it.refreshRate)
            }?.distinct().orEmpty(),
            diagonalText = if (diagonal > 0) {
                context.getString(R.string.unit_inches, decimal(diagonal, 1))
            } else {
                context.getString(R.string.common_unknown)
            },
        )
    }

    /** Format names are brand names — they stay as they are in every language. */
    private fun hdrName(context: Context, type: Int): String = when (type) {
        Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> "Dolby Vision"
        Display.HdrCapabilities.HDR_TYPE_HDR10 -> "HDR10"
        Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS -> "HDR10+"
        Display.HdrCapabilities.HDR_TYPE_HLG -> "HLG"
        else -> context.getString(R.string.disp_hdr_type, type)
    }

    /**
     * System brightness, 0-100. This is the stored user setting; with adaptive brightness on it
     * won't always match what the panel is actually doing.
     */
    private fun brightnessPercent(context: Context): Int? = runCatching {
        val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        (raw * 100f / 255f).roundToInt().coerceIn(0, 100)
    }.getOrNull()

    /** Whether adaptive (automatic) brightness is switched on. */
    fun adaptiveBrightness(context: Context): Boolean? = runCatching {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE) ==
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    }.getOrNull()

    /** Live refresh rate of the window the app is actually rendering in. */
    fun activeRefreshRate(activity: Activity): Float? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display?.refreshRate
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager.defaultDisplay.refreshRate
        }
    }.getOrNull()
}
