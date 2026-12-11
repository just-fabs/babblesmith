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

class DictionaryPromptGateTest {
    private fun gate(
        switch: Boolean = true,
        incognito: Boolean = false,
        suggestions: Boolean = true,
        dictionary: Boolean = true,
        password: Boolean = false,
        noSuggestionsFlag: Boolean = false,
    ) = DictionaryPromptGate.of(switch, incognito, suggestions, dictionary, password, noSuggestionsFlag)

    @Test
    fun everythingOnKeepsAndAsks() {
        assertEquals(DictionaryPromptGate(keepAsTyped = true, askQuestion = true), gate())
    }

    @Test
    fun switchOffStillKeepsButDoesNotAsk() {
        assertEquals(DictionaryPromptGate(keepAsTyped = true, askQuestion = false), gate(switch = false))
    }

    @Test
    fun incognitoStopsBoth() {
        assertEquals(DictionaryPromptGate(false, false), gate(incognito = true))
        assertEquals(DictionaryPromptGate(false, false), gate(incognito = true, switch = false))
    }

    @Test
    fun suggestionsNotWantedStopsBoth() {
        assertEquals(DictionaryPromptGate(false, false), gate(suggestions = false))
    }

    @Test
    fun passwordFieldBlocksEverythingEvenWhenSuggestionsAreWanted() {
        assertEquals(DictionaryPromptGate(false, false), gate(password = true))
        assertEquals(DictionaryPromptGate(false, false), gate(password = true, switch = false))
    }

    @Test
    fun noSuggestionsFlagBlocksEverythingEvenWhenSuggestionsAreWanted() {
        assertEquals(DictionaryPromptGate(false, false), gate(noSuggestionsFlag = true, suggestions = true))
    }

    @Test
    fun missingUserDictionaryStopsBoth() {
        assertEquals(DictionaryPromptGate(false, false), gate(dictionary = false))
    }
}
