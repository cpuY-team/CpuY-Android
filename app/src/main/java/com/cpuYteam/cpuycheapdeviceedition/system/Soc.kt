package com.cpuYteam.cpuycheapdeviceedition.system

import android.content.Context
import com.cpuYteam.cpuycheapdeviceedition.R
import org.json.JSONArray

/**
 * One entry of the chip catalog — the counterpart to the iOS `Device` struct.
 *
 * Where iOS ships a table of iPhones (feasible because Apple releases a handful a year), the
 * Android equivalent is the silicon: thousands of phones, but a tractable number of SoCs, and the
 * chip is what actually determines how a device behaves.
 */
data class Soc(
    val name: String,
    val vendor: String,
    val year: Int,
    val process: String?,
    val cores: Int?,
    /** Cluster shape, e.g. "1+3+4". */
    val layout: String?,
    /** Full core breakdown with clocks where they're known. */
    val cpu: String?,
    val gpu: String?,
    /** Every SoC code Android may report for this chip, e.g. ["EXYNOS9810", "UNIVERSAL9810"]. */
    val codes: List<String>,
) {
    val id: String get() = name

    /** "2018 · 4+4 · Mali-G72 MP18 · 10 nm" — the subtitle in the catalog list. */
    val summary: String
        get() = listOfNotNull(layout, gpu, process).joinToString(" · ")
}

/**
 * Loads and queries the bundled chip catalog (`res/raw/socs.json`), the direct analogue of the
 * iOS app's bundled `devices.json`.
 *
 * This is also the single source of truth for turning the raw SoC code Android reports into a
 * marketing name, so the catalog and the rest of the app can never disagree.
 */
object SocCatalog {

    @Volatile
    private var cached: List<Soc>? = null

    fun all(context: Context): List<Soc> {
        cached?.let { return it }
        val parsed = synchronized(this) {
            cached ?: parse(context).also { cached = it }
        }
        return parsed
    }

    /** The catalog entry for the running device, or null when the chip isn't in the table. */
    fun current(context: Context): Soc? = resolve(context, SocIdentity.rawCode)

    fun resolve(context: Context, code: String): Soc? {
        val needle = normalize(code)
        if (needle.isEmpty()) return null
        return all(context).firstOrNull { soc ->
            soc.codes.any { normalize(it) == needle }
        }
    }

    /**
     * "Exynos 9810", "exynos9810" and "universal9810" all have to match the same entry, so codes
     * are compared with punctuation and case stripped.
     */
    private fun normalize(code: String): String =
        code.uppercase().filter { it.isLetterOrDigit() }

    private fun parse(context: Context): List<Soc> = runCatching {
        val json = context.resources.openRawResource(R.raw.socs)
            .bufferedReader()
            .use { it.readText() }

        val array = JSONArray(json)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val codesArray = item.optJSONArray("codes")
            Soc(
                name = item.optString("name"),
                vendor = item.optString("vendor"),
                year = item.optInt("year"),
                process = item.optString("process").takeIf { it.isNotBlank() },
                cores = item.optInt("cores").takeIf { it > 0 },
                layout = item.optString("layout").takeIf { it.isNotBlank() },
                cpu = item.optString("cpu").takeIf { it.isNotBlank() },
                gpu = item.optString("gpu").takeIf { it.isNotBlank() },
                codes = (0 until (codesArray?.length() ?: 0)).mapNotNull { codeIndex ->
                    codesArray?.optString(codeIndex)?.takeIf { it.isNotBlank() }
                },
            )
        }.filter { it.name.isNotBlank() }
    }.getOrDefault(emptyList())
}
