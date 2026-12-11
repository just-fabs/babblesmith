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

/**
 * What [WearSync] needs from the Wear data layer. An interface so unit tests can check what would be written;
 * the real one is [PlayServicesWearChannel].
 */
interface WearDataChannel {
    /** Number of currently connected watches (Wear nodes). */
    suspend fun connectedNodeCount(): Int

    /** Writes the settings snapshot [json] as a data item. */
    suspend fun putSettings(json: String, publishedAt: Long)

    /** Deletes the data items older versions wrote under the settings path. */
    suspend fun deleteSettingsItems()
}

/**
 * The rules for the phone-to-watch settings sync (Babblesmith, E4):
 *  - nothing is written unless the user switched the sync on AND at least one watch is connected;
 *  - API keys never go into the payload, whatever the switch says;
 *  - the old items that carried keys are deleted once, and a failure of that never throws.
 */
object WearSync {

    /** [settings] with everything that authenticates removed. The last line of defence, the resolver already leaves keys out. */
    fun withoutKeys(settings: DictateSyncedSettings): DictateSyncedSettings =
        settings.copy(apiKey = "", rewordingApiKey = "", keySyncEnabled = false)

    /**
     * Writes the snapshot if allowed. [settings] is only evaluated when a write will happen.
     * Returns true when something was written.
     */
    suspend fun publish(
        channel: WearDataChannel,
        syncEnabled: Boolean,
        now: Long = System.currentTimeMillis(),
        settings: suspend () -> DictateSyncedSettings,
    ): Boolean {
        if (!syncEnabled) return false
        val nodes = runCatching { channel.connectedNodeCount() }.getOrDefault(0)
        if (nodes <= 0) return false
        channel.putSettings(withoutKeys(settings()).encode(), now)
        return true
    }

    /** Deletes the old items unless [alreadyDone]. Returns true when they are gone (now or before); false means: try again next start. */
    suspend fun purgeOldItems(channel: WearDataChannel, alreadyDone: Boolean): Boolean {
        if (alreadyDone) return true
        return runCatching { channel.deleteSettingsItems() }.isSuccess
    }
}
