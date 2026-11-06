package com.studygate.app

import java.math.BigInteger
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * The installed app and the mentor use the same v1 challenge-response calculation.
 * This key is embedded in the source and APK: it is NOT tamper-proof or secret from
 * someone determined to reverse-engineer their own device. See README.
 */
internal object MentorCode {
    private const val SHARED_KEY_HEX = "fd236b57771e770a86eed29c1cdbd17621d04c2c68c0bb9dd09537a0f52a886c"

    private fun hexToBytes(hex: String): ByteArray =
        hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    fun expectedCode(date: String, challenge: String): String {
        val payload = "STUDYGATE-V1\n$date\n$challenge"
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(hexToBytes(SHARED_KEY_HEX), "HmacSHA256"))
        val digest = mac.doFinal(payload.toByteArray(StandardCharsets.UTF_8))
        val number = BigInteger(1, digest.copyOfRange(0, 8))
            .mod(BigInteger("100000000"))
        return number.toString().padStart(8, '0')
    }

    fun matches(date: String, challenge: String, typed: String): Boolean =
        MessageDigest.isEqual(
            expectedCode(date, challenge).toByteArray(StandardCharsets.UTF_8),
            typed.toByteArray(StandardCharsets.UTF_8)
        )
}
