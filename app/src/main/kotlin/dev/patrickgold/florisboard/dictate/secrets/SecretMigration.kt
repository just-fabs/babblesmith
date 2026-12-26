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

import dev.patrickgold.florisboard.app.FlorisPreferenceStore

/**
 * Moves secrets that earlier versions kept in plain text in the preference file into the sealed
 * [SecretStore] (Babblesmith, E4).
 *
 * Writing a preference runs its serializer, which seals the value and leaves only an empty one in the file,
 * so "migrate" is "write each secret preference once more". Safe to run at every start: with nothing left in
 * plain text it rewrites the same values and the store skips the write. The deprecated flat key preferences,
 * which exist only as the source of the one-time keyring import, are emptied once that import is done.
 */
object SecretMigration {

    @Suppress("DEPRECATION")
    suspend fun run() {
        val prefs by FlorisPreferenceStore
        runCatching {
            if (prefs.dictate.providerAccounts.getOrNull() != null) {
                prefs.dictate.providerAccounts.set(prefs.dictate.providerAccounts.get())
            }
            prefs.dictate.proxyPassword.getOrNull()?.let { prefs.dictate.proxyPassword.set(it) }
            prefs.gif.klipyApiKey.getOrNull()?.let { prefs.gif.klipyApiKey.set(it) }
            prefs.gif.giphyApiKey.getOrNull()?.let { prefs.gif.giphyApiKey.set(it) }
            if (prefs.dictate.providerAccountsMigrated.get()) {
                if (prefs.dictate.apiKey.get().isNotEmpty()) prefs.dictate.apiKey.set("")
                if (prefs.dictate.rewordingApiKey.get().isNotEmpty()) prefs.dictate.rewordingApiKey.set("")
            }
        }
    }
}
