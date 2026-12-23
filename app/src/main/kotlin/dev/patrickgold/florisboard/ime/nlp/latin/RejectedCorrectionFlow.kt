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
 * (taking a count back) comes in as [Effects], so a JVM test can run a whole sequence against a text in memory.
 */
class RejectedCorrectionFlow(
    val tracker: RejectedCorrectionTracker,
    private val gate: () -> RejectedCorrectionGate,
    private val effects: Effects,
) {
    interface Effects {
        /** Take back the count written for the word of [reworking] (the caller checks word and token). */
        fun withdrawCount(reworking: RejectedCorrectionTracker.Reworking)
    }

    /**
     * Trigger A: the correction that replaced a word was taken back; [restored] is the word now in the text and
     * [token] belongs to the count written for it. Remembered whenever the gate lets words be kept as typed.
     */
    fun onCorrectionUndone(restored: String, token: Any?) {
        if (!gate().keepAsTyped) return
        tracker.onCorrectionUndone(restored, token)
    }

    /**
     * A backspace that deletes one position. [textBeforeCursor] is only asked for when something is watched
     * (it is a round trip to the app). Deleting into the word of a taken-back correction withdraws the double
     * count.
     */
    fun onBackspace(selectionMode: Boolean, ownFieldActive: Boolean, textBeforeCursor: () -> CharSequence) {
        if (!RejectedCorrectionRework.watchesBackspace(selectionMode) || ownFieldActive || !tracker.isWatching) return
        tracker.onDeletedIntoWord(textBeforeCursor())?.let { effects.withdrawCount(it) }
    }

    /** What [onWordEnd] found out about the word that was just finished. */
    class WordEnd(val typed: String, val reworked: Boolean, val keepAsTyped: Boolean)

    /**
     * A word ends. [composing] is the word as the editor knows it; while a word is being reworked the cached text
     * can be stale, so the word is then read from the app ([freshTextBeforeCursor], R7-M3).
     */
    fun onWordEnd(composing: String, freshTextBeforeCursor: () -> CharSequence): WordEnd {
        val typed = if (tracker.isReworking) {
            RejectedCorrectionRework.trailingWord(freshTextBeforeCursor()).ifEmpty { composing }
        } else {
            composing
        }
        tracker.onWordFinished(typed)
        val reworked = RejectedCorrectionRework.leavesReworkedWordAlone(tracker.consumeReworking(typed), gate())
        val retyped = gate().keepAsTyped && tracker.shouldKeepAsTyped(typed)
        return WordEnd(typed, reworked, RejectedCorrectionRework.keepsAsTyped(reworked = reworked, retyped = retyped))
    }

    /**
     * The word was left as typed: it becomes the subject (R8-K1), so a second edit of it is noticed.
     */
    fun afterKeptWord(end: WordEnd) {
        if (!gate().keepAsTyped) return
        tracker.onKeptAsTyped(end.typed)
    }
}
