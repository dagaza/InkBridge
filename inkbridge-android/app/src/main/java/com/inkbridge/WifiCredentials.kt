package com.inkbridge

import android.content.Context
import java.security.SecureRandom

/**
 * Network name and password of this tablet's Wi-Fi Direct group. The password is
 * also the one for home Wi-Fi, so that it has to be entered on the PC only once.
 */
data class WifiCredentials(val networkName: String, val password: String) {
    companion object {
        // No 0/O, 1/l/I: the password is read off one screen and typed on another.
        private const val PASSWORD_CHARS = "abcdefghjkmnpqrstuvwxyz23456789"
        private const val NAME_CHARS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        private const val PASSWORD_LENGTH = 12 // About 59 bits

        fun generate(random: SecureRandom = SecureRandom()): WifiCredentials {
            fun pick(chars: String, count: Int) =
                String(CharArray(count) { chars[random.nextInt(chars.length)] })
            // Android requires the "DIRECT-xy" prefix. The suffix keeps the PC from
            // confusing two tablets, or reusing the password of an older version.
            return WifiCredentials("DIRECT-IB-InkBridge-" + pick(NAME_CHARS, 4), pick(PASSWORD_CHARS, PASSWORD_LENGTH))
        }

        /** Created on first use, then kept so the PC can remember the network. */
        fun load(context: Context): WifiCredentials {
            val prefs = context.getSharedPreferences("wifi_direct", Context.MODE_PRIVATE)
            val name = prefs.getString("network", null)
            val password = prefs.getString("password", null)
            if (name != null && password != null) return WifiCredentials(name, password)
            return generate().also {
                prefs.edit().putString("network", it.networkName).putString("password", it.password).apply()
            }
        }
    }
}
