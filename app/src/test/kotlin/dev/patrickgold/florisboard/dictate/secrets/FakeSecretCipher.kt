/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.secrets

/**
 * Stand-in for the Keystore cipher: XORs with a one-byte "device key" and a marker, so a different [deviceKey]
 * cannot open what another one sealed, like a restore on another phone.
 */
class FakeSecretCipher(private val deviceKey: Int = 0x5A) : SecretCipher {
    var failEncrypt = false
    var encryptCalls = 0
        private set

    override fun encrypt(plain: ByteArray): ByteArray {
        if (failEncrypt) error("keystore unavailable")
        encryptCalls++
        return byteArrayOf(MARKER) + plain.map { (it.toInt() xor deviceKey).toByte() }.toByteArray()
    }

    override fun decrypt(sealed: ByteArray): ByteArray {
        require(sealed.isNotEmpty() && sealed[0] == MARKER) { "not sealed by this cipher" }
        val plain = sealed.drop(1).map { (it.toInt() xor deviceKey).toByte() }.toByteArray()
        // Like GCM, a wrong key must be detected rather than yield garbage.
        require(plain.size >= 2 && plain.first() == '{'.code.toByte() && plain.last() == '}'.code.toByte()) { "bad tag" }
        return plain
    }

    private companion object {
        const val MARKER: Byte = 0x7F
    }
}
