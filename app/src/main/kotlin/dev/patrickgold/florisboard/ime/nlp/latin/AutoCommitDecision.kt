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
 * Whether a dictionary correction of an unknown word may be swapped in **silently** — the decision
 * [LatinLanguageProvider.suggest] used to take inline.
 *
 * Pure Kotlin on purpose: `suggest()` needs an Android context and cannot run on the JVM, so the rule
 * lives here and both the provider and the German evaluation (`GermanEvalDecision`) call this very code.
 * A copy in the test would measure the copy.
 *
 * All parameters are mandatory. A new input that a caller forgets must be a compile error, not a default
 * that silently stays true or false.
 */
object AutoCommitDecision {

    /**
     * Step one: is the *slot* open for a silent swap at all (the strip shows every candidate either way).
     *
     * @param autoCorrectOn the user's autocorrect switch.
     * @param slotClaimed an earlier restoration (umlaut, spelling, apostrophe) already took the slot.
     * @param touchReadingPresent the touch decoder produced a reading for this word.
     * @param topTouchCost excess tap distance of its best reading (key-width²), null when it did not
     *   speak about the cost (a dropped or doubled letter).
     * @param tapCount letters typed, one tap each.
     * @param leadFreq dictionary frequency of the first correction (0 when there is none).
     * @param topMargin score lead of the touch reading's winner over its runner-up (positive infinity
     *   without one).
     * @param topKind what the touch reading's winner explains the typed word with (a neighbouring key, a
     *   letter left out or doubled, two swapped); read only when [topTouchCost] is null.
     * @param hadCandidatesBefore the typed word is the beginning of some dictionary word.
     * @param distance1Empty the string reading found nothing at edit distance 1.
     */
    fun allowsSilentSwap(
        autoCorrectOn: Boolean,
        slotClaimed: Boolean,
        touchReadingPresent: Boolean,
        topTouchCost: Float?,
        tapCount: Int,
        leadFreq: Int,
        topMargin: Double,
        topKind: SlipKind,
        hadCandidatesBefore: Boolean,
        distance1Empty: Boolean,
        strength: AutoCorrectStrength,
    ): Boolean = autoCorrectOn && !slotClaimed && when {
        // Decoded from the taps: act only when the fingers really were near that key. This replaces the
        // `hadCandidatesBefore` gate, which suppressed 2.7 % of otherwise correct fixes merely because the
        // typo prefixed some dictionary word — while a bare "a correction exists" rule would rewrite 30 %
        // of correctly typed names.
        topTouchCost != null -> AutoCommitGate.allows(topTouchCost, tapCount, leadFreq, topMargin, strength)
        // A dropped, doubled or swapped letter: the beam cannot see it, the taps say nothing either way.
        // Judged by how clearly the answer leads (AutoCommitGate.allowsEdit), and no longer by whether the
        // typed word happens to begin another one (`nich` begins `nicht`).
        touchReadingPresent -> AutoCommitGate.allowsEdit(topKind, tapCount, topMargin, hadCandidatesBefore, strength)
        else -> !hadCandidatesBefore && !distance1Empty
    }

    /**
     * Step two: may this particular candidate carry the silent swap.
     *
     * @param allowSilentSwap result of [allowsSilentSwap].
     * @param isLeadCorrection it is the first of the corrections.
     * @param personalFixesEmpty nothing of the user's own already took the slot (two bold candidates
     *   would be a lie about which one Space is going to take).
     * @param freq its dictionary frequency, 128..255.
     * @param tapCount letters typed.
     * @param margin score lead over the runner-up (positive infinity without one); null when no touch
     *   reading spoke.
     * @param topTouchCost, topKind as for [allowsSilentSwap].
     */
    fun isEligible(
        allowSilentSwap: Boolean,
        isLeadCorrection: Boolean,
        personalFixesEmpty: Boolean,
        freq: Int,
        tapCount: Int,
        margin: Double?,
        topTouchCost: Float?,
        topKind: SlipKind,
        strength: AutoCorrectStrength,
    ): Boolean = allowSilentSwap && isLeadCorrection && personalFixesEmpty &&
        AutoCommitGate.frequentEnough(freq, tapCount, margin, topTouchCost, topKind, strength)
}
