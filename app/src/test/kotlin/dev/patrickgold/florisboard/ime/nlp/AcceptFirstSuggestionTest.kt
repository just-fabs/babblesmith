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

import androidx.compose.ui.graphics.vector.ImageVector
import dev.patrickgold.florisboard.ime.smartbar.SmartbarLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AcceptFirstSuggestionTest {
    private fun word(t: String, auto: Boolean = false) =
        WordSuggestionCandidate(text = t, confidence = 0.5, isEligibleForAutoCommit = auto)

    private class Other(override val text: CharSequence, override val isEligibleForAutoCommit: Boolean = false) :
        SuggestionCandidate {
        override val secondaryText: CharSequence? = null
        override val confidence = 1.0
        override val isEligibleForUserRemoval = false
        override val icon: ImageVector? = null
        override val sourceProvider: SuggestionProvider? = null
    }

    private fun pick(list: List<SuggestionCandidate>, typed: String = "") =
        pickSuggestionToAccept(list, typed)?.text?.toString()

    // Rot, wenn die Hervorhebung ignoriert und einfach der erste genommen wird.
    @Test fun highlightedWins() = assertEquals("beta", pick(listOf(word("alpha"), word("beta", auto = true)), "al"))

    // Rot, wenn das getippte Wort selbst übernommen wird statt des ersten abweichenden.
    @Test fun skipsTypedWordWithoutHighlight() = assertEquals("hello", pick(listOf(word("helo"), word("hello")), "helo"))

    // Rot, wenn der Vergleich ohne Beachtung der Schreibweise läuft (Wort "The" -> Vorschlag "the" ist eine Änderung).
    @Test fun typedComparisonIsExact() = assertEquals("the", pick(listOf(word("the"), word("then")), "The"))

    // Rot, wenn bei leerem Wort nicht der erste Vorhersage-Eintrag genommen wird.
    @Test fun emptyWordTakesFirstPrediction() = assertEquals("und", pick(listOf(word("und"), word("ich"))))

    // Rot, wenn eine leere Leiste etwas liefert.
    @Test fun emptyStripGivesNothing() = assertNull(pick(emptyList(), "x"))

    // Rot, wenn nur das getippte Wort in der Leiste steht und es trotzdem "übernommen" wird.
    @Test fun onlyTypedWordGivesNothing() = assertNull(pick(listOf(word("abc")), "abc"))

    // Rot, wenn Nicht-Wort-Einträge (Zwischenablage, Emoji, Summe) übernommen werden, auch hervorgehoben oder an erster Stelle.
    @Test fun nonWordsAreNeverTaken() {
        assertNull(pick(listOf(Other("secret", true), Other("\uD83D\uDE00"), Other("2+3=5"))))
        assertEquals("wort", pick(listOf(Other("secret", true), word("wort"))))
    }

    // Rot, wenn ein leerer oder nur aus Leerraum bestehender Vorschlagstext übernommen wird.
    @Test fun emptySuggestionTextIsNeverTaken() {
        assertNull(pick(listOf(word("", auto = true), word("  "))))
        assertEquals("ein", pick(listOf(word("", auto = true), word("ein"))))
        assertNull(decide(candidates = listOf(word("", auto = true))))
    }

    private val strip = listOf(word("Hallo", auto = true), word("Halle"))

    private fun decide(
        candidates: List<SuggestionCandidate> = strip,
        typedWord: String = "Hal",
        selectionActive: Boolean = false,
        gliding: Boolean = false,
        passwordField: Boolean = false,
        stripShowsSuggestions: Boolean = true,
        listTail: String? = "Das ist Hal",
        currentTail: String? = "Das ist Hal",
        listVersion: Int = 5,
        lastAcceptedVersion: Int? = 4,
    ) = decideAcceptFirstSuggestion(
        AcceptInput(
            candidates, typedWord, selectionActive, gliding, passwordField, stripShowsSuggestions,
            listTail, currentTail, listVersion, lastAcceptedVersion,
        ),
    )?.text?.toString()

    // Rot, wenn der Normalfall nichts liefert.
    @Test fun normalCaseTakesTheHighlighted() = assertEquals("Hallo", decide())

    // Rot, wenn bei aktiver Auswahl übernommen wird (R9-M2).
    @Test fun selectionGivesNothing() = assertNull(decide(selectionActive = true))

    // Rot, wenn beim Cursor-Gleiten übernommen wird (R9-M1 c).
    @Test fun glidingGivesNothing() = assertNull(decide(gliding = true))

    // Rot, wenn im Passwortfeld übernommen wird (R9-S3).
    @Test fun passwordFieldGivesNothing() = assertNull(decide(passwordField = true))

    // Rot, wenn übernommen wird, obwohl die Leiste keine Vorschläge zeigt (R9-S2).
    @Test fun stripWithoutSuggestionsGivesNothing() = assertNull(decide(stripShowsSuggestions = false))

    // Rot, wenn die Liste zu "Hal" auf dem Stand "Hall" übernommen wird (R9-S1).
    @Test fun listForEarlierStateOfTheWordGivesNothing() = assertNull(decide(currentTail = "Das ist Hall"))

    // Rot, wenn eine Liste ohne bekannten Stand (Gleit-Alternativen, Leeren) übernommen wird.
    @Test fun listWithoutKnownStateGivesNothing() = assertNull(decide(listTail = null, currentTail = null))

    // Rot, wenn der Stand nicht lesbar ist und trotzdem übernommen wird.
    @Test fun unreadableCurrentStateGivesNothing() = assertNull(decide(currentTail = null))

    // Rot, wenn ein zweiter Wisch auf dieselbe Veröffentlichung wieder übernimmt (kein Zeitfenster mehr).
    @Test fun secondSwipeWithoutNewListGivesNothing() = assertNull(decide(lastAcceptedVersion = 5))

    // Rot, wenn eine neue Liste mit gleichen Texten und gleichem Stand blockiert wird.
    @Test fun newListWithSameTextsIsTaken() = assertEquals("Hallo", decide(listVersion = 6, lastAcceptedVersion = 5))

    // Rot, wenn die erste Übernahme überhaupt (nichts gemerkt) blockiert wird.
    @Test fun firstAcceptanceNeedsNoMemory() = assertEquals("Hallo", decide(lastAcceptedVersion = null))

    // Rot, wenn die Leiste mit Frage "Ins Wörterbuch?" oder Bestätigung, ausgeschaltet oder "nur Aktionen" als Vorschlagsleiste gilt.
    @Test fun stripLayoutQuestion() {
        fun shows(
            enabled: Boolean = true,
            layout: SmartbarLayout = SmartbarLayout.SUGGESTIONS_ACTIONS_SHARED,
            expanded: Boolean = false,
            question: Boolean = false,
            confirmation: Boolean = false,
        ) = stripShowsWordSuggestions(
            enabled, layout, expanded, question, confirmation, dictating = false, inlineAutofillShown = false,
        )
        assertTrue(shows())
        assertFalse(shows(question = true))
        assertFalse(shows(confirmation = true))
        assertFalse(shows(enabled = false))
        assertFalse(shows(expanded = true))
        assertFalse(shows(layout = SmartbarLayout.ACTIONS_ONLY))
        assertTrue(shows(layout = SmartbarLayout.SUGGESTIONS_ONLY, expanded = true))
        assertTrue(shows(layout = SmartbarLayout.SUGGESTIONS_ACTIONS_EXTENDED, expanded = true))
    }

    // Rot, wenn der Stand nicht an den letzten Zeichen vor dem Cursor hängt.
    // Rot, wenn acceptTail die ersten statt der letzten Zeichen nimmt oder zwei Texte mit gleichem Anfang
    // und verschiedenem Ende als gleich gelten (R10-S3).
    @Test fun tailIsTheLastCharacters() {
        assertEquals("ab", acceptTail("ab"))
        assertEquals(ACCEPT_TAIL_LENGTH, acceptTail("x".repeat(100)).length)
        assertEquals("Hallo ", acceptTail("Das ist Hallo ").takeLast(6))
        val long = "Anfang " + "x".repeat(30) + " Ende"
        assertEquals(" Ende", acceptTail(long).takeLast(5))
        assertFalse(acceptTail(long).contains("Anfang"))
        assertEquals(long.takeLast(ACCEPT_TAIL_LENGTH), acceptTail(long))
        assertTrue(acceptTail("y".repeat(40) + "a") != acceptTail("y".repeat(40) + "b"))
        assertTrue(acceptTail("a" + "y".repeat(40)) == acceptTail("b" + "y".repeat(40)))
    }
}
