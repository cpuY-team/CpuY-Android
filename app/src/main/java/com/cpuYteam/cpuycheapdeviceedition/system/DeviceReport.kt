package com.cpuYteam.cpuycheapdeviceedition.system

import android.content.Context
import android.content.Intent
import com.cpuYteam.cpuycheapdeviceedition.R
import java.util.Locale

/** The shareable text report — the counterpart to the iOS `ShareLink(item: deviceReport)`. */
object DeviceReport {

    fun build(context: Context): String {
        val memory = SystemStats.memory(context)
        val storage = SystemStats.storage(context)
        val battery = SystemStats.battery(context)
        val soc = SocIdentity.current(context)
        val gpu = GpuInfo.query(context)
        val unavailable = context.getString(R.string.common_unavailable)

        fun line(labelRes: Int, value: String) = "${context.getString(labelRes)}: $value"

        return buildString {
            appendLine(context.getString(R.string.report_heading))
            appendLine("—————————————")
            appendLine(line(R.string.report_device, DeviceIdentity.marketingName))
            appendLine(line(R.string.report_model, DeviceIdentity.model))
            appendLine(line(R.string.report_android, DeviceIdentity.androidVersionLong(context)))
            appendLine(line(R.string.report_security_patch, DeviceIdentity.securityPatch(context)))
            appendLine(line(R.string.report_soc, "${soc.name} (${soc.rawCode})"))
            appendLine(
                line(
                    R.string.report_cpu,
                    context.resources.getQuantityString(
                        R.plurals.report_cpu_value,
                        CpuInfo.coreCount,
                        CpuInfo.coreCount,
                        CpuInfo.topologyText(context),
                    ),
                ),
            )
            appendLine(line(R.string.report_gpu, gpu?.renderer ?: unavailable))
            appendLine(
                line(
                    R.string.report_ram,
                    context.getString(R.string.report_used_of, memory.usedText, memory.totalText),
                ),
            )
            appendLine(
                line(
                    R.string.report_storage,
                    context.getString(R.string.report_used_of, storage.usedText, storage.totalText),
                ),
            )
            appendLine(line(R.string.report_battery, "${battery.percentText} (${battery.stateText})"))
            appendLine(
                line(
                    R.string.report_battery_temp,
                    String.format(Locale.getDefault(), "%.1f °C", battery.temperature),
                ),
            )
            appendLine(
                line(
                    R.string.report_thermal,
                    SystemStats.thermalText(context, SystemStats.thermal(context)),
                ),
            )
            appendLine(line(R.string.report_region, DeviceIdentity.regionText(context)))
            appendLine(line(R.string.report_language, DeviceIdentity.languageText()))
            appendLine(line(R.string.report_uptime, formatDuration(context, SystemStats.uptimeSeconds())))
            appendLine()
            append(context.getString(R.string.report_footer))
        }
    }

    fun share(context: Context) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.report_subject))
            putExtra(Intent.EXTRA_TEXT, build(context))
        }
        context.startActivity(
            Intent.createChooser(intent, context.getString(R.string.report_chooser)),
        )
    }
}
