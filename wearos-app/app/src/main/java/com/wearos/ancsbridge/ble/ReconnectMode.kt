package com.wearos.ancsbridge.ble

import android.content.Context

/**
 * How the watch gets its iPhone back after the link drops. Set by the pairing path the user
 * took, so nobody has to pick it in settings.
 */
enum class ReconnectMode {
    /** Paired through the companion app: the watch reconnects with autoConnect (default). */
    AUTO_CONNECT,

    /**
     * Paired from iPhone Settings -> Bluetooth with no companion app: the watch advertises as an
     * ANCS accessory and the iPhone does the reconnecting. Some iPhones never accept a
     * watch-initiated connection (GATT 133), but they reconnect to a bonded accessory that
     * advertises.
     */
    ADVERTISE;

    companion object {
        private const val PREFS_NAME = "wearbridge"
        private const val KEY = "reconnect_mode"

        fun get(context: Context): ReconnectMode =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY, null)
                .let(::fromStored)

        /** Anything unknown (nothing stored, a value from a newer build) falls back to the default. */
        internal fun fromStored(name: String?): ReconnectMode =
            entries.firstOrNull { it.name == name } ?: AUTO_CONNECT

        fun set(context: Context, mode: ReconnectMode) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY, mode.name).apply()
        }
    }
}
