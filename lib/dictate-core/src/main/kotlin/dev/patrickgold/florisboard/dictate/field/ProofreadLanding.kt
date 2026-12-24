/*
 * Copyright (C) 2026 just-fabs (Babblesmith)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.field

/** What to do with a proofread text once the model has answered. */
enum class ProofreadLanding {
    /** Put the corrected text in the place of the one that was read. */
    WRITE,

    /** Nothing to correct: leave the text alone. */
    RELEASE,

    /** The field is another one by now, or no longer holds what was read: write nothing. */
    REFUSE;

    companion object {
        /**
         * The answer takes seconds, up to two minutes, and nothing keeps the user from typing or leaving
         * meanwhile. A write goes to whatever has the keys at that moment, so it is only allowed over exactly
         * the text that was read, in the field it was read from.
         *
         * @param source the text that was read.
         * @param corrected the text to write.
         * @param readFrom the field [source] was read from, null when that is not known.
         * @param fieldNow the field a write would go to now, null when there is none.
         * @param selectedNow the text of that field, read just now, if all of it is still selected; else null.
         *   Without the selection a write would add to the text instead of replacing it.
         */
        fun of(source: String, corrected: String, readFrom: Any?, fieldNow: Any?, selectedNow: String?) = when {
            corrected == source -> RELEASE
            readFrom != null && readFrom == fieldNow && selectedNow == source -> WRITE
            else -> REFUSE
        }

        /**
         * Whether the field still shows [source], as far as the keyboard can see without selecting anything.
         * Asked before the whole text is selected for the write: an app takes a moment to do that, and a key
         * pressed in that moment replaces everything. Once typing went on nothing will be written anyway.
         *
         * [before] and [after] are only a stretch around the cursor, so they are compared at the place where
         * [cursor] says they stand. That also tells a character deleted at the very start, or a field emptied.
         * With a selection the two do not join up and the answer is no.
         *
         * @param cursor where the cursor stands in the whole text, null when the keyboard has lost track of it.
         * @param before the text in front of the cursor, null when the field cannot say; then [of] decides alone.
         * @param after the same behind the cursor.
         */
        fun stillShows(source: String, cursor: Int?, before: String?, after: String?): Boolean {
            if (before == null || after == null) return true
            if (cursor == null || !source.startsWith(before + after, cursor - before.length)) return false
            return after.isNotEmpty() || cursor == source.length
        }
    }
}
