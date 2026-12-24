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
 * What happens when a typed word ends (E8), decided from two facts so it can be tested without an editor.
 *
 *  - [correct]: the pending auto-correction is applied.
 *  - [learnNormally]: the word goes the ordinary way into the vocabulary (weight 1, slip check and all).
 *    There is deliberately no "trusted" way: a word typed by hand a second time is one more sighting,
 *    not a decision, and the learning ladder must not be skipped by correction + retyping.
 *  - [rememberKept]: the word was left as typed and is remembered, so editing it afterwards is noticed.
 */
data class EndOfWordPlan(val correct: Boolean, val learnNormally: Boolean, val rememberKept: Boolean) {
    companion object {
        /**
         * @param keepAsTyped the word was replaced a moment ago and typed again by hand
         * @param hasCorrection the corrector has a replacement for it (only relevant when not kept)
         */
        fun of(keepAsTyped: Boolean, hasCorrection: Boolean): EndOfWordPlan = when {
            keepAsTyped -> EndOfWordPlan(correct = false, learnNormally = true, rememberKept = true)
            hasCorrection -> EndOfWordPlan(correct = true, learnNormally = false, rememberKept = false)
            else -> EndOfWordPlan(correct = false, learnNormally = true, rememberKept = false)
        }
    }
}
