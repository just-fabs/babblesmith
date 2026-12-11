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

/**
 * The decisions of E8b ("the question follows the edited word") that the editor and [NlpManager] only
 * carry out, kept apart so they can be tested without either (pattern: [EndOfWordPlan]).
 */
object DictionaryPromptRework {
    /**
     * What to do when a taken-back correction is reported: [remember] the word (so it can be edited next,
     * and its count taken back) and, only with [ask], show the question. [remember] does not depend on the
     * switch (R7-M2), [ask] does.
     */
    data class UndoPlan(val remember: Boolean, val ask: Boolean)

    fun undoPlan(gate: DictionaryPromptGate): UndoPlan = UndoPlan(remember = gate.keepAsTyped, ask = gate.askQuestion)

    /** A backspace is only watched when it deletes a single position; a selection is just deleted. */
    fun watchesBackspace(selectionMode: Boolean): Boolean = !selectionMode

    /**
     * Whether the count written when a correction was taken back goes again: only for trigger A, and only
     * when the count was written for exactly the word being edited ([countedWord]).
     */
    fun withdrawsCount(reworking: DictionaryPromptTracker.Reworking?, countedWord: String?): Boolean =
        reworking != null && reworking.undoneCorrection && countedWord != null && countedWord == reworking.word

    /**
     * The word that ends [text] (the text before the cursor), with the boundaries of the word run that
     * the editor uses ([WordRun]): letters and digits, apostrophes inside a word, and what [WordRun.runStart]
     * glues on (addresses, links). Empty when the text does not end in a word character.
     */
    fun trailingWord(text: CharSequence): String {
        var start = text.length
        while (start > 0 && (text[start - 1].isLetterOrDigit() || (isApostrophe(text[start - 1]) && start > 1 && text[start - 2].isLetterOrDigit()))) {
            start--
        }
        if (start == text.length) return ""
        start = WordRun.runStart(text, start)
        return text.substring(start)
    }

    /** The straight and the typographic apostrophe both belong inside a word (R8-K4). */
    private fun isApostrophe(c: Char): Boolean = c == '\'' || c == '\u2019'

    /** The word just finished is left as typed: either it is the reworked word or one typed again. */
    fun keepsAsTyped(reworked: Boolean, retyped: Boolean): Boolean = reworked || retyped

    /** The reworked word is only left alone when the gate allows keeping words as typed at all. */
    fun leavesReworkedWordAlone(consumed: Boolean, gate: DictionaryPromptGate): Boolean = consumed && gate.keepAsTyped

    /** The question for the reworked word is shown only when the switch (and everything else) allows. */
    fun asksAboutReworkedWord(gate: DictionaryPromptGate): Boolean = gate.askQuestion
}
