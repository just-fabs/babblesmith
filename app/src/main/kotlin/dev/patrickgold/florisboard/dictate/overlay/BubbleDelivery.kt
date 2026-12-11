/*
 * Copyright (C) 2026 just-fabs (Babblesmith), based on Dictate by DevEmperor
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.overlay

/**
 * Where a dictation started from the floating button ends up, and what happens when there is no place
 * for it (decision E6, "Immer sichtbar").
 *
 * With the button always on screen, a dictation can finish while no text field holds focus. The text is
 * then never lost: it goes to the clipboard and the button says so. The same route serves a field that
 * refuses the write. The system pieces are passed in so the rule can be tested without a phone.
 */
object BubbleDelivery {

    enum class Outcome {
        /** Nothing to deliver (silence), or a field accepted the text. */
        INSERTED,

        /** No field took the text; it is on the clipboard now. */
        COPIED_TO_CLIPBOARD,
    }

    /**
     * Tries [commit] (the accessibility sink's write into the focused field). When it reports failure, or
     * throws, [copyToClipboard] gets the text. An empty [text] is a success: there is nothing to lose.
     */
    fun deliver(text: String, commit: (String) -> Boolean, copyToClipboard: (String) -> Unit): Outcome {
        if (text.isEmpty()) return Outcome.INSERTED
        val inserted = runCatching { commit(text) }.getOrDefault(false)
        if (inserted) return Outcome.INSERTED
        copyToClipboard(text)
        return Outcome.COPIED_TO_CLIPBOARD
    }

    /**
     * The recovery step for a write that already failed: copies [text] and returns true, or does nothing
     * and returns false when there was no failure or nothing to keep.
     */
    fun recoverRefusedInsert(committed: Boolean, text: String, copyToClipboard: (String) -> Unit): Boolean {
        if (committed || text.isEmpty()) return false
        copyToClipboard(text)
        return true
    }
}
