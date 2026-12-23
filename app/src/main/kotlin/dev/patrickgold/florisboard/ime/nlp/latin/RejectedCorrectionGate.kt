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
 *  - [keepAsTyped]: a word the user already saw replaced and typed again by hand is left alone, and a
 *    correction that was taken back is remembered so that editing the restored word is noticed.
 *
 * Incognito, fields without suggestions, password fields and a missing personal dictionary stop it.
 * A password field or a field that sets `TYPE_TEXT_FLAG_NO_SUGGESTIONS` is a block of its own, not
 * something [suggestionsWanted] may or may not happen to cover: the user's "ignore the app's block"
 * setting must not remember typed words there.
 */
data class RejectedCorrectionGate(val keepAsTyped: Boolean) {
    companion object {
        fun of(
            incognito: Boolean,
            suggestionsWanted: Boolean,
            userDictionaryAvailable: Boolean,
            passwordField: Boolean = false,
            noSuggestionsFlag: Boolean = false,
        ): RejectedCorrectionGate {
            val allowed = !incognito && suggestionsWanted && userDictionaryAvailable &&
                !passwordField && !noSuggestionsFlag
            return RejectedCorrectionGate(keepAsTyped = allowed)
        }
    }
}
