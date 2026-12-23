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

import android.content.Context
import java.io.File

/**
 * The [TouchOffsets] of this device's user, one per keyboard arrangement ([KeyProximityInfo.Layout
 * .signature]): portrait and landscape are different hands on the same letters.
 *
 * Holds positions relative to keys and counts, nothing that was typed. Kept in one small file in the
 * app's private storage and never leaves the device; switching the setting off deletes it ([clear]).
 *
 * Only the autocorrect reads it. Which letter a tap produces is still decided by the key the finger is on.
 */
object PersonalTouch {

    private const val FILE_NAME = "touch_offsets.txt"

    /** Words between two writes of the file. What is lost when the process dies before is that many words. */
    private const val SAVE_EVERY = 25

    private val models = HashMap<String, TouchOffsets>()
    private var loaded = false
    private var unsaved = 0

    // The last layout handed out, so a decode per keystroke does not rebuild it.
    private var cachedBase: KeyProximityInfo.Layout? = null
    private var cachedVersion = -1
    private var cachedResult: KeyProximityInfo.Layout? = null

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    private fun load(context: Context) {
        if (loaded) return
        loaded = true
        val text = runCatching { file(context).takeIf { it.isFile }?.readText() }.getOrNull() ?: return
        for (line in text.lineSequence()) {
            val tab = line.indexOf('\t')
            if (tab <= 0) continue
            val offsets = TouchOffsets.decode(line.substring(tab + 1))
            if (!offsets.isEmpty) models[line.substring(0, tab)] = offsets
        }
    }

    private fun save(context: Context) {
        unsaved = 0
        val text = models.entries.joinToString("\n") { (signature, offsets) -> "$signature\t${offsets.encode()}" }
        runCatching {
            val target = file(context)
            val temp = File(target.parentFile, "$FILE_NAME.tmp")
            temp.writeText(text)
            if (!temp.renameTo(target)) {
                target.writeText(text)
                temp.delete()
            }
        }
    }

    /** [base] as this user's taps have shown its keys to be; [base] itself while nothing is known. */
    @Synchronized
    fun layoutFor(context: Context, base: KeyProximityInfo.Layout): KeyProximityInfo.Layout {
        load(context)
        val offsets = models[base.signature()] ?: return base
        if (cachedBase === base && cachedVersion == offsets.version) cachedResult?.let { return it }
        return offsets.applyTo(base).also {
            cachedBase = base
            cachedVersion = offsets.version
            cachedResult = it
        }
    }

    /** Counts the taps of [word], which was typed as it stands and is a word. Reads and writes a file: not for the UI thread. */
    @Synchronized
    fun learn(context: Context, base: KeyProximityInfo.Layout, word: String, points: FloatArray) {
        load(context)
        val signature = base.signature()
        val offsets = models[signature] ?: TouchOffsets()
        if (!offsets.learn(base, word, points)) return
        models[signature] = offsets
        if (++unsaved >= SAVE_EVERY) save(context)
    }

    /** Forgets everything that was learned, in memory and on disk. */
    @Synchronized
    fun clear(context: Context) {
        models.clear()
        loaded = true
        unsaved = 0
        cachedBase = null
        cachedResult = null
        runCatching { file(context).delete() }
    }
}
