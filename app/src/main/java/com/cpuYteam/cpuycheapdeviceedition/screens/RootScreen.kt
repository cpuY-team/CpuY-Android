package com.cpuYteam.cpuycheapdeviceedition.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.system.root.RootInfo
import com.cpuYteam.cpuycheapdeviceedition.system.root.RootManager
import com.cpuYteam.cpuycheapdeviceedition.system.root.RootPrefs
import com.cpuYteam.cpuycheapdeviceedition.system.root.RootStatus
import com.cpuYteam.cpuycheapdeviceedition.ui.EvidenceRow
import com.cpuYteam.cpuycheapdeviceedition.ui.InfoRow
import com.cpuYteam.cpuycheapdeviceedition.ui.RowDivider
import com.cpuYteam.cpuycheapdeviceedition.ui.SectionCard
import com.cpuYteam.cpuycheapdeviceedition.ui.SubScreen
import com.cpuYteam.cpuycheapdeviceedition.ui.ToggleRow
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.Tint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The one place root is switched on, and the only thing in cpuY that can trigger a grant prompt.
 *
 * The footers matter as much as the toggle: an app asking for root owes the user a plain statement
 * of what it will do with it, before it asks rather than after.
 */
@Composable
fun RootScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by RootManager.status.collectAsState()
    var modules by remember { mutableStateOf<List<RootInfo.Module>>(emptyList()) }

    LaunchedEffect(status) {
        modules = if (status.isGranted) {
            withContext(Dispatchers.IO) { RootInfo.modules() }
        } else {
            emptyList()
        }
    }

    SubScreen(title = stringResource(R.string.root_title), onBack = onBack, modifier = modifier) {
        item {
            SectionCard(
                footer = when (status) {
                    is RootStatus.NotRooted -> stringResource(R.string.root_not_rooted_footer)
                    is RootStatus.Denied -> stringResource(R.string.root_denied_footer)
                    is RootStatus.Granted -> stringResource(R.string.root_promise_footer)
                    else -> stringResource(R.string.root_intro_footer)
                },
            ) {
                ToggleRow(
                    label = stringResource(R.string.root_enable),
                    icon = Icons.Filled.Terminal,
                    // Tracks what actually happened, not what was asked for: after a refusal
                    // this falls back to off, matching the preference, and the footer says why.
                    checked = status.isGranted || status is RootStatus.Checking,
                    tint = Tint.Red,
                    onCheckedChange = { wanted ->
                        RootPrefs.setEnabled(context, wanted)
                        if (wanted) {
                            scope.launch { RootManager.requestRoot(context) }
                        } else {
                            RootManager.disable()
                        }
                    },
                )
            }
        }

        item {
            SectionCard {
                InfoRow(
                    stringResource(R.string.root_status),
                    when (val current = status) {
                        is RootStatus.Disabled -> stringResource(R.string.root_status_disabled)
                        is RootStatus.Checking -> stringResource(R.string.root_status_checking)
                        is RootStatus.NotRooted -> stringResource(R.string.root_status_not_rooted)
                        is RootStatus.Denied -> stringResource(
                            R.string.root_status_denied,
                            stringResource(current.provider.label),
                        )
                        is RootStatus.Granted -> stringResource(R.string.root_status_granted)
                    },
                    Icons.Filled.Security,
                    when (status) {
                        is RootStatus.Granted -> Tint.Green
                        is RootStatus.Denied -> Tint.Orange
                        else -> Tint.Gray
                    },
                )
                (status as? RootStatus.Granted)?.let { granted ->
                    RowDivider()
                    InfoRow(
                        stringResource(R.string.root_provider),
                        stringResource(granted.provider.label),
                        Icons.Filled.Terminal,
                        Tint.Indigo,
                    )
                    granted.version?.let { version ->
                        RowDivider()
                        InfoRow(stringResource(R.string.root_version), version, Icons.Filled.Tag, Tint.Gray)
                    }
                }
            }
        }

        if (modules.isNotEmpty()) {
            item {
                SectionCard(title = stringResource(R.string.section_modules, modules.size)) {
                    modules.forEachIndexed { index, module ->
                        if (index > 0) RowDivider()
                        EvidenceRow(
                            key = module.name,
                            value = stringResource(
                                if (module.enabled) R.string.root_module_enabled else R.string.root_module_disabled,
                            ),
                            explanation = "${module.id} · ${module.version}",
                            tint = if (module.enabled) Tint.Green else Tint.Gray,
                            icon = Icons.Filled.Extension,
                        )
                    }
                }
            }
        }
    }
}
