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
 * E13 Fix C: a long word one slip away from exactly one dictionary word is swapped in even when that word
 * is rare. The silent swap used to need a correction at least 170 frequent ([AutoCommitGate.MIN_FREQ]);
 * `zurückgebracht` (167), `Enttäuschung` (168) and `Flüssigkeit` (168) lie just under it, as do 91 % of
 * all dictionary words, so `zuruckgebracht` stayed as typed although it had one reading.
 *
 * Fixed cases through the shipping readers and [AutoCommitDecision] on the shipped `de.json`, at the default
 * level. Each is a word below 170 (asserted, so a dictionary update cannot turn the test into a no-op).
 */
class GermanRareTargetTest {

    private val dict = GermanEvalDict(EvalKeyboard.readDict("de.json"))

    private fun check(typed: String, meant: String) {
        val freq = dict.freq[meant.lowercase()] ?: error("$meant is not in de.json")
        assertTrue(freq < AutoCommitGate.MIN_FREQ, "$meant ($freq) must be rarer than MIN_FREQ for this to test anything")
        val p = GermanEvalDecision.decide(typed, GermanEvalKeyboard.tapsFor(typed.lowercase()), dict)
        val state = "$typed → $meant (freq $freq): lead=${p.top} margin=${p.topMargin} cost=${p.topTouchCost} " +
            "route=${p.route} offered=${p.offered.take(3)} committed=${p.committed(AutoCorrectStrength.BALANCED)}"
        assertEquals(meant, p.committed(AutoCorrectStrength.BALANCED), "silent swap: $state")
    }

    // Umlaut typed without the dots.
    @Test fun zuruckgebrachtIsZurueckgebracht() = check("zuruckgebracht", "zurückgebracht")
    @Test fun enttauschungIsEnttaeuschung() = check("Enttauschung", "Enttäuschung")
    @Test fun flussigkeitIsFluessigkeit() = check("Flussigkeit", "Flüssigkeit")

    // Two letters swapped in a long word: `unterschiedlich` is 163, `Wahrscheinlichkeit` 166.
    @Test fun unterschiedlihcIsUnterschiedlich() = check("unterschiedlihc", "unterschiedlich")
    @Test fun wahrscheinlichkiet() = check("Wahrscheinlichkiet", "Wahrscheinlichkeit")
}
