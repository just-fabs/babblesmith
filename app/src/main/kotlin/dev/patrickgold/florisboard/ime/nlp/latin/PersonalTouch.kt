/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.nlp.latin

import java.io.File

/**
 * The [TouchOffsets] of this device's user, one per keyboard arrangement ([KeyProximityInfo.Layout
 * .signature]): portrait and landscape are different hands on the same letters.
 *
 * Holds positions relative to keys and counts, nothing that was typed. Kept in one small file in the
 * app's private storage ([dir]) and never leaves the device; switching the setting off deletes it ([clear]).
 *
 * [isOn] is that setting. It is asked under the same lock that [clear] takes: a word that was on its way here
 * when the setting was switched off finds it off and leaves nothing behind.
 *
 * Only the autocorrect reads it. Which letter a tap produces is still decided by the key the finger is on.
 */
class PersonalTouch(private val dir: File, private val isOn: () -> Boolean) {

    private val models = HashMap<String, TouchOffsets>()
    private var loaded = false
    private var unsaved = 0

    // The last layout handed out, so a decode per keystroke does not rebuild it.
    private var cachedBase: KeyProximityInfo.Layout? = null
    private var cachedVersion = -1
    private var cachedResult: KeyProximityInfo.Layout? = null

    private val file get() = File(dir, FILE_NAME)

    /** Written first and then renamed. Left behind when the process dies in between. */
    private val tempFile get() = File(dir, "$FILE_NAME.tmp")

    private fun load() {
        if (loaded) return
        loaded = true
        val text = runCatching { file.takeIf { it.isFile }?.readText() }.getOrNull() ?: return
        for (line in text.lineSequence()) {
            val tab = line.indexOf('\t')
            if (tab <= 0) continue
            val offsets = TouchOffsets.decode(line.substring(tab + 1))
            if (!offsets.isEmpty) models[line.substring(0, tab)] = offsets
        }
    }

    private fun save() {
        unsaved = 0
        val text = models.entries.joinToString("\n") { (signature, offsets) -> "$signature\t${offsets.encode()}" }
        runCatching {
            tempFile.writeText(text)
            if (!tempFile.renameTo(file)) {
                file.writeText(text)
                tempFile.delete()
            }
        }
    }

    /** [base] as this user's taps have shown its keys to be; [base] itself while nothing is known or the setting is off. */
    @Synchronized
    fun layoutFor(base: KeyProximityInfo.Layout): KeyProximityInfo.Layout {
        if (!isOn()) return base
        load()
        val offsets = models[base.signature()] ?: return base
        if (cachedBase === base && cachedVersion == offsets.version) cachedResult?.let { return it }
        return offsets.applyTo(base).also {
            cachedBase = base
            cachedVersion = offsets.version
            cachedResult = it
        }
    }

    /**
     * Counts the taps of [word], which passed [mayLearn] — unless it is not a word of the dictionary
     * ([isKnownWord]): then nobody knows which keys were meant. Reads and writes a file: not for the UI thread.
     */
    @Synchronized
    fun learn(base: KeyProximityInfo.Layout, word: String, points: FloatArray, isKnownWord: Boolean) {
        if (!isKnownWord || !isOn()) return
        load()
        val signature = base.signature()
        val offsets = models[signature] ?: TouchOffsets()
        if (!offsets.learn(base, word, points)) return
        models[signature] = offsets
        if (++unsaved >= SAVE_EVERY) save()
    }

    /** Forgets everything that was learned, in memory and on disk. */
    @Synchronized
    fun clear() {
        models.clear()
        loaded = true
        unsaved = 0
        cachedBase = null
        cachedResult = null
        runCatching { file.delete() }
        runCatching { tempFile.delete() }
    }

    companion object {
        /**
         * Whether a finished word may teach anything: every letter came from a key press, and the session is
         * not an incognito one. Asked when the word ends, before anything is handed to a coroutine.
         */
        fun mayLearn(wasTyped: Boolean, isIncognito: Boolean): Boolean = wasTyped && !isIncognito

        private const val FILE_NAME = "touch_offsets.txt"

        /** Words between two writes of the file. What is lost when the process dies before is that many words. */
        private const val SAVE_EVERY = 25
    }
}
