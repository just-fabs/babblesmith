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
        topKind: SlipKind = SlipKind.NEIGHBOUR_KEYS,
        hadCandidatesBefore: Boolean = false,
        distance1Empty: Boolean = false,
        strength: AutoCorrectStrength = balanced,
    ) = AutoCommitDecision.allowsSilentSwap(
        autoCorrectOn, slotClaimed, touchReadingPresent, topTouchCost, tapCount, leadFreq, topMargin,
        topKind, hadCandidatesBefore, distance1Empty, strength,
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
    fun withoutTapCostTheLeadOfTheAnswerDecides() {
        // A dropped letter: the beam spoke, but not about the cost. The lead decides, not whether the typed
        // word begins another one (`nich` begins `nicht`).
        val missing = SlipKind.LETTER_MISSING
        assertTrue(decision(topTouchCost = null, topKind = missing, topMargin = 0.85, hadCandidatesBefore = true))
        assertFalse(decision(topTouchCost = null, topKind = missing, topMargin = 0.8, hadCandidatesBefore = true))
        assertTrue(decision(topTouchCost = null, topKind = missing, topMargin = 1.0, hadCandidatesBefore = false))
        assertFalse(decision(topTouchCost = null, topKind = missing, topMargin = 0.5, hadCandidatesBefore = false))
        // Nothing weighed against the answer (no runner-up) and the typed word begins a real one: no evidence.
        assertFalse(decision(topTouchCost = null, topKind = missing, topMargin = Double.POSITIVE_INFINITY, hadCandidatesBefore = true))
        assertTrue(decision(topTouchCost = null, topKind = missing, topMargin = Double.POSITIVE_INFINITY, hadCandidatesBefore = false))
        // No touch reading at all: string reading only, the classic rule.
        assertTrue(decision(touchReadingPresent = false, topTouchCost = null))
        assertFalse(decision(touchReadingPresent = false, topTouchCost = null, distance1Empty = true))
        assertFalse(decision(touchReadingPresent = false, topTouchCost = null, hadCandidatesBefore = true))
    }

    private fun edit(kind: SlipKind, margin: Double, taps: Int = 5, hadCand: Boolean = true, s: AutoCorrectStrength = balanced) =
        AutoCommitGate.allowsEdit(kind, taps, margin, hadCand, s)

    @Test
    fun eachKindOfSlipNeedsItsOwnLeadAtBalanced() {
        assertTrue(edit(SlipKind.LETTER_MISSING, 0.85)); assertFalse(edit(SlipKind.LETTER_MISSING, 0.84))
        assertTrue(edit(SlipKind.LETTER_DOUBLED, 1.5)); assertFalse(edit(SlipKind.LETTER_DOUBLED, 1.49))
        assertTrue(edit(SlipKind.LETTERS_SWAPPED, 2.0)); assertFalse(edit(SlipKind.LETTERS_SWAPPED, 1.99))
        // Typed word begins nothing: a lead of one is enough for all three.
        for (k in listOf(SlipKind.LETTER_DOUBLED, SlipKind.LETTERS_SWAPPED)) {
            assertTrue(edit(k, 1.0, hadCand = false), "$k"); assertFalse(edit(k, 0.99, hadCand = false), "$k")
        }
        assertTrue(edit(SlipKind.LETTER_MISSING, 0.85, hadCand = false))
        // A doubled letter in a three-letter typo would leave a two-letter word.
        assertFalse(edit(SlipKind.LETTER_DOUBLED, 9.0, taps = 3, hadCand = false))
        // A neighbouring-key reading has a tap cost and is none of this gate's business.
        assertFalse(edit(SlipKind.NEIGHBOUR_KEYS, 99.0))
    }

    @Test
    fun editLevelsAreOrdered() {
        for (k in SlipKind.entries) for (had in listOf(false, true)) for (taps in 3..6) for (m in listOf(0.0, 0.5, 1.0, 1.5, 2.0, 3.0, Double.POSITIVE_INFINITY)) {
            val c = edit(k, m, taps, had, cautious); val b = edit(k, m, taps, had, balanced); val a = edit(k, m, taps, had, aggressive)
            assertTrue(!c || b, "cautious ⊆ balanced: $k/$taps/$m/$had"); assertTrue(!b || a, "balanced ⊆ aggressive: $k/$taps/$m/$had")
        }
        assertTrue(edit(SlipKind.LETTER_MISSING, 0.0, hadCand = false, s = aggressive), "AGGRESSIVE keeps the plain rule")
        assertFalse(edit(SlipKind.LETTER_MISSING, 1.9, hadCand = false, s = cautious))
        assertFalse(edit(SlipKind.LETTER_MISSING, 9.0, hadCand = true, s = cautious))
    }

    private fun eligible(
        swap: Boolean = true, lead: Boolean = true, personalEmpty: Boolean = true, freq: Int,
        taps: Int = 5, margin: Double? = 0.0, cost: Float? = 1.0f, kind: SlipKind = SlipKind.NEIGHBOUR_KEYS,
        s: AutoCorrectStrength = balanced,
    ) = AutoCommitDecision.isEligible(swap, lead, personalEmpty, freq, taps, margin, cost, kind, s)

    @Test
    fun onlyTheLeadCorrectionOfSufficientFrequencyWithNothingPersonalCarriesTheSwap() {
        assertTrue(eligible(freq = AutoCommitGate.MIN_FREQ))
        assertFalse(eligible(swap = false, freq = 255))
        assertFalse(eligible(lead = false, freq = 255))
        assertFalse(eligible(personalEmpty = false, freq = 255))
        assertFalse(eligible(freq = AutoCommitGate.MIN_FREQ - 1))
        assertEquals(170, AutoCommitGate.MIN_FREQ)
    }

    // --- The frequency floor by kind, length and lead (E13 Fix C) --------------------------------------

    private val swapped = SlipKind.LETTERS_SWAPPED
    private val tapKind = SlipKind.NEIGHBOUR_KEYS

    @Test
    fun aLongWordReadFromTheTapsWithAClearLeadMayBeRare() {
        assertEquals(128, AutoCommitGate.minFreq(11, 4.0, 1.0f, tapKind, balanced))
        assertEquals(128, AutoCommitGate.minFreq(14, inf, 0.2f, tapKind, balanced), "no runner-up at all")
        assertTrue(eligible(freq = 128, taps = 14, margin = 5.0))
        assertEquals(128, AutoCommitGate.minFreq(11, 4.0, 1.0f, tapKind, aggressive))
        assertEquals(170, AutoCommitGate.minFreq(14, inf, 1.57f, tapKind, balanced), "more than one neighbouring key")
    }

    @Test
    fun twoSwappedLettersNeedOnlyTheLength() {
        assertEquals(128, AutoCommitGate.minFreq(8, 0.5, null, swapped, balanced))
        assertEquals(170, AutoCommitGate.minFreq(7, 9.0, null, swapped, balanced))
        assertTrue(eligible(freq = 128, taps = 15, margin = 1.0, cost = null, kind = swapped))
    }

    @Test
    fun aDroppedOrDoubledLetterKeepsTheOldFloorHoweverLong() {
        for (kind in listOf(SlipKind.LETTER_MISSING, SlipKind.LETTER_DOUBLED)) {
            assertEquals(170, AutoCommitGate.minFreq(16, inf, null, kind, balanced), "$kind")
            assertFalse(eligible(freq = 169, taps = 16, margin = inf, cost = null, kind = kind), "$kind")
        }
    }

    @Test
    fun aShortWordAnUnclearLeadOrNoTouchReadingKeepsTheOldFloor() {
        assertEquals(170, AutoCommitGate.minFreq(10, 9.0, 1.0f, tapKind, balanced), "ten letters: not yet long")
        assertEquals(170, AutoCommitGate.minFreq(14, 3.9, 1.0f, tapKind, balanced), "a runner-up almost as good")
        assertEquals(170, AutoCommitGate.minFreq(3, inf, 1.0f, tapKind, balanced))
        assertEquals(170, AutoCommitGate.minFreq(14, null, null, swapped, balanced), "no touch reading: nothing weighed")
        assertFalse(eligible(freq = 169, taps = 5, margin = 9.0))
    }

    @Test
    fun cautiousKeepsTheOldFloorAndTheLevelsAreOrdered() {
        assertEquals(170, AutoCommitGate.minFreq(20, inf, 0.1f, tapKind, cautious))
        for (letters in 1..16) for (margin in listOf(null, 0.0, 1.0, 4.0, inf)) for (cost in listOf(null, 0.3f, 1.0f)) {
            for (kind in SlipKind.entries) {
                val c = AutoCommitGate.minFreq(letters, margin, cost, kind, cautious)
                val b = AutoCommitGate.minFreq(letters, margin, cost, kind, balanced)
                val a = AutoCommitGate.minFreq(letters, margin, cost, kind, aggressive)
                assertTrue(c >= b && b >= a, "CAUTIOUS $c ≥ BALANCED $b ≥ AGGRESSIVE $a at $letters/$margin/$cost/$kind")
            }
        }
    }

    @Test
    fun theRestorationTakesARareSpellingOnlyWhenItIsTheOnlyOneAndLong() {
        assertEquals(128, AutoCommitGate.minFreqForRestoration(14, onlyVariant = true))
        assertEquals(128, AutoCommitGate.minFreqForRestoration(7, onlyVariant = true))
        assertEquals(170, AutoCommitGate.minFreqForRestoration(6, onlyVariant = true), "fur → für is short")
        assertEquals(170, AutoCommitGate.minFreqForRestoration(14, onlyVariant = false), "two spellings compete")
    }
}
