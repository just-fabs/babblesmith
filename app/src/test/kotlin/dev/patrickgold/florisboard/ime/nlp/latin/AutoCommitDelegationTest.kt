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

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * `LatinLanguageProvider.suggest()` needs an Android context and cannot run on the JVM, so nothing here
 * can *call* it. What can be checked is that it still does nothing but hand its inputs to
 * [AutoCommitDecision] — the object [AutoCommitGateTest] and `GermanAutocorrectEvalTest` exercise. The
 * silent-swap rule used to sit inline in `suggest()`, where a change (or a bare `true`) would have passed
 * every test; this reads the source so that it cannot.
 */
class AutoCommitDelegationTest {

    private val source: String = listOf(
        File("src/main/kotlin/dev/patrickgold/florisboard/ime/nlp/latin/LatinLanguageProvider.kt"),
        File("app/src/main/kotlin/dev/patrickgold/florisboard/ime/nlp/latin/LatinLanguageProvider.kt"),
    ).first { it.isFile }.readText()

    private fun callOf(name: String): String {
        val start = source.indexOf("$name(")
        assertTrue(start >= 0, "suggest() must call $name")
        assertEquals(start, source.lastIndexOf("$name("), "$name must be called exactly once")
        var depth = 0
        var i = start + name.length
        val begin = i
        while (i < source.length) {
            when (source[i]) {
                '(' -> depth++
                ')' -> if (--depth == 0) return source.substring(begin, i + 1)
            }
            i++
        }
        error("unbalanced call of $name")
    }

    @Test
    fun theSilentSwapRuleIsTheSharedOneFedWithTheRealInputs() {
        val call = callOf("AutoCommitDecision.allowsSilentSwap")
        for (argument in listOf(
            "autoCorrectOn = autoCorrectOn",
            "slotClaimed = slotClaimed",
            "touchReadingPresent = touchCorrections != null",
            "topTouchCost = topTouchCost",
            "tapCount = word.length",
            "hadCandidatesBefore = hadCandidatesBefore",
            "distance1Empty = distance1Empty",
            "strength = autoCorrectStrength",
        )) assertTrue(call.contains(argument), "allowsSilentSwap must be given `$argument`:\n$call")
        assertTrue(source.contains("val autoCorrectStrength = prefs.correction.autoCorrectStrength.get()"), "the level is the user's")
        assertTrue(call.contains("topMargin = touchCorrections?.topMargin"), "the margin comes from the touch reading")
        assertTrue(call.contains("topKind = touchCorrections?.topKind"), "the kind of slip comes from the touch reading")
        assertTrue(call.contains("leadFreq ="), "the frequency of the lead correction is passed")
        assertTrue(source.contains("val allowAutoCommit = AutoCommitDecision.allowsSilentSwap("), "allowAutoCommit is that call, nothing else")
    }

    @Test
    fun theEligibilityOfACorrectionIsTheSharedOneToo() {
        val call = callOf("AutoCommitDecision.isEligible")
        for (argument in listOf(
            "allowSilentSwap = allowAutoCommit",
            "isLeadCorrection = correction == lead",
            "personalFixesEmpty = personalFixes.isEmpty()",
            "freq = freq",
            "tapCount = word.length",
            "margin = touchCorrections?.topMargin",
            "topTouchCost = topTouchCost",
            "topKind = touchCorrections?.topKind",
            "strength = autoCorrectStrength",
        )) assertTrue(call.contains(argument), "isEligible must be given `$argument`:\n$call")
    }

    @Test
    fun suggestKeepsNoCopyOfTheRule() {
        assertFalse(source.contains("AutoCommitGate.allows("), "the gate is asked through AutoCommitDecision only")
        assertFalse(
            Regex("""allowAutoCommit\s*&&\s*correction\s*==\s*lead""").containsMatchIn(source),
            "no inline `allowAutoCommit && correction == lead …` eligibility",
        )
    }

    // R17-S1: the data path into the shared rule. The evaluation harness rebuilds these four hand-overs
    // itself, so a wrong one in suggest() would pass every other test. Source checks, on purpose.

    @Test
    fun theLeadFrequencyIsThatOfTheFirstCorrectionLookedUpInTheIndex() {
        val call = callOf("AutoCommitDecision.allowsSilentSwap")
        assertTrue(
            call.contains("leadFreq = corrections.firstOrNull()?.let { index.freq[index.fold(it)] } ?: 0"),
            "leadFreq must be the dictionary frequency of the first correction, not a constant:\n$call",
        )
    }

    @Test
    fun theUmlautBranchAsksTheSharedFrequencyFloorWithWordLengthAndSingleSpelling() {
        assertTrue(
            source.contains("AutoCommitGate.minFreqForRestoration(word.length, ranked.size == 1)"),
            "the umlaut branch must ask minFreqForRestoration(word.length, ranked.size == 1)",
        )
        assertEquals(
            1, Regex("""minFreqForRestoration\(""").findAll(source).count(),
            "minFreqForRestoration is asked in one place only",
        )
    }

    @Test
    fun theTouchReadingKeepsItsMarginAndKindOnTheWayToTheDecision() {
        val start = source.indexOf("CorrectionReaders.TouchReading(")
        assertTrue(start >= 0, "touchCorrectionsFor must build a TouchReading")
        assertEquals(start, source.lastIndexOf("CorrectionReaders.TouchReading("), "built in one place only")
        val end = source.indexOf("\n        )", start)
        val block = source.substring(start, end)
        assertTrue(block.contains("topMargin = reading.topMargin,"), "the margin is the reader's:\n$block")
        assertTrue(block.contains("topKind = reading.topKind,"), "the kind of slip is the reader's:\n$block")
        assertTrue(block.contains("topCost = reading.topCost,"), "the cost is the reader's:\n$block")
    }

    @Test
    fun theEligibilityCallIsNotCombinedWithAnythingAfterItsClosingBracket() {
        val call = callOf("AutoCommitDecision.isEligible")
        val after = source.substring(source.indexOf(call) + call.length)
        assertTrue(
            Regex("""^,\s*sourceProvider = this""").containsMatchIn(after),
            "isEligible(...) must be followed directly by `, sourceProvider`, not by `|| …`:\n${after.take(80)}",
        )
    }

    // R17b-S1: the other side of the checked text. A term in front of the call (`freq >= 250 || …`,
    // `true || …`) or behind the floor (`… || f >= 128`) would make a candidate eligible on its own.

    @Test
    fun theEligibilityCallIsNotCombinedWithAnythingBeforeIt() {
        assertTrue(
            source.contains("isEligibleForAutoCommit = AutoCommitDecision.isEligible("),
            "isEligibleForAutoCommit must be the isEligible(...) call itself, nothing in front of it",
        )
    }

    @Test
    fun theUmlautFloorIsNotCombinedWithAnythingAfterIt() {
        val floor = "f >= AutoCommitGate.minFreqForRestoration(word.length, ranked.size == 1)"
        val start = source.indexOf(floor)
        assertTrue(start >= 0, "the umlaut branch must ask the shared floor")
        val after = source.substring(start + floor.length)
        assertTrue(
            Regex("""^,\s*sourceProvider = this""").containsMatchIn(after),
            "the floor must be followed directly by `, sourceProvider`, not by `|| …`:\n${after.take(80)}",
        )
    }
}
