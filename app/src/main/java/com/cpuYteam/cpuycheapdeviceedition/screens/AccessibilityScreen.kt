package com.cpuYteam.cpuycheapdeviceedition.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.system.AccessibilityInfo
import com.cpuYteam.cpuycheapdeviceedition.ui.InfoRow
import com.cpuYteam.cpuycheapdeviceedition.ui.RowDivider
import com.cpuYteam.cpuycheapdeviceedition.ui.SectionCard
import com.cpuYteam.cpuycheapdeviceedition.ui.SubScreen
import com.cpuYteam.cpuycheapdeviceedition.ui.pollState
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.Tint

/** The counterpart to the iOS `AccessibilityView` (`UIAccessibility.*`). */
@Composable
fun AccessibilityScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val info by pollState(
        initial = remember { AccessibilityInfo.info(context) },
        intervalMillis = 2000L,
    ) { AccessibilityInfo.info(context) }

    val on = stringResource(R.string.common_on)
    val off = stringResource(R.string.common_off)
    fun onOff(enabled: Boolean) = if (enabled) on else off
    fun tintFor(enabled: Boolean) = if (enabled) Tint.Blue else Tint.Gray

    SubScreen(title = stringResource(R.string.accessibility_title), onBack = onBack, modifier = modifier) {
        item {
            SectionCard(title = stringResource(R.string.section_vision)) {
                InfoRow(
                    stringResource(R.string.a11y_screen_reader),
                    onOff(info.screenReader),
                    Icons.Filled.RecordVoiceOver,
                    tintFor(info.screenReader),
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.a11y_text_size),
                    info.fontScaleText,
                    Icons.Filled.TextFields,
                    Tint.Blue,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.a11y_bold_text),
                    onOff(info.boldText),
                    Icons.Filled.FormatBold,
                    tintFor(info.boldText),
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.a11y_high_contrast),
                    onOff(info.highTextContrast),
                    Icons.Filled.Contrast,
                    tintFor(info.highTextContrast),
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.a11y_color_inversion),
                    onOff(info.colorInversion),
                    Icons.Filled.InvertColors,
                    tintFor(info.colorInversion),
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.a11y_color_correction),
                    onOff(info.colorCorrection),
                    Icons.Filled.Palette,
                    tintFor(info.colorCorrection),
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.a11y_magnification),
                    onOff(info.magnification),
                    Icons.Filled.ZoomIn,
                    tintFor(info.magnification),
                )
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.section_interaction),
                footer = stringResource(R.string.a11y_interaction_footer),
            ) {
                InfoRow(
                    stringResource(R.string.a11y_touch_exploration),
                    onOff(info.touchExploration),
                    Icons.Filled.TouchApp,
                    tintFor(info.touchExploration),
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.a11y_animation_scale),
                    info.animationText,
                    Icons.Filled.Animation,
                    if (info.animationScale == 0f) Tint.Orange else Tint.Green,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.a11y_services),
                    pluralStringResource(R.plurals.a11y_services_value, info.enabledServices, info.enabledServices),
                    Icons.Filled.Extension,
                    if (info.enabledServices > 0) Tint.Green else Tint.Gray,
                )
            }
        }

        item {
            SectionCard(title = stringResource(R.string.section_appearance)) {
                InfoRow(
                    stringResource(R.string.a11y_dark_theme),
                    onOff(info.darkMode),
                    Icons.Filled.DarkMode,
                    if (info.darkMode) Tint.Indigo else Tint.Gray,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.a11y_display_size),
                    stringResource(R.string.unit_dpi, info.displayScaleDpi),
                    Icons.Filled.ZoomIn,
                    Tint.Gray,
                )
            }
        }
    }
}
