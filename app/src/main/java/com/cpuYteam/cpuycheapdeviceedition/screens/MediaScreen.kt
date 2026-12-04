package com.cpuYteam.cpuycheapdeviceedition.screens

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.VideoSettings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.system.MediaCapabilities
import com.cpuYteam.cpuycheapdeviceedition.ui.EvidenceRow
import com.cpuYteam.cpuycheapdeviceedition.ui.InfoRow
import com.cpuYteam.cpuycheapdeviceedition.ui.MessageRow
import com.cpuYteam.cpuycheapdeviceedition.ui.RowDivider
import com.cpuYteam.cpuycheapdeviceedition.ui.SectionCard
import com.cpuYteam.cpuycheapdeviceedition.ui.SubScreen
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.Tint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What this device can play, and how well it is allowed to.
 *
 * The Widevine level at the top is the reason this screen exists: it is the difference between HD
 * and SD on every major streaming service, and nothing in Android's own Settings will tell you.
 */
@Composable
fun MediaScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    var state by remember { mutableStateOf<MediaState?>(null) }

    // Enumerating every codec and opening a DRM session both take a beat.
    LaunchedEffect(Unit) {
        state = withContext(Dispatchers.IO) {
            val all = MediaCapabilities.codecs()
            MediaState(
                widevine = MediaCapabilities.widevineLevel(),
                decoders = MediaCapabilities.decoders(all),
                encoders = MediaCapabilities.encoders(all),
            )
        }
    }

    SubScreen(title = stringResource(R.string.media_title), onBack = onBack, modifier = modifier) {
        val current = state
        if (current == null) {
            item { SectionCard { MessageRow(stringResource(R.string.common_reading)) } }
            return@SubScreen
        }

        item {
            SectionCard(
                title = stringResource(R.string.section_drm),
                footer = stringResource(R.string.media_widevine_footer),
            ) {
                InfoRow(
                    stringResource(R.string.media_widevine),
                    current.widevine ?: stringResource(R.string.common_unavailable),
                    Icons.Filled.Hd,
                    // L1 decodes in the TEE and unlocks HD; anything else does not.
                    if (current.widevine == "L1") Tint.Green else Tint.Orange,
                )
            }
        }

        codecSection(R.string.section_decoders, current.decoders)
        codecSection(R.string.section_encoders, current.encoders)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.codecSection(
    @StringRes titleRes: Int,
    codecs: List<MediaCapabilities.Codec>,
) {
    if (codecs.isEmpty()) return
    item {
        SectionCard(title = stringResource(titleRes, codecs.size)) {
            codecs.forEachIndexed { index, codec ->
                if (index > 0) RowDivider()
                EvidenceRow(
                    key = codec.name,
                    value = stringResource(
                        if (codec.isHardwareAccelerated) R.string.media_hardware else R.string.media_software,
                    ),
                    explanation = codec.formats,
                    tint = if (codec.isHardwareAccelerated) Tint.Green else Tint.Gray,
                    icon = if (codec.isHardwareAccelerated) Icons.Filled.Movie else Icons.Filled.VideoSettings,
                )
            }
        }
    }
}

private data class MediaState(
    val widevine: String?,
    val decoders: List<MediaCapabilities.Codec>,
    val encoders: List<MediaCapabilities.Codec>,
)
