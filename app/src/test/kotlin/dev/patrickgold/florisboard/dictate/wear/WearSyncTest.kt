/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.wear

import dev.patrickgold.florisboard.dictate.sync.DictateSyncedSettings
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the phone may write to the Wear data layer, and what never. */
class WearSyncTest {

    private class FakeChannel(var nodes: Int = 1) : WearDataChannel {
        val written = mutableListOf<String>()
        var deleteCalls = 0
        var failNodes = false
        var failDelete = false

        override suspend fun connectedNodeCount(): Int {
            if (failNodes) error("play services missing")
            return nodes
        }

        override suspend fun putSettings(json: String, publishedAt: Long) {
            written += json
        }

        override suspend fun deleteSettingsItems() {
            deleteCalls++
            if (failDelete) error("no play services")
        }
    }

    private val withKeys = DictateSyncedSettings(
        providerLabel = "OpenAI",
        apiKey = "sk-transkription-GEHEIM",
        rewordingApiKey = "sk-umschreiben-GEHEIM",
        keySyncEnabled = true,
    )

    private fun publish(channel: WearDataChannel, enabled: Boolean, onResolve: () -> Unit = {}): Boolean =
        runBlocking { WearSync.publish(channel, enabled) { onResolve(); withKeys } }

    @Test
    fun `nothing is written when the switch is off, even with a watch connected`() {
        val channel = FakeChannel(nodes = 2)
        var resolved = false
        assertFalse(publish(channel, enabled = false) { resolved = true })
        assertTrue(channel.written.isEmpty())
        assertFalse(resolved, "the settings were even read")
    }

    @Test
    fun `nothing is written without a connected watch, even with the switch on`() {
        val channel = FakeChannel(nodes = 0)
        assertFalse(publish(channel, enabled = true))
        assertTrue(channel.written.isEmpty())
    }

    @Test
    fun `an unavailable node client counts as no watch and does not throw`() {
        val channel = FakeChannel().also { it.failNodes = true }
        assertFalse(publish(channel, enabled = true))
        assertTrue(channel.written.isEmpty())
    }

    @Test
    fun `with the switch on and a watch connected the settings are written, without keys`() {
        val channel = FakeChannel(nodes = 1)
        assertTrue(publish(channel, enabled = true))

        assertEquals(1, channel.written.size)
        val payload = channel.written.single()
        assertFalse(payload.contains("GEHEIM"), "a key is in the payload: $payload")
        assertTrue(payload.contains("OpenAI"), "the rest of the settings is there")
        val decoded = DictateSyncedSettings.decode(payload)!!
        assertEquals("", decoded.apiKey)
        assertEquals("", decoded.rewordingApiKey)
        assertFalse(decoded.keySyncEnabled)
    }

    @Test
    fun `deleting the old items runs once and a failure does not throw`() {
        val channel = FakeChannel()
        assertTrue(runBlocking { WearSync.purgeOldItems(channel, alreadyDone = false) })
        assertEquals(1, channel.deleteCalls)

        assertTrue(runBlocking { WearSync.purgeOldItems(channel, alreadyDone = true) })
        assertEquals(1, channel.deleteCalls, "deleted again although it was done")

        val failing = FakeChannel().also { it.failDelete = true }
        assertFalse(runBlocking { WearSync.purgeOldItems(failing, alreadyDone = false) })
        assertEquals(1, failing.deleteCalls)
    }
}
