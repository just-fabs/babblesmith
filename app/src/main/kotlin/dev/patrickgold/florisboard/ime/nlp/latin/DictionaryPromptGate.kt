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

/**
 * What the rejected-correction feature (E8) may do right now, decided from plain flags so it can be
 * tested without an editor or preferences.
 *
 * Two things hang off the same situation but not off the same switch:
 *  - [keepAsTyped]: a word the user already saw replaced and typed again by hand is left alone. This is
 *    part of E8 and does not depend on the "ask" switch.
 *  - [askQuestion]: the "add to dictionary?" question in the strip. This is what the switch controls.
 *
 * Incognito, fields without suggestions, password fields and a missing personal dictionary stop both.
 * A password field or a field that sets `TYPE_TEXT_FLAG_NO_SUGGESTIONS` is a block of its own, not
 * something [suggestionsWanted] may or may not happen to cover: the user's "ignore the app's block"
 * setting must not open the dictionary question there.
 */
data class DictionaryPromptGate(val keepAsTyped: Boolean, val askQuestion: Boolean) {
    companion object {
        fun of(
            askSwitchOn: Boolean,
            incognito: Boolean,
            suggestionsWanted: Boolean,
            userDictionaryAvailable: Boolean,
            passwordField: Boolean = false,
            noSuggestionsFlag: Boolean = false,
        ): DictionaryPromptGate {
            val allowed = !incognito && suggestionsWanted && userDictionaryAvailable &&
                !passwordField && !noSuggestionsFlag
            return DictionaryPromptGate(keepAsTyped = allowed, askQuestion = allowed && askSwitchOn)
        }
    }
}
