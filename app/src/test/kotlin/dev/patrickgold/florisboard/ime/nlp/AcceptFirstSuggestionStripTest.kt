/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.nlp

import dev.patrickgold.florisboard.ime.smartbar.SmartbarLayout
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** R10-S1 (dictation row, inline autofill) and R10-S2 (list and stamp published as one object). */
class AcceptFirstSuggestionStripTest {
    private fun shows(
        dictating: Boolean = false,
        autofill: Boolean = false,
        layout: SmartbarLayout = SmartbarLayout.SUGGESTIONS_ACTIONS_SHARED,
    ) = stripShowsWordSuggestions(
        smartbarEnabled = true,
        layout = layout,
        sharedActionsExpanded = false,
        dictionaryQuestionOpen = false,
        dictionaryConfirmationOpen = false,
        dictating = dictating,
        inlineAutofillShown = autofill,
    )

    // Rot, wenn ein laufendes Diktat (Diktier-Zeile in der Leiste) als Vorschlagsleiste gilt.
    @Test fun dictationRowIsNoWordStrip() {
        assertTrue(shows())
        assertFalse(shows(dictating = true))
        assertFalse(shows(dictating = true, layout = SmartbarLayout.SUGGESTIONS_ONLY))
        assertFalse(shows(dictating = true, layout = SmartbarLayout.SUGGESTIONS_ACTIONS_EXTENDED))
    }

    // Rot, wenn sichtbare Autofill-Einträge des Systems als Vorschlagsleiste gelten.
    @Test fun inlineAutofillIsNoWordStrip() {
        assertFalse(shows(autofill = true))
        assertFalse(shows(autofill = true, layout = SmartbarLayout.SUGGESTIONS_ONLY))
        assertFalse(shows(autofill = true, dictating = true))
    }

    // Rot, wenn die Entscheidung die Leiste nicht beachtet (die Eingänge kommen bis in die Entscheidung).
    @Test fun decisionGivesNothingWhileTheStripIsTaken() {
        val list = listOf<SuggestionCandidate>(WordSuggestionCandidate(text = "Hallo", confidence = 0.5, isEligibleForAutoCommit = true))
        fun decide(strip: Boolean) = decideAcceptFirstSuggestion(
            AcceptInput(
                candidates = list, typedWord = "Hal", selectionActive = false, gliding = false, passwordField = false,
                stripShowsSuggestions = strip, listTail = "Hal", currentTail = "Hal", listVersion = 2, lastAcceptedVersion = 1,
            ),
        )
        assertEquals("Hallo", decide(shows())?.text)
        assertEquals(null, decide(shows(dictating = true)))
        assertEquals(null, decide(shows(autofill = true)))
    }

    // Rot, wenn die Veröffentlichung Liste und Stempel einzeln ablegt: Ein Leser sieht dann eine Liste mit
    // dem Stempel einer anderen (R10-S2). Der Schreiber legt immer Liste "n" mit Version n ab.
    @Test fun readerNeverSeesListAndStampFromDifferentPublications() {
        val publication = CandidatePublication()
        val done = AtomicBoolean(false)
        val torn = AtomicBoolean(false)
        val writer = thread {
            for (n in 1..400_000) {
                publication.publish(
                    listOf(WordSuggestionCandidate(text = n.toString(), confidence = 0.5)),
                    SuggestionStamp(n.toString(), n),
                )
            }
            done.set(true)
        }
        val reader = thread {
            while (!done.get()) {
                val seen = publication.current
                val text = seen.candidates.firstOrNull()?.text?.toString()
                if (text != null && (text != seen.stamp.tail || text != seen.stamp.version.toString())) torn.set(true)
            }
        }
        writer.join()
        reader.join()
        assertFalse(torn.get())
    }

    // Rot, wenn current bei jedem Lesen ein neues Objekt baut oder nach publish nicht die neuen Werte liefert.
    @Test fun currentIsTheWholePublishedObject() {
        val publication = CandidatePublication()
        assertEquals(0, publication.current.stamp.version)
        assertTrue(publication.current.candidates.isEmpty())
        val list = listOf<SuggestionCandidate>(WordSuggestionCandidate(text = "a", confidence = 0.5))
        publication.publish(list, SuggestionStamp("x", 7))
        assertSame(publication.current, publication.current)
        assertSame(list, publication.current.candidates)
        assertEquals(SuggestionStamp("x", 7), publication.current.stamp)
    }
}
