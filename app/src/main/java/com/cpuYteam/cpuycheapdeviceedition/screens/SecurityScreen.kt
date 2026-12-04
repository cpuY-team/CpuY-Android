package com.cpuYteam.cpuycheapdeviceedition.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.system.Confidence
import com.cpuYteam.cpuycheapdeviceedition.system.LockVerdict
import com.cpuYteam.cpuycheapdeviceedition.system.SecurityInfo
import com.cpuYteam.cpuycheapdeviceedition.system.root.RootManager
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
 * The counterpart to the iOS `SecurityView`. Root detection stands in for jailbreak detection,
 * with the same caveat: it's a heuristic, not a verdict.
 *
 * Every red/green decision below reads the enum rather than the displayed words, so the colours
 * mean the same thing in every language.
 */
@Composable
fun SecurityScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var info by remember { mutableStateOf<SecurityInfo.Info?>(null) }
    val rooted by RootManager.status.collectAsState()

    // Keyed on root status so granting it re-runs the analysis: the lock-state verdict can flip
    // from "Locked" to "Spoofed" the moment a root shell exists.
    LaunchedEffect(rooted) {
        info = withContext(Dispatchers.IO) { SecurityInfo.info(context, rooted.isGranted) }
    }

    SubScreen(title = stringResource(R.string.security_title), onBack = onBack, modifier = modifier) {
        val current = info
        if (current == null) {
            item { SectionCard { MessageRow(stringResource(R.string.common_checking)) } }
            return@SubScreen
        }

        item {
            SectionCard(title = stringResource(R.string.section_lock)) {
                InfoRow(
                    stringResource(R.string.sec_biometrics),
                    current.biometricsText,
                    Icons.Filled.Fingerprint,
                    if (current.biometrics.isEmpty()) Tint.Gray else Tint.Green,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.sec_screen_lock),
                    stringResource(if (current.deviceSecure) R.string.common_yes else R.string.common_no),
                    if (current.deviceSecure) Icons.Filled.Lock else Icons.Filled.LockOpen,
                    if (current.deviceSecure) Tint.Green else Tint.Red,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.sec_encryption),
                    current.encryptionText,
                    Icons.Filled.EnhancedEncryption,
                    if (current.encryption.isActive) Tint.Green else Tint.Orange,
                )
            }
        }

        item {
            SectionCard(title = stringResource(R.string.section_platform)) {
                InfoRow(
                    stringResource(R.string.info_security_patch),
                    current.securityPatch,
                    Icons.Filled.Update,
                    Tint.Green,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.sec_verified_boot),
                    current.verifiedBootText,
                    Icons.Filled.Shield,
                    if (current.verifiedBoot == SecurityInfo.BootState.GREEN) Tint.Green else Tint.Orange,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.sec_bootloader),
                    when (current.bootloaderLocked) {
                        true -> stringResource(R.string.sec_locked)
                        false -> stringResource(R.string.sec_unlocked)
                        null -> stringResource(R.string.common_unavailable)
                    },
                    if (current.bootloaderLocked == false) Icons.Filled.LockOpen else Icons.Filled.Lock,
                    if (current.bootloaderLocked == false) Tint.Orange else Tint.Green,
                )
                current.liveSelinux?.let { live ->
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.root_selinux_live),
                        live,
                        Icons.Filled.Shield,
                        if (live.equals("Enforcing", ignoreCase = true)) Tint.Green else Tint.Orange,
                    )
                }
                RowDivider()
                InfoRow(
                    stringResource(R.string.sec_selinux),
                    current.selinuxText,
                    Icons.Filled.Shield,
                    if (current.selinux == SecurityInfo.Selinux.ENFORCING) Tint.Green else Tint.Orange,
                )
            }
        }

        item {
            val release = current.releaseChannel
            SectionCard(
                title = stringResource(R.string.section_release),
                footer = stringResource(release.channel.summary) +
                    if (release.isHint) " " + stringResource(R.string.channel_summary_hint) else "",
            ) {
                InfoRow(
                    stringResource(R.string.sec_release_channel),
                    stringResource(release.channel.label),
                    if (release.isStable) Icons.Filled.CheckCircle else Icons.Filled.Science,
                    if (release.isStable) Tint.Green else Tint.Orange,
                )
                release.osName?.let { name ->
                    RowDivider()
                    InfoRow(stringResource(R.string.sec_os_build), name, Icons.Filled.Layers, Tint.Indigo)
                }
                release.evidence.forEach { row ->
                    RowDivider()
                    EvidenceRow(row.key, row.value, stringResource(row.explanation), Tint.Orange)
                }
            }
        }

        item {
            val report = current.bootloaderReport
            SectionCard(
                title = stringResource(R.string.sec_bootloader_integrity),
                footer = stringResource(report.summary),
            ) {
                InfoRow(
                    stringResource(R.string.sec_bootloader),
                    stringResource(report.verdict.label),
                    when (report.verdict) {
                        LockVerdict.LOCKED -> Icons.Filled.Lock
                        LockVerdict.UNLOCKED -> Icons.Filled.LockOpen
                        else -> Icons.Filled.Warning
                    },
                    when (report.verdict) {
                        LockVerdict.LOCKED -> Tint.Green
                        LockVerdict.SPOOFED_LOCKED -> Tint.Red
                        LockVerdict.INCONSISTENT -> Tint.Orange
                        LockVerdict.UNLOCKED -> Tint.Orange
                        LockVerdict.UNKNOWN -> Tint.Gray
                    },
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.sec_confidence),
                    stringResource(
                        when (report.confidence) {
                            Confidence.HIGH -> R.string.confidence_high
                            Confidence.MEDIUM -> R.string.confidence_medium
                            Confidence.LOW -> R.string.confidence_low
                        },
                    ),
                    Icons.Filled.Shield,
                    if (report.confidence == Confidence.HIGH) Tint.Green else Tint.Gray,
                )
                // Every property the verdict was reasoned from, so a wrong call is arguable
                // rather than mysterious.
                report.evidence.forEach { row ->
                    RowDivider()
                    EvidenceRow(row.key, row.value, stringResource(row.explanation))
                }
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.section_root),
                footer = stringResource(R.string.sec_root_footer),
            ) {
                InfoRow(
                    stringResource(R.string.sec_root_status),
                    stringResource(
                        if (current.rooted) R.string.sec_root_detected else R.string.sec_root_not_detected,
                    ),
                    if (current.rooted) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                    if (current.rooted) Tint.Red else Tint.Green,
                )
                current.rootSignalTexts.forEach { signal ->
                    RowDivider()
                    InfoRow(stringResource(R.string.sec_signal), signal, Icons.Filled.BugReport, Tint.Orange)
                }
            }
        }

        item {
            SectionCard(title = stringResource(R.string.section_developer)) {
                InfoRow(
                    stringResource(R.string.sec_developer_options),
                    stringResource(
                        if (current.developerOptions) R.string.common_enabled else R.string.common_disabled,
                    ),
                    Icons.Filled.Code,
                    if (current.developerOptions) Tint.Orange else Tint.Gray,
                )
                RowDivider()
                InfoRow(
                    stringResource(R.string.sec_usb_debugging),
                    stringResource(
                        if (current.adbEnabled) R.string.common_enabled else R.string.common_disabled,
                    ),
                    Icons.Filled.Usb,
                    if (current.adbEnabled) Tint.Orange else Tint.Gray,
                )
            }
        }
    }
}
