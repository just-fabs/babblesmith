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
 * Bookkeeping for what follows a rejected silent auto-correction (E8): the word the user insisted on is
 * left as typed, and the count written when a correction was taken back is withdrawn again when the user
 * then edits the restored word.
 *
 * Pure Kotlin on purpose: no editor, no preferences, no coroutines. Everything that depends on the
 * environment (incognito, password fields, the user dictionary being on) is decided by the caller; this
 * class only answers *which* words were replaced a moment ago and *which* word is being edited.
 *
 * Two triggers report the word the user actually typed:
 *  - A: backspace right after the silent correction ([onCorrectionUndone]);
 *  - B: the same word is typed by hand again in the same field ([shouldKeepAsTyped], [onKeptAsTyped]).
 *
 * A third thing can happen to the word of such a trigger: the user deletes into it and finishes it by
 * hand ([onDeletedIntoWord], [consumeReworking]). Whatever word comes out is then left as typed.
 *
 * For that the *subject* is kept (E8b, R7-M2): the word that has just been restored or left as typed,
 * with an opaque token for what the caller wrote for it.
 *
 * Thread-safe, because the keyboard thread feeds it and other threads may reset it.
 */
class RejectedCorrectionTracker {
    private data class Correction(val replaced: String, val inserted: String)

    /** The word just restored / left as typed; [token] belongs to the caller. */
    private class Subject(val word: String, val fromUndo: Boolean, val token: Any?)

    private val recent = ArrayDeque<Correction>()
    private var subject: Subject? = null
    private var reworking = false
    private var reworkedWord: String? = null

    /**
     * What [onDeletedIntoWord] found: the word that is being edited, whether it came from trigger A, and
     * the token handed in with [onCorrectionUndone] (null for trigger B).
     */
    data class Reworking(val word: String, val undoneCorrection: Boolean, val token: Any? = null)

    /** True from [onDeletedIntoWord] until the next finished word, [endReworking] or [reset]. */
    val isReworking: Boolean
        @Synchronized get() = reworking

    /** True while there is a subject or an editing state, i.e. a backspace may matter. */
    val isWatching: Boolean
        @Synchronized get() = subject != null || reworking

    /** The word that was just restored or left as typed and may be edited next, or null. */
    val subjectWord: String?
        @Synchronized get() = subject?.word

    /**
     * Remembers a silent correction of the current field; only the last [MAX_REMEMBERED] are kept.
     *
     * A change of case alone is not a correction in this sense: "i" → "I" is not a spelling the user
     * could insist on.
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
     * [onDeletedIntoWord] hands back).
     */
    @Synchronized
    fun onCorrectionUndone(replaced: String, token: Any? = null) {
        val word = replaced.trim()
        if (word.isEmpty()) return
        subject = Subject(word, fromUndo = true, token = token)
    }

    /**
     * Trigger B, the check: [typedWord] is exactly (case included) a word one of the last corrections
     * replaced, so it should be left alone this time.
     */
    @Synchronized
    fun shouldKeepAsTyped(typedWord: String): Boolean =
        typedWord.isNotBlank() && recent.any { it.replaced == typedWord }

    /**
     * Trigger B, after [shouldKeepAsTyped] said yes and the word was left alone: the word becomes the
     * subject.
     */
    @Synchronized
    fun onKeptAsTyped(typedWord: String) {
        val word = typedWord.trim()
        if (word.isEmpty()) return
        subject = Subject(word, fromUndo = false, token = null)
    }

    /**
     * Backspace pressed while the text before the cursor is [textBeforeCursor]. When it ends with the
     * subject, a letter of the word is about to go: the word no longer counts as replaced a moment ago,
     * and the next finished word is left as typed ([consumeReworking]). Returns what is being edited, or
     * null when this backspace is none of our business.
     *
     * Text that ends in the word *plus white space* ("…W ") is what stands in the field right after a
     * correction was taken back: that backspace removes the space and keeps everything. Text that is empty
     * or ends in white space *without* ending in the word means the backspace has left the word behind:
     * subject and editing state end then (R7-S1).
     */
    @Synchronized
    fun onDeletedIntoWord(textBeforeCursor: CharSequence): Reworking? {
        val s = subject
        if (s == null || !endsWithWord(textBeforeCursor, s.word)) {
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
        val word = s.word
        val result = Reworking(word = word, undoneCorrection = s.fromUndo, token = s.token)
        // Only a word that really was replaced is remembered as replaced again later (R11-S2).
        val wasReplaced = recent.removeAll { it.replaced == word }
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
     * suggestion tapped, a dictation, a glided word, Enter, a cursor jump the keyboard did not cause).
     */
    @Synchronized
    fun endReworking() {
        subject = null
        reworking = false
    }

    /**
     * A word has been finished. True when it is the first one since [onDeletedIntoWord]: it must be left
     * as typed. Ends the state either way; a blank word does not count.
     */
    @Synchronized
    fun consumeReworking(word: String): Boolean {
        if (word.isBlank() || !reworking) return false
        reworking = false
        return true
    }

    /** A finished word ends the subject; a blank word does not count. */
    @Synchronized
    fun onWordFinished(word: String) {
        if (word.isBlank()) return
        subject = null
    }

    /** New field, new typing language or keyboard closed: forget corrections, subject and editing state. */
    @Synchronized
    fun reset() {
        recent.clear()
        endReworking()
    }

    /** [text] ends with [word], and the character before it (if any) is no letter or digit (R7-S3). */
    private fun endsWithWord(text: CharSequence, word: String): Boolean {
        if (word.isEmpty() || !text.endsWith(word)) return false
        val before = text.length - word.length - 1
        return before < 0 || !text[before].isLetterOrDigit()
    }

    companion object {
        const val MAX_REMEMBERED = 3
    }
}
