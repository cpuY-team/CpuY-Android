package com.cpuYteam.cpuycheapdeviceedition.system

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.cpuYteam.cpuycheapdeviceedition.R
import java.util.Locale

/** The counterpart to the iOS `AccessibilityView` (`UIAccessibility.*`). */
object AccessibilityInfo {

    data class Info(
        val screenReader: Boolean,
        val touchExploration: Boolean,
        val enabledServices: Int,
        val fontScale: Float,
        val boldText: Boolean,
        val highTextContrast: Boolean,
        val colorInversion: Boolean,
        val colorCorrection: Boolean,
        val magnification: Boolean,
        val darkMode: Boolean,
        /** Animation scale; 0 means animations are off — Android's "Reduce Motion". */
        val animationScale: Float,
        val displayScaleDpi: Int,
        val fontScaleText: String,
        val animationText: String,
    )

    fun info(context: Context): Info {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val configuration = context.resources.configuration
        val fontScale = configuration.fontScale
        val animationScale = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)

        return Info(
            screenReader = am.isEnabled,
            touchExploration = am.isTouchExplorationEnabled,
            enabledServices = runCatching {
                am.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK).size
            }.getOrDefault(0),
            fontScale = fontScale,
            boldText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                configuration.fontWeightAdjustment > 0
            } else {
                false
            },
            highTextContrast = secureFlag(context, "high_text_contrast_enabled"),
            colorInversion = secureFlag(context, "accessibility_display_inversion_enabled"),
            colorCorrection = secureFlag(context, "accessibility_display_daltonizer_enabled"),
            magnification = secureFlag(context, "accessibility_display_magnification_enabled"),
            darkMode = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES,
            animationScale = animationScale,
            displayScaleDpi = configuration.densityDpi,
            fontScaleText = String.format(Locale.getDefault(), "%.2f×", fontScale) + " " +
                context.getString(
                    when {
                        fontScale < 0.9f -> R.string.font_scale_small
                        fontScale < 1.05f -> R.string.font_scale_default
                        fontScale < 1.2f -> R.string.font_scale_large
                        fontScale < 1.4f -> R.string.font_scale_larger
                        else -> R.string.font_scale_largest
                    },
                ),
            animationText = if (animationScale == 0f) {
                context.getString(R.string.animation_off)
            } else {
                String.format(Locale.getDefault(), "%.1f×", animationScale)
            },
        )
    }

    private fun secureFlag(context: Context, key: String): Boolean = runCatching {
        Settings.Secure.getInt(context.contentResolver, key, 0) == 1
    }.getOrDefault(false)
}
