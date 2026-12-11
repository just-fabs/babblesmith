/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.dictionary

import dev.patrickgold.florisboard.ime.dictionary.LearnedWordWithdrawal.Decision
import dev.patrickgold.florisboard.ime.nlp.latin.WordLearningGate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * E8b: taking back the double count of a restored word once that word is being edited. The database code
 * only carries out what [LearnedWordWithdrawal.decide] says, so these cases are the decision (there is no
 * database test in this repo; the Room path is covered only through this function).
 */
class LearnedWordWithdrawalTest {
    private val w = WordLearningGate.REJECTION_WEIGHT

    @Test
    fun `a row that only holds the withdrawn count is deleted`() {
        assertEquals(Decision.Delete(unpromote = false), LearnedWordWithdrawal.decide(2, false, false, w))
    }

    @Test
    fun `earlier real sightings stay`() {
        assertEquals(Decision.Lower(1, unpromote = false), LearnedWordWithdrawal.decide(3, false, false, w))
    }

    @Test
    fun `a missing row is left alone`() {
        assertEquals(Decision.Nothing, LearnedWordWithdrawal.decide(null, false, false, w))
    }

    @Test
    fun `a count below the weight deletes rather than going negative`() {
        assertEquals(Decision.Delete(unpromote = false), LearnedWordWithdrawal.decide(1, false, false, w))
    }

    @Test
    fun `a promotion caused by exactly this count goes back with it`() {
        assertEquals(Decision.Lower(1, unpromote = true), LearnedWordWithdrawal.decide(3, true, true, w))
        assertEquals(Decision.Delete(unpromote = true), LearnedWordWithdrawal.decide(2, true, true, w))
    }

    @Test
    fun `a promoted row not caused by this count is never touched`() {
        // entered by hand, promoted earlier, or the dictionary entry was there already
        assertEquals(Decision.Nothing, LearnedWordWithdrawal.decide(5, true, false, w))
        assertEquals(Decision.Nothing, LearnedWordWithdrawal.decide(2, true, false, w))
    }

    @Test
    fun `nothing to take back`() {
        assertEquals(Decision.Nothing, LearnedWordWithdrawal.decide(3, false, false, 0))
    }

    @Test
    fun `lifted by the count only when the count without it was below the threshold`() {
        val promote = (1..20).first {
            WordLearningGate.stageOf(it.toDouble()) == WordLearningGate.Stage.PROMOTED
        }
        // crossing the line with this weight
        assertTrue(LearnedWordWithdrawal.liftedByCount(promote, 1))
        assertTrue(LearnedWordWithdrawal.liftedByCount(promote + w - 1, w))
        // already over it without this weight
        assertFalse(LearnedWordWithdrawal.liftedByCount(promote + w, w))
        // not over it at all
        assertFalse(LearnedWordWithdrawal.liftedByCount(promote - 1, 1))
    }
}
