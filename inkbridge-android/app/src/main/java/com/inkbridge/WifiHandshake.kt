package com.inkbridge

import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Mutual password check at the start of every Wi-Fi connection, so that pen
 * input only flows between a tablet and a PC that both know the password shown
 * on the tablet. The password itself is never sent.
 *
 *   tablet -> PC   "INKB" version tabletNonce[16]
 *   PC -> tablet   "INKB" version pcNonce[16] HMAC("pc" + nonces)
 *   tablet -> PC   accepted[1] HMAC("tablet" + nonces)     (zeros if refused)
 *
 * After that the tablet streams pen packets, and the PC sends one zero byte per
 * second to show that it is still there.
 *
 * Must match wifidirectclient.cpp. Bump VERSION when the format changes.
 */
object WifiHandshake {
    const val VERSION: Byte = 2
    const val NONCE_SIZE = 16
    const val MAC_SIZE = 32
    private val MAGIC = "INKB".toByteArray(Charsets.US_ASCII)

    /** Runs the tablet's side. Returns whether the PC proved it knows [password]. */
    fun serve(input: InputStream, output: OutputStream, password: String): Boolean {
        val tabletNonce = ByteArray(NONCE_SIZE).also { SecureRandom().nextBytes(it) }
        output.write(MAGIC + VERSION + tabletNonce)
        output.flush()

        val reply = ByteArray(MAGIC.size + 1 + NONCE_SIZE + MAC_SIZE)
        DataInputStream(input).readFully(reply)
        val header = MAGIC + VERSION
        if (!reply.copyOf(header.size).contentEquals(header)) return false
        val pcNonce = reply.copyOfRange(header.size, header.size + NONCE_SIZE)
        val pcMac = reply.copyOfRange(header.size + NONCE_SIZE, reply.size)

        val accepted = MessageDigest.isEqual(pcMac, mac(password, "pc", tabletNonce, pcNonce))
        val answer = if (accepted) mac(password, "tablet", tabletNonce, pcNonce) else ByteArray(MAC_SIZE)
        output.write(byteArrayOf(if (accepted) 1 else 0) + answer)
        output.flush()
        return accepted
    }

    fun mac(password: String, role: String, tabletNonce: ByteArray, pcNonce: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(password.toByteArray(Charsets.UTF_8), "HmacSHA256"))
            update(role.toByteArray(Charsets.US_ASCII))
            update(tabletNonce)
            update(pcNonce)
            doFinal()
        }
}
