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
import kotlin.test.assertTrue

/**
 * Misspellings the shipped `de.json` must not hold. Hunspell takes them for compounds (wieder + Rum), so
 * they came in when the list was extended, and a listed misspelling is neither underlined nor corrected
 * (`tools/glide-dict/generate.py`, `near_miss_compounds`).
 */
class GermanMisspellingsTest {
    private val dict = GermanEvalDict(EvalKeyboard.readDict("de.json"))

    @Test
    fun `common misspellings are not words`() {
        val listed = listOf(
            "wiederrum", "wiederspiegeln", "wiedersprechen", "wiederlegen", "ersteinmal", "einkaufzentrum",
            "weihachten", "unterstutzen", "nachtmittag", "buchalter", "strohalm", "rücksichtlos", "überaschen",
            "beispielweise", "schadenbegrenzung", "vorraus", "garnicht", "vieleicht",
        ).filter { it in dict.freq }
        assertEquals(emptyList(), listed)
    }

    @Test
    fun `their neighbours that are real words stay`() {
        val missing = listOf("wiederum", "Jahreswende", "Backöfen", "Überfahrten", "Stadtbahn", "Lebenslage")
            .filter { it.lowercase() !in dict.freq }
        assertEquals(emptyList(), missing)
    }

    @Test
    fun `the right word is offered for them again`() {
        for ((typed, meant) in listOf("wiederrum" to "wiederum", "wiederspiegeln" to "widerspiegeln", "unterstutzen" to "unterstützen")) {
            val p = GermanEvalDecision.decide(typed, GermanEvalKeyboard.tapsFor(typed), dict)
            assertTrue(p.offered.any { it.equals(meant, ignoreCase = true) }, "$typed: offered ${p.offered.take(5)}")
        }
    }
}
