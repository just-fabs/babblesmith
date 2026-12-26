/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.app.settings.advanced

import dev.patrickgold.florisboard.dictate.provider.ProviderAccount
import dev.patrickgold.florisboard.dictate.provider.ProviderAccounts
import dev.patrickgold.florisboard.dictate.secrets.Secrets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The app's own export: keys are in the archive only when the user chose to include credentials. The
 * preference document holds no keys any more (they are sealed), so the "with credentials" path puts them back.
 */
class BackupCredentialsTest {
    private val local = ProviderAccounts(
        mapOf("openai" to ProviderAccount(providerId = "openai", apiKey = "sk-GEHEIM", transcriptionModel = "whisper-1"))
    )

    // What the preference store hands over now: the keyring without keys, secret lines empty.
    private val document: String = run {
        Secrets.install(null)
        val keyring = ProviderAccounts.Serializer.serialize(local.copy(accounts = local.accounts.mapValues { it.value.copy(apiKey = "") }))
        "s;${BackupRedaction.ACCOUNTS_KEY};${BackupRedaction.encodeValue(keyring)}\n" +
            "s;dictate__proxy_password;${BackupRedaction.encodeValue("")}\n" +
            "s;gif__klipy_api_key;${BackupRedaction.encodeValue("")}\n" +
            "s;gif__giphy_api_key;${BackupRedaction.encodeValue("")}\n" +
            "b;dictate__other;true\n"
    }

    @Test
    fun `with credentials chosen, the keys are in the export`() {
        val out = BackupRedaction.withSecrets(document, local, "pw-GEHEIM", "klipy-GEHEIM", "giphy-GEHEIM")
        assertEquals("sk-GEHEIM", BackupRedaction.accountsFrom(out)!!["openai"]!!.apiKey)
        assertTrue(out.contains(BackupRedaction.encodeValue("pw-GEHEIM")))
        assertTrue(out.contains(BackupRedaction.encodeValue("klipy-GEHEIM")))
        assertTrue(out.contains(BackupRedaction.encodeValue("giphy-GEHEIM")))
        assertTrue(out.contains("b;dictate__other;true"))
    }

    @Test
    fun `without credentials, nothing secret is in the export`() {
        val out = BackupRedaction.redact(document)
        assertFalse(out.contains("GEHEIM"))
        assertFalse(out.contains("dictate__proxy_password"))
    }

    @Test
    fun `the preference document itself holds no key`() {
        assertFalse(document.contains("GEHEIM"))
    }
}
