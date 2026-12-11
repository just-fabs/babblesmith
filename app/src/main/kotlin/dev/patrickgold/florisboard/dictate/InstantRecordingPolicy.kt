/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate

import dev.patrickgold.florisboard.ime.editor.ImeOptions
import dev.patrickgold.florisboard.ime.editor.InputAttributes

/**
 * Fields in which the instant recording must never start by itself (Babblesmith, E4): the audio goes to the
 * dictation provider, and what is dictated into a password or a field that asked for no personalized
 * learning is not meant to leave the phone.
 */
object InstantRecordingPolicy {

    /** True for text, visible-text, web and number password fields, and for IME_FLAG_NO_PERSONALIZED_LEARNING. */
    fun blockedForField(inputType: Int, imeOptions: Int): Boolean {
        val attributes = InputAttributes.wrap(inputType)
        val isPassword = when (attributes.type) {
            InputAttributes.Type.TEXT, InputAttributes.Type.NUMBER -> attributes.variation in PASSWORD_VARIATIONS
            else -> false
        }
        return isPassword || ImeOptions.wrap(imeOptions).flagNoPersonalizedLearning
    }

    private val PASSWORD_VARIATIONS = setOf(
        InputAttributes.Variation.PASSWORD,
        InputAttributes.Variation.VISIBLE_PASSWORD,
        InputAttributes.Variation.WEB_PASSWORD,
    )
}
