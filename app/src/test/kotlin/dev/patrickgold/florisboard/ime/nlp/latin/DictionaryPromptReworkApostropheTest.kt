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

class DictionaryPromptReworkApostropheTest {
    // Rot, wenn der typografische Apostroph ein Wort zerschneidet ("don’t" ergäbe "t").
    @Test
    fun `R8-K4 the typographic apostrophe is part of the word like the straight one`() {
        assertEquals("don't", DictionaryPromptRework.trailingWord("Ich sage don't"))
        assertEquals("don\u2019t", DictionaryPromptRework.trailingWord("Ich sage don\u2019t"))
        assertEquals("l\u2019amour", DictionaryPromptRework.trailingWord("C\u2019est l\u2019amour"))
    }

    // Rot, wenn ein Apostroph am Wortanfang oder allein mitgenommen wird.
    @Test
    fun `R8-K4 a lone typographic apostrophe is no part of the word`() {
        assertEquals("", DictionaryPromptRework.trailingWord("Ich sage \u2019"))
        assertEquals("hallo", DictionaryPromptRework.trailingWord("\u2019hallo"))
    }
}
