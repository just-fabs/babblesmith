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

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SecretStoreTest {
    private val dir = File.createTempFile("secrets", "dir").also { it.delete(); it.mkdirs() }
    private val file = File(dir, "fabs_secrets.bin")

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun `values survive a restart and are not in the file in plain text`() {
        val cipher = FakeSecretCipher()
        assertTrue(SecretStore(file, cipher).put("account:openai", "sk-geheim-123"))

        val reopened = SecretStore(file, cipher)
        assertEquals("sk-geheim-123", reopened.get("account:openai"))
        assertFalse(file.readBytes().decodeToString().contains("sk-geheim-123"))
    }

    @Test
    fun `a blank value removes the entry`() {
        val store = SecretStore(file, FakeSecretCipher())
        store.put("a", "1")
        store.put("a", "")
        assertNull(SecretStore(file, FakeSecretCipher()).get("a"))
    }

    @Test
    fun `an unchanged value is not written again`() {
        val cipher = FakeSecretCipher()
        val store = SecretStore(file, cipher)
        store.put("a", "1")
        val calls = cipher.encryptCalls
        store.put("a", "1")
        store.putAll(mapOf("a" to "1", "b" to ""))
        assertEquals(calls, cipher.encryptCalls)
    }

    @Test
    fun `a file sealed by another device reads as empty and does not throw`() {
        SecretStore(file, FakeSecretCipher(deviceKey = 0x11)).put("account:openai", "sk-geheim-123")

        val onOtherDevice = SecretStore(file, FakeSecretCipher(deviceKey = 0x22))
        assertNull(onOtherDevice.get("account:openai"))
        assertTrue(onOtherDevice.unreadable)
        // and the user can enter a new key
        assertTrue(onOtherDevice.put("account:openai", "neu"))
        assertEquals("neu", SecretStore(file, FakeSecretCipher(deviceKey = 0x22)).get("account:openai"))
    }

    @Test
    fun `a damaged file reads as empty and does not throw`() {
        file.writeBytes(byteArrayOf(1, 2, 3, 4))
        val store = SecretStore(file, FakeSecretCipher())
        assertNull(store.get("x"))
        assertTrue(store.names().isEmpty())
    }

    @Test
    fun `a failing keystore on write reports false and keeps the old file`() {
        val cipher = FakeSecretCipher()
        val store = SecretStore(file, cipher)
        store.put("a", "1")
        cipher.failEncrypt = true
        assertFalse(store.put("a", "2"))
        assertEquals("1", SecretStore(file, FakeSecretCipher()).get("a"))
    }
}
