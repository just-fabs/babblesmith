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
 * The E8b steps that [dev.patrickgold.florisboard.ime.keyboard.KeyboardManager] and
 * [dev.patrickgold.florisboard.ime.nlp.NlpManager] used to wire by hand (R8-S1): which call is made in
 * which order, with which text and which value. The keyboard now only calls this class; what it reaches out to
 * (the dictionary question on screen, taking a count back) comes in as [Effects], so a JVM test can run a whole
 * sequence against a text in memory.
 */
class DictionaryPromptFlow(
    val tracker: DictionaryPromptTracker,
    private val gate: () -> DictionaryPromptGate,
    private val effects: Effects,
) {
    interface Effects {
        /** Show the question for [word]; [checkAllDictionaries] asks the main dictionary too. */
        fun openQuestion(word: String, checkAllDictionaries: Boolean)

        /** The question goes off the screen at once. */
        fun hideQuestion()

        /** Take back the count written for the word of [reworking] (the caller checks word and token). */
        fun withdrawCount(reworking: DictionaryPromptTracker.Reworking)
    }

    /**
     * Trigger A: the correction that replaced a word was taken back; [restored] is the word now in the text and
     * [token] belongs to the count written for it. Remembered whenever the gate lets words be kept as typed,
     * the question only with the switch on ([DictionaryPromptRework.undoPlan]).
     */
    fun onCorrectionUndone(restored: String, token: Any?) {
        val plan = DictionaryPromptRework.undoPlan(gate())
        if (!plan.remember) return
        tracker.onCorrectionUndone(restored, token, plan.ask)?.let { effects.openQuestion(it, false) }
    }

    /**
     * A backspace that deletes one position. [textBeforeCursor] is only asked for when something is watched
     * (it is a round trip to the app). Deleting into the word of the question or of a taken-back correction
     * withdraws the question and, for trigger A, the double count.
     */
    fun onBackspace(selectionMode: Boolean, ownFieldActive: Boolean, textBeforeCursor: () -> CharSequence) {
        if (!DictionaryPromptRework.watchesBackspace(selectionMode) || ownFieldActive || !tracker.isWatching) return
        val reworking = synchronized(tracker) {
            tracker.onDeletedIntoWord(textBeforeCursor())?.also { effects.hideQuestion() }
        }
        reworking?.let { effects.withdrawCount(it) }
    }

    /** What [onWordEnd] found out about the word that was just finished. */
    class WordEnd(val typed: String, val reworked: Boolean, val keepAsTyped: Boolean)

    /**
     * A word ends. [composing] is the word as the editor knows it; while a word is being reworked the cached text
     * can be stale, so the word is then read from the app ([freshTextBeforeCursor], R7-M3).
     */
    fun onWordEnd(composing: String, freshTextBeforeCursor: () -> CharSequence): WordEnd {
        val typed = if (tracker.isReworking) {
            DictionaryPromptRework.trailingWord(freshTextBeforeCursor()).ifEmpty { composing }
        } else {
            composing
        }
        if (tracker.onWordFinished(typed)) effects.hideQuestion()
        val reworked = DictionaryPromptRework.leavesReworkedWordAlone(tracker.consumeReworking(typed), gate())
        val retyped = gate().keepAsTyped && tracker.shouldKeepAsTyped(typed)
        return WordEnd(typed, reworked, DictionaryPromptRework.keepsAsTyped(reworked = reworked, retyped = retyped))
    }

    /**
     * The word was left as typed and the plan says to ask: it becomes the subject, with the switch on also the
     * question. A reworked word is remembered with the switch off too (R8-K1), so a second edit of it is
     * noticed, and the main dictionary is consulted for it.
     */
    fun afterKeptWord(end: WordEnd) {
        val g = gate()
        if (!g.keepAsTyped) return
        val ask = if (end.reworked) DictionaryPromptRework.asksAboutReworkedWord(g) else g.askQuestion
        tracker.onKeptAsTyped(end.typed, ask = ask)?.let { effects.openQuestion(it, end.reworked) }
    }
}
