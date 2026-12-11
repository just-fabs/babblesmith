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
 * A third thing can happen to the word of such a trigger: the user deletes into it and finishes it by
 * hand ([onDeletedIntoWord], [consumeReworking]). The question then moves on to whatever word comes out.
 *
 * Two separate things are kept for that (E8b, R7-M2): the *question* (open, shown in the strip; it may
 * be missing because the switch is off, the word was declined, or the word turned out to be known) and
 * the *subject* (the word that has just been restored or left as typed, with an opaque token for what
 * the caller wrote for it). Editing works on the subject, so it does not depend on a question being open.
 *
 * Thread-safe, because the keyboard thread feeds it and the answer comes back from the UI.
 */
class DictionaryPromptTracker {
    private data class Correction(val replaced: String, val inserted: String)

    /** The word just restored / left as typed, question or not; [token] belongs to the caller. */
    private class Subject(val word: String, val fromUndo: Boolean, val token: Any?)

    private val recent = ArrayDeque<Correction>()
    private val declined = HashSet<String>()
    private var subject: Subject? = null
    private var open: String? = null
    private var openFromUndo = false
    private var reworking = false
    private var reworkedWord: String? = null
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

    /**
     * What [onDeletedIntoWord] found: the word that is being edited, whether it came from trigger A, and
     * the token handed in with [onCorrectionUndone] (null for trigger B).
     */
    data class Reworking(val word: String, val undoneCorrection: Boolean, val token: Any? = null)

    /** True from [onDeletedIntoWord] until the next finished word, [endReworking], [close] or [reset]. */
    val isReworking: Boolean
        @Synchronized get() = reworking

    /** True while there is a subject, a question or an editing state, i.e. a backspace may matter. */
    val isWatching: Boolean
        @Synchronized get() = subject != null || open != null || reworking

    /** The word that was just restored or left as typed and may be edited next, or null. */
    val subjectWord: String?
        @Synchronized get() = subject?.word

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

    /**
     * Trigger A: the correction was taken back. The word becomes the subject (with [token], which
     * [onDeletedIntoWord] hands back) whether or not a question is wanted; only with [ask] a question is
     * opened. Returns the word to ask about, or null for no question.
     */
    @Synchronized
    fun onCorrectionUndone(replaced: String, token: Any? = null, ask: Boolean = true): String? {
        val word = replaced.trim()
        if (word.isEmpty()) return null
        subject = Subject(word, fromUndo = true, token = token)
        return if (ask) openFor(word, fromUndo = true) else null
    }

    /**
     * Trigger B, the check: [typedWord] is exactly (case included) a word one of the last corrections
     * replaced, so it should be left alone this time. Independent of the declined set: a "no" only
     * stops the question, the word the user typed twice still stays as typed.
     */
    @Synchronized
    fun shouldKeepAsTyped(typedWord: String): Boolean =
        typedWord.isNotBlank() && recent.any { it.replaced == typedWord }

    /**
     * Trigger B, after [shouldKeepAsTyped] said yes and the word was left alone: the word becomes the
     * subject; only with [ask] a question is opened.
     */
    @Synchronized
    fun onKeptAsTyped(typedWord: String, ask: Boolean = true): String? {
        val word = typedWord.trim()
        if (word.isEmpty()) return null
        subject = Subject(word, fromUndo = false, token = null)
        return if (ask) openFor(word, fromUndo = false) else null
    }

    /**
     * Backspace pressed while the text before the cursor is [textBeforeCursor]. When it ends with the
     * subject (or the standing question's word), a letter of the word is about to go: the question is
     * withdrawn, the word no longer counts as replaced a moment ago, and the next finished word is the one
     * to ask about ([consumeReworking]). Returns what was withdrawn, or null when this backspace is none of
     * our business.
     *
     * Text that ends in the word *plus white space* ("…W ") is what stands in the field right after a
     * correction was taken back: that backspace removes the space and keeps everything. Text that is empty
     * or ends in white space *without* ending in the word means the backspace has left the word behind:
     * subject and editing state end then (R7-S1).
     */
    @Synchronized
    fun onDeletedIntoWord(textBeforeCursor: CharSequence): Reworking? {
        val s = subject
        val asked = open
        val word = when {
            s != null && endsWithWord(textBeforeCursor, s.word) -> s.word
            asked != null && endsWithWord(textBeforeCursor, asked) -> asked
            else -> {
                // Empty text does not end the state (R8-S2): nothing was deleted past the word there, a held
                // backspace on a field that is empty by now must not drop what is being edited.
                val leftTheWord = textBeforeCursor.isNotEmpty() && textBeforeCursor.last().isWhitespace() &&
                    !(s != null && endsWithWord(textBeforeCursor.trimEnd(), s.word))
                if (leftTheWord) {
                    // Deleted past the word W that was being edited: W counts as replaced a moment ago again,
                    // so typing W anew stays as typed, as on main (R8-S2).
                    val edited = reworkedWord.takeIf { reworking }
                    endReworking()
                    if (edited != null) rememberReplaced(edited)
                }
                return null
            }
        }
        val own = s?.takeIf { it.word == word }
        val result = Reworking(word = word, undoneCorrection = own?.fromUndo ?: openFromUndo, token = own?.token)
        // Only a word that really was replaced is remembered as replaced again later (R11-S2).
        val wasReplaced = recent.removeAll { it.replaced == word }
        closeQuestion()
        subject = null
        reworking = true
        reworkedWord = word.takeIf { wasReplaced }
        return result
    }

    private fun rememberReplaced(word: String) {
        recent.removeAll { it.replaced == word }
        recent.addLast(Correction(replaced = word, inserted = ""))
        while (recent.size > MAX_REMEMBERED) recent.removeFirst()
    }

    /**
     * Ends "being reworked" and forgets the subject: for whatever else ends the editing of the word (a
     * suggestion tapped, a dictation, a cursor jump the keyboard did not cause). A standing question stays.
     */
    @Synchronized
    fun endReworking() {
        subject = null
        reworking = false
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
     * Counts a finished word, which also ends the subject. Returns true when that was the
     * [QUESTION_LIFETIME_WORDS]th since the question opened, which closes it — the caller then has to take
     * it off the screen.
     */
    @Synchronized
    fun onWordFinished(word: String): Boolean {
        if (word.isBlank()) return false
        subject = null
        if (open == null) return false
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
        closeQuestion()
        subject = null
        reworking = false
    }

    /**
     * Only the question goes (the word turned out to be known, or is not learnable); the subject and the
     * editing state stay, so a taken-back correction can still be taken back (R7-S2).
     */
    @Synchronized
    fun closeQuestion() {
        open = null
        openFromUndo = false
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

    /** [text] ends with [word], and the character before it (if any) is no letter or digit (R7-S3). */
    private fun endsWithWord(text: CharSequence, word: String): Boolean {
        if (word.isEmpty() || !text.endsWith(word)) return false
        val before = text.length - word.length - 1
        return before < 0 || !text[before].isLetterOrDigit()
    }

    companion object {
        const val MAX_REMEMBERED = 3
        const val QUESTION_LIFETIME_WORDS = 3
    }
}
