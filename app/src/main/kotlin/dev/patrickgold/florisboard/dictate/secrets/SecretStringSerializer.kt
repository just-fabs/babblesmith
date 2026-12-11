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

import dev.patrickgold.jetpref.datastore.model.PreferenceSerializer

/**
 * Keeps one string preference (proxy password, KLIPY key) out of the plain preference file: the value goes to
 * the [SecretStore] under [name] and the file gets an empty string.
 *
 * Reading prefers a non-empty value found in the file. That can only be a plain-text value from before this
 * existed or from a restored backup, i.e. newer than what the store holds; the next write moves it over.
 * Without an installed store this is a plain string preference.
 */
class SecretStringSerializer(private val name: String) : PreferenceSerializer<String> {
    override fun serialize(value: String): String {
        val store = Secrets.store ?: return value
        return if (store.put(name, value)) "" else value
    }

    override fun deserialize(value: String): String =
        if (value.isNotEmpty()) value else Secrets.store?.get(name).orEmpty()
}

/** Pure part of the keyring handling, so it can be tested without JetPref. */
object AccountSecrets {
    /** Names to write for [keys] (provider id to key) and the stale `account:` names to delete. */
    fun changesFor(existingNames: Set<String>, keys: Map<String, String>): Map<String, String> {
        val changes = LinkedHashMap<String, String>()
        existingNames.filter { it.startsWith(Secrets.ACCOUNT_PREFIX) }.forEach { changes[it] = "" }
        keys.forEach { (id, key) -> changes[Secrets.ACCOUNT_PREFIX + id] = key }
        return changes
    }
}
