/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.ime.dictionary

import dev.patrickgold.florisboard.ime.nlp.latin.WordLearningGate

/**
 * Taking back one count that was written a moment ago (E8b).
 *
 * Taking an auto-correction back counts the restored word twice
 * ([WordLearningGate.REJECTION_WEIGHT]). When the user then edits that very word, the spelling turns out
 * not to have been intended after all, and that count has to go again — without touching what was there
 * before (earlier real sightings) and without touching anything the user put into the dictionary.
 *
 * Pure: the database code only reads the row, asks here, and carries out the answer.
 */
object LearnedWordWithdrawal {
    sealed interface Decision {
        /** No row, or a row that is not ours to change. */
        data object Nothing : Decision

        /** The row stays with [newCount]. [unpromote]: the count had lifted it into the dictionary; that goes back. */
        data class Lower(val newCount: Int, val unpromote: Boolean) : Decision

        /** The count was all there was: the row goes. [unpromote]: the dictionary entry it created goes too. */
        data class Delete(val unpromote: Boolean) : Decision
    }

    /**
     * @param count the row's count now, or null when there is no row
     * @param promoted whether the row is marked as living in the personal dictionary
     * @param promotedByThisCount whether exactly the count being withdrawn lifted it there (see
     *  [liftedByCount]); a promoted row for which this is false was promoted earlier or entered by hand
     */
    fun decide(count: Int?, promoted: Boolean, promotedByThisCount: Boolean, weight: Int): Decision {
        if (count == null || weight <= 0) return Decision.Nothing
        if (promoted && !promotedByThisCount) return Decision.Nothing
        val unpromote = promoted && promotedByThisCount
        val remaining = count - weight
        return if (remaining <= 0) Decision.Delete(unpromote) else Decision.Lower(remaining, unpromote)
    }

    /**
     * Did adding [weight] to a row that now stands at [countAfter] move it over the promotion threshold?
     * True only when the count without it would not have been promoted yet.
     */
    fun liftedByCount(countAfter: Int, weight: Int): Boolean =
        WordLearningGate.stageOf(countAfter.toDouble()) == WordLearningGate.Stage.PROMOTED &&
            WordLearningGate.stageOf((countAfter - weight).coerceAtLeast(0).toDouble()) != WordLearningGate.Stage.PROMOTED

    /**
     * Whether a promotion may be undone later: only one that exactly this count caused ([liftedByThisCount])
     * and whose dictionary entry this very call created ([insertedEntry] true; null = failed, false = it was
     * there already, typically entered by hand).
     */
    fun promotedByThisCount(liftedByThisCount: Boolean, insertedEntry: Boolean?): Boolean =
        liftedByThisCount && insertedEntry == true
}
