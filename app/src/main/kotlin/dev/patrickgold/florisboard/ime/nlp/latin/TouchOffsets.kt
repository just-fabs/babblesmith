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

import kotlin.math.sqrt

/**
 * Where this user's finger lands for each key, relative to the middle of the key.
 *
 * The touch decoder reads a tap as evidence for the keys near it and measures "near" from the middle of
 * each key. Nobody hits the middle: a right thumb reaching for `e` lands to the right of it and low, every
 * time. Measured from the middle that tap is weak evidence for `e` and some evidence for `r`; measured from
 * where this thumb lands for `e`, it is an `e`.
 *
 * Learned only from words that were typed and are words — the taps of a word the dictionary knows landed on
 * the keys that were meant. Taps that slid onto the neighbouring key never get here (the word they produced
 * is not a word), so what is learned falls short of the real offset rather than beyond it.
 *
 * Pure: no Android, no clock, no file. [PersonalTouch] keeps one of these per keyboard arrangement.
 */
internal class TouchOffsets {

    private class Stat(var n: Int, var x: Float, var y: Float)

    private val stats = HashMap<Int, Stat>()

    /** Counts up on every change, so a caller can tell a cached [applyTo] result is stale. */
    var version: Int = 0
        private set

    val isEmpty: Boolean get() = stats.isEmpty()

    /** How many taps were counted for the key with [code]. */
    fun samples(code: Int): Int = stats[code]?.n ?: 0

    /**
     * Counts the taps of [word], a word that was typed as it stands. [points] is `[x0, y0, x1, y1, …]` in
     * key widths, NaN for a letter picked from a long-press. Returns whether anything was counted.
     */
    fun learn(layout: KeyProximityInfo.Layout, word: String, points: FloatArray): Boolean {
        if (points.size != word.length * 2) return false
        var counted = false
        for (i in word.indices) {
            val x = points[i * 2]
            val y = points[i * 2 + 1]
            if (x.isNaN() || y.isNaN()) continue
            val index = layout.indexOf(word[i])
            if (index < 0) continue
            val dx = x - layout.xAt(index)
            val dy = y - layout.yAt(index)
            // Further out than a key reaches: the geometry is not the one the tap was made on.
            if (dx * dx + dy * dy > MAX_TAP_DISTANCE * MAX_TAP_DISTANCE) continue
            val stat = stats.getOrPut(layout.codeAt(index)) { Stat(0, 0f, 0f) }
            // A running mean over the last [WINDOW] taps: enough to be steady, short enough to follow a
            // user who changes hands or phones.
            if (stat.n < WINDOW) stat.n++
            stat.x += (dx - stat.x) / stat.n
            stat.y += (dy - stat.y) / stat.n
            counted = true
        }
        if (counted) version++
        return counted
    }

    /**
     * How far to move the key with [code], or null for a key without taps. Pulled towards zero while there
     * are few taps — three taps are not a habit — and never further than [MAX_SHIFT].
     */
    fun offsetOf(code: Int): FloatArray? {
        val stat = stats[code] ?: return null
        val trust = stat.n.toFloat() / (stat.n + PRIOR_TAPS)
        var x = stat.x * trust
        var y = stat.y * trust
        val length = sqrt(x * x + y * y)
        if (length > MAX_SHIFT) {
            x *= MAX_SHIFT / length
            y *= MAX_SHIFT / length
        }
        return floatArrayOf(x, y)
    }

    /** [layout] with its keys where this user's finger lands for them. */
    fun applyTo(layout: KeyProximityInfo.Layout): KeyProximityInfo.Layout =
        if (stats.isEmpty()) layout else layout.shifted(::offsetOf)

    /** `code:taps:x:y` per key, separated by `;`. */
    fun encode(): String = stats.entries.sortedBy { it.key }.joinToString(";") { (code, s) ->
        "$code:${s.n}:${s.x}:${s.y}"
    }

    companion object {
        /** Taps a key's mean is taken over. */
        const val WINDOW = 200

        /** With this many taps a key is moved by half of what was measured. */
        const val PRIOR_TAPS = 12f

        /** Key widths. Half a key is the next key's edge; a model that moves a key past it has gone wrong. */
        const val MAX_SHIFT = 0.4f

        const val MAX_TAP_DISTANCE = 1.0f

        /** Reads what [encode] wrote. Anything that is not a well-formed entry is left out. */
        fun decode(text: String): TouchOffsets {
            val out = TouchOffsets()
            for (entry in text.split(';')) {
                val parts = entry.split(':')
                if (parts.size != 4) continue
                val code = parts[0].toIntOrNull() ?: continue
                val n = parts[1].toIntOrNull()?.takeIf { it in 1..WINDOW } ?: continue
                val x = parts[2].toFloatOrNull()?.takeIf { it.isFinite() && it in -1f..1f } ?: continue
                val y = parts[3].toFloatOrNull()?.takeIf { it.isFinite() && it in -1f..1f } ?: continue
                out.stats[code] = Stat(n, x, y)
            }
            return out
        }
    }
}
