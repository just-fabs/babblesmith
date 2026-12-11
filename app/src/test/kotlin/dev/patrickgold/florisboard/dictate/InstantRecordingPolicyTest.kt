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

import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.core.view.inputmethod.EditorInfoCompat
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The instant recording must not start in password fields or in fields that asked for no learning. */
class InstantRecordingPolicyTest {
    private fun blocked(inputType: Int, imeOptions: Int = 0) =
        InstantRecordingPolicy.blockedForField(inputType, imeOptions)

    @Test
    fun `password fields are blocked`() {
        assertTrue(blocked(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertTrue(blocked(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
        assertTrue(blocked(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
        assertTrue(blocked(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
    }

    @Test
    fun `no personalized learning blocks any field`() {
        assertTrue(blocked(InputType.TYPE_CLASS_TEXT, EditorInfoCompat.IME_FLAG_NO_PERSONALIZED_LEARNING))
        assertTrue(
            blocked(
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_NORMAL,
                EditorInfo.IME_ACTION_SEND or EditorInfoCompat.IME_FLAG_NO_PERSONALIZED_LEARNING,
            )
        )
    }

    @Test
    fun `ordinary fields are not blocked`() {
        assertFalse(blocked(InputType.TYPE_CLASS_TEXT))
        assertFalse(blocked(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
        assertFalse(blocked(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE, EditorInfo.IME_ACTION_SEND))
        assertFalse(blocked(InputType.TYPE_CLASS_NUMBER))
    }
}
