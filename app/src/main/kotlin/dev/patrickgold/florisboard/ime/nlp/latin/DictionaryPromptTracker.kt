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

/**
 * Bookkeeping for the "add to dictionary?" question that follows a rejected silent auto-correction (E8).
 *
 * Pure Kotlin on purpose: no editor, no preferences, no coroutines. Everything that depends on the
 * environment (incognito, password fields, the user dictionary being on, whether the word is already in
 * it) is decided by the caller; this class only answers *which* word is being asked about, *for how
 * long*, and *which words must not be asked about again*.
 *
 * Two triggers open a question, both reporting the word the user actually typed:
 *  - A: backspace right after the silent correction ([onCorrectionUndone]);
 *  - B: the same word is typed by hand again in the same field ([shouldKeepAsTyped], [onKeptAsTyped]).
 *
 * A third thing can happen to a standing question: the user deletes into its word and finishes it by
 * hand ([onDeletedIntoWord], [consumeReworking]). The question then moves on to whatever word comes out.
 *
 * Thread-safe, because the keyboard thread feeds it and the answer comes back from the UI.
 */
class DictionaryPromptTracker {
    private data class Correction(val replaced: String, val inserted: String)

    private val recent = ArrayDeque<Correction>()
    private val declined = HashSet<String>()
    private var open: String? = null
    private var openFromUndo = false
    private var reworking = false
    private var wordsSinceOpen = 0
    private var generation = 0

    /**
     * Counts [reset]s. An asynchronous follow-up (the dictionary lookup before the question is shown)
     * takes it before it starts and asks [isCurrent] before it acts, so a question from a field that
     * has been left meanwhile is never shown in the next one.
     */
    val resetGeneration: Int
        @Synchronized get() = generation

    /** True when the question about [word] is still the standing one and no [reset] happened since [gen]. */
    @Synchronized
    fun isCurrent(word: String, gen: Int): Boolean = gen == generation && open == word

    /** What [onDeletedIntoWord] found: the word that is being edited and whether it came from trigger A. */
    data class Reworking(val word: String, val undoneCorrection: Boolean)

    /** True from [onDeletedIntoWord] until the next finished word, [close] or [reset]. */
    val isReworking: Boolean
        @Synchronized get() = reworking

    /** The word the standing question is about, or null when none is open. */
    val openWord: String?
        @Synchronized get() = open

    /**
     * Remembers a silent correction of the current field; only the last [MAX_REMEMBERED] are kept.
     *
     * A change of case alone is not a correction in this sense: "i" → "I" is not a spelling the user
     * could want in the dictionary.
     */
    @Synchronized
    fun onSilentCorrection(replaced: String, inserted: String) {
        if (replaced.isBlank() || replaced == inserted) return
        if (replaced.equals(inserted, ignoreCase = true)) return
        recent.addLast(Correction(replaced = replaced, inserted = inserted))
        while (recent.size > MAX_REMEMBERED) recent.removeFirst()
    }

    /** Trigger A: the correction was taken back. Returns the word to ask about, or null for no question. */
    @Synchronized
    fun onCorrectionUndone(replaced: String): String? = openFor(replaced.trim(), fromUndo = true)

    /**
     * Trigger B, the check: [typedWord] is exactly (case included) a word one of the last corrections
     * replaced, so it should be left alone this time. Independent of the declined set: a "no" only
     * stops the question, the word the user typed twice still stays as typed.
     */
    @Synchronized
    fun shouldKeepAsTyped(typedWord: String): Boolean =
        typedWord.isNotBlank() && recent.any { it.replaced == typedWord }

    /** Trigger B, the question: call after [shouldKeepAsTyped] said yes and the word was left alone. */
    @Synchronized
    fun onKeptAsTyped(typedWord: String): String? = openFor(typedWord.trim(), fromUndo = false)

    /**
     * Backspace pressed while the text before the cursor is [textBeforeCursor]. When a question stands
     * and that text ends with its word, a letter of the word is about to go: the question is withdrawn,
     * the word no longer counts as replaced a moment ago, and the next finished word is the one to ask
     * about ([consumeReworking]). Returns what was withdrawn, or null when this backspace is none of our
     * business (no question, or the cursor is not at the end of its word).
     */
    @Synchronized
    fun onDeletedIntoWord(textBeforeCursor: CharSequence): Reworking? {
        val word = open ?: return null
        if (!textBeforeCursor.endsWith(word)) return null
        val result = Reworking(word = word, undoneCorrection = openFromUndo)
        recent.removeAll { it.replaced == word }
        close()
        reworking = true
        return result
    }

    /**
     * A word has been finished. True when it is the first one since [onDeletedIntoWord]: it must be left
     * as typed, and the question is for it. Ends the state either way; a blank word does not count.
     */
    @Synchronized
    fun consumeReworking(word: String): Boolean {
        if (word.isBlank() || !reworking) return false
        reworking = false
        return true
    }

    /**
     * Counts a finished word. Returns true when that was the [QUESTION_LIFETIME_WORDS]th since the
     * question opened, which closes it — the caller then has to take it off the screen.
     */
    @Synchronized
    fun onWordFinished(word: String): Boolean {
        if (word.isBlank() || open == null) return false
        wordsSinceOpen++
        if (wordsSinceOpen < QUESTION_LIFETIME_WORDS) return false
        open = null
        wordsSinceOpen = 0
        return true
    }

    /** The answer was "no": no new question for [word] until the process ends. Closes a standing one. */
    @Synchronized
    fun decline(word: String) {
        declined += word.trim()
        close()
    }

    /** The answer was "yes" (or the question went away otherwise): close without blocking the word. */
    @Synchronized
    fun close() {
        open = null
        openFromUndo = false
        reworking = false
        wordsSinceOpen = 0
    }

    /**
     * New field, new typing language or keyboard closed: forget corrections and the standing question.
     * Declines stay.
     */
    @Synchronized
    fun reset() {
        generation++
        recent.clear()
        close()
    }

    private fun openFor(word: String, fromUndo: Boolean): String? {
        if (word.isEmpty() || word in declined) return null
        open = word
        openFromUndo = fromUndo
        wordsSinceOpen = 0
        return word
    }

    companion object {
        const val MAX_REMEMBERED = 3
        const val QUESTION_LIFETIME_WORDS = 3
    }
}
