/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.nlp

import androidx.compose.ui.graphics.vector.ImageVector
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

    // Rot, wenn die gleiche Liste direkt nach einer Übernahme nicht als veraltet gilt.
    @Test fun sameListRightAfterAcceptanceIsStale() {
        val g = SuggestionAcceptGuard(windowMs = 2000)
        val list = listOf(word("der"), word("die"))
        assertFalse(g.isStale(list, 100))
        g.remember(list, 100)
        assertTrue(g.isStale(list, 500))
    }

    // Rot, wenn eine neu gefüllte Leiste blockiert wird.
    @Test fun refreshedListIsNotStale() {
        val g = SuggestionAcceptGuard(windowMs = 2000)
        g.remember(listOf(word("der"), word("die")), 100)
        assertFalse(g.isStale(listOf(word("Mann"), word("Frau")), 500))
    }

    // Rot, wenn der Schutz nie verfällt.
    @Test fun guardExpires() {
        val g = SuggestionAcceptGuard(windowMs = 2000)
        val list = listOf(word("der"))
        g.remember(list, 100)
        assertFalse(g.isStale(list, 2100))
    }
}
