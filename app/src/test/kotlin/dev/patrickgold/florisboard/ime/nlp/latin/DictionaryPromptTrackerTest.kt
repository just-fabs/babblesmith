/*
 * Copyright (C) 2026 FabsCGN (fabs-pad)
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
import kotlin.test.assertNotNull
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

    // ── E8b: the question follows the word the user edits ────────────────────────────────────────

    @Test
    fun yokoToYolo_questionFollowsTheEditedWord() {
        val t = DictionaryPromptTracker()
        t.onSilentCorrection("YOKO", "X")
        assertEquals("YOKO", t.onCorrectionUndone("YOKO"))
        assertTrue(t.shouldKeepAsTyped("YOKO"))
        assertNotNull(t.onDeletedIntoWord("Ich sage YOKO"))
        assertNull(t.openWord)
        assertFalse(t.shouldKeepAsTyped("YOKO"), "YOKO must no longer count as replaced a moment ago")
        assertTrue(t.consumeReworking("YOLO"), "YOLO must be left as typed")
        assertEquals("YOLO", t.onKeptAsTyped("YOLO"))
        assertEquals("YOLO", t.openWord)
    }

    @Test
    fun deletingIntoTheWord_withdrawsQuestionAndRemembersReworking_forBothTriggers() {
        val a = DictionaryPromptTracker()
        a.onSilentCorrection("YOKO", "X")
        a.onCorrectionUndone("YOKO")
        val b = DictionaryPromptTracker()
        b.onKeptAsTyped("YOKO")
        for (t in listOf(a, b)) {
            assertFalse(t.isReworking)
            assertNotNull(t.onDeletedIntoWord("YOKO"))
            assertNull(t.openWord)
            assertFalse(t.isCurrent("YOKO", t.resetGeneration))
            assertTrue(t.isReworking)
        }
    }

    @Test
    fun reworkingReportsWhetherTheQuestionCameFromTakingACorrectionBack() {
        val a = DictionaryPromptTracker()
        a.onCorrectionUndone("YOKO")
        assertEquals(DictionaryPromptTracker.Reworking("YOKO", undoneCorrection = true), a.onDeletedIntoWord("YOKO"))
        val b = DictionaryPromptTracker()
        b.onKeptAsTyped("YOKO")
        assertEquals(DictionaryPromptTracker.Reworking("YOKO", undoneCorrection = false), b.onDeletedIntoWord("YOKO"))
    }

    @Test
    fun backspaceElsewhereChangesNothing() {
        val none = DictionaryPromptTracker()
        assertNull(none.onDeletedIntoWord("YOKO"))
        assertFalse(none.isReworking)
        val t = DictionaryPromptTracker()
        t.onCorrectionUndone("YOKO")
        assertNull(t.onDeletedIntoWord("YOKO "), "the cursor is behind a space, not in the word")
        assertNull(t.onDeletedIntoWord("Hallo"))
        assertEquals("YOKO", t.openWord)
        assertFalse(t.isReworking)
    }

    @Test
    fun sameWordTypedAgain_asksAboutIt() {
        val t = DictionaryPromptTracker()
        t.onKeptAsTyped("YOKO")
        t.onDeletedIntoWord("YOKO")
        assertTrue(t.consumeReworking("YOKO"))
        assertEquals("YOKO", t.onKeptAsTyped("YOKO"))
    }

    @Test
    fun reworkingEndsWithTheNextFinishedWord() {
        val t = DictionaryPromptTracker()
        t.onKeptAsTyped("YOKO")
        t.onDeletedIntoWord("YOKO")
        assertFalse(t.consumeReworking(" "), "a blank does not count")
        assertTrue(t.consumeReworking("YOLO"))
        assertFalse(t.isReworking)
        assertFalse(t.consumeReworking("next"), "only the first word is left alone")
    }

    @Test
    fun reworkingEndsOnResetAndOnClose() {
        for (end in listOf<(DictionaryPromptTracker) -> Unit>({ it.reset() }, { it.close() })) {
            val t = DictionaryPromptTracker()
            t.onKeptAsTyped("YOKO")
            t.onDeletedIntoWord("YOKO")
            assertTrue(t.isReworking)
            end(t)
            assertFalse(t.isReworking)
            assertFalse(t.consumeReworking("YOLO"))
        }
    }

    @Test
    fun declineOfTheFirstWordDoesNotBlockTheEditedWord_butTheEditedWordCanBeDeclined() {
        val t = DictionaryPromptTracker()
        t.onKeptAsTyped("YOKO")
        t.decline("YOKO")
        t.onKeptAsTyped("YOKA") // a second question that the user then edits
        t.onDeletedIntoWord("YOKA")
        assertTrue(t.consumeReworking("YOLO"))
        assertEquals("YOLO", t.onKeptAsTyped("YOLO"), "a no to YOKO does not lock YOLO")
        t.decline("YOLO")
        t.onKeptAsTyped("YOLA")
        t.onDeletedIntoWord("YOLA")
        assertTrue(t.consumeReworking("YOLO"), "still left as typed")
        assertNull(t.onKeptAsTyped("YOLO"), "but not asked about again")
    }
}
