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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * R8-S1: the whole E8b sequence against a text in memory. [Editor] makes the calls that KeyboardManager makes,
 * in its order (see handleBackwardDelete, undoAutoCorrection, endOfWord); everything else is [DictionaryPromptFlow].
 */
class DictionaryPromptFlowTest {
    private class Editor(
        askSwitchOn: Boolean = true,
        allowed: Boolean = true,
        private val corrections: Map<String, String> = mapOf("YOKO" to "YOGA"),
    ) {
        val text = StringBuilder()
        val counts = mutableMapOf<String, Int>()
        var question: String? = null
        var questionChecksAllDictionaries = false
        val tracker = DictionaryPromptTracker()
        private val gate = DictionaryPromptGate(keepAsTyped = allowed, askQuestion = allowed && askSwitchOn)
        val flow = DictionaryPromptFlow(
            tracker, { gate },
            object : DictionaryPromptFlow.Effects {
                override fun openQuestion(word: String, checkAllDictionaries: Boolean) {
                    question = word
                    questionChecksAllDictionaries = checkAllDictionaries
                }
                override fun hideQuestion() { question = null }
                override fun withdrawCount(reworking: DictionaryPromptTracker.Reworking) {
                    if (DictionaryPromptRework.withdrawsCount(reworking, reworking.token as? String)) {
                        counts.merge(reworking.word, -2, Int::plus)
                    }
                }
            },
        )
        private var pending: Pair<String, String>? = null // replaced, inserted

        /** Letters typed by hand; the editor's composing word is passed on at the space ([composingAtSpace]). */
        fun type(chars: String) { text.append(chars) }

        fun space(composingAtSpace: String? = null) {
            val composing = composingAtSpace ?: DictionaryPromptRework.trailingWord(text)
            val end = flow.onWordEnd(composing) { text.toString() }
            val fix = if (end.keepAsTyped) null else corrections[end.typed]
            if (fix != null) {
                text.setLength(text.length - end.typed.length)
                text.append(fix).append(' ')
                if (gate.keepAsTyped) tracker.onSilentCorrection(end.typed, fix)
                pending = end.typed to fix
            } else {
                text.append(' ')
                if (end.keepAsTyped) flow.afterKeptWord(end)
            }
        }

        fun backspace() {
            pending?.let { (replaced, inserted) ->
                pending = null
                text.setLength(text.length - inserted.length - 1)
                text.append(replaced).append(' ')
                counts.merge(replaced, 2, Int::plus)
                flow.onCorrectionUndone(replaced, replaced)
                return
            }
            flow.onBackspace(selectionMode = false, ownFieldActive = false) { text.toString() }
            if (text.isNotEmpty()) text.setLength(text.length - 1)
        }
    }

    // Rot, wenn irgendein Schritt der Folge fehlt oder in falscher Reihenfolge steht: Rücknahme nie gemeldet,
    // Merkmal nicht übergeben, Zählung nicht zurückgenommen, W' doch korrigiert, Frage am falschen Wort, Wort aus dem
    // Zwischenspeicher statt frisch gelesen.
    @Test
    fun `R8-S1 YOKO to YOLO - question stands at YOLO and the count for YOKO is taken back`() {
        val e = Editor()
        e.type("YOKO"); e.space()
        assertEquals("YOGA ", e.text.toString())
        e.backspace() // key 1: takes the correction back ("YOKO ", counted twice, question for YOKO)
        assertEquals("YOKO ", e.text.toString())
        assertEquals(2, e.counts["YOKO"])
        assertEquals("YOKO", e.question)
        e.backspace(); e.backspace(); e.backspace() // keys 2-4: the space, O, K
        assertEquals("YO", e.text.toString())
        assertEquals(0, e.counts["YOKO"], "count taken back")
        assertNull(e.question, "question off the screen while the word is edited")
        e.type("LO")
        e.space(composingAtSpace = "LO") // the editor's cache is stale: only the app's text has YOLO
        assertEquals("YOLO ", e.text.toString(), "not corrected")
        assertEquals("YOLO", e.question)
        assertTrue(e.questionChecksAllDictionaries, "a reworked word is looked up in all dictionaries")
    }

    // Rot, wenn die Rücknahme auch für Auslöser B (Merkmal null) oder ein anderes Wort zählt.
    @Test
    fun `R8-S1 a retyped word is asked about but nothing is taken back when it is edited`() {
        val e = Editor()
        e.type("YOKO"); e.space(); e.backspace() // YOKO counted twice
        e.backspace(); e.backspace() // the space, then O: into the word -> reworking, count back; text "YOK"
        e.type("O"); e.space()
        assertEquals("YOKO", e.question)
        val after = e.counts["YOKO"]
        assertEquals(0, after)
        e.backspace(); e.backspace(); e.backspace() // space, O, K: into the word again, subject has no token
        assertEquals(0, e.counts["YOKO"], "no second withdrawal")
    }

