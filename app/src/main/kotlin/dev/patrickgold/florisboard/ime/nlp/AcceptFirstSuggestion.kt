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
 * Stops one swipe from taking the same suggestion twice.
 *
 * After a commit the strip is refilled asynchronously (the editor's content flow triggers a new
 * suggest(), which computes off the main thread), so a swipe straight afterwards can still see the list
 * of the word just written. A list identical to the one the last acceptance acted on, within [windowMs],
 * is that old list.
 */
class SuggestionAcceptGuard(private val windowMs: Long = 2000L) {
    private var lastList: List<String>? = null
    private var lastAt = 0L

    fun isStale(candidates: List<SuggestionCandidate>, nowMs: Long): Boolean =
        lastList == candidates.map { it.text.toString() } && nowMs - lastAt in 0 until windowMs

    fun remember(candidates: List<SuggestionCandidate>, nowMs: Long) {
        lastList = candidates.map { it.text.toString() }
        lastAt = nowMs
    }
}
