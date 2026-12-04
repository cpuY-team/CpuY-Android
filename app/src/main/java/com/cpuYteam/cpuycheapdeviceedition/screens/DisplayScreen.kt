package com.cpuYteam.cpuycheapdeviceedition.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.HdrOn
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.system.DisplayInfo
import com.cpuYteam.cpuycheapdeviceedition.ui.InfoRow
import com.cpuYteam.cpuycheapdeviceedition.ui.RowDivider
import com.cpuYteam.cpuycheapdeviceedition.ui.SectionCard
import com.cpuYteam.cpuycheapdeviceedition.ui.SubScreen
import com.cpuYteam.cpuycheapdeviceedition.ui.pollState
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.Tint

/** The counterpart to the iOS `ScreenView`. */
@Composable
fun DisplayScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val info by pollState(
        initial = remember { DisplayInfo.info(context) },
        intervalMillis = 2000L,
    ) { DisplayInfo.info(context) }

    val adaptive = remember { DisplayInfo.adaptiveBrightness(context) }
    val unavailable = stringResource(R.string.common_unavailable)

    SubScreen(title = stringResource(R.string.display_title), onBack = onBack, modifier = modifier) {
        item {
            SectionCard(title = stringResource(R.string.section_panel)) {
                InfoRow(
                    stringResource(R.string.disp_resolution),
                    info.resolutionText,
                    Icons.Filled.AspectRatio,
                    Tint.Purple,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.disp_pixel_density),
                    stringResource(R.string.unit_ppi, info.ppi),
                    Icons.Filled.Straighten,
                    Tint.Purple,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.disp_density_bucket),
                    stringResource(R.string.disp_density_value, info.densityDpi, info.densityBucket),
                    Icons.Filled.ZoomIn,
                    Tint.Gray,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.disp_diagonal),
                    info.diagonalText,
                    Icons.Filled.Monitor,
                    Tint.Gray,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.disp_wide_gamut),
                    stringResource(if (info.wideColorGamut) R.string.common_yes else R.string.common_no),
                    Icons.Filled.Palette,
                    if (info.wideColorGamut) Tint.Green else Tint.Gray,
                )
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.section_refresh),
                footer = stringResource(R.string.disp_refresh_footer),
            ) {
                InfoRow(
                    stringResource(R.string.disp_current_rate),
                    info.refreshRateText,
                    Icons.Filled.Timeline,
                    Tint.Purple,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.disp_supported_rates),
                    info.supportedRefreshText,
                    Icons.Filled.Timeline,
                    Tint.Gray,
                )
                info.modes.takeIf { it.size > 1 }?.forEach { mode ->
                    RowDivider()
                    InfoRow(stringResource(R.string.disp_mode), mode, Icons.Filled.AspectRatio, Tint.Gray)
                }
            }
        }

        item {
            SectionCard(title = stringResource(R.string.section_brightness)) {
                InfoRow(
                    stringResource(R.string.disp_level),
                    info.brightnessPercent?.let { "$it%" } ?: unavailable,
                    Icons.Filled.Brightness6,
                    Tint.Yellow,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.disp_adaptive),
                    when (adaptive) {
                        true -> stringResource(R.string.common_on)
                        false -> stringResource(R.string.common_off)
                        null -> unavailable
                    },
                    Icons.Filled.BrightnessAuto,
                    if (adaptive == true) Tint.Yellow else Tint.Gray,
                )
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.section_hdr),
                footer = if (info.hdrTypes.isEmpty()) {
                    stringResource(R.string.disp_hdr_none_footer)
                } else {
                    null
                },
            ) {
                if (info.hdrTypes.isEmpty()) {
                    InfoRow(
                        stringResource(R.string.disp_hdr_support),
                        stringResource(R.string.common_none),
                        Icons.Filled.HdrOn,
                        Tint.Gray,
                    )
                } else {
                    info.hdrTypes.forEachIndexed { index, type ->
                        if (index > 0) RowDivider()
                        InfoRow(type, stringResource(R.string.common_supported), Icons.Filled.HdrOn, Tint.Green)
                    }
                }
            }
        }
    }
}
