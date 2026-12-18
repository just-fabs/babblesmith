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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The exact answers of [AutoCommitGate.allows] and [AutoCommitDecision] — the statistics are
 * `GermanAutocorrectEvalTest` and `AutocorrectEvalTest`.
 */
class AutoCommitGateTest {

    private val cautious = AutoCorrectStrength.CAUTIOUS
    private val balanced = AutoCorrectStrength.BALANCED
    private val aggressive = AutoCorrectStrength.AGGRESSIVE
    private val inf = Double.POSITIVE_INFINITY

    @Test
    fun aCommonThreeLetterWordWithOneNeighbourKeyIsFixedAtBalancedOnly() {
        // "ixh" for "ich": cost 1.0 over three letters — the per-letter budget alone (0.9) refused this.
        assertFalse(AutoCommitGate.allows(1.0f, 3, 255, 3.0, cautious))
        assertTrue(AutoCommitGate.allows(1.0f, 3, 255, 3.0, balanced))
        assertTrue(AutoCommitGate.allows(1.0f, 3, 255, 3.0, aggressive))
    }

    @Test
    fun aRarerCorrectionOrAnAmbiguousOneIsNotSwappedAtBalanced() {
        assertFalse(AutoCommitGate.allows(1.0f, 3, 189, 3.0, balanced), "below the frequency the tiers need")
        assertFalse(AutoCommitGate.allows(1.0f, 3, 255, 0.4, balanced), "a runner-up almost as good")
        assertFalse(AutoCommitGate.allows(1.0f, 4, 255, 1.9, balanced), "four letters ask for a clearer lead")
        assertTrue(AutoCommitGate.allows(1.0f, 4, 255, 2.0, balanced))
        assertTrue(AutoCommitGate.allows(1.0f, 3, 189, 3.0, aggressive), "the loose level only counts the cost")
    }

    @Test
    fun twoNeighbourKeysNeedFourLettersAFrequentWordAndAClearLead() {
        assertTrue(AutoCommitGate.allows(2.3225f, 5, 220, 5.0, balanced))
        assertFalse(AutoCommitGate.allows(2.3225f, 5, 220, 2.9, balanced), "lead below 3")
        assertFalse(AutoCommitGate.allows(2.3225f, 5, 180, 5.0, balanced), "frequency below the tiers")
        assertFalse(AutoCommitGate.allows(2.0f, 3, 255, inf, balanced), "two slips in three letters is most of the word")
        assertFalse(AutoCommitGate.allows(2.8f, 5, 255, inf, balanced), "more than two neighbour keys")
        assertTrue(AutoCommitGate.allows(2.3225f, 5, 220, inf, balanced), "no runner-up at all")
    }

    @Test
    fun thePerLetterBudgetAtBalancedNowAsksForALead() {
        // Before E13 this was swapped (1.0 ≤ 0.3 × 6) whatever the runner-up looked like; it is what broke
        // correctly typed words the English dictionary does not hold.
        assertFalse(AutoCommitGate.allows(1.0f, 6, 180, 1.0, balanced))
        assertTrue(AutoCommitGate.allows(1.0f, 6, 180, 4.0, balanced))
        assertTrue(AutoCommitGate.allows(0.5f, 6, 180, 0.0, balanced), "a tap nearly on the key is cheap enough")
    }

    @Test
    fun cautiousIsUnchanged() {
        assertTrue(AutoCommitGate.allows(0.39f, 4, 128, 0.0, cautious))
        assertFalse(AutoCommitGate.allows(0.41f, 4, 255, inf, cautious))
        assertFalse(AutoCommitGate.allows(1.0f, 3, 255, inf, cautious))
    }

    @Test
    fun noTapsNoSwap() {
        for (s in AutoCorrectStrength.entries) assertFalse(AutoCommitGate.allows(0f, 0, 255, inf, s))
    }

    @Test
    fun everyLevelAdmitsEverythingTheStricterOneDoes() {
        for (cost in listOf(0f, 0.2f, 0.4f, 0.9f, 1.0f, 1.32f, 1.6f, 2.0f, 2.64f, 3.1f, 5f)) {
            for (taps in 1..10) for (freq in listOf(128, 170, 190, 220, 255)) for (margin in listOf(0.0, 0.5, 2.0, 3.0, 4.0, inf)) {
                val c = AutoCommitGate.allows(cost, taps, freq, margin, cautious)
                val b = AutoCommitGate.allows(cost, taps, freq, margin, balanced)
                val a = AutoCommitGate.allows(cost, taps, freq, margin, aggressive)
                assertTrue(!c || b, "cautious ⊆ balanced: $cost/$taps/$freq/$margin")
                assertTrue(!b || a, "balanced ⊆ aggressive: $cost/$taps/$freq/$margin")
            }
        }
    }

    // --- AutoCommitDecision --------------------------------------------------------------------------

    private fun decision(
        autoCorrectOn: Boolean = true,
        slotClaimed: Boolean = false,
        touchReadingPresent: Boolean = true,
        topTouchCost: Float? = 1.0f,
        tapCount: Int = 3,
        leadFreq: Int = 255,
        topMargin: Double = 3.0,
        hadCandidatesBefore: Boolean = false,
        distance1Empty: Boolean = false,
        strength: AutoCorrectStrength = balanced,
    ) = AutoCommitDecision.allowsSilentSwap(
        autoCorrectOn, slotClaimed, touchReadingPresent, topTouchCost, tapCount, leadFreq, topMargin,
        hadCandidatesBefore, distance1Empty, strength,
    )

    @Test
    fun theSwitchAndAnAlreadyClaimedSlotComeFirst() {
        assertTrue(decision())
        assertFalse(decision(autoCorrectOn = false))
        assertFalse(decision(slotClaimed = true))
    }

    @Test
    fun withTapCostTheGateDecidesAndHadCandidatesBeforeDoesNotMatter() {
        assertTrue(decision(hadCandidatesBefore = true))
        assertFalse(decision(topTouchCost = 3.0f))
    }

    @Test
    fun withoutTapCostTheClassicRulesApply() {
        // A dropped or doubled letter: the beam spoke, but not about the cost.
        assertTrue(decision(topTouchCost = null, hadCandidatesBefore = false))
        assertFalse(decision(topTouchCost = null, hadCandidatesBefore = true))
        // No touch reading at all: string reading only.
        assertTrue(decision(touchReadingPresent = false, topTouchCost = null))
        assertFalse(decision(touchReadingPresent = false, topTouchCost = null, distance1Empty = true))
        assertFalse(decision(touchReadingPresent = false, topTouchCost = null, hadCandidatesBefore = true))
    }

    @Test
    fun onlyTheLeadCorrectionOfSufficientFrequencyWithNothingPersonalCarriesTheSwap() {
        assertTrue(AutoCommitDecision.isEligible(true, true, true, AutoCommitGate.MIN_FREQ))
        assertFalse(AutoCommitDecision.isEligible(false, true, true, 255))
        assertFalse(AutoCommitDecision.isEligible(true, false, true, 255))
        assertFalse(AutoCommitDecision.isEligible(true, true, false, 255))
        assertFalse(AutoCommitDecision.isEligible(true, true, true, AutoCommitGate.MIN_FREQ - 1))
        assertEquals(170, AutoCommitGate.MIN_FREQ)
    }
}
