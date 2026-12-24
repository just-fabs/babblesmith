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

import kotlin.test.Test
import kotlin.test.assertEquals

class RejectedCorrectionGateTest {
    private fun gate(
        incognito: Boolean = false,
        suggestions: Boolean = true,
        dictionary: Boolean = true,
        password: Boolean = false,
        noSuggestionsFlag: Boolean = false,
    ) = RejectedCorrectionGate.of(incognito, suggestions, dictionary, password, noSuggestionsFlag)

    @Test
    fun everythingOnKeeps() {
        assertEquals(RejectedCorrectionGate(keepAsTyped = true), gate())
    }

    @Test
    fun incognitoStopsIt() {
        assertEquals(RejectedCorrectionGate(false), gate(incognito = true))
    }

    @Test
    fun suggestionsNotWantedStopsIt() {
        assertEquals(RejectedCorrectionGate(false), gate(suggestions = false))
    }

    @Test
    fun passwordFieldBlocksEverythingEvenWhenSuggestionsAreWanted() {
        assertEquals(RejectedCorrectionGate(false), gate(password = true))
    }

    @Test
    fun noSuggestionsFlagBlocksEverythingEvenWhenSuggestionsAreWanted() {
        assertEquals(RejectedCorrectionGate(false), gate(noSuggestionsFlag = true, suggestions = true))
    }

    @Test
    fun missingUserDictionaryStopsIt() {
        assertEquals(RejectedCorrectionGate(false), gate(dictionary = false))
    }
}
