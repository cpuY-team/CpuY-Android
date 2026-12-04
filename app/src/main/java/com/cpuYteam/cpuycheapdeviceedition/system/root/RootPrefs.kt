package com.cpuYteam.cpuycheapdeviceedition.system.root

import android.content.Context

/** Whether the user has switched root on. Off until they do, and remembered across launches. */
object RootPrefs {

    private const val FILE = "cpuy_root"
    private const val KEY_ENABLED = "enabled"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }
}
