/*
 * Copyright (C) 2026 just-fabs (Babblesmith), based on Dictate by DevEmperor
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.overlay

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WholeFieldSelectionTest {
    private val text = "Hello world"

    @Test fun `whole selection is confirmed`() = assertEquals(text, confirmedWholeField(text, text, 0, text.length))

    @Test fun `reversed whole selection is confirmed`() = assertEquals(text, confirmedWholeField(text, text, text.length, 0))

    @Test fun `partial selection stays refused`() {
        assertNull(confirmedWholeField(text, text, 0, 5))
        assertNull(confirmedWholeField(text, text, 3, text.length))
    }

    @Test fun `bare cursor is refused`() {
        assertNull(confirmedWholeField(text, text, 4, 4))
        assertNull(confirmedWholeField(text, text, -1, -1))
    }

    @Test fun `changed text is refused`() = assertNull(confirmedWholeField(text, "Hello", 0, 5))

    @Test fun `unreadable read-back is refused`() = assertNull(confirmedWholeField(text, null, 0, text.length))

    @Test fun `empty field is refused`() {
        assertNull(confirmedWholeField("", "", 0, 0))
        assertNull(confirmedWholeField("  \n", "  \n", 0, 3))
    }
}
