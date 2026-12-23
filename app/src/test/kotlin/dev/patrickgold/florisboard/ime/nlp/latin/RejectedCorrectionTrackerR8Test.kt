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

/** R8-S2 (decision lead): empty text does not end the editing; leaving the word brings W back as "replaced". */
class RejectedCorrectionTrackerR8Test {
    // Rot, wenn leerer Text (gehaltene Löschtaste auf leerem Feld) den Zustand "wird nachbearbeitet" beendet.
    @Test
    fun `R8-S2 empty text does not end the editing or the subject`() {
        val t = RejectedCorrectionTracker()
        t.onKeptAsTyped("YOKO")
        assertNotNull(t.onDeletedIntoWord("YOKO"))
        assertNull(t.onDeletedIntoWord(""))
        assertTrue(t.isReworking)
        val u = RejectedCorrectionTracker()
        u.onCorrectionUndone("YOKO", "token")
        assertNull(u.onDeletedIntoWord(""))
        assertEquals("YOKO", u.subjectWord)
        // …and the next finished word is still the reworked one.
        assertTrue(t.consumeReworking("YOLO"))
    }

    // Rot, wenn W nach dem Löschen über W hinaus nicht wieder als "zuvor ersetzt" gemerkt wird
    // (dann würde ein neu getipptes W erneut still korrigiert).
    @Test
    fun `R8-S2 deleting past the word brings it back as replaced`() {
        for (left in listOf("Ich sage ", "Ich sage\n")) {
            val t = RejectedCorrectionTracker()
            t.onSilentCorrection("YOKO", "YOGA")
            t.onCorrectionUndone("YOKO", "token")
            assertNotNull(t.onDeletedIntoWord("Ich sage YOKO"))
            assertFalse(t.shouldKeepAsTyped("YOKO"), "forgotten while it is edited")
            assertNull(t.onDeletedIntoWord(left))
            assertFalse(t.isReworking)
            assertTrue(t.shouldKeepAsTyped("YOKO"), "typed anew it stays as typed: '$left'")
            assertFalse(t.shouldKeepAsTyped("YOLO"))
        }
    }

    // Rot, wenn W auch dann gemerkt wird, wenn der Zustand nicht an W endet (kein Nachbearbeiten) oder
    // ein anderes Wort als W.
    @Test
    fun `R8-S2 only the word that was being edited comes back`() {
        val t = RejectedCorrectionTracker()
        t.onKeptAsTyped("YOKO")
        assertNull(t.onDeletedIntoWord("Ich sage "))
        assertFalse(t.shouldKeepAsTyped("YOKO"), "never edited, so nothing to bring back")
    }

    // Rot, wenn die Wortzahl-Grenze (MAX_REMEMBERED) beim Zurückmerken verletzt wird.
    @Test
    fun `R8-S2 bringing back respects the limit of remembered words`() {
        val t = RejectedCorrectionTracker()
        t.onSilentCorrection("YOKO", "YOGA")
        t.onCorrectionUndone("YOKO", "token")
        t.onDeletedIntoWord("YOKO")
        for (w in listOf("aaa", "bbb", "ccc")) t.onSilentCorrection(w, w + "x")
        t.onDeletedIntoWord("x ")
        assertTrue(t.shouldKeepAsTyped("YOKO"))
        assertFalse(t.shouldKeepAsTyped("aaa"))
        assertTrue(t.shouldKeepAsTyped("ccc"))
    }

    // Rot, wenn ein nachbearbeitetes Wort, das nie ersetzt wurde, beim Löschen darüber hinaus als "zuvor
    // ersetzt" gemerkt wird (R11-S2): neu getippt bliebe es unkorrigiert und würde ohne Blick ins
    // Hauptwörterbuch erfragt.
    @Test
    fun `R11-S2 a reworked word that was never replaced is not remembered as replaced`() {
        for (word in listOf("YOLO", "Haus")) {
            val t = RejectedCorrectionTracker()
            t.onKeptAsTyped(word)
            assertNotNull(t.onDeletedIntoWord("Ich sage $word"))
            assertNull(t.onDeletedIntoWord("Ich sage "))
            assertFalse(t.isReworking)
            assertFalse(t.shouldKeepAsTyped(word), "typed anew it runs through the normal correction: $word")
        }
    }
}
