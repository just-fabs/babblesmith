/*
 * Copyright (C) 2026 DevEmperor (Dictate)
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
 * Incognito, fields without suggestions and a missing personal dictionary stop both.
 */
data class DictionaryPromptGate(val keepAsTyped: Boolean, val askQuestion: Boolean) {
    companion object {
        fun of(
            askSwitchOn: Boolean,
            incognito: Boolean,
            suggestionsWanted: Boolean,
            userDictionaryAvailable: Boolean,
        ): DictionaryPromptGate {
            val allowed = !incognito && suggestionsWanted && userDictionaryAvailable
            return DictionaryPromptGate(keepAsTyped = allowed, askQuestion = allowed && askSwitchOn)
        }
    }
}
