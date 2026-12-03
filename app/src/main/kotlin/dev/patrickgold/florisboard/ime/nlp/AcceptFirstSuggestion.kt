/*
 * Copyright (C) 2026 FabsCGN (fabs-pad)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.nlp

import dev.patrickgold.florisboard.ime.smartbar.SmartbarLayout

/**
 * Which suggestion the space-bar swipe up takes (E11, fabs8), as plain functions with no Android in them.
 */

/**
 * The word suggestion to accept, or null when the strip has none that fits.
 *
 * Only [WordSuggestionCandidate]s count: the clipboard offer, an emoji, a sum and the system's autofill
 * entries are not words, and a gesture that cannot be seen to land must never paste a password or a
 * phone number. The one the strip highlights ([SuggestionCandidate.isEligibleForAutoCommit]) wins;
 * without one, the first word that is not exactly what stands in the field already.
 */
fun pickSuggestionToAccept(
    candidates: List<SuggestionCandidate>,
    typedWord: String,
): WordSuggestionCandidate? {
    val words = candidates.filterIsInstance<WordSuggestionCandidate>().filter { it.text.isNotBlank() }
    return words.firstOrNull { it.isEligibleForAutoCommit }
        ?: words.firstOrNull { it.text.toString() != typedWord }
}

/**
 * What a published list was computed for (fabs-pad, R9-S1): the text before the cursor at that time and a
 * counter that grows with every new list. [tail] is null for a list that belongs to no typed text
 * (a glide's alternatives, a clear). The space-bar swipe up only takes a list whose tail matches the text now,
 * and only once per [version].
 */
data class SuggestionStamp(val tail: String?, val version: Int)

/** A suggestion list together with its [stamp]; immutable, so the two can only be seen as a pair (R10-S2). */
class StampedCandidates(val candidates: List<SuggestionCandidate>, val stamp: SuggestionStamp)

/**
 * Publishes list and stamp in one step: [publish] swaps the whole [StampedCandidates], [current] reads the
 * whole of it. A reader never sees an old list with a new stamp or the other way round (R10-S2).
 */
class CandidatePublication {
    @Volatile
    var current: StampedCandidates = StampedCandidates(emptyList(), SuggestionStamp(null, 0))
        private set

    fun publish(candidates: List<SuggestionCandidate>, stamp: SuggestionStamp) {
        current = StampedCandidates(candidates, stamp)
    }
}

/** How many characters before the cursor say what a suggestion list was computed for (the word and its lead-in). */
const val ACCEPT_TAIL_LENGTH = 24

/** Marks a list that was computed for one of the keyboard's own fields; the field itself is checked by the caller. */
const val ACCEPT_FIELD_TAIL = "\u0000field"

/** What the text before the cursor looks like to the staleness check: its last [ACCEPT_TAIL_LENGTH] characters. */
fun acceptTail(textBeforeCursor: CharSequence): String = textBeforeCursor.takeLast(ACCEPT_TAIL_LENGTH).toString()

/**
 * Whether the strip is showing word suggestions right now (R9-S2). False while the dictionary question or its
 * confirmation stands in it, while the smartbar is off, in the layout "actions only" and while the shared
 * actions row is open on top of the suggestions, while a dictation runs (the strip shows the dictation row,
 * R10-S1) and while the system's inline autofill entries stand in it (R10-S1). Not asked: selection prompt
 * chips (a selection is refused anyway).
 */
fun stripShowsWordSuggestions(
    smartbarEnabled: Boolean,
    layout: SmartbarLayout,
    sharedActionsExpanded: Boolean,
    dictionaryQuestionOpen: Boolean,
    dictionaryConfirmationOpen: Boolean,
    dictating: Boolean = false,
    inlineAutofillShown: Boolean = false,
): Boolean {
    if (!smartbarEnabled || dictionaryQuestionOpen || dictionaryConfirmationOpen) return false
    if (dictating || inlineAutofillShown) return false
    return when (layout) {
        SmartbarLayout.ACTIONS_ONLY -> false
        SmartbarLayout.SUGGESTIONS_ACTIONS_SHARED -> !sharedActionsExpanded
        SmartbarLayout.SUGGESTIONS_ONLY, SmartbarLayout.SUGGESTIONS_ACTIONS_EXTENDED -> true
    }
}

/**
 * Everything the swipe's decision depends on (R9-S4).
 *
 * [listTail] and [listVersion] say what the strip's list was computed for and which publication it is;
 * [currentTail] is the text before the cursor read now. [lastAcceptedVersion] is the publication the last
 * acceptance used: a counter, not a time window.
 */
data class AcceptInput(
    val candidates: List<SuggestionCandidate>,
    val typedWord: String,
    val selectionActive: Boolean,
    val gliding: Boolean,
    val passwordField: Boolean,
    val stripShowsSuggestions: Boolean,
    val listTail: String?,
    val currentTail: String?,
    val listVersion: Int,
    val lastAcceptedVersion: Int?,
)

/**
 * The one decision behind the space-bar swipe up: the suggestion to take, or null for "do nothing".
 *
 * Nothing happens with a selection (a commit would replace it), while the cursor glides (no text, no word),
 * in a password field, when the strip does not show suggestions, when the list belongs to another state of
 * the text than the one now ([listTail] against [currentTail]), and when the list was already used once
 * ([lastAcceptedVersion] equals [listVersion]). Otherwise [pickSuggestionToAccept] chooses.
 */
fun decideAcceptFirstSuggestion(input: AcceptInput): WordSuggestionCandidate? {
    if (input.passwordField || input.selectionActive || input.gliding || !input.stripShowsSuggestions) return null
    if (input.listTail == null || input.listTail != input.currentTail) return null
    if (input.lastAcceptedVersion == input.listVersion) return null
    return pickSuggestionToAccept(input.candidates, input.typedWord)
}
