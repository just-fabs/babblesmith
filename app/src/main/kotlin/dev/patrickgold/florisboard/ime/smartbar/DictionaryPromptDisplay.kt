/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.smartbar

import dev.patrickgold.florisboard.ime.text.key.KeyCode

/**
 * The decisions behind the "add to dictionary?" question in the strip (E8), kept free of Compose so
 * they run as plain unit tests.
 */
object DictionaryPromptDisplay {
    /** Taps on the two buttons are ignored for this long after the question appears (UX-Spec). */
    const val TAP_GUARD_MS = 300L

    /** How long the confirmation after "Add" stays in the strip. */
    const val CONFIRMATION_MS = 1500L

    /** Cross-fade between suggestions and question. */
    const val FADE_MS = 150

    /** Hard cap on the characters handed to the layout; the width-based ellipsis does the rest. */
    const val MAX_SHOWN_CHARS = 24

    /** The strip shows the question instead of the suggestions exactly when a question is standing. */
    fun showsQuestion(promptWord: String?): Boolean = !promptWord.isNullOrBlank()

    /**
     * The confirmation ends with the next key the user presses. Pure modifier keys do not count: a Shift
     * tap is the start of a letter, not the next thing typed.
     */
    fun keyEndsConfirmation(keyCode: Int): Boolean = keyCode !in MODIFIER_CODES

    private val MODIFIER_CODES = setOf(
        KeyCode.SHIFT, KeyCode.CAPS_LOCK, KeyCode.CTRL, KeyCode.CTRL_LOCK,
        KeyCode.ALT, KeyCode.ALT_LOCK, KeyCode.FN,
    )

    /** True once the tap guard has run out. */
    fun isTapArmed(shownAtMs: Long, nowMs: Long): Boolean = nowMs - shownAtMs >= TAP_GUARD_MS

    /**
     * Shortens a long word in the middle ("Kitaplatzv…verfahren"), because the start and the end are
     * what tells words apart. Counts code points, so a surrogate pair is never cut in half.
     */
    fun shortenMiddle(word: String, maxChars: Int = MAX_SHOWN_CHARS): String {
        val points = word.codePoints().toArray()
        if (points.size <= maxChars || maxChars < 3) return word
        val keep = maxChars - 1
        val head = (keep + 1) / 2
        val tail = keep - head
        return buildString {
            for (i in 0 until head) appendCodePoint(points[i])
            append('…')
            for (i in points.size - tail until points.size) appendCodePoint(points[i])
        }
    }
}
