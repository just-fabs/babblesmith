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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RejectedCorrectionTrackerTest {
    @Test
    fun triggerA_remembersTheRestoredWord() {
        val t = RejectedCorrectionTracker()
        t.onSilentCorrection("Fabs", "Fads")
        t.onCorrectionUndone("Fabs")
        assertEquals("Fabs", t.subjectWord)
    }

    @Test
    fun triggerB_matchesExactSpellingOnly() {
        val t = RejectedCorrectionTracker()
        t.onSilentCorrection("haus", "Haus x")
        assertTrue(t.shouldKeepAsTyped("haus"))
        assertFalse(t.shouldKeepAsTyped("Haus"))
        assertFalse(t.shouldKeepAsTyped("haush"))
        t.onKeptAsTyped("haus")
        assertEquals("haus", t.subjectWord)
    }

    @Test
    fun onlyLastThreeCorrectionsCount() {
        val t = RejectedCorrectionTracker()
        listOf("aaa", "bbb", "ccc", "ddd").forEach { t.onSilentCorrection(it, it + "x") }
        assertFalse(t.shouldKeepAsTyped("aaa"))
        assertTrue(t.shouldKeepAsTyped("bbb"))
        assertTrue(t.shouldKeepAsTyped("ccc"))
        assertTrue(t.shouldKeepAsTyped("ddd"))
    }

    @Test
    fun resetForLanguageChangeForgetsCorrectionsAndSubject() {
        val t = RejectedCorrectionTracker()
        t.onSilentCorrection("Fabs", "Fads")
        t.onCorrectionUndone("Dario")
        t.reset()
        assertNull(t.subjectWord)
        assertFalse(t.shouldKeepAsTyped("Fabs"))
    }

    @Test
    fun caseOnlyCorrectionTriggersNothing() {
        val t = RejectedCorrectionTracker()
        t.onSilentCorrection("i", "I")
        t.onSilentCorrection("haus", "Haus")
        assertFalse(t.shouldKeepAsTyped("i"))
        assertFalse(t.shouldKeepAsTyped("haus"))
    }

    @Test
    fun blankWordsAreNotRemembered() {
        val t = RejectedCorrectionTracker()
        t.onCorrectionUndone("  ")
        t.onKeptAsTyped("")
        assertNull(t.subjectWord)
        assertFalse(t.shouldKeepAsTyped(""))
    }

    // ── E8b: the word the user edits is the one left as typed ────────────────────────────────────

    @Test
    fun yokoToYolo_theEditedWordIsLeftAsTypedAndRemembered() {
        val t = RejectedCorrectionTracker()
        t.onSilentCorrection("YOKO", "X")
        t.onCorrectionUndone("YOKO")
        assertTrue(t.shouldKeepAsTyped("YOKO"))
        assertNotNull(t.onDeletedIntoWord("Ich sage YOKO"))
        assertNull(t.subjectWord)
        assertFalse(t.shouldKeepAsTyped("YOKO"), "YOKO must no longer count as replaced a moment ago")
        assertTrue(t.consumeReworking("YOLO"), "YOLO must be left as typed")
        t.onKeptAsTyped("YOLO")
        assertEquals("YOLO", t.subjectWord)
    }

    @Test
    fun deletingIntoTheWord_remembersReworking_forBothTriggers() {
        val a = RejectedCorrectionTracker()
        a.onSilentCorrection("YOKO", "X")
        a.onCorrectionUndone("YOKO")
        val b = RejectedCorrectionTracker()
        b.onKeptAsTyped("YOKO")
        for (t in listOf(a, b)) {
            assertFalse(t.isReworking)
            assertNotNull(t.onDeletedIntoWord("YOKO"))
            assertNull(t.subjectWord)
            assertTrue(t.isReworking)
        }
    }

    @Test
    fun reworkingReportsWhetherTheWordCameFromTakingACorrectionBack() {
        val a = RejectedCorrectionTracker()
        a.onCorrectionUndone("YOKO")
        assertEquals(RejectedCorrectionTracker.Reworking("YOKO", undoneCorrection = true), a.onDeletedIntoWord("YOKO"))
        val b = RejectedCorrectionTracker()
        b.onKeptAsTyped("YOKO")
        assertEquals(RejectedCorrectionTracker.Reworking("YOKO", undoneCorrection = false), b.onDeletedIntoWord("YOKO"))
    }

    @Test
    fun backspaceElsewhereChangesNothing() {
        val none = RejectedCorrectionTracker()
        assertNull(none.onDeletedIntoWord("YOKO"))
        assertFalse(none.isReworking)
        val t = RejectedCorrectionTracker()
        t.onCorrectionUndone("YOKO")
        assertNull(t.onDeletedIntoWord("YOKO "), "the cursor is behind a space, not in the word")
        assertNull(t.onDeletedIntoWord("Hallo"))
        assertEquals("YOKO", t.subjectWord)
        assertFalse(t.isReworking)
    }

    @Test
    fun sameWordTypedAgain_isLeftAsTypedAndRemembered() {
        val t = RejectedCorrectionTracker()
        t.onKeptAsTyped("YOKO")
        t.onDeletedIntoWord("YOKO")
        assertTrue(t.consumeReworking("YOKO"))
        t.onKeptAsTyped("YOKO")
        assertEquals("YOKO", t.subjectWord)
    }

    @Test
    fun reworkingEndsWithTheNextFinishedWord() {
        val t = RejectedCorrectionTracker()
        t.onKeptAsTyped("YOKO")
        t.onDeletedIntoWord("YOKO")
        assertFalse(t.consumeReworking(" "), "a blank does not count")
        assertTrue(t.consumeReworking("YOLO"))
        assertFalse(t.isReworking)
        assertFalse(t.consumeReworking("next"), "only the first word is left alone")
    }

    @Test
    fun reworkingEndsOnResetAndOnEndReworking() {
        for (end in listOf<(RejectedCorrectionTracker) -> Unit>({ it.reset() }, { it.endReworking() })) {
            val t = RejectedCorrectionTracker()
            t.onKeptAsTyped("YOKO")
            t.onDeletedIntoWord("YOKO")
            assertTrue(t.isReworking)
            end(t)
            assertFalse(t.isReworking)
            assertFalse(t.consumeReworking("YOLO"))
        }
    }

    // ── E8b, round 2 (R7-M1, M2, S1, S2, S3, S5a) ─────────────────────────────────────────────────

    private val job = Any()

    @Test
    fun `R7-M1 the backspace on the space keeps the token and the next one into the word hands it back`() {
        val t = RejectedCorrectionTracker()
        t.onSilentCorrection("YOKO", "X")
        t.onCorrectionUndone("YOKO", job)
        assertNull(t.onDeletedIntoWord("Ich sage YOKO "), "the cursor stands behind the space")
        assertFalse(t.isReworking)
        assertEquals("YOKO", t.subjectWord, "the subject survives the space")
        val r = t.onDeletedIntoWord("Ich sage YOKO")
        assertEquals(RejectedCorrectionTracker.Reworking("YOKO", undoneCorrection = true, token = job), r)
        assertTrue(r!!.token === job)
        assertTrue(t.isReworking)
    }

    @Test
    fun `R7-M2 the restored word is reworked and hands its token back`() {
        val t = RejectedCorrectionTracker()
        t.onCorrectionUndone("YOKO", job)
        assertEquals(job, t.onDeletedIntoWord("YOKO")?.token)
        assertTrue(t.consumeReworking("YOLO"))
    }

    @Test
    fun `token and subject end with endReworking, reset and the next finished word`() {
        for (end in listOf<(RejectedCorrectionTracker) -> Unit>({ it.endReworking() }, { it.reset() }, { it.onWordFinished("next") })) {
            val t = RejectedCorrectionTracker()
            t.onCorrectionUndone("YOKO", job)
            end(t)
            assertNull(t.subjectWord)
            assertNull(t.onDeletedIntoWord("YOKO"))
        }
    }

    @Test
    fun `R7-S1 a blank finished word does not end the subject`() {
        val t = RejectedCorrectionTracker()
        t.onCorrectionUndone("YOKO", job)
        t.onWordFinished(" ")
        assertEquals("YOKO", t.subjectWord)
    }

    @Test
    fun `R7-S1 endReworking ends subject and editing state`() {
        val t = RejectedCorrectionTracker()
        t.onCorrectionUndone("YOKO", job)
        t.endReworking()
        assertNull(t.subjectWord)
        assertFalse(t.isWatching)
        t.onKeptAsTyped("YOKO")
        t.onDeletedIntoWord("YOKO")
        assertTrue(t.isReworking)
        t.endReworking()
        assertFalse(t.isReworking)
    }

    @Test
    fun `R7-S1 a backspace on text ending in white space ends the editing`() {
        for (left in listOf("Ich sage ", "Ich sage\n")) {
            val t = RejectedCorrectionTracker()
            t.onKeptAsTyped("YOKO")
            t.onDeletedIntoWord("YOKO") // reworking now
            assertTrue(t.isReworking)
            assertNull(t.onDeletedIntoWord(left))
            assertFalse(t.isReworking, "left the word behind: '$left'")
            val u = RejectedCorrectionTracker()
            u.onCorrectionUndone("YOKO", job)
            assertNull(u.onDeletedIntoWord(left))
            assertNull(u.subjectWord, "subject ends too: '$left'")
        }
    }

    @Test
    fun `R7-S1 a backspace inside the word being reworked keeps the state`() {
        val t = RejectedCorrectionTracker()
        t.onKeptAsTyped("YOKO")
        t.onDeletedIntoWord("Ich YOKO")
        assertNull(t.onDeletedIntoWord("Ich YOK"))
        assertNull(t.onDeletedIntoWord("Ich YO"))
        assertTrue(t.isReworking)
    }

    @Test
    fun `R7-S3 the word has to stand alone, a longer word with the same ending is not it`() {
        val t = RejectedCorrectionTracker()
        t.onKeptAsTyped("lich")
        assertNull(t.onDeletedIntoWord("Das ist freundlich"))
        assertEquals("lich", t.subjectWord)
        assertFalse(t.isReworking)
        assertNotNull(t.onDeletedIntoWord("Das ist lich"))
        val u = RejectedCorrectionTracker()
        u.onKeptAsTyped("lich")
        assertNotNull(u.onDeletedIntoWord("lich"), "start of the text counts as a boundary")
        val v = RejectedCorrectionTracker()
        v.onKeptAsTyped("lich")
        assertNotNull(v.onDeletedIntoWord("(lich"), "punctuation counts as a boundary")
    }

    @Test
    fun `R7-S5a with two remembered corrections only the edited word is forgotten`() {
        val t = RejectedCorrectionTracker()
        t.onSilentCorrection("YOKO", "X")
        t.onSilentCorrection("FABZ", "Y")
        t.onCorrectionUndone("YOKO", job)
        assertNotNull(t.onDeletedIntoWord("YOKO"))
        assertFalse(t.shouldKeepAsTyped("YOKO"))
        assertTrue(t.shouldKeepAsTyped("FABZ"), "the other correction must stay remembered")
    }
}
