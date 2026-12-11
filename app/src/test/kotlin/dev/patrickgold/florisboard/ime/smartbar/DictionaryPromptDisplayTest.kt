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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DictionaryPromptDisplayTest {
    @Test
    fun questionStandingReplacesSuggestions() {
        assertTrue(DictionaryPromptDisplay.showsQuestion("Büdchen"))
    }

    @Test
    fun noQuestionKeepsSuggestions() {
        assertFalse(DictionaryPromptDisplay.showsQuestion(null))
        assertFalse(DictionaryPromptDisplay.showsQuestion(""))
        assertFalse(DictionaryPromptDisplay.showsQuestion("  "))
    }

    @Test
    fun shortWordIsUntouched() {
        assertEquals("Büdchen", DictionaryPromptDisplay.shortenMiddle("Büdchen"))
        val exact = "a".repeat(DictionaryPromptDisplay.MAX_SHOWN_CHARS)
        assertEquals(exact, DictionaryPromptDisplay.shortenMiddle(exact))
    }

    @Test
    fun longWordLosesItsMiddle() {
        val word = "Kitaplatzvergabeverfahrensordnung"
        val shown = DictionaryPromptDisplay.shortenMiddle(word, 12)
        assertEquals(12, shown.length)
        assertTrue(shown.startsWith("Kitapl"))
        assertTrue(shown.endsWith("ordnung".takeLast(5)))
        assertTrue('…' in shown)
    }

    @Test
    fun surrogatePairsAreNotSplit() {
        val word = "😀".repeat(30)
        val shown = DictionaryPromptDisplay.shortenMiddle(word, 10)
        assertEquals(10, shown.codePointCount(0, shown.length))
        // Every kept piece is a whole emoji or the ellipsis, never a lone surrogate half.
        assertTrue(shown.codePoints().toArray().all { it == '…'.code || it == "😀".codePointAt(0) })
    }

    @Test
    fun tapGuardHoldsFor300Ms() {
        assertFalse(DictionaryPromptDisplay.isTapArmed(shownAtMs = 1000, nowMs = 1299))
        assertTrue(DictionaryPromptDisplay.isTapArmed(shownAtMs = 1000, nowMs = 1300))
    }

    @Test
    fun confirmationEndsWithTheNextLetterDigitOrEditKey() {
        for (code in listOf('a'.code, 'Z'.code, '1'.code, ' '.code, KeyCode.DELETE, KeyCode.ENTER)) {
            assertTrue(DictionaryPromptDisplay.keyEndsConfirmation(code), "code $code")
        }
    }

    @Test
    fun confirmationSurvivesAPureModifierKey() {
        for (code in listOf(KeyCode.SHIFT, KeyCode.CAPS_LOCK, KeyCode.CTRL, KeyCode.ALT, KeyCode.FN)) {
            assertFalse(DictionaryPromptDisplay.keyEndsConfirmation(code), "code $code")
        }
    }
}
