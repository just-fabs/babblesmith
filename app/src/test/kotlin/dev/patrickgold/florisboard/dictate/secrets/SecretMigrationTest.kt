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

import dev.patrickgold.florisboard.dictate.provider.ProviderAccount
import dev.patrickgold.florisboard.dictate.provider.ProviderAccounts
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The keyring and the single secrets between the preference file and the sealed store. */
class SecretMigrationTest {
    private val dir = File.createTempFile("secrets", "dir").also { it.delete(); it.mkdirs() }
    private val file = File(dir, "fabs_secrets.bin")
    private val cipher = FakeSecretCipher()

    private val accounts = ProviderAccounts(
        mapOf(
            "openai" to ProviderAccount(providerId = "openai", apiKey = "sk-openai-GEHEIM", transcriptionModel = "whisper-1"),
            "groq" to ProviderAccount(providerId = "groq", apiKey = "gsk-groq-GEHEIM"),
        )
    )

    @AfterTest
    fun cleanUp() {
        Secrets.install(null)
        dir.deleteRecursively()
    }

    private fun install(c: SecretCipher = cipher) = SecretStore(file, c).also { Secrets.install(it) }

    @Test
    fun `plain text keys are moved into the store and gone from the file value`() {
        // What an older version wrote: keys inline.
        val legacyFileValue = ProviderAccounts.Serializer.serialize(accounts)
        assertTrue(legacyFileValue.contains("sk-openai-GEHEIM"))

        val store = install()
        // First start: read (keys from the file), write once more.
        val loaded = ProviderAccounts.Serializer.deserialize(legacyFileValue)
        assertEquals("sk-openai-GEHEIM", loaded["openai"]!!.apiKey)
        val migrated = ProviderAccounts.Serializer.serialize(loaded)

        assertFalse(migrated.contains("GEHEIM"), "plain text key still in the file value")
        assertEquals("sk-openai-GEHEIM", store.get("account:openai"))
        assertEquals("gsk-groq-GEHEIM", store.get("account:groq"))
        assertFalse(file.readBytes().decodeToString().contains("GEHEIM"))

        // The other fields are untouched, and the key comes back on the next read.
        val again = ProviderAccounts.Serializer.deserialize(migrated)
        assertEquals("sk-openai-GEHEIM", again["openai"]!!.apiKey)
        assertEquals("whisper-1", again["openai"]!!.transcriptionModel)
    }

    @Test
    fun `the migration is idempotent`() {
        val store = install()
        val first = ProviderAccounts.Serializer.serialize(accounts)
        val callsAfterFirst = cipher.encryptCalls
        val second = ProviderAccounts.Serializer.serialize(ProviderAccounts.Serializer.deserialize(first))

        assertEquals(first, second)
        assertEquals(callsAfterFirst, cipher.encryptCalls, "the store was rewritten without a change")
        assertEquals("sk-openai-GEHEIM", store.get("account:openai"))
    }

    @Test
    fun `a removed account loses its sealed key`() {
        val store = install()
        ProviderAccounts.Serializer.serialize(accounts)
        ProviderAccounts.Serializer.serialize(accounts.remove("groq"))
        assertEquals(null, store.get("account:groq"))
        assertEquals("sk-openai-GEHEIM", store.get("account:openai"))
    }

    @Test
    fun `a key that cannot be decrypted counts as not set and nothing throws`() {
        val fileValue = run {
            install(FakeSecretCipher(deviceKey = 0x11))
            ProviderAccounts.Serializer.serialize(accounts)
        }
        // Another device: the same preference file, a store sealed with a different key.
        install(FakeSecretCipher(deviceKey = 0x22))
        val loaded = ProviderAccounts.Serializer.deserialize(fileValue)

        assertEquals(setOf("openai", "groq"), loaded.accounts.keys)
        assertFalse(loaded["openai"]!!.hasKey)
        assertFalse(loaded["groq"]!!.hasKey)
    }

    @Test
    fun `a plain text key in the file wins over the sealed copy`() {
        install()
        ProviderAccounts.Serializer.serialize(accounts)
        // A restored backup brings a newer plain text key.
        Secrets.install(null)
        val restored = ProviderAccounts.Serializer.serialize(
            ProviderAccounts(mapOf("openai" to ProviderAccount(providerId = "openai", apiKey = "sk-neu")))
        )
        install()
        assertEquals("sk-neu", ProviderAccounts.Serializer.deserialize(restored)["openai"]!!.apiKey)
    }

    @Test
    fun `a single secret preference is sealed, read back and cleared`() {
        val store = install()
        val serializer = SecretStringSerializer(Secrets.PROXY_PASSWORD)

        assertEquals("", serializer.serialize("pw-GEHEIM"))
        assertEquals("pw-GEHEIM", store.get(Secrets.PROXY_PASSWORD))
        assertEquals("pw-GEHEIM", serializer.deserialize(""))

        // legacy plain text value
        assertEquals("alt", serializer.deserialize("alt"))

        assertEquals("", serializer.serialize(""))
        assertEquals("", serializer.deserialize(""))
    }

    @Test
    fun `without a store the serializers keep the value inline as before`() {
        Secrets.install(null)
        assertEquals("pw", SecretStringSerializer(Secrets.PROXY_PASSWORD).serialize("pw"))
        assertTrue(ProviderAccounts.Serializer.serialize(accounts).contains("sk-openai-GEHEIM"))
    }

    @Test
    fun `if the store cannot be written the key stays inline instead of being lost`() {
        val failing = FakeSecretCipher().also { it.failEncrypt = true }
        install(failing)
        assertTrue(ProviderAccounts.Serializer.serialize(accounts).contains("sk-openai-GEHEIM"))
        assertEquals("pw", SecretStringSerializer(Secrets.PROXY_PASSWORD).serialize("pw"))
    }
}
