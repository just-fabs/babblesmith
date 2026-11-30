/*
 * Copyright (C) 2026 DevEmperor (Dictate)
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DictionaryPromptTrackerTest {
    @Test
    fun triggerA_opensQuestionForRestoredWord() {
        val t = DictionaryPromptTracker()
        t.onSilentCorrection("Fabs", "Fads")
        assertEquals("Fabs", t.onCorrectionUndone("Fabs"))
        assertEquals("Fabs", t.openWord)
    }

    @Test
    fun triggerB_matchesExactSpellingOnly() {
        val t = DictionaryPromptTracker()
        t.onSilentCorrection("haus", "Haus x")
        assertTrue(t.shouldKeepAsTyped("haus"))
        assertFalse(t.shouldKeepAsTyped("Haus"))
        assertFalse(t.shouldKeepAsTyped("haush"))
        assertEquals("haus", t.onKeptAsTyped("haus"))
    }

    @Test
    fun onlyLastThreeCorrectionsCount() {
        val t = DictionaryPromptTracker()
        listOf("aaa", "bbb", "ccc", "ddd").forEach { t.onSilentCorrection(it, it + "x") }
        assertFalse(t.shouldKeepAsTyped("aaa"))
        assertTrue(t.shouldKeepAsTyped("bbb"))
        assertTrue(t.shouldKeepAsTyped("ccc"))
        assertTrue(t.shouldKeepAsTyped("ddd"))
    }

    @Test
    fun questionLapsesAfterThreeMoreWords() {
        val t = DictionaryPromptTracker()
        t.onCorrectionUndone("Fabs")
        assertFalse(t.onWordFinished("eins"))
        assertFalse(t.onWordFinished("zwei"))
        assertEquals("Fabs", t.openWord) // still there after two
        assertTrue(t.onWordFinished("drei"))
        assertNull(t.openWord)
        assertFalse(t.onWordFinished("vier")) // nothing open any more
    }

    @Test
    fun wordsBeforeTheQuestionDoNotCount() {
        val t = DictionaryPromptTracker()
        t.onWordFinished("a1"); t.onWordFinished("a2"); t.onWordFinished("a3")
        t.onCorrectionUndone("Fabs")
        assertFalse(t.onWordFinished("eins"))
        assertEquals("Fabs", t.openWord)
    }

    @Test
    fun declineSuppressesBothTriggersForThatWordOnly() {
        val t = DictionaryPromptTracker()
        t.onSilentCorrection("Fabs", "Fads")
        t.onSilentCorrection("Dario", "Daria")
        assertEquals("Fabs", t.onCorrectionUndone("Fabs"))
        t.decline("Fabs")
        assertNull(t.openWord)
        assertNull(t.onCorrectionUndone("Fabs"))
        // A "no" stops the question only; the word typed twice still stays as typed.
        assertTrue(t.shouldKeepAsTyped("Fabs"))
        assertNull(t.onKeptAsTyped("Fabs"))
        assertNull(t.openWord)
        assertTrue(t.shouldKeepAsTyped("Dario"))
    }

    @Test
    fun newQuestionReplacesOpenOneCountRestartsAndOldIsNotADecline() {
        val t = DictionaryPromptTracker()
        assertEquals("Fabs", t.onCorrectionUndone("Fabs"))
        assertFalse(t.onWordFinished("eins"))
        assertFalse(t.onWordFinished("zwei"))
        assertEquals("Dario", t.onCorrectionUndone("Dario"))
        assertEquals("Dario", t.openWord)
        // Count starts over: two more words do not close it, the third does.
        assertFalse(t.onWordFinished("a"))
        assertFalse(t.onWordFinished("b"))
        assertEquals("Dario", t.openWord)
        assertTrue(t.onWordFinished("c"))
        // The replaced question was never answered "no": it can be asked again.
        assertEquals("Fabs", t.onCorrectionUndone("Fabs"))
    }

    @Test
    fun resetForLanguageChangeForgetsCorrectionsAndQuestion() {
        val t = DictionaryPromptTracker()
        t.onSilentCorrection("Fabs", "Fads")
        t.onCorrectionUndone("Dario")
        t.reset()
        assertNull(t.openWord)
        assertFalse(t.shouldKeepAsTyped("Fabs"))
    }

    @Test
    fun resetInvalidatesAQuestionThatWasStillBeingLookedUp() {
        val t = DictionaryPromptTracker()
        t.onCorrectionUndone("Fabs")
        val gen = t.resetGeneration
        assertTrue(t.isCurrent("Fabs", gen))
        t.reset()
        // Same word asked again in the next field must not revive the old lookup.
        t.onCorrectionUndone("Fabs")
        assertFalse(t.isCurrent("Fabs", gen))
        assertTrue(t.isCurrent("Fabs", t.resetGeneration))
    }

    @Test
    fun closedQuestionIsNoLongerCurrent() {
        val t = DictionaryPromptTracker()
        t.onCorrectionUndone("Fabs")
        val gen = t.resetGeneration
        t.close() // glide / Enter expiry
        assertFalse(t.isCurrent("Fabs", gen))
    }

    @Test
    fun resetClearsCorrectionsAndQuestionButNotDeclines() {
        val t = DictionaryPromptTracker()
        t.onSilentCorrection("Fabs", "Fads")
        t.onCorrectionUndone("Dario")
        t.decline("Nope")
        t.reset()
        assertNull(t.openWord)
        assertFalse(t.shouldKeepAsTyped("Fabs"))
        // Declines live until the process ends, across fields.
        assertNull(t.onCorrectionUndone("Nope"))
    }

    @Test
    fun caseOnlyCorrectionTriggersNothing() {
        val t = DictionaryPromptTracker()
        t.onSilentCorrection("i", "I")
        t.onSilentCorrection("haus", "Haus")
        assertFalse(t.shouldKeepAsTyped("i"))
        assertFalse(t.shouldKeepAsTyped("haus"))
    }

    @Test
    fun blankWordsOpenNothing() {
        val t = DictionaryPromptTracker()
        assertNull(t.onCorrectionUndone("  "))
        assertNull(t.onKeptAsTyped(""))
        assertFalse(t.shouldKeepAsTyped(""))
    }
}
