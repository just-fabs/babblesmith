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

/** E8b: the decisions behind the editor wiring ([DictionaryPromptRework]) and the field flow built from them. */
class DictionaryPromptReworkTest {
    private fun gate(switchOn: Boolean = true, incognito: Boolean = false, suggestions: Boolean = true,
                     userDict: Boolean = true, password: Boolean = false, noSuggestions: Boolean = false) =
        DictionaryPromptGate.of(switchOn, incognito, suggestions, userDict, password, noSuggestions)

    @Test
    fun `switch on remembers and asks`() {
        assertEquals(DictionaryPromptRework.UndoPlan(remember = true, ask = true), DictionaryPromptRework.undoPlan(gate()))
    }

    @Test
    fun `switch off still remembers the word but asks nothing`() {
        assertEquals(DictionaryPromptRework.UndoPlan(remember = true, ask = false), DictionaryPromptRework.undoPlan(gate(switchOn = false)))
    }

    @Test
    fun `incognito, password field, no suggestions and no user dictionary remember nothing`() {
        val none = DictionaryPromptRework.UndoPlan(remember = false, ask = false)
        assertEquals(none, DictionaryPromptRework.undoPlan(gate(incognito = true)))
        assertEquals(none, DictionaryPromptRework.undoPlan(gate(password = true)))
        assertEquals(none, DictionaryPromptRework.undoPlan(gate(noSuggestions = true)))
        assertEquals(none, DictionaryPromptRework.undoPlan(gate(suggestions = false)))
        assertEquals(none, DictionaryPromptRework.undoPlan(gate(userDict = false)))
    }

    @Test
    fun `a selection is not watched`() {
        assertTrue(DictionaryPromptRework.watchesBackspace(selectionMode = false))
        assertFalse(DictionaryPromptRework.watchesBackspace(selectionMode = true))
    }

    @Test
    fun `the count goes back only for trigger A and the word that was counted`() {
        val a = DictionaryPromptTracker.Reworking("YOKO", undoneCorrection = true)
        val b = DictionaryPromptTracker.Reworking("YOKO", undoneCorrection = false)
        assertTrue(DictionaryPromptRework.withdrawsCount(a, "YOKO"))
        assertFalse(DictionaryPromptRework.withdrawsCount(b, "YOKO"), "trigger B stays counted")
        assertFalse(DictionaryPromptRework.withdrawsCount(a, "YOKA"), "another word was counted")
        assertFalse(DictionaryPromptRework.withdrawsCount(a, null), "nothing was counted")
        assertFalse(DictionaryPromptRework.withdrawsCount(null, "YOKO"))
    }

    @Test
    fun `the reworked word is not corrected, and only while the gate allows`() {
        assertTrue(DictionaryPromptRework.keepsAsTyped(reworked = true, retyped = false))
        assertTrue(DictionaryPromptRework.keepsAsTyped(reworked = false, retyped = true))
        assertFalse(DictionaryPromptRework.keepsAsTyped(reworked = false, retyped = false))
        assertTrue(DictionaryPromptRework.leavesReworkedWordAlone(consumed = true, gate = gate(switchOn = false)))
        assertFalse(DictionaryPromptRework.leavesReworkedWordAlone(consumed = true, gate = gate(incognito = true)))
        assertFalse(DictionaryPromptRework.leavesReworkedWordAlone(consumed = false, gate = gate()))
        val plan = EndOfWordPlan.of(
            keepAsTyped = DictionaryPromptRework.keepsAsTyped(reworked = true, retyped = false),
            hasCorrection = true,
        )
        assertFalse(plan.correct)
        assertTrue(plan.learnNormally)
    }

    @Test
    fun `the question for the reworked word follows the switch`() {
        assertTrue(DictionaryPromptRework.asksAboutReworkedWord(gate()))
        assertFalse(DictionaryPromptRework.asksAboutReworkedWord(gate(switchOn = false)))
        assertFalse(DictionaryPromptRework.asksAboutReworkedWord(gate(incognito = true)))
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
        assertEquals("YOLO", DictionaryPromptRework.trailingWord("Ich sage YOLO"))
        assertEquals("YOLO", DictionaryPromptRework.trailingWord("YOLO"))
        assertEquals("don't", DictionaryPromptRework.trailingWord("I don't"))
        assertEquals("a@b.de", DictionaryPromptRework.trailingWord("mail a@b.de"))
        assertEquals("", DictionaryPromptRework.trailingWord("Ich sage "))
        assertEquals("", DictionaryPromptRework.trailingWord(""))
        assertEquals("LO", DictionaryPromptRework.trailingWord("Ich sage YO LO"), "a space ends the word")
    }

    /** The whole field flow of the device test, without an editor: "YOKO␣", back, space, O, K, "LO", space. */
    @Test
    fun `YOKO to YOLO flow with the switch off`() {
        val t = DictionaryPromptTracker()
        val job = Any()
        val g = gate(switchOn = false)
        t.onSilentCorrection("YOKO", "X")
        val plan = DictionaryPromptRework.undoPlan(g)
        assertNull(t.onCorrectionUndone("YOKO", job, plan.ask))
        assertNull(t.onDeletedIntoWord("Ich sage YOKO "))              // backspace 2: the space
        val r = t.onDeletedIntoWord("Ich sage YOKO")                   // backspace 3: into the word
        assertTrue(DictionaryPromptRework.withdrawsCount(r, "YOKO"))
        assertNull(t.onDeletedIntoWord("Ich sage YOK"))                // backspace 4
        assertTrue(DictionaryPromptRework.leavesReworkedWordAlone(t.consumeReworking("YOLO"), g)) // YOLO + space
        assertFalse(DictionaryPromptRework.asksAboutReworkedWord(g), "no question with the switch off")
    }
}
