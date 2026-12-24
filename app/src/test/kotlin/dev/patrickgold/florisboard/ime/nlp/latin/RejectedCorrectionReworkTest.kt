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

import dev.patrickgold.florisboard.ime.dictionary.LearnedWordWithdrawal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** E8b: the decisions behind the editor wiring ([RejectedCorrectionRework]) and the field flow built from them. */
class RejectedCorrectionReworkTest {
    private fun gate(incognito: Boolean = false, suggestions: Boolean = true,
                     userDict: Boolean = true, password: Boolean = false, noSuggestions: Boolean = false) =
        RejectedCorrectionGate.of(incognito, suggestions, userDict, password, noSuggestions)

    @Test
    fun `a selection is not watched`() {
        assertTrue(RejectedCorrectionRework.watchesBackspace(selectionMode = false))
        assertFalse(RejectedCorrectionRework.watchesBackspace(selectionMode = true))
    }

    @Test
    fun `the count goes back only for trigger A and the word that was counted`() {
        val a = RejectedCorrectionTracker.Reworking("YOKO", undoneCorrection = true)
        val b = RejectedCorrectionTracker.Reworking("YOKO", undoneCorrection = false)
        assertTrue(RejectedCorrectionRework.withdrawsCount(a, "YOKO"))
        assertFalse(RejectedCorrectionRework.withdrawsCount(b, "YOKO"), "trigger B stays counted")
        assertFalse(RejectedCorrectionRework.withdrawsCount(a, "YOKA"), "another word was counted")
        assertFalse(RejectedCorrectionRework.withdrawsCount(a, null), "nothing was counted")
        assertFalse(RejectedCorrectionRework.withdrawsCount(null, "YOKO"))
    }

    @Test
    fun `the reworked word is not corrected, and only while the gate allows`() {
        assertTrue(RejectedCorrectionRework.keepsAsTyped(reworked = true, retyped = false))
        assertTrue(RejectedCorrectionRework.keepsAsTyped(reworked = false, retyped = true))
        assertFalse(RejectedCorrectionRework.keepsAsTyped(reworked = false, retyped = false))
        assertTrue(RejectedCorrectionRework.leavesReworkedWordAlone(consumed = true, gate = gate()))
        assertFalse(RejectedCorrectionRework.leavesReworkedWordAlone(consumed = true, gate = gate(incognito = true)))
        assertFalse(RejectedCorrectionRework.leavesReworkedWordAlone(consumed = false, gate = gate()))
        val plan = EndOfWordPlan.of(
            keepAsTyped = RejectedCorrectionRework.keepsAsTyped(reworked = true, retyped = false),
            hasCorrection = true,
        )
        assertFalse(plan.correct)
        assertTrue(plan.learnNormally)
    }

    @Test
    fun `a promotion goes back only when this count caused it and this call created the entry`() {
        assertTrue(LearnedWordWithdrawal.promotedByThisCount(liftedByThisCount = true, insertedEntry = true))
        assertFalse(LearnedWordWithdrawal.promotedByThisCount(liftedByThisCount = true, insertedEntry = false), "entered by hand")
        assertFalse(LearnedWordWithdrawal.promotedByThisCount(liftedByThisCount = true, insertedEntry = null), "insert failed")
        assertFalse(LearnedWordWithdrawal.promotedByThisCount(liftedByThisCount = false, insertedEntry = true), "earlier promotion")
    }

    @Test
    fun `trailing word reads the whole word from fresh text`() {
        assertEquals("YOLO", RejectedCorrectionRework.trailingWord("Ich sage YOLO"))
        assertEquals("YOLO", RejectedCorrectionRework.trailingWord("YOLO"))
        assertEquals("don't", RejectedCorrectionRework.trailingWord("I don't"))
        assertEquals("a@b.de", RejectedCorrectionRework.trailingWord("mail a@b.de"))
        assertEquals("", RejectedCorrectionRework.trailingWord("Ich sage "))
        assertEquals("", RejectedCorrectionRework.trailingWord(""))
        assertEquals("LO", RejectedCorrectionRework.trailingWord("Ich sage YO LO"), "a space ends the word")
    }

    /** The whole field flow of the device test, without an editor: "YOKO␣", back, space, O, K, "LO", space. */
    @Test
    fun `YOKO to YOLO flow`() {
        val t = RejectedCorrectionTracker()
        val job = Any()
        val g = gate()
        t.onSilentCorrection("YOKO", "X")
        t.onCorrectionUndone("YOKO", job)
        assertNull(t.onDeletedIntoWord("Ich sage YOKO "))              // backspace 2: the space
        val r = t.onDeletedIntoWord("Ich sage YOKO")                   // backspace 3: into the word
        assertTrue(RejectedCorrectionRework.withdrawsCount(r, "YOKO"))
        assertNull(t.onDeletedIntoWord("Ich sage YOK"))                // backspace 4
        assertTrue(RejectedCorrectionRework.leavesReworkedWordAlone(t.consumeReworking("YOLO"), g)) // YOLO + space
    }
}
