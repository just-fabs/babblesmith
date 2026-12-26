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

import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Where API keys and other secrets live: one file, sealed as a whole by a [SecretCipher], in the app's
 * private storage and excluded from Android backup and device transfer (see `data_extraction_rules.xml`).
 *
 * Reading is forgiving by design. A file that is missing, damaged or sealed by another device's key (a
 * restore on a new phone) reads as empty, which the app treats as "no key set"; the user enters it again.
 * Nothing here throws to the caller on bad data. A failed write is reported by returning false and keeps the
 * previous file.
 *
 * Callers pass names like `account:openai`; a blank value removes the entry.
 */
class SecretStore(private val file: File, private val cipher: SecretCipher) {

    private val lock = Any()
    private var cache: MutableMap<String, String>? = null

    /** True when a file existed but could not be opened (other device, damaged). Informational. */
    @Volatile
    var unreadable: Boolean = false
        private set

    fun get(name: String): String? = synchronized(lock) { load()[name] }

    fun names(): Set<String> = synchronized(lock) { load().keys.toSet() }

    /** Sets or (for a blank [value]) removes [name]. Writes only when something changed. */
    fun put(name: String, value: String): Boolean = synchronized(lock) {
        val map = load()
        if (value.isBlank()) {
            if (map.remove(name) == null) return true
        } else {
            if (map[name] == value) return true
            map[name] = value
        }
        persist(map)
    }

    /** Applies several changes in one write. [changes] maps a name to its value, blank meaning removal. */
    fun putAll(changes: Map<String, String>): Boolean = synchronized(lock) {
        val map = load()
        var dirty = false
        for ((name, value) in changes) {
            if (value.isBlank()) {
                if (map.remove(name) != null) dirty = true
            } else if (map[name] != value) {
                map[name] = value
                dirty = true
            }
        }
        if (!dirty) true else persist(map)
    }

    private fun load(): MutableMap<String, String> {
        cache?.let { return it }
        val loaded = readFile()
        cache = loaded
        return loaded
    }

    private fun readFile(): MutableMap<String, String> {
        if (!file.exists()) return mutableMapOf()
        return try {
            val plain = cipher.decrypt(file.readBytes())
            Json.decodeFromString(SERIALIZER, plain.decodeToString()).toMutableMap().also { unreadable = false }
        } catch (e: Exception) {
            // Wrong device, damaged file, keystore trouble: as good as no secrets.
            unreadable = true
            mutableMapOf()
        }
    }

    private fun persist(map: Map<String, String>): Boolean = try {
        val sealed = cipher.encrypt(Json.encodeToString(SERIALIZER, map).encodeToByteArray())
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeBytes(sealed)
        if (!tmp.renameTo(file)) {
            file.writeBytes(sealed)
            tmp.delete()
        }
        unreadable = false
        true
    } catch (e: Exception) {
        false
    }

    private companion object {
        val SERIALIZER = MapSerializer(String.serializer(), String.serializer())
    }
}

/**
 * The process-wide [SecretStore], installed once at start (`FlorisApplication`). While none is installed
 * (unit tests, the instant before start) preference serializers behave as before and keep values inline.
 */
object Secrets {
    @Volatile
    var store: SecretStore? = null
        private set

    fun install(store: SecretStore?) {
        this.store = store
    }

    const val ACCOUNT_PREFIX = "account:"
    const val PROXY_PASSWORD = "proxy_password"
    const val KLIPY_API_KEY = "klipy_api_key"
    const val GIPHY_API_KEY = "giphy_api_key"
}