    // Rot, wenn bei ausgeschaltetem Schalter W' nicht als Subjekt gemerkt wird (R8-K1).
    @Test
    fun `R8-K1 switch off - the reworked word is still remembered and can be edited again`() {
        val e = Editor(askSwitchOn = false)
        e.type("YOKO"); e.space(); e.backspace()
        assertNull(e.question, "no question with the switch off")
        e.backspace(); e.backspace(); e.backspace()
        assertEquals(0, e.counts["YOKO"], "count taken back also with the switch off")
        e.type("LO"); e.space(composingAtSpace = "LO")
        assertEquals("YOLO ", e.text.toString())
        assertNull(e.question)
        assertEquals("YOLO", e.tracker.subjectWord)
        e.backspace(); e.backspace() // space, then into YOLO
        assertTrue(e.tracker.isReworking, "second edit of YOLO is noticed, so YOLO'' is not corrected")
        assertFalse(e.tracker.shouldKeepAsTyped("YOLO"))
    }

    // Rot, wenn im gesperrten Zustand (privat, Passwortfeld) etwas gemerkt oder gefragt wird.
    @Test
    fun `R8-S1 blocked gate remembers and asks nothing`() {
        val e = Editor(allowed = false)
        e.type("YOKO"); e.space(); e.backspace()
        e.backspace(); e.backspace(); e.backspace()
        e.type("LO"); e.space(composingAtSpace = "LO")
        assertNull(e.question)
        assertFalse(e.tracker.isWatching)
        assertEquals(2, e.counts["YOKO"], "no token, no withdrawal")
    }

    // Rot, wenn eine gehaltene Löschtaste auf leer gewordenem Feld den Zustand beendet (R8-S2, mit Verdrahtung).
    @Test
    fun `R8-S2 held backspace to the start of the field - the word typed anew is not corrected`() {
        val e = Editor()
        e.type("YOKO"); e.space(); e.backspace() // YOKO restored
        repeat(8) { e.backspace() } // way past the field start
        assertEquals("", e.text.toString())
        e.type("YOKO"); e.space()
        assertEquals("YOKO ", e.text.toString())
    }

    // Rot, wenn nach dem Löschen über das Wort hinaus das neu getippte W wieder korrigiert wird (R8-S2).
    @Test
    fun `R8-S2 deleting past the word - typing it anew leaves it as typed`() {
        val e = Editor()
        e.type("Hi "); e.type("YOKO"); e.space(); e.backspace()
        repeat(6) { e.backspace() } // the space, YOKO (4 keys), and the space in front of it: past the word
        assertEquals("Hi", e.text.toString())
        e.type(" YOKO"); e.space(composingAtSpace = "YOKO")
        assertEquals("Hi YOKO ", e.text.toString())
    }

    // Rot, wenn ein nachbearbeitetes Wort, das nie ersetzt wurde, nach dem Löschen darüber hinaus beim neuen
    // Tippen unkorrigiert bleibt (YOLO) oder ohne Blick ins Hauptwörterbuch erfragt wird (Haus) (R11-S2).
    @Test
    fun `R11-S2 deleting past a reworked word that was never replaced - typed anew it is handled normally`() {
        val yolo = Editor(corrections = mapOf("YOKO" to "YOGA", "YOLO" to "YOGO"))
        yolo.type("Hi "); yolo.type("YOKO"); yolo.space(); yolo.backspace() // YOKO restored
        repeat(3) { yolo.backspace() } // the space, O, K: "Hi YO"
        yolo.type("LO"); yolo.space(composingAtSpace = "LO")
        assertEquals("Hi YOLO ", yolo.text.toString(), "YOLO is left as typed")
        repeat(6) { yolo.backspace() } // the space, YOLO (4 keys), the space in front of it
        assertEquals("Hi", yolo.text.toString())
        yolo.type(" YOLO"); yolo.space(composingAtSpace = "YOLO")
        assertEquals("Hi YOGO ", yolo.text.toString(), "YOLO was never replaced: the normal correction runs")

        val haus = Editor()
        haus.type("Hi "); haus.type("YOKO"); haus.space(); haus.backspace()
        repeat(5) { haus.backspace() } // the space and YOKO
        assertEquals("Hi ", haus.text.toString())
        haus.type("Haus"); haus.space(composingAtSpace = "Haus")
        assertEquals("Haus", haus.question, "the reworked word is asked about, with a look into all dictionaries")
        assertTrue(haus.questionChecksAllDictionaries)
        repeat(6) { haus.backspace() }
        assertEquals("Hi", haus.text.toString())
        assertNull(haus.question)
        haus.type(" Haus"); haus.space(composingAtSpace = "Haus")
        assertEquals("Hi Haus ", haus.text.toString())
        assertNull(haus.question, "a known word typed anew raises no question")
    }
}
