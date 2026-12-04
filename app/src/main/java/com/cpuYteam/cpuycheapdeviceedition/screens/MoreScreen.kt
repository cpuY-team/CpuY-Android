package com.cpuYteam.cpuycheapdeviceedition.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.cpuYteam.cpuycheapdeviceedition.R
import com.cpuYteam.cpuycheapdeviceedition.system.root.RootManager
import com.cpuYteam.cpuycheapdeviceedition.system.root.RootStatus
import com.cpuYteam.cpuycheapdeviceedition.ui.NavRow
import com.cpuYteam.cpuycheapdeviceedition.ui.RowDivider
import com.cpuYteam.cpuycheapdeviceedition.ui.SectionCard
import com.cpuYteam.cpuycheapdeviceedition.ui.TabScreen
import com.cpuYteam.cpuycheapdeviceedition.ui.theme.Tint

/** The counterpart to the iOS `MoreView` — the hub for everything outside the four main tabs. */
@Composable
fun MoreScreen(
    onNavigate: (SubRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    TabScreen(title = stringResource(R.string.more_title), modifier = modifier) {
        item {
            SectionCard {
                NavRow(
                    label = stringResource(R.string.more_history),
                    icon = Icons.AutoMirrored.Filled.ShowChart,
                    tint = Tint.Red,
                    subtitle = stringResource(R.string.more_history_subtitle),
                ) { onNavigate(SubRoute.History) }
            }
        }

        item {
            SectionCard {
                NavRow(stringResource(R.string.more_network), Icons.Filled.Wifi, Tint.Blue) {
                    onNavigate(SubRoute.Network)
                }
                RowDivider()
                NavRow(stringResource(R.string.more_display), Icons.Filled.Monitor, Tint.Purple) {
                    onNavigate(SubRoute.Display)
                }
                RowDivider()
                NavRow(stringResource(R.string.more_security), Icons.Filled.Security, Tint.Green) {
                    onNavigate(SubRoute.Security)
                }
                RowDivider()
                NavRow(stringResource(R.string.more_sensors), Icons.Filled.Sensors, Tint.Teal) {
                    onNavigate(SubRoute.Sensors)
                }
                RowDivider()
                NavRow(stringResource(R.string.more_accessibility), Icons.Filled.Accessibility, Tint.Blue) {
                    onNavigate(SubRoute.Accessibility)
                }
                RowDivider()
                NavRow(
                    label = stringResource(R.string.more_media),
                    icon = Icons.Filled.Movie,
                    tint = Tint.Pink,
                    subtitle = stringResource(R.string.more_media_subtitle),
                ) { onNavigate(SubRoute.Media) }
            }
        }

        item {
            val rootStatus by RootManager.status.collectAsState()
            SectionCard {
                NavRow(
                    label = stringResource(R.string.more_root),
                    icon = Icons.Filled.Terminal,
                    tint = Tint.Red,
                    subtitle = (rootStatus as? RootStatus.Granted)?.let {
                        stringResource(R.string.more_root_subtitle_on, stringResource(it.provider.label))
                    } ?: stringResource(R.string.more_root_subtitle),
                ) { onNavigate(SubRoute.Root) }
            }
        }

        item {
            SectionCard {
                NavRow(
                    label = stringResource(R.string.more_status_notification),
                    icon = Icons.Filled.Notifications,
                    tint = Tint.Yellow,
                    subtitle = stringResource(R.string.more_status_subtitle),
                ) { onNavigate(SubRoute.StatusNotification) }
            }
        }

        item {
            SectionCard {
                NavRow(
                    label = stringResource(R.string.more_encyclopedia),
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    tint = Tint.Orange,
                    subtitle = stringResource(R.string.more_encyclopedia_subtitle),
                ) { onNavigate(SubRoute.Encyclopedia) }
            }
        }

        // Android 13 introduced per-app languages. Below that the app simply follows the system
        // language, so there is nothing to offer and the row is left out entirely.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                SectionCard {
                    NavRow(
                        label = stringResource(R.string.more_language),
                        icon = Icons.Filled.Language,
                        tint = Tint.Teal,
                        subtitle = stringResource(R.string.more_language_subtitle),
                    ) {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APP_LOCALE_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                ),
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionCard {
                NavRow(stringResource(R.string.more_about), Icons.Filled.Info, Tint.Gray) {
                    onNavigate(SubRoute.About)
                }
            }
        }
    }
}

/** The screens reachable from More. One level deep, exactly like the iOS navigation stack. */
enum class SubRoute {
    History,
    Network,
    Display,
    Security,
    Sensors,
    Accessibility,
    Media,
    Root,
    StatusNotification,
    Encyclopedia,
    About,
}
