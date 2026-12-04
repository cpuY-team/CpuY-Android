package com.cpuYteam.cpuycheapdeviceedition.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.system.Soc
import com.cpuYteam.cpuycheapdeviceedition.system.SocCatalog
import com.cpuYteam.cpuycheapdeviceedition.system.SocIdentity
import com.cpuYteam.cpuycheapdeviceedition.ui.HighlightBadge
import com.cpuYteam.cpuycheapdeviceedition.ui.MessageRow
import com.cpuYteam.cpuycheapdeviceedition.ui.RowDivider
import com.cpuYteam.cpuycheapdeviceedition.ui.SectionCard
import com.cpuYteam.cpuycheapdeviceedition.ui.SubScreen
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.Tint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The counterpart to the iOS `DeviceEncyclopediaView`: a browsable catalog loaded from a bundled
 * JSON table, with the entry matching the running device badged.
 *
 * The catalog is of chips rather than phones — Android ships thousands of devices but a tractable
 * number of SoCs, and the chip is what actually decides how a phone behaves.
 */
@Composable
fun EncyclopediaScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var selectedName by rememberSaveable { mutableStateOf<String?>(null) }

    // Parsing res/raw/socs.json is the single heaviest read in the app; it must not happen in
    // composition. SocCatalog caches after the first parse, so this costs nothing on re-entry.
    var loaded by remember { mutableStateOf<CatalogSnapshot?>(null) }
    LaunchedEffect(Unit) {
        loaded = withContext(Dispatchers.IO) {
            CatalogSnapshot(
                catalog = SocCatalog.all(context),
                currentSoc = SocCatalog.current(context),
                identity = SocIdentity.current(context),
            )
        }
    }
    val catalog = loaded?.catalog.orEmpty()
    val currentSoc = loaded?.currentSoc
    val identity = loaded?.identity

    val selected = selectedName?.let { name -> catalog.firstOrNull { it.name == name } }

    // Takes priority over the More-stack handler while a chip is open.
    BackHandler(enabled = selected != null) { selectedName = null }

    if (selected != null) {
        SocDetailScreen(
            soc = selected,
            isCurrentDevice = selected.name == currentSoc?.name,
            onBack = { selectedName = null },
            modifier = modifier,
        )
        return
    }

    val filtered = remember(query, catalog) {
        val needle = query.trim()
        if (needle.isEmpty()) {
            catalog
        } else {
            catalog.filter { soc ->
                soc.name.contains(needle, ignoreCase = true) ||
                    soc.vendor.contains(needle, ignoreCase = true) ||
                    soc.gpu.orEmpty().contains(needle, ignoreCase = true) ||
                    soc.cpu.orEmpty().contains(needle, ignoreCase = true) ||
                    soc.codes.any { it.contains(needle, ignoreCase = true) }
            }
        }
    }

    val grouped = remember(filtered) {
        filtered.groupBy { it.vendor }
            .toSortedMap()
            .mapValues { (_, list) -> list.sortedByDescending { it.year } }
    }

    SubScreen(title = stringResource(R.string.encyclopedia_title), onBack = onBack, modifier = modifier) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.enc_search)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
        }

        if (query.isBlank()) {
            item {
                SectionCard(
                    title = stringResource(R.string.enc_your_chip),
                    footer = if (currentSoc == null && identity != null) {
                        stringResource(R.string.enc_unknown_footer, identity.rawCode)
                    } else {
                        null
                    },
                ) {
                    if (currentSoc == null) {
                        MessageRow(
                            identity?.let { "${it.rawCode} · ${it.vendor}" }
                                ?: stringResource(R.string.common_reading),
                        )
                    } else {
                        SocRow(
                            soc = currentSoc,
                            isCurrentDevice = true,
                            onClick = { selectedName = currentSoc.name },
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty() && loaded != null) {
            item { SectionCard { MessageRow(stringResource(R.string.enc_no_match, query)) } }
        }

        grouped.forEach { (vendor, socs) ->
            item(key = vendor) {
                SectionCard(title = stringResource(R.string.enc_vendor_count, vendor, socs.size)) {
                    socs.forEachIndexed { index, soc ->
                        if (index > 0) RowDivider()
                        SocRow(
                            soc = soc,
                            isCurrentDevice = soc.name == currentSoc?.name,
                            onClick = { selectedName = soc.name },
                        )
                    }
                }
            }
        }

        item {
            SectionCard(footer = pluralStringResource(R.plurals.enc_footer, catalog.size, catalog.size)) {
                Spacer(Modifier.padding(2.dp))
            }
        }
    }
}

@Composable
private fun SocRow(soc: Soc, isCurrentDevice: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = soc.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.enc_row_subtitle, soc.year, soc.summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (isCurrentDevice) {
            Spacer(Modifier.width(10.dp))
            HighlightBadge(tint = Tint.Blue)
        }
    }
}

/** The catalog and the running device's place in it, loaded once off the main thread. */
private data class CatalogSnapshot(
    val catalog: List<Soc>,
    val currentSoc: Soc?,
    val identity: SocIdentity.Match,
)
